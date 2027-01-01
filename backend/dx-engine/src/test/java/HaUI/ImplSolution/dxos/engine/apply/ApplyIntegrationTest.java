// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.time.BusinessTime;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.engine.catalog.CatalogService;
import HaUI.ImplSolution.dxos.engine.data.RecordCodes;
import HaUI.ImplSolution.dxos.engine.event.AdminEventPublisher;
import HaUI.ImplSolution.dxos.engine.event.WebhookTargets;
import HaUI.ImplSolution.dxos.engine.files.AttachmentCleaner;
import HaUI.ImplSolution.dxos.engine.process.ProcessDeployer;
import HaUI.ImplSolution.dxos.engine.projects.ProjectLinks;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.registry.ModelUseFilter;
import HaUI.ImplSolution.dxos.model.Model;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

// Applying model files on PostgreSQL: the plan, the refusals that protect running data, an apply
// that stops half way, and going back. The schema tool and Keycloak stand in as test doubles.
@Testcontainers
class ApplyIntegrationTest {

  private static final String FIRST =
      """
      format: 1
      name: stock
      roles:
        - name: CLERK
          staff: true
        - name: BUYER
      entities:
        order:
          label: Đơn hàng
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            note: {type: text, label: Ghi chú}
          access: {CLERK: all, BUYER: own}
          process: {family: approval, handler: CLERK, deadline: 48h}
      """;

  private static final String MORE_ROLES =
      FIRST.replace("  - name: BUYER\n", "  - name: BUYER\n  - name: AUDITOR\n");

  private static final String NOTE_REQUIRED =
      FIRST.replace("label: Ghi chú}", "label: Ghi chú, required: true}");

  private static final String LONGER_DEADLINE = FIRST.replace("48h", "72h");

  private static final String NOTE_DROPPED =
      FIRST.replace("      note: {type: text, label: Ghi chú}\n", "");

  // Orders with a choice, and lines that are closed with their order.
  private static final String WITH_LINES =
      FIRST.replace(
              "label: Ghi chú}",
              "label: Ghi chú}\n      kind: {type: choice, label: Loại, options: [A, B]}")
          + """
            line:
              label: Dòng
              owner_via: order
              fields:
                order: {type: reference, to: order, label: Đơn, required: true}
                qty: {type: number, label: Số lượng}
              access: {CLERK: all, BUYER: own}
          """;

  private static final String CALENDAR =
      "calendars:\n  office:\n    days: [mon]\n    hours: ['08:00-12:00']\n";

  private static final String PROCESS =
      "process: {family: approval, handler: CLERK, deadline: 48h}";

  // A model whose process uses a calendar and a field the completion step can read.
  private static final String RICH =
      CALENDAR
          + FIRST
              .replace("entities:", "entities:")
              .replace(
                  "      note: {type: text, label: Ghi chú}\n",
                  "      note: {type: text, label: Ghi chú}\n"
                      + "      team: {type: choice, label: Nhóm, options: [A, B]}\n")
              .replace(
                  PROCESS,
                  "process: {family: approval, handler: CLERK, deadline: 8h, calendar: office}");

  private static String richWith(String process) {
    return RICH.replace(
        "process: {family: approval, handler: CLERK, deadline: 8h, calendar: office}", process);
  }

  private static final ApplyService.Actor ADMIN = new ApplyService.Actor("admin", "Admin");

  @Container
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  private static JdbcTemplate jdbc;

  private final KeycloakAdminClient keycloak = mock(KeycloakAdminClient.class);
  private final ProcessDeployer processes = mock(ProcessDeployer.class);
  private ModelRegistry registry;
  private ApplyService service;
  // The tables the schema tool was last asked for.
  private String desired;
  // What the schema tool finds out of step in tables that exist.
  private List<SchemaTool.Statement> drifted = List.of();

  @BeforeAll
  static void migrate() {
    for (String[] part : new String[][] {{"core", "public"}, {"engine", "engine"}}) {
      Flyway.configure()
          .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
          .schemas(part[1])
          .locations("classpath:db/migration/" + part[0])
          .table("flyway_schema_history_" + part[0])
          .baselineOnMigrate(true)
          .baselineVersion("0")
          .load()
          .migrate();
    }
    jdbc =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    jdbc.execute(
        "DO $$ BEGIN CREATE ROLE report_ro; EXCEPTION WHEN duplicate_object THEN NULL; END $$");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS engine.act_ru_execution "
            + "(proc_inst_id_ text, business_key_ text)");
  }

  @BeforeEach
  void freshStart() {
    jdbc.execute("DROP SCHEMA IF EXISTS m_stock CASCADE");
    jdbc.execute(
        "TRUNCATE engine.apply_step, engine.apply_run, engine.model_version, engine.process_version, engine.record_event,"
            + " engine.record_counter, engine.model_retired, engine.model_removal,"
            + " engine.model_version_removed RESTART IDENTITY CASCADE");
    registry = new ModelRegistry(jdbc);
    registry.reload();
    when(keycloak.clientRoleNames(anyString()))
        .thenReturn(Optional.of(List.of("CLERK", "BUYER", "AUDITOR")));
    when(keycloak.groupExists(anyString())).thenReturn(true);
    service = service("");
  }

  private ApplyService service(String faultStep) {
    WebhookTargets webhooks = mock(WebhookTargets.class);
    when(webhooks.missing(any())).thenReturn(Optional.empty());
    return new ApplyService(
        jdbc,
        keycloak,
        registry,
        schemaTool(),
        mock(AttachmentCleaner.class),
        new ObjectMapper(),
        webhooks,
        mock(AdminEventPublisher.class),
        mock(AuditRecorder.class),
        processes,
        new RecordCodes(
            new NamedParameterJdbcTemplate(jdbc),
            Clock.fixed(Instant.parse("2026-06-15T03:00:00Z"), BusinessTime.ZONE)),
        new TemplateResolver(mock(CatalogService.class)),
        mock(ProjectLinks.class),
        "",
        faultStep);
  }

  // Creates the tables of a model that has none yet and leaves existing tables as they are.
  private SchemaTool schemaTool() {
    SchemaTool tool = mock(SchemaTool.class);
    when(tool.plan(any(), anyString()))
        .thenAnswer(
            call -> {
              Model model = call.getArgument(0);
              desired = call.getArgument(1);
              List<SchemaTool.Statement> statements =
                  hasTables(model)
                      ? drifted
                      : List.of(
                          new SchemaTool.Statement(
                              desired, "table", "create", model.schema() + ".order"));
              return new SchemaTool.Plan("{}", statements);
            });
    doAnswer(
            call -> {
              Model model = call.getArgument(0);
              if (!hasTables(model)) {
                new JdbcTemplate(
                        new DriverManagerDataSource(
                            POSTGRES.getJdbcUrl() + "&currentSchema=" + model.schema(),
                            POSTGRES.getUsername(),
                            POSTGRES.getPassword()))
                    .execute(desired);
              }
              return null;
            })
        .when(tool)
        .apply(any(), any());
    return tool;
  }

  private static boolean hasTables(Model model) {
    return jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.tables WHERE table_schema = ?",
            Long.class,
            model.schema())
        > 0;
  }

  private void applyFirst() {
    service.apply(FIRST, ADMIN, null, null);
  }

  private void applyRich() {
    service.apply(RICH, ADMIN, null, null);
  }

  private static String scenario(int version) {
    return jdbc.queryForObject(
        "SELECT scenario FROM engine.model_version WHERE model = 'stock' AND version = ?",
        String.class,
        version);
  }

  private static void order(String note) {
    jdbc.update(
        "INSERT INTO m_stock.\"order\" (title, note, status, created_by, process_version) "
            + "VALUES ('A', ?, 'submitted', 'buyer', coalesce((SELECT version FROM engine.process_version "
            + "WHERE model = 'stock' AND entity = 'order'), 1))",
        note);
  }

  private static void saveVersion(String model, int version, String content) {
    jdbc.update(
        "INSERT INTO engine.model_version (model, version, hash, content, applied_by) "
            + "VALUES (?, ?, 'h', ?, 'admin')",
        model,
        version,
        content);
  }

  private static long versions() {
    return jdbc.queryForObject("SELECT count(*) FROM engine.model_version", Long.class);
  }

  @Test
  void aPlanOfANewModelChangesNothing() {
    ApplyService.Plan plan = service.plan(FIRST);

    assertEquals(List.of(), plan.affected());
    assertEquals(List.of(new ModelEffects.Unseen("outside", null)), plan.unseen());
    assertEquals("create", plan.action());
    assertEquals(0, plan.fromVersion());
    assertEquals(1, plan.version());
    assertTrue(plan.rejections().isEmpty(), plan.rejections().toString());
    assertEquals(0, versions());
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.schemata WHERE schema_name = 'm_stock'",
            Long.class));
    verify(keycloak, never()).ensureClient(anyString());
  }

  @Test
  void anApplySavesTheVersionAndPreparesEveryPart() {
    ApplyService.Applied applied = service.apply(FIRST, ADMIN, null, null);

    assertEquals("applied", applied.status());
    assertEquals(1, applied.version());
    assertTrue(registry.find("stock").isPresent());
    assertFalse(registry.isHeld("stock"));
    verify(keycloak).ensureClient(anyString());
    assertEquals(1, service.models(false).size());
    assertEquals("done", service.runs("stock").get(0).get("status"));
  }

  @Test
  void theListSaysWhatEachModelDeclares() {
    saveVersion(
        "archive",
        1,
        """
        format: 1
        name: archive
        roles: [{name: CLERK, staff: true}, {name: READER}]
        units: [{name: NORTH}]
        entities:
          letter:
            label: Công văn
            fields:
              title: {type: text}
            access: {CLERK: all}
            process:
              handler: CLERK
              states: {open: {label: Mới}, signed: {label: Đã ký, terminal: true}}
              actions:
                sign: {label: Ký, from: open, to: signed}
          folder:
            fields:
              title: {type: text}
            access: {READER: read}
          loan:
            label: Phiếu mượn
            fields:
              title: {type: text}
            access: {CLERK: all}
            process: {family: approval, handler: CLERK}
        """);
    registry.reload();

    assertEquals(
        new ModelSummary(
            List.of(
                new ModelSummary.RecordType("letter", "Công văn", "custom", "none"),
                new ModelSummary.RecordType("folder", "folder", null, "none"),
                new ModelSummary.RecordType("loan", "Phiếu mượn", "approval", "none")),
            2,
            1),
        service.models(true).get(0).get("summary"));
  }

  private static final String ARCHIVE =
      """
      format: 1
      name: archive
      label: Kho cũ
      roles: [{name: CLERK, staff: true}]
      entities:
        folder:
          fields:
            title: {type: text}
          access: {CLERK: all}
      """;

  @Test
  void theListDescribesTheVersionItNamesBeforeTheRegistryHasReadIt() {
    saveVersion("archive", 1, ARCHIVE);
    registry.reload();
    saveVersion("archive", 2, ARCHIVE.replace("Kho cũ", "Kho mới").replace("folder", "letter"));

    Map<String, Object> listed = service.models(true).get(0);

    assertEquals(2, listed.get("version"));
    assertEquals("Kho mới", listed.get("label"));
    assertEquals(
        new ModelSummary(
            List.of(new ModelSummary.RecordType("letter", "letter", null, "none")), 1, 0),
        listed.get("summary"));
  }

  @Test
  void aModelThatIsLeftOutStaysInTheListWithoutASummary() {
    saveVersion("broken", 1, "format: 1\nname: broken\n");
    registry.reload();

    Map<String, Object> listed = service.models(true).get(0);

    assertEquals(true, listed.get("leftOut"));
    assertNull(listed.get("summary"));
  }

  @Test
  void aCorrectedFileHasNoWarningsInTheListBeforeTheRegistryHasReadIt() {
    saveVersion("archive", 1, ARCHIVE.replace("{CLERK: all}", "{CLERK: read, CLERK: all}"));
    registry.reload();
    assertEquals(1, ((List<?>) service.models(false).get(0).get("warnings")).size());
    saveVersion("archive", 2, ARCHIVE);

    assertEquals(List.of(), service.models(false).get(0).get("warnings"));
  }

  @Test
  void theSameFileAgainIsUnchanged() {
    applyFirst();

    ApplyService.Plan plan = service.plan(FIRST);
    assertEquals("unchanged", plan.action());
    assertEquals(List.of(new ModelEffects.Unseen("outside", null)), plan.unseen());
    assertEquals("unchanged", service.apply(FIRST, ADMIN, null, null).status());
    assertEquals(1, versions());
  }

  @Test
  void aMissingRoleIsRepaired() {
    applyFirst();
    when(keycloak.clientRoleNames(anyString())).thenReturn(Optional.of(List.of("CLERK")));

    assertEquals("repair", service.plan(FIRST).action());
  }

  @Test
  void aChangeMustNameTheRunningVersion() {
    applyFirst();

    assertThrows(InvalidStateException.class, () -> service.apply(MORE_ROLES, ADMIN, null, null));
    assertThrows(InvalidStateException.class, () -> service.apply(MORE_ROLES, ADMIN, 7, null));
    assertEquals(2, service.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.MIGRATION).version());
  }

  @Test
  void aRoleThatUsersStillHoldIsAskedAbout() {
    applyFirst();
    when(keycloak.usersWithClientRole(anyString(), anyString()))
        .thenReturn(List.of(mock(KeycloakAdminClient.Person.class)));

    ApplyService.Plan plan = service.plan(MORE_ROLES);

    assertEquals(1, plan.questions().size());
    assertThrows(InvalidStateException.class, () -> service.apply(MORE_ROLES, ADMIN, 1, null));
  }

  @Test
  void aRiskyChangeNeedsItsLevelAccepted() {
    applyFirst();

    ApplyService.Plan plan = service.plan(NOTE_DROPPED);

    assertEquals("LOSS", plan.level().name());
    assertThrows(InvalidStateException.class, () -> service.apply(NOTE_DROPPED, ADMIN, 1, null));
    assertEquals(1, versions());
  }

  @Test
  void aPlanKeepsItsEffectsWhenApplicationsCannotBeListed() {
    applyFirst();
    when(keycloak.appClients()).thenThrow(new IllegalStateException("down"));

    ApplyService.Plan plan = service.plan(LONGER_DEADLINE);

    assertTrue(plan.affected().stream().anyMatch(a -> "CLERK".equals(a.name())));
    assertTrue(plan.unseen().stream().anyMatch(u -> "apps".equals(u.kind())));
  }

  @Test
  void aRuleOnAValueTheSameChangeWorksOutWaitsForASecondApply() {
    applyFirst();
    order(null);
    String total =
        FIRST.replace(
            "label: Ghi chú}", "label: Ghi chú}\n      size: {type: number, formula: \"1 + 1\"}");
    String both = total.replace("label: Ghi chú}", "label: Ghi chú, required_when: \"size > 1\"}");

    ApplyService.Plan plan = service.plan(both);

    // Judged now the rows hold no size, so they would pass and break the rule once it is filled.
    assertEquals("rejected", plan.action());
    assertTrue(plan.rejections().get(0).contains("order.note"));
    assertThrows(
        InvalidStateException.class, () -> service.apply(both, ADMIN, 1, ModelDiff.Level.LOSS));
    assertEquals("change", service.plan(total).action());
  }

  @Test
  void aRuleThatExistingRowsBreakStopsTheApply() {
    applyFirst();
    order(null);

    ApplyService.Plan plan = service.plan(NOTE_REQUIRED);

    assertEquals("rejected", plan.action());
    assertEquals("note", plan.violations().get(0).field());
    assertEquals(1, plan.violations().get(0).rows());
    assertThrows(
        InvalidStateException.class,
        () -> service.apply(NOTE_REQUIRED, ADMIN, 1, ModelDiff.Level.LOSS));
    assertEquals(1, versions());
    assertFalse(registry.isHeld("stock"));
  }

  @Test
  void aNewRuleIsJudgedOnOpenRecordsAndTheDatabaseLetsOnlyTheClosedOnesThrough() {
    service.apply(WITH_LINES, ADMIN, null, null);
    order(null);
    order(null);
    jdbc.update("UPDATE m_stock.\"order\" SET kind = 'B', status = 'approved' WHERE id = 1");
    jdbc.update(
        "INSERT INTO m_stock.line (created_by, \"order\", qty) VALUES ('b', 1, 50), ('b', 2, 5)");
    String after =
        WITH_LINES
            .replace("label: Ghi chú}", "label: Ghi chú, required: true}")
            .replace("options: [A, B]", "options: [A]")
            .replace("label: Số lượng}", "label: Số lượng, max: 10}");

    ApplyService.Plan plan = service.plan(after);

    assertEquals("rejected", plan.action());
    assertEquals(
        List.of(new ApplyService.Violation("order", "note", "REQUIRED", 1, List.of(2L))),
        plan.violations());
    assertEquals(
        List.of(
            new ApplyService.Violation("order", "note", "REQUIRED", 1, List.of(1L)),
            new ApplyService.Violation("order", "kind", "OPTIONS", 1, List.of(1L)),
            new ApplyService.Violation("line", "qty", "MAX", 1, List.of(1L))),
        plan.closedRows());

    jdbc.update("UPDATE m_stock.\"order\" SET note = 'x' WHERE id = 2");
    service.apply(after, ADMIN, 1, ModelDiff.Level.MIGRATION);

    assertEquals(2, versions());
    assertTrue(desired.contains("CHECK (id <= 1 OR \"note\" IS NOT NULL)"), desired);
    assertTrue(desired.contains("CHECK (id <= 1 OR \"kind\" IN ('A'))"), desired);
    assertTrue(desired.contains("CHECK (id <= 1 OR \"qty\" <= 10)"), desired);
    assertTrue(desired.contains("\"title\" TEXT NOT NULL"), desired);
  }

  @Test
  void anApplyThatStoppedAfterRenamingTheOwnerOfTheLinesStillKnowsWhichAreClosed() {
    service.apply(WITH_LINES, ADMIN, null, null);
    order(null);
    jdbc.update("UPDATE m_stock.\"order\" SET status = 'approved'");
    jdbc.update("INSERT INTO m_stock.line (created_by, \"order\", qty) VALUES ('b', 1, 50)");
    String after =
        WITH_LINES
            .replace("owner_via: order", "owner_via: parent")
            .replace(
                "      order: {type: reference,",
                "      parent: {renamed_from: order, type: reference,")
            .replace("label: Số lượng}", "label: Số lượng, max: 10}");
    ApplyService failing = service("CHANGE_SCHEMA");

    assertThrows(
        IllegalStateException.class,
        () -> failing.apply(after, ADMIN, 1, ModelDiff.Level.MIGRATION));

    assertEquals("applied", service.resume("stock", ADMIN).status());
  }

  @Test
  void aRepairPutsAConstraintBackOnlyWhenNoRowThatCanStillChangeBreaksIt() {
    String limited =
        WITH_LINES.replace("label: Số lượng}", "label: Số lượng, max: 10}")
            + """
              memo:
                label: Ghi nhớ
                fields:
                  size: {type: number, label: Cỡ, min: 0}
                access: {CLERK: all}
            """;
    service.apply(limited, ADMIN, null, null);
    order(null);
    jdbc.execute("ALTER TABLE m_stock.memo DROP CONSTRAINT \"ck_memo_size$min\"");
    jdbc.update("INSERT INTO m_stock.memo (created_by, size) VALUES ('b', -1)");
    drifted =
        List.of(
            new SchemaTool.Statement(
                "ALTER TABLE memo ADD CONSTRAINT ...", "table", "alter", "m_stock.memo"));

    ApplyService.Plan plan = service.plan(limited);

    assertEquals("rejected", plan.action());
    assertEquals(
        List.of(new ApplyService.Violation("memo", "size", "MIN", 1, List.of(1L))),
        plan.violations());
    assertTrue(desired.contains("CHECK (\"size\" >= 0)"), desired);
    assertThrows(
        InvalidStateException.class,
        () -> service.apply(limited, ADMIN, 1, ModelDiff.Level.MIGRATION));
    assertFalse(registry.isHeld("stock"));

    jdbc.update("UPDATE m_stock.memo SET size = 1");
    assertEquals("repair", service.plan(limited).action());
  }

  @Test
  void anotherOwnerOpensTheLinesOfAClosedRecordSoTheyAreJudgedAgain() {
    String limited = WITH_LINES.replace("label: Số lượng}", "label: Số lượng, max: 10}");
    service.apply(WITH_LINES, ADMIN, null, null);
    order(null);
    jdbc.update("UPDATE m_stock.\"order\" SET status = 'approved'");
    jdbc.update("INSERT INTO m_stock.line (created_by, \"order\", qty) VALUES ('b', 1, 50)");

    assertEquals("change", service.plan(limited).action());
    ApplyService.Plan both = service.plan(limited.replace("    owner_via: order\n", ""));
    service.apply(limited, ADMIN, 1, ModelDiff.Level.MIGRATION);
    ApplyService.Plan later = service.plan(limited.replace("    owner_via: order\n", ""));

    List<ApplyService.Violation> broken =
        List.of(new ApplyService.Violation("line", "qty", "MAX", 1, List.of(1L)));
    assertEquals(broken, both.violations());
    assertEquals(broken, later.violations());
  }

  @Test
  void aChoiceAndAUnitThatOnlyClosedRecordsHoldKeepTheirLabels() {
    String before =
        FIRST
            .replace(
                "roles:",
                "units:\n  - {name: EAST, label: Phòng Đông}\n  - {name: WEST, label: Phòng Tây}\nroles:")
            .replace(
                "label: Ghi chú}",
                "label: Ghi chú}\n      dept: {type: unit, label: Đơn vị}\n"
                    + "      tags: {type: choice, label: Nhãn, options: [A, B, C], multiple: true}\n"
                    + "      side: {type: choice, label: Hướng, options: [WEST, A]}");
    service.apply(before, ADMIN, null, null);
    order(null);
    order(null);
    jdbc.update(
        "UPDATE m_stock.\"order\" SET dept = 'WEST', side = 'WEST', tags = '{A,B}', status = 'approved' WHERE id = 1");
    jdbc.update("UPDATE m_stock.\"order\" SET dept = 'EAST', tags = '{A}' WHERE id = 2");
    String after =
        before
            .replace("  - {name: WEST, label: Phòng Tây}\n", "")
            .replace("options: [A, B, C]", "options: [A]")
            .replace("options: [WEST, A]", "options: [A]");

    service.apply(after, ADMIN, 1, ModelDiff.Level.MIGRATION);
    service.apply(after.replace("48h", "72h"), ADMIN, 2, ModelDiff.Level.MIGRATION);

    Model model = registry.require("stock");
    Model.Entity order = model.entities().get("order");
    assertEquals(
        List.of(new Model.Unit("WEST", "Phòng Tây")),
        registry.formerOptions(model, order, order.fields().get("dept")));
    assertEquals(
        List.of(new Model.Unit("B", "B")),
        registry.formerOptions(model, order, order.fields().get("tags")));
    assertEquals("Phòng Tây", registry.unitLabel(model, "WEST"));
    assertEquals("Phòng Đông", registry.unitLabel(model, "EAST"));
  }

  @Test
  void aProcessIsAddedToAnEntityThatHasNoRowsAndRefusedOnceItHasSome() {
    String without =
        FIRST.replace("      " + PROCESS + "\n", "").replace("    " + PROCESS + "\n", "");
    service.apply(without, ADMIN, null, null);

    assertEquals("change", service.plan(FIRST).action());
    jdbc.update("INSERT INTO m_stock.\"order\" (created_by, title) VALUES ('b', 'x')");
    assertEquals("rejected", service.plan(FIRST).action());
    jdbc.update("DELETE FROM m_stock.\"order\"");

    assertEquals("applied", service.apply(FIRST, ADMIN, 1, ModelDiff.Level.MIGRATION).status());
    assertEquals("unchanged", service.plan(FIRST).action());
  }

  @Test
  void aRecordIsClosedByTheRulesItRunsAndNotByTheLatestOnes() {
    String sized =
        FIRST.replace(
            "label: Ghi chú}", "label: Ghi chú}\n      size: {type: number, formula: \"1 + 1\"}");
    String held =
        sized.replace(
            "deadline: 48h}",
            "states: {held: {label: Giữ, terminal: true}},"
                + " actions: {hold: {label: Giữ, from: [submitted], to: held}}}");
    String released =
        held.replace(", terminal: true", "")
            .replace("to: held}}}", "to: held}, back: {label: Trả, from: [held], to: submitted}}}");
    service.apply(held, ADMIN, null, null);
    order(null);
    jdbc.update("UPDATE m_stock.\"order\" SET status = 'held', size = 2");
    service.apply(released, ADMIN, 1, ModelDiff.Level.SAFE);
    order(null);
    jdbc.update("UPDATE m_stock.\"order\" SET status = 'held', size = 2 WHERE id = 2");
    String after =
        released
            .replace("label: Ghi chú}", "label: Ghi chú, required: true}")
            .replace("1 + 1", "1 + 2");

    ApplyService.Plan plan = service.plan(after);

    assertEquals(List.of(2L), plan.violations().get(0).sample());
    assertEquals(List.of(1L), plan.closedRows().get(0).sample());

    jdbc.update("UPDATE m_stock.\"order\" SET note = 'x' WHERE id = 2");
    service.apply(after, ADMIN, 2, ModelDiff.Level.MIGRATION);

    assertEquals(
        List.of(2, 3),
        jdbc.queryForList("SELECT size::int FROM m_stock.\"order\" ORDER BY id", Integer.class));
  }

  @Test
  void aProcessRuleChangeAppliesWhileRecordsAreOpenAndTheyKeepTheirRules() {
    String ownFlow =
        "process: {family: approval, handler: CLERK, deadline: 8h, calendar: office, states:"
            + " {extra: {label: Extra}}, actions: {go: {label: Go, from: [submitted], to: extra},"
            + " back: {label: Back, from: [extra], to: submitted}}}";
    java.util.Map<String, String> changes = new java.util.LinkedHashMap<>();
    changes.put(
        "CHANGE_DEADLINE",
        richWith("process: {family: approval, handler: CLERK, deadline: 72h, calendar: office}"));
    changes.put(
        "CHANGE_SELF_DECISION",
        richWith(
            "process: {family: approval, handler: CLERK, deadline: 8h, calendar: office,"
                + " allow_self_decision: true}"));
    changes.put("CHANGE_FLOW", richWith(ownFlow));
    changes.put(
        "CHANGE_COMPLETION",
        richWith(
            "process: {family: approval, handler: CLERK, deadline: 8h, calendar: office, after:"
                + " {approved: [{do: add_to_group, user: created_by, group_from: team}]}}"));
    changes.put("CHANGE_CALENDAR", RICH.replace("days: [mon]", "days: [tue]"));
    changes.forEach(
        (kind, file) -> {
          freshStart();
          service.apply(RICH, ADMIN, null, null);
          order("x");

          ApplyService.Plan plan = service.plan(file);
          assertFalse("rejected".equals(plan.action()), kind + ": " + plan.rejections());
          assertEquals(1L, plan.openRecords().get("order"), kind);

          service.apply(file, ADMIN, 1, ModelDiff.Level.SAFE);

          assertEquals(2, processVersion(), kind);
          assertEquals(
              1,
              jdbc.queryForObject("SELECT process_version FROM m_stock.\"order\"", Integer.class),
              kind);
        });
  }

  @Test
  void aRecordCannotLoseItsProcessWhileItIsOpen() {
    String without = RICH.replaceAll("    process: .*\n", "");

    applyRich();
    assertFalse("rejected".equals(service.plan(without).action()));

    order("x");
    ApplyService.Plan plan = service.plan(without);
    assertEquals("rejected", plan.action());
    assertTrue(plan.rejections().toString().contains("Cannot change DROP_PROCESS"));
  }

  @Test
  void rulesThatOpenRecordsStillRunKeepTheirFieldsAndRoles() {
    String own =
        FIRST.replace(
            PROCESS,
            "process: {family: approval, handler: CLERK, deadline: 48h, states: {extra: {label:"
                + " Extra}}, actions: {go: {label: Go, from: [submitted], to: extra, require:"
                + " [note]}, back: {label: Back, from: [extra], to: submitted}}}");
    service.apply(own, ADMIN, null, null);

    assertFalse(service.plan(NOTE_DROPPED).rejections().toString().contains("Cannot drop note"));

    order("x");
    ApplyService.Plan plan = service.plan(NOTE_DROPPED);

    assertTrue(
        plan.rejections().toString().contains("Cannot drop note"), plan.rejections().toString());
  }

  @Test
  void aFieldThatDecidesTheDeadlineOfAnOpenRecordStays() {
    service.apply(
        richWith(
            "process: {family: approval, handler: CLERK, deadline: {by: team, values: {A: 4h},"
                + " otherwise: 8h}, calendar: office}"),
        ADMIN,
        null,
        null);
    order("x");

    ApplyService.Plan plan =
        service.plan(
            RICH.replace("      team: {type: choice, label: Nhóm, options: [A, B]}\n", ""));

    assertTrue(
        plan.rejections().toString().contains("Cannot drop team"), plan.rejections().toString());
  }

  @Test
  void aFieldThatTheCompletionOfAnOpenRecordReadsStays() {
    String completes =
        RICH.replace(
            "calendar: office}",
            "calendar: office, after: {approved: [{do: add_to_group, user: created_by,"
                + " group_from: team}]}}");
    service.apply(completes, ADMIN, null, null);
    String dropped = RICH.replace("      team: {type: choice, label: Nhóm, options: [A, B]}\n", "");
    order("x");

    ApplyService.Plan plan = service.plan(dropped);

    assertTrue(
        plan.rejections().toString().contains("Cannot drop team"), plan.rejections().toString());
  }

  @Test
  void theVersionIsNotSavedWithoutTheVersionsOfItsRules() {
    applyFirst();
    order("x");
    jdbc.execute(
        "CREATE FUNCTION engine.refuse() RETURNS trigger LANGUAGE plpgsql AS "
            + "'BEGIN RAISE EXCEPTION ''refused''; END'");
    jdbc.execute(
        "CREATE TRIGGER refuse BEFORE INSERT OR UPDATE ON engine.process_version "
            + "FOR EACH ROW EXECUTE FUNCTION engine.refuse()");
    try {
      assertThrows(
          RuntimeException.class,
          () -> service.apply(LONGER_DEADLINE, ADMIN, 1, ModelDiff.Level.SAFE));
      assertEquals(1, versions());
    } finally {
      jdbc.execute("DROP FUNCTION engine.refuse() CASCADE");
    }

    service.resume("stock", ADMIN);

    assertEquals(2, processVersion());
  }

  @Test
  void aVersionKeepsItsScenarioAndARollbackBringsItBack() {
    String first =
        "arazzo: 1.0.1\ninfo: {title: t, version: 1.0.0}\n"
            + "sourceDescriptions: [{name: api, url: ./openapi.json, type: openapi}]\n"
            + "workflows: [{workflowId: a, steps: [{stepId: s, operationId: listOrder}]}]\n";
    String second = first.replace("workflowId: a", "workflowId: b");
    service.apply(FIRST, ADMIN, null, null, first);

    service.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.SAFE);
    assertEquals(first, scenario(2));

    assertEquals("scenario", service.apply(MORE_ROLES, ADMIN, 2, null, second).status());
    assertEquals(second, scenario(2));
    assertEquals(2, versions());

    service.rollback("stock", ADMIN, 2, ModelDiff.Level.LOSS);
    assertEquals(first, scenario(3));
  }

  @Test
  void aRollbackLeavesEveryRecordOnTheRulesItStartedWith() {
    applyFirst();
    order("first");
    service.apply(MORE_ROLES.replace("48h", "72h"), ADMIN, 1, ModelDiff.Level.SAFE);
    order("second");

    service.rollback("stock", ADMIN, 2, ModelDiff.Level.SAFE);

    Model model = registry.require("stock");
    Model.Entity entity = model.entities().get("order");
    assertEquals(3, registry.processVersion(model, entity));
    assertEquals(
        java.time.Duration.ofHours(48), registry.rulesOf(model, entity, 1).process().deadline());
    assertEquals(
        java.time.Duration.ofHours(72), registry.rulesOf(model, entity, 2).process().deadline());
    assertEquals(
        java.time.Duration.ofHours(48), registry.rulesOf(model, entity, 3).process().deadline());
    assertEquals(
        List.of(1, 2),
        jdbc.queryForList(
            "SELECT process_version FROM m_stock.\"order\" ORDER BY id", Integer.class));
  }

  @Test
  void whatAppliesAtOnceStillReachesRecordsThatAreOpen() {
    applyFirst();
    order("x");
    String changed =
        FIRST
            .replace("deadline: 48h}", "deadline: 48h, actions: {approve: {label: Duyệt nhanh}}}")
            .replace("label: Đơn hàng", "label: Phiếu mua");

    ApplyService.Plan plan = service.plan(changed);

    assertFalse("rejected".equals(plan.action()));
    service.apply(changed, ADMIN, 1, ModelDiff.Level.SAFE);
    assertEquals(2, versions());
    assertEquals(
        "submitted", jdbc.queryForObject("SELECT status FROM m_stock.\"order\"", String.class));
  }

  @Test
  void anApplyWaitsForTheRequestsThatWriteRecordsAndTheirRecordsStay() throws Exception {
    applyFirst();
    CountDownLatch inside = new CountDownLatch(1);
    CountDownLatch leave = new CountDownLatch(1);
    AtomicBoolean applied = new AtomicBoolean();
    ModelUseFilter filter = new ModelUseFilter(registry);

    CompletableFuture<Void> request =
        CompletableFuture.runAsync(
            () -> {
              try {
                filter.doFilter(
                    new MockHttpServletRequest(),
                    new MockHttpServletResponse(),
                    (req, res) -> {
                      registry.require("stock");
                      order("written during the apply");
                      inside.countDown();
                      try {
                        leave.await(20, TimeUnit.SECONDS);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                      }
                    });
              } catch (Exception e) {
                throw new IllegalStateException(e);
              }
            });
    assertTrue(inside.await(20, TimeUnit.SECONDS));

    CompletableFuture<Void> apply =
        CompletableFuture.runAsync(
            () -> {
              service.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.SAFE);
              applied.set(true);
            });
    Thread.sleep(500);
    assertFalse(applied.get(), "the apply goes on only after the request ended");
    assertEquals(1, versions());

    leave.countDown();
    request.get(20, TimeUnit.SECONDS);
    apply.get(20, TimeUnit.SECONDS);

    assertEquals(2, versions());
    assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM m_stock.\"order\"", Long.class));
  }

  @Test
  void anEntityKeepsTheVersionInWhichItsProcessRulesLastChanged() {
    applyFirst();
    assertEquals(1, processVersion());

    service.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.SAFE);
    assertEquals(1, processVersion(), "a change that leaves the process rules keeps the version");

    String longer = MORE_ROLES.replace("48h", "72h");
    service.apply(longer, ADMIN, 2, ModelDiff.Level.SAFE);
    assertEquals(3, processVersion());

    Model model = registry.require("stock");
    Model.Entity order = model.entities().get("order");
    assertEquals(3, registry.processVersion(model, order));
    assertEquals(
        java.time.Duration.ofHours(72), registry.rulesOf(model, order, 3).process().deadline());
    assertEquals(
        java.time.Duration.ofHours(48), registry.rulesOf(model, order, 1).process().deadline());
  }

  // Once no open record runs the rules that name a field, the field can go, and nothing that looks
  // for open records reads those rules again.
  @Test
  void theRulesOfClosedRecordsAreNotAskedForOpenOnes() {
    String promised =
        FIRST
            .replace(
                "label: Ghi chú}", "label: Ghi chú}\n      fix_by: {type: datetime, label: Hẹn}")
            .replace("deadline: 48h", "deadline: 48h, due_at: {submitted: fix_by}");
    service.apply(promised, ADMIN, null, null);
    order("x");
    jdbc.update("UPDATE m_stock.\"order\" SET status = 'approved'");
    service.apply(FIRST, ADMIN, 1, ModelDiff.Level.LOSS);
    jdbc.execute("ALTER TABLE m_stock.\"order\" DROP COLUMN fix_by");
    order("y");

    Model model = registry.require("stock");
    Model.Entity order = model.entities().get("order");
    assertEquals(Set.of(1, 2), registry.versionsOf(model, order));
    assertEquals(Set.of(2), registry.openVersionsOf(model, order));
    service.retire("stock", ADMIN);
    assertEquals("reopened", service.reopen("stock", ADMIN).status());
  }

  @Test
  void aTableFromBeforeTheVersionColumnTakesTheVersionThatRuns() {
    applyFirst();
    order("x");
    jdbc.execute("ALTER TABLE m_stock.\"order\" DROP COLUMN process_version");
    jdbc.execute("DELETE FROM engine.process_version");

    ModelRegistry fresh = new ModelRegistry(jdbc);
    fresh.start();
    fresh.start();

    assertEquals(
        1, jdbc.queryForObject("SELECT process_version FROM m_stock.\"order\"", Integer.class));
    assertEquals(1, processVersion());
    assertEquals(
        1,
        fresh.processVersion(
            fresh.require("stock"), fresh.require("stock").entities().get("order")));
  }

  private static int processVersion() {
    return jdbc.queryForObject(
        "SELECT version FROM engine.process_version WHERE model = 'stock' AND entity = 'order'",
        Integer.class);
  }

  @Test
  void anEntityWithRunningProcessesIsNotDropped() {
    applyFirst();
    jdbc.update("INSERT INTO engine.act_ru_execution VALUES ('p1', 'stock.order.1')");
    String withoutOrder =
        FIRST.substring(0, FIRST.indexOf("  order:"))
            + "  item:\n    label: Hàng\n    fields:\n      title: {type: text, label: Tên}\n"
            + "    access: {CLERK: all}\n";

    ApplyService.Plan plan = service.plan(withoutOrder);

    assertTrue(plan.rejections().toString().contains("process instances running"));
    jdbc.execute("TRUNCATE engine.act_ru_execution");
  }

  @Test
  void anApplyThatStoppedHoldsTheModelUntilItIsResumed() {
    ApplyService failing = service("SAVE_VERSION");

    assertThrows(IllegalStateException.class, () -> failing.apply(FIRST, ADMIN, null, null));
    assertTrue(registry.isHeld("stock"));
    assertEquals("failed", service.runs("stock").get(0).get("status"));
    assertEquals(true, service.models(false).get(0).get("held"));

    assertEquals("applied", service.resume("stock", ADMIN).status());
    assertFalse(registry.isHeld("stock"));
  }

  @Test
  void aFirstApplyThatStoppedCanBeAbandoned() {
    ApplyService failing = service("SAVE_VERSION");
    assertThrows(IllegalStateException.class, () -> failing.apply(FIRST, ADMIN, null, null));

    assertEquals(0, service.abandon("stock", ADMIN).version());

    assertFalse(registry.isHeld("stock"));
    verify(keycloak).deleteClient(anyString());
    assertEquals(0, versions());
  }

  @Test
  void aStoppedChangeIsAbandonedBackToTheRunningVersion() {
    applyFirst();
    ApplyService failing = service("SAVE_VERSION");
    assertThrows(
        IllegalStateException.class,
        () -> failing.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.LOSS));

    assertEquals(1, service.abandon("stock", ADMIN).version());
    assertFalse(registry.isHeld("stock"));
  }

  @Test
  void aModelWithoutAStoppedApplyHasNothingToResume() {
    applyFirst();

    assertThrows(InvalidStateException.class, () -> service.resume("stock", ADMIN));
    assertThrows(InvalidStateException.class, () -> service.planRollback("stock"));
  }

  @Test
  void aRetiredModelTakesNoNewVersionUntilItIsReopened() {
    applyFirst();

    assertEquals("retired", service.retire("stock", ADMIN).status());
    assertEquals("unchanged", service.retire("stock", ADMIN).status());
    assertTrue(registry.isRetired("stock"));
    assertThrows(InvalidStateException.class, () -> service.apply(MORE_ROLES, ADMIN, 1, null));

    assertEquals("reopened", service.reopen("stock", ADMIN).status());
    assertFalse(registry.isRetired("stock"));
    assertEquals(
        "applied", service.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.MIGRATION).status());
  }

  @Test
  void aRemovalNeedsTheNameAndNoOpenRecords() {
    applyFirst();
    order("x");

    assertThrows(IllegalArgumentException.class, () -> service.remove("stock", "other", ADMIN));
    assertThrows(InvalidStateException.class, () -> service.remove("stock", "stock", ADMIN));
    assertEquals(1L, service.planRemove("stock").openRecords().get("order"));
    assertEquals(1, versions());
  }

  @Test
  void aRemovedModelComesBackWithTheNextVersionAndTheNextIds() {
    applyFirst();
    order("x");
    order("y");
    jdbc.update("UPDATE m_stock.\"order\" SET status = 'approved'");

    assertEquals("removed", service.remove("stock", "stock", ADMIN).status());

    assertTrue(registry.find("stock").isEmpty());
    assertEquals(0L, versions());
    assertEquals(
        1L, jdbc.queryForObject("SELECT count(*) FROM engine.model_version_removed", Long.class));
    assertFalse(
        jdbc.queryForObject(
            "SELECT count(*) > 0 FROM information_schema.schemata WHERE schema_name = 'm_stock'",
            Boolean.class));

    assertEquals(2, service.apply(FIRST, ADMIN, null, null).version());
    order("z");
    assertEquals(3L, jdbc.queryForObject("SELECT max(id) FROM m_stock.\"order\"", Long.class));
  }

  @Test
  void aRollbackBringsBackTheEarlierFile() {
    applyFirst();
    service.apply(MORE_ROLES, ADMIN, 1, ModelDiff.Level.MIGRATION);

    assertEquals(2, service.planRollback("stock").fromVersion());
    ApplyService.Applied back = service.rollback("stock", ADMIN, 2, ModelDiff.Level.LOSS);

    assertEquals("applied", back.status());
    assertEquals(2, registry.require("stock").roles().size());
  }

  @Test
  void theStartAppliesOnlyWhatIsSafe(@TempDir Path dir) throws Exception {
    Files.writeString(dir.resolve("stock.yaml"), FIRST);
    ModelBootstrap bootstrap =
        new ModelBootstrap(
            service, keycloak, registry, jdbc, "stock.yaml, absent.yaml", dir.toString(), 1);

    bootstrap.run();
    bootstrap.run();
    assertEquals(1, versions());

    Files.writeString(dir.resolve("stock.yaml"), NOTE_DROPPED);
    bootstrap.run();
    assertEquals(1, versions());

    Files.writeString(dir.resolve("stock.yaml"), "format: 1\nname: Bad Name\n");
    bootstrap.run();
    assertEquals(1, versions());
  }

  @Test
  void aModelLeftByAnApplyIsReadByANewRegistry() {
    applyFirst();

    ModelRegistry reread = new ModelRegistry(jdbc);
    reread.reload();

    assertEquals("Đơn hàng", reread.require("stock").entities().get("order").label());
  }
}
