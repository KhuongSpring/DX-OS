// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.drafts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.scheduling.AdvisoryJobLock;
import HaUI.ImplSolution.dxos.engine.apply.ApplyService;
import HaUI.ImplSolution.dxos.engine.apply.TemplateResolver;
import HaUI.ImplSolution.dxos.engine.catalog.CatalogService;
import HaUI.ImplSolution.dxos.engine.catalog.ProcessDiagramService;
import HaUI.ImplSolution.dxos.model.ModelException;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

// Drafts on PostgreSQL: what is saved, and what keeps a draft from being applied. Applying itself
// stands in as a test double.
@Testcontainers
class ModelDraftIntegrationTest {

  private static final String FILE =
      """
      format: 1
      name: stock
      roles:
        - name: CLERK
      entities:
        item:
          label: Item
          fields:
            title: {type: text, required: true}
          access: {CLERK: all}
      """;

  private static final ApplyService.Actor ADMIN = new ApplyService.Actor("admin", "Admin");

  @Container
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  private static JdbcTemplate jdbc;

  private final ApplyService models = mock(ApplyService.class);
  private ModelDraftService service;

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
  }

  @BeforeEach
  void freshStart() {
    jdbc.execute("TRUNCATE engine.model_draft, engine.model_version CASCADE");
    TemplateResolver templates = new TemplateResolver(new CatalogService(jdbc, new ObjectMapper()));
    when(models.parse(anyString()))
        .thenAnswer(call -> templates.parse(call.<String>getArgument(0)));
    when(models.apply(anyString(), any(), any(), any(), any()))
        .thenReturn(new ApplyService.Applied("stock", 1, "applied", 1, List.of()));
    service =
        new ModelDraftService(jdbc, models, new AdvisoryJobLock(jdbc), mock(AuditRecorder.class));
  }

  private ModelDraftService.Draft saved() {
    return service.create(new ModelDraftService.NewDraft(FILE, null, "a stock list", null), ADMIN);
  }

  private static void runs(int version) {
    jdbc.update(
        "INSERT INTO engine.model_version (model, version, hash, content, applied_by) "
            + "VALUES ('stock', ?, 'h', ?, 'admin')",
        version,
        FILE);
  }

  private static String reason(Runnable call) {
    return assertThrows(InvalidStateException.class, call::run).getReason();
  }

  @Test
  void aFileTheReaderRefusesIsNotSaved() {
    var draft = new ModelDraftService.NewDraft("format: 1\nname: stock\n", null, null, null);

    assertThrows(ModelException.class, () -> service.create(draft, ADMIN));

    assertEquals(0, service.list(null, null, null, 0, 20).totalElements());
  }

  @Test
  void aDraftThatExtendsATemplateKeepsItsScenario() {
    String scenario =
        (String)
            new CatalogService(jdbc, new ObjectMapper())
                .templates().stream()
                    .filter(template -> "purchase_request".equals(template.get("id")))
                    .findFirst()
                    .orElseThrow()
                    .get("scenario");
    String file = "extends: purchase_request\nname: my_purchase\n";

    var draft =
        service.create(new ModelDraftService.NewDraft(file, null, null, null, scenario), ADMIN);

    assertEquals(scenario, draft.scenario());
  }

  @Test
  void theListIsFilteredByStatusAndModelAndPaged() {
    var first = saved();
    var second = saved();
    service.discard(first.id(), ADMIN);

    assertEquals(2, service.list(null, null, null, 0, 20).totalElements());
    assertEquals(second.id(), service.list("open", "stock", null, 0, 20).items().get(0).id());
    assertEquals(1, service.list("discarded", null, null, 0, 20).totalElements());
    assertEquals(0, service.list(null, "other", null, 0, 20).totalElements());
    assertEquals(first.id(), service.list(null, null, null, 1, 1).items().get(0).id());
  }

  @Test
  void aDraftIsAppliedOnceOnTheVersionItWasWrittenOn() {
    var draft = saved();

    service.apply(draft.id(), draft.revision(), null, ADMIN);

    verify(models).apply(FILE, ADMIN, 0, null, null);
    var closed = service.get(draft.id());
    assertEquals("applied", closed.status());
    assertEquals(1, closed.appliedVersion());
    assertEquals(
        "DRAFT_CLOSED", reason(() -> service.apply(draft.id(), draft.revision(), null, ADMIN)));
  }

  @Test
  void aDraftOfAModelThatChangedSinceIsStaleAndNotApplied() {
    var draft = saved();
    assertFalse(draft.stale());

    runs(1);

    assertTrue(service.get(draft.id()).stale());
    assertEquals(
        "DRAFT_STALE", reason(() -> service.apply(draft.id(), draft.revision(), null, ADMIN)));
    verify(models, never()).apply(anyString(), any(), any(), any(), any());
    var rewritten =
        service.update(draft.id(), new ModelDraftService.ChangedDraft(FILE, null, 1, 1), ADMIN);
    assertFalse(rewritten.stale());
    assertEquals("a stock list", rewritten.request());
  }

  @Test
  void aDraftChangedSinceItWasReadIsNotRunOrApplied() {
    var draft = saved();
    service.update(draft.id(), new ModelDraftService.ChangedDraft(FILE, null, null, 1), ADMIN);

    assertEquals("DRAFT_CHANGED", reason(() -> service.apply(draft.id(), 1, null, ADMIN)));
    assertEquals("DRAFT_CHANGED", reason(() -> service.get(draft.id(), 1)));
    verify(models, never()).apply(anyString(), any(), any(), any(), any());
  }

  @Test
  void aDraftIsNotChangedWhileItIsApplied() {
    var draft = saved();
    when(models.apply(anyString(), any(), any(), any(), any()))
        .thenAnswer(
            call -> {
              assertEquals("DRAFT_BUSY", reason(() -> service.discard(draft.id(), ADMIN)));
              throw new InvalidStateException("refused");
            });

    assertThrows(InvalidStateException.class, () -> service.apply(draft.id(), 1, null, ADMIN));

    assertEquals("open", service.get(draft.id()).status());
  }

  @Test
  void theReviewComparesAnOpenDraftWithTheVersionThatRuns() {
    jdbc.update(
        "INSERT INTO engine.model_version (model, version, hash, content, applied_by) "
            + "VALUES ('stock', 1, 'h', ?, 'admin')",
        FILE.replace("    fields:\n", "    fields:\n      note: {type: text}\n"));
    var draft = saved();

    var review = reviews().review(draft.id());

    assertEquals(1, review.previous().version());
    assertEquals(2, review.previous().facts().entities().get(0).fields().size());
    assertEquals(List.of("note"), review.removed().stream().map(Removal::name).toList());
    assertEquals("item", review.facts().entities().get(0).name());
    assertTrue(review.problems().isEmpty());
  }

  @Test
  void theReviewSaysWhyThereIsNoPlanAndStillShowsTheFile() {
    when(models.plan(anyString())).thenThrow(new InvalidStateException("an apply stopped halfway"));
    var draft = saved();

    var review = reviews().review(draft.id());

    assertNull(review.plan());
    assertNull(review.previous());
    assertEquals(List.of("an apply stopped halfway"), review.problems());
    assertEquals(FILE, review.content());
  }

  @Test
  void theReviewOfAClosedDraftMakesNoPlan() {
    var draft = saved();
    service.discard(draft.id(), ADMIN);

    var review = reviews().review(draft.id());

    assertNull(review.plan());
    assertEquals("item", review.facts().entities().get(0).name());
    verify(models, never()).plan(anyString());
  }

  @Test
  void theReviewOfAClosedDraftComparesWithTheVersionItWasWrittenOn() {
    runs(1);
    var draft = saved();
    service.discard(draft.id(), ADMIN);
    runs(2);

    assertEquals(1, reviews().review(draft.id()).previous().version());
  }

  @Test
  void theWarningsOfALanguageModelAreOutOfDateOnceTheDraftChanges() {
    var draft = saved();
    var warning = new DraftAiReviewService.Finding("request", null, "No quantity");
    var review = new DraftAiReviewService.NewReview(1, 0, "a model", List.of(warning));

    assertTrue(aiReviews().save(draft.id(), review, ADMIN).current());
    assertEquals(List.of(warning), reviews().review(draft.id()).aiReview().findings());
    service.update(draft.id(), new ModelDraftService.ChangedDraft(FILE, "more", null, 1), ADMIN);
    assertFalse(reviews().review(draft.id()).aiReview().current());
    assertEquals("DRAFT_CHANGED", reason(() -> aiReviews().save(draft.id(), review, ADMIN)));
  }

  private ModelReviewService reviews() {
    return new ModelReviewService(
        service,
        aiReviews(),
        models,
        new ProcessDiagramService(mock(TemplateResolver.class)),
        jdbc);
  }

  private DraftAiReviewService aiReviews() {
    return new DraftAiReviewService(jdbc, service, mock(AuditRecorder.class), new ObjectMapper());
  }
}
