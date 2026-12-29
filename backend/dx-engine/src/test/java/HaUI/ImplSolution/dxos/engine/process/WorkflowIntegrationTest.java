// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.core.api.exception.ActionNotAllowedException;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.scheduling.JobLock;
import HaUI.ImplSolution.dxos.core.api.time.BusinessTime;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.agents.AgentRecordsPolicy;
import HaUI.ImplSolution.dxos.engine.apply.DdlGenerator;
import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.engine.data.EventLog;
import HaUI.ImplSolution.dxos.engine.data.HistoryChain;
import HaUI.ImplSolution.dxos.engine.data.RecordCodes;
import HaUI.ImplSolution.dxos.engine.data.WebLinks;
import HaUI.ImplSolution.dxos.engine.event.ActionCheck;
import HaUI.ImplSolution.dxos.engine.event.Outbox;
import HaUI.ImplSolution.dxos.engine.event.OverdueSweep;
import HaUI.ImplSolution.dxos.engine.event.RecordEventPublisher;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.files.AttachmentCleaner;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.registry.RecordRules;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.ModelParser;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.ProcessEngineConfiguration;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

// Records going through their process on Flowable and PostgreSQL: who may take which action in
// which state, which rows each person reaches, and what the background jobs do with waiting
// records.
@Testcontainers
class WorkflowIntegrationTest {

  private static final String YAML =
      """
      format: 1
      name: desk
      roles:
        - name: STUDENT
        - name: OFFICER
          staff: true
        - name: SUPERVISOR
          staff: true
      units:
        - name: NORTH
          label: Phòng Bắc
        - name: SOUTH
          label: Phòng Nam
      entities:
        request:
          label: Hồ sơ
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            department: {type: unit, label: Đơn vị, required: true}
            note: {type: text, label: Ghi chú}
          access: {STUDENT: own, OFFICER: unit, SUPERVISOR: read}
          process: {family: approval, handler: OFFICER, deadline: 48h, escalate: [{after: 1h, to: SUPERVISOR}]}
        ticket:
          label: Phiếu
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            fix: {type: text, label: Cách xử lý, filled_by: OFFICER}
            helper: {type: user, label: Người hỗ trợ}
            stamped: {type: date, label: Ngày ghi, default: today, filled_by: OFFICER}
          access: {STUDENT: own, OFFICER: all}
          process:
            family: work_item
            handler: OFFICER
            auto_close: 7d
            after: {closed: [{do: add_to_group, user: helper, group: helpers}]}
        incident:
          label: Sự cố
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            level: {type: choice, label: Mức, options: [high, low], default: high}
            fix_by: {type: datetime, label: Hẹn sửa}
          access: {STUDENT: own, OFFICER: all, SUPERVISOR: read}
          process:
            family: work_item
            handler: OFFICER
            actions:
              reject: {role: SUPERVISOR}
            deadline: {by: level, values: {high: 4h, low: 3d}, otherwise: 1d}
            due_at: {in_progress: fix_by}
        purchase:
          label: Mua sắm
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            amount: {type: number, label: Số tiền}
            due: {type: date, label: Hạn}
            signer: {type: user, label: Người ký}
          access: {STUDENT: own, OFFICER: all, SUPERVISOR: all}
          process:
            family: approval
            handler: [OFFICER, SUPERVISOR]
            actions:
              approve: {role: OFFICER, when: "amount <= 5"}
              escalated_sign: {from: submitted, to: approved, role: SUPERVISOR, when: "amount == 50"}
              named: {from: submitted, to: approved, role: SUPERVISOR, by_field: signer, when: "amount == 7"}
              both: {from: submitted, to: approved, approvals: [OFFICER, SUPERVISOR], when: "amount > 100"}
              reject: {role: OFFICER}
              return: {role: OFFICER}
        inspection:
          label: Kiểm tra
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            passed: {type: boolean, label: Đạt, filled_by: SUPERVISOR}
          access: {STUDENT: own, OFFICER: all, SUPERVISOR: all}
          process:
            family: approval
            handler: [OFFICER, SUPERVISOR]
            actions:
              approve: {role: SUPERVISOR, when: "passed == true"}
              reject: {role: OFFICER}
              return: {role: OFFICER}
        claim:
          label: Đề nghị
          fields:
            title: {type: text, label: Tiêu đề, required: true}
          access: {STUDENT: own, OFFICER: all}
          process: {family: approval, handler: OFFICER, editable_in: [returned]}
        claim_line:
          label: Khoản chi
          fields:
            claim: {type: reference, label: Đề nghị, to: claim, required: true}
            note: {type: text, label: Nội dung}
          access: {STUDENT: own, OFFICER: all}
          owner_via: claim
        claim_extra:
          label: Bổ sung
          fields:
            claim: {type: reference, label: Đề nghị, to: claim, required: true}
            note: {type: text, label: Nội dung}
          access: {STUDENT: own, OFFICER: all}
          owner_via: claim
          after_close: add
        leave:
          label: Nghỉ
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            site: {type: unit, label: Đơn vị, required: true, from_my_units: true}
          access: {STUDENT: own, OFFICER: all}
        memo:
          label: Tờ trình
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            manager: {type: user, label: Quản lý}
          access: {STUDENT: own, OFFICER: all, SUPERVISOR: all}
          process:
            handler: [OFFICER, SUPERVISOR]
            states:
              todo: {label: Mới}
              done: {label: Xong, terminal: true}
            actions:
              pick: {from: todo, to: done, role: OFFICER, by_field: manager}
              sign: {from: todo, to: done, approvals: [OFFICER, SUPERVISOR]}
              settle: {from: todo, to: done, role: OFFICER, approvals: ["field:manager", SUPERVISOR]}
        dossier:
          label: Bộ hồ sơ
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            paper: {type: text, label: Giấy tờ}
          access: {STUDENT: own, OFFICER: all}
          process:
            handler: OFFICER
            states:
              todo: {label: Mới}
              done: {label: Xong, terminal: true}
            actions:
              close: {from: todo, to: done, require: [paper]}
              finish: {from: todo, to: done, by: owner}
        room:
          label: Phòng
          fields:
            title: {type: text, label: Tên, required: true}
          access: {STUDENT: read, OFFICER: all}
        booking:
          label: Lượt đặt
          fields:
            room: {type: reference, label: Phòng, to: room, required: true}
            starts: {type: datetime, label: Từ, required: true}
            ends: {type: datetime, label: Đến, required: true}
          access: {STUDENT: own, OFFICER: all}
          process:
            family: reservation
            handler: OFFICER
            booking: {resource: room, starts: starts, ends: ends}
      """;

  @Container
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  private static final Person USER = new Person();
  private static final AgentCaller AGENTS =
      new AgentCaller(new AgentRecordsPolicy("agent-door"), USER, event -> {});

  private static JdbcTemplate jdbc;
  private static TransactionTemplate transaction;
  private static ProcessEngine engine;
  private static Model model;
  private static Model.Entity request;
  private static Model.Entity ticket;
  private static Model.Entity memo;
  private static Model.Entity claim;
  private static Model.Entity claimLine;
  private static Model.Entity claimExtra;
  private static Model.Entity leave;
  private static Model.Entity incident;
  private static DataService data;
  private static ModelRegistry registry;
  private static OverdueSweep overdue;
  private static AutoCloseSweep autoClose;
  private static boolean accountsAnswer;

  private static final class Person implements UserContext {
    String id = "stu";
    String client = "dxos-web";
    Set<String> roles = Set.of("STUDENT");
    Set<String> groups = Set.of();

    @Override
    public String currentUserId() {
      if (id == null) {
        throw new IllegalStateException("Nobody is signed in");
      }
      return id;
    }

    @Override
    public String currentFullName() {
      return "Name of " + id;
    }

    @Override
    public String clientId() {
      return client;
    }

    @Override
    public Set<String> roles() {
      return Set.of();
    }

    @Override
    public boolean hasRole(String role) {
      return false;
    }

    @Override
    public Set<String> clientRoles(String clientId) {
      return roles;
    }

    @Override
    public Set<String> groups() {
      return groups;
    }

    @Override
    public boolean isStaff() {
      return !roles.contains("STUDENT");
    }
  }

  @BeforeAll
  static void start() {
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
    DataSource source =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    jdbc = new JdbcTemplate(source);
    model = ModelParser.parse(YAML);
    request = model.entities().get("request");
    ticket = model.entities().get("ticket");
    memo = model.entities().get("memo");
    claim = model.entities().get("claim");
    claimLine = model.entities().get("claim_line");
    claimExtra = model.entities().get("claim_extra");
    leave = model.entities().get("leave");
    incident = model.entities().get("incident");
    jdbc.execute(
        "DO $$ BEGIN CREATE ROLE report_ro; EXCEPTION WHEN duplicate_object THEN NULL; END $$");
    jdbc.execute(DdlGenerator.createSchema(model));
    new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl() + "&currentSchema=" + model.schema(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword()))
        .execute(DdlGenerator.desiredState(model, Map.of()));

    DataSourceTransactionManager transactions = new DataSourceTransactionManager(source);
    transaction = new TransactionTemplate(transactions);
    registry = mock(ModelRegistry.class);
    when(registry.require("desk")).thenReturn(model);
    when(registry.find("desk")).thenReturn(Optional.of(model));
    when(registry.all()).thenReturn(List.of(model));
    when(registry.rulesOf(any(), any(), anyInt()))
        .thenAnswer(
            call ->
                new RecordRules(
                    call.getArgument(0), ((Model.Entity) call.getArgument(1)).process()));
    when(registry.versionsOf(any(), any())).thenReturn(Set.of(0));
    when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0));
    JobLock lock = mock(JobLock.class);
    when(lock.runIfFree(anyString(), any()))
        .thenAnswer(
            call -> {
              call.getArgument(1, Runnable.class).run();
              return true;
            });

    ObjectMapper json = new ObjectMapper();
    Clock clock = Clock.fixed(Instant.parse("2026-06-15T03:00:00Z"), BusinessTime.ZONE);
    Deadlines deadlines = new Deadlines(clock);
    HistoryChain chain = new HistoryChain(jdbc, transactions);
    RecordEventPublisher publisher = mock(RecordEventPublisher.class);
    EventLog events = new EventLog(jdbc, USER, publisher, chain, json);
    overdue =
        new OverdueSweep(
            jdbc, registry, lock, publisher, transactions, chain, Duration.ofHours(24));
    RecordStatus status =
        new RecordStatus(jdbc, registry, new Outbox(jdbc, json), events, overdue, deadlines);

    SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
    configuration.setDataSource(source);
    configuration.setTransactionManager(transactions);
    configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_TRUE);
    configuration.setDatabaseSchema("engine");
    configuration.setDatabaseTablePrefix("engine.");
    configuration.setTablePrefixIsSchema(true);
    configuration.setAsyncExecutorActivate(false);
    configuration.setBeans(new java.util.HashMap<>(Map.of("recordStatus", status)));
    engine = configuration.buildProcessEngine();
    for (String name : List.of("approval", "work_item", "reservation")) {
      engine
          .getRepositoryService()
          .createDeployment()
          .addClasspathResource("processes/" + name + ".bpmn20.xml")
          .deploy();
    }
    for (Model.Entity custom :
        List.of(
            memo,
            model.entities().get("purchase"),
            model.entities().get("inspection"),
            model.entities().get("dossier"))) {
      String key = custom.process().processKey(model.name(), custom.name());
      engine
          .getRepositoryService()
          .createDeployment()
          .addString(
              key + ".bpmn20.xml",
              ProcessBpmnGenerator.generate(key, custom.label(), custom.process().definition()))
          .deploy();
    }
    ProcessService process =
        new ProcessService(engine.getRuntimeService(), engine.getTaskService(), status, false);
    autoClose = new AutoCloseSweep(jdbc, registry, lock, process, publisher, chain, transactions);
    KeycloakAdminClient keycloak = mock(KeycloakAdminClient.class);
    when(keycloak.userExists(anyString())).thenReturn(true);
    when(keycloak.enabledUsersWithClientRole(anyString(), anyString()))
        .thenAnswer(
            call -> {
              if (!accountsAnswer) {
                throw new KeycloakAdminException("Keycloak is unreachable");
              }
              return List.of(
                  new KeycloakAdminClient.Person("boss", "Boss"),
                  new KeycloakAdminClient.Person("first", "First"));
            });
    data =
        new DataService(
            new NamedParameterJdbcTemplate(source),
            USER,
            AGENTS,
            process,
            new ProcessRules(),
            new BookingGuard(jdbc, new OpenRecords(jdbc, registry)),
            events,
            keycloak,
            mock(AttachmentCleaner.class),
            mock(ActionCheck.class),
            new RecordCodes(new NamedParameterJdbcTemplate(source), clock),
            deadlines,
            status,
            new WebLinks("", "core"),
            registry,
            transactions);
  }

  @AfterAll
  static void stop() {
    engine.close();
  }

  @BeforeEach
  void emptyTables() {
    for (Model.Entity entity :
        List.of(
            request,
            ticket,
            memo,
            claim,
            incident,
            model.entities().get("purchase"),
            model.entities().get("room"))) {
      engine
          .getRuntimeService()
          .createProcessInstanceQuery()
          .list()
          .forEach(i -> engine.getRuntimeService().deleteProcessInstance(i.getId(), "reset"));
      jdbc.execute("TRUNCATE " + table(entity) + " RESTART IDENTITY CASCADE");
    }
    jdbc.execute("TRUNCATE engine.record_event, engine.record_approval RESTART IDENTITY CASCADE");
    accountsAnswer = true;
    student("stu");
  }

  private static String table(Model.Entity entity) {
    return "\"" + model.schema() + "\".\"" + entity.name() + "\"";
  }

  @Test
  void theDeadlineFollowsTheChoiceAndTheDateFieldWithoutStartingTheClockAgain() {
    student("stu");
    long id =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        incident,
                        new LinkedHashMap<>(Map.of("title", "A", "level", "low")))));
    assertEquals(Duration.ofDays(3), granted(id));
    long unsaid =
        id(tx(() -> data.create(model, incident, new LinkedHashMap<>(Map.of("title", "B")))));
    assertEquals(Duration.ofHours(4), granted(unsaid));
    tx(() -> data.update(model, incident, id, new LinkedHashMap<>(Map.of("level", "high"))));
    assertEquals(Duration.ofHours(4), granted(id));

    officer("north", "NORTH");
    act(incident, id, "start", null);
    assertEquals(Duration.ofHours(4), handled(id));
    Instant promised = Instant.parse("2027-01-01T00:00:00Z");
    tx(
        () ->
            data.update(
                model, incident, id, new LinkedHashMap<>(Map.of("fix_by", promised.toString()))));
    assertEquals(
        promised,
        jdbc.queryForObject(
                "SELECT handle_by FROM " + model.schema() + ".incident WHERE id = ?",
                Timestamp.class,
                id)
            .toInstant());
  }

  // The time given is the one the rules declare, whatever a calendar or a pause of the model adds;
  // only a deadline read from a field is measured.
  @Test
  void aRecordIsWarnedBeforehandOnlyWhenItWasGivenMoreThanTheWindow() {
    student("stu");
    long longer = incidentDueInAnHour("low", 71);
    long shorter = incidentDueInAnHour("high", 3);
    long paused = incidentDueInAnHour("high", 71);
    long promised = incidentDueInAnHour("high", 71);
    long promisedLate = incidentDueInAnHour("low", 3);
    jdbc.update(
        "UPDATE "
            + table(incident)
            + " SET status = 'in_progress', fix_by = handle_by WHERE id IN (?, ?)",
        promised,
        promisedLate);
    Model later = ModelParser.parse(YAML.replace("otherwise: 1d}", "otherwise: 3d}"));
    long unlisted = incidentDueInAnHour("low", 71);
    long listed = incidentDueInAnHour("high", 71);
    jdbc.update(
        "UPDATE " + table(incident) + " SET process_version = 2 WHERE id IN (?, ?)",
        unlisted,
        listed);
    jdbc.update("UPDATE " + table(incident) + " SET level = NULL WHERE id = ?", unlisted);

    when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0, 2));
    doReturn(new RecordRules(later, later.entities().get("incident").process()))
        .when(registry)
        .rulesOf(any(), eq(incident), eq(2));
    try {
      overdue.run();
    } finally {
      when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0));
    }

    assertEquals(List.of(1, 0, 0), warned(longer, shorter, paused));
    assertEquals(List.of(1, 0), warned(promised, promisedLate));
    assertEquals(List.of(1, 0), warned(unlisted, listed));
  }

  // An incident created the given hours ago whose handle_by is an hour from now.
  private static long incidentDueInAnHour(String level, int hoursAgo) {
    long id =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        incident,
                        new LinkedHashMap<>(Map.of("title", level, "level", level)))));
    String back = "now() - make_interval(hours => " + hoursAgo + ")";
    jdbc.update(
        "UPDATE "
            + model.schema()
            + ".incident SET created_at = "
            + back
            + ", handle_by = now() + interval '1 hour' WHERE id = ?",
        id);
    jdbc.update(
        "UPDATE engine.record_event SET at = "
            + back
            + " WHERE entity = 'incident' AND record_id = ?",
        id);
    return id;
  }

  private static List<Integer> warned(long... ids) {
    return Arrays.stream(ids)
        .mapToObj(
            id ->
                jdbc.queryForObject(
                    "SELECT count(*) FROM engine.record_event WHERE entity = 'incident' "
                        + "AND record_id = ? AND action = 'due_soon'",
                    Integer.class,
                    id))
        .toList();
  }

  // The time between the creation of the incident and its handle_by.
  private static Duration granted(long id) {
    return Duration.ofSeconds(
        jdbc.queryForObject(
            "SELECT round(EXTRACT(EPOCH FROM handle_by - created_at)) FROM "
                + model.schema()
                + ".incident WHERE id = ?",
            Long.class,
            id));
  }

  // The time between the step that started the incident and its handle_by.
  private static Duration handled(long id) {
    return Duration.ofSeconds(
        jdbc.queryForObject(
            "SELECT round(EXTRACT(EPOCH FROM i.handle_by - e.at)) FROM "
                + model.schema()
                + ".incident i JOIN "
                + "engine.record_event e ON e.record_id = i.id AND e.entity = 'incident' "
                + "AND e.to_status = 'in_progress' AND e.from_status = 'submitted' WHERE i.id = ?",
            Long.class,
            id));
  }

  private static void signIn(String id, Set<String> roles, Set<String> groups) {
    USER.id = id;
    USER.roles = roles;
    USER.groups = groups;
  }

  private static void student(String id) {
    signIn(id, Set.of("STUDENT"), Set.of());
  }

  private static void officer(String id, String unit) {
    signIn(id, Set.of("OFFICER"), Set.of(unit));
  }

  private static <T> T tx(Supplier<T> work) {
    return transaction.execute(status -> work.get());
  }

  private static long submit(String department) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("title", "Xin giấy xác nhận");
    body.put("department", department);
    return id(tx(() -> data.create(model, request, body)));
  }

  private static long openTicket() {
    return id(tx(() -> data.create(model, ticket, new LinkedHashMap<>(Map.of("title", "Hỏng")))));
  }

  private static long id(Map<String, Object> record) {
    return ((Number) record.get("id")).longValue();
  }

  private static Map<String, Object> act(Model.Entity entity, long id, String action, String note) {
    return tx(() -> data.act(model, entity, id, action, note));
  }

  private static String refusal(Model.Entity entity, long id, String action, String note) {
    RuntimeException e = assertThrows(RuntimeException.class, () -> act(entity, id, action, note));
    if (e instanceof ActionNotAllowedException refused) {
      return refused.getReason();
    }
    if (e instanceof InvalidStateException state) {
      return state.getReason();
    }
    return e.getClass().getSimpleName();
  }

  private static List<String> actions(Model.Entity entity, long id) {
    return tx(() -> data.events(model, entity, id)).stream()
        .map(line -> (String) line.get("action"))
        .toList();
  }

  // What pressing the action would end in, without keeping it: "ok", the reason of the refusal, or
  // the field that is missing.
  private static String pressed(Model.Entity entity, long id, String action) {
    try {
      return transaction.execute(
          status -> {
            status.setRollbackOnly();
            data.act(model, entity, id, action, "note");
            return "ok";
          });
    } catch (ActionNotAllowedException e) {
      return e.getReason();
    } catch (InvalidStateException e) {
      return e.getReason();
    } catch (ModelValidationException e) {
      return "missing " + e.fieldErrors().keySet().iterator().next();
    }
  }

  // The actions a record shows the caller, each checked against pressing it.
  private static Map<String, String> offered(Model.Entity entity, long id) {
    Map<String, String> offered = new LinkedHashMap<>();
    for (DataService.ActionState state : tx(() -> data.actions(model, entity, id))) {
      String said =
          state.reason() != null
              ? state.reason()
              : state.missing().isEmpty() ? "ok" : "missing " + state.missing().get(0).name();
      assertEquals(pressed(entity, id, state.name()), said, state.name() + " by " + USER.id);
      assertEquals("ok".equals(said), state.allowed());
      offered.put(state.name(), said);
    }
    return offered;
  }

  @Test
  void theActionsOfARecordSayWhatPressingThemWouldMeet() {
    Model.Entity dossier = model.entities().get("dossier");
    Model.Entity purchase = model.entities().get("purchase");
    student("stu");
    long paperless =
        id(tx(() -> data.create(model, dossier, new LinkedHashMap<>(Map.of("title", "A")))));
    long small =
        id(
            tx(
                () ->
                    data.create(
                        model, purchase, new LinkedHashMap<>(Map.of("title", "A", "amount", 9)))));
    long signed =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        purchase,
                        new LinkedHashMap<>(Map.of("title", "A", "amount", 7, "signer", "boss")))));
    long large =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        purchase,
                        new LinkedHashMap<>(Map.of("title", "A", "amount", 200)))));
    assertEquals("HANDLER_ONLY", offered(dossier, paperless).get("close"));
    assertEquals("ok", offered(dossier, paperless).get("finish"));

    officer("north", "NORTH");
    assertEquals("missing paper", offered(dossier, paperless).get("close"));
    assertEquals("OWNER_ONLY", offered(dossier, paperless).get("finish"));
    assertEquals("CONDITION_NOT_MET", offered(purchase, small).get("approve"));
    assertEquals("ok", offered(purchase, large).get("both"));
    act(purchase, large, "both", null);
    assertEquals("ALREADY_APPROVED", offered(purchase, large).get("both"));
    officer("second", "NORTH");
    assertEquals("NOT_A_PARTY", offered(purchase, large).get("both"));

    signIn("chief", Set.of("SUPERVISOR"), Set.of());
    assertEquals("NOT_DESIGNATED", offered(purchase, signed).get("named"));

    long own =
        id(
            tx(
                () ->
                    data.create(
                        model, purchase, new LinkedHashMap<>(Map.of("title", "B", "amount", 50)))));
    assertEquals("SELF_DECISION", offered(purchase, own).get("escalated_sign"));

    officer("north", "NORTH");
    tx(() -> data.assign(model, purchase, small, "first"));
    assertEquals("ASSIGNED_TO_OTHER", offered(purchase, small).get("approve"));
  }

  @Test
  void aStepThatNeedsTheAccountsIsNotOfferedWhileTheyCannotBeAsked() {
    Model.Entity memo = model.entities().get("memo");
    student("stu");
    long id =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        memo,
                        new LinkedHashMap<>(Map.of("title", "A", "manager", "boss")))));
    officer("north", "NORTH");
    accountsAnswer = false;

    Map<String, String> said = new LinkedHashMap<>();
    for (DataService.ActionState state : tx(() -> data.actions(model, memo, id))) {
      said.put(state.name(), state.allowed() ? "ok" : state.reason());
    }

    assertEquals(
        Map.of("pick", "ACCOUNTS_UNAVAILABLE", "sign", "ok", "settle", "ACCOUNTS_UNAVAILABLE"),
        said);
  }

  @Test
  void aRecordKeepsTheDeadlineOfTheRulesItWasCreatedUnder() {
    Model changed = ModelParser.parse(YAML.replace("deadline: 48h,", "deadline: 8h,"));
    Model.Entity newer = changed.entities().get("request");
    long older = submit("NORTH");

    when(registry.processVersion(any(), any())).thenReturn(2);
    when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0, 2));
    doReturn(new RecordRules(changed, newer.process())).when(registry).rulesOf(any(), any(), eq(2));
    try {
      long fresh =
          id(
              tx(
                  () ->
                      data.create(
                          model,
                          newer,
                          new LinkedHashMap<>(Map.of("title", "T", "department", "NORTH")))));

      Map<String, Object> first = tx(() -> data.get(model, request, older));
      Map<String, Object> second = tx(() -> data.get(model, newer, fresh));
      assertEquals(0, first.get("process_version"));
      assertEquals(2, second.get("process_version"));
      long hours =
          java.time.Duration.between(
                  (java.time.Instant) second.get("handle_by"),
                  (java.time.Instant) first.get("handle_by"))
              .toHours();
      assertTrue(
          hours >= 39 && hours <= 40, "the older record keeps 48 hours, the newer 8: " + hours);

      officer("north", "NORTH");
      assertEquals(2L, tx(() -> data.countWaiting(model, request)));
      assertEquals("approved", act(request, older, "approve", null).get("status"));
      assertEquals("approved", act(newer, fresh, "approve", null).get("status"));
    } finally {
      when(registry.processVersion(any(), any())).thenReturn(0);
      when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0));
    }
  }

  @Test
  void aSubmittedRecordWaitsForItsHandlerWithADeadline() {
    long id = submit("NORTH");
    Map<String, Object> record = tx(() -> data.get(model, request, id));
    assertEquals("submitted", record.get("status"));
    assertNotNull(record.get("handle_by"));

    officer("north", "NORTH");
    assertEquals(1L, tx(() -> data.countWaiting(model, request)));
    assertEquals(1, tx(() -> data.waiting(model, request, 10)).size());
  }

  @Test
  void anOfficerOfAnotherUnitNeitherSeesNorDecidesTheRecord() {
    long id = submit("NORTH");

    officer("south", "SOUTH");
    assertEquals(0L, tx(() -> data.countWaiting(model, request)));
    assertThrows(ResourceNotFoundException.class, () -> tx(() -> data.get(model, request, id)));
    assertThrows(ResourceNotFoundException.class, () -> act(request, id, "approve", null));
  }

  @Test
  void aSubmitterEditsOnlyInTheStatesTheProcessListsWhileAnOfficerAlwaysCan() {
    long id = id(tx(() -> data.create(model, claim, new LinkedHashMap<>(Map.of("title", "A")))));
    Map<String, Object> edit = new LinkedHashMap<>(Map.of("title", "B"));

    InvalidStateException locked =
        assertThrows(
            InvalidStateException.class, () -> tx(() -> data.update(model, claim, id, edit)));
    assertEquals("RECORD_LOCKED", locked.getReason());

    officer("north", "NORTH");
    tx(() -> data.update(model, claim, id, new LinkedHashMap<>(Map.of("title", "C"))));
    act(claim, id, "return", "Bổ sung");

    student("stu");
    assertEquals("B", tx(() -> data.update(model, claim, id, edit)).get("title"));
  }

  @Test
  void aSubmitterWhoWritesEveryRecordIsHeldToTheListToo() {
    officer("north", "NORTH");
    long id = id(tx(() -> data.create(model, claim, new LinkedHashMap<>(Map.of("title", "A")))));
    Map<String, Object> edit = new LinkedHashMap<>(Map.of("title", "B"));
    Map<String, Object> line = new LinkedHashMap<>(Map.of("claim", id, "note", "later"));

    assertEquals(
        "RECORD_LOCKED",
        assertThrows(
                InvalidStateException.class, () -> tx(() -> data.update(model, claim, id, edit)))
            .getReason());
    assertEquals(
        "RECORD_LOCKED",
        assertThrows(
                InvalidStateException.class,
                () -> tx(() -> data.create(model, claimLine, line, Map.of(), null)))
            .getReason());

    officer("other", "NORTH");
    assertEquals("B", tx(() -> data.update(model, claim, id, edit)).get("title"));
    tx(() -> data.create(model, claimLine, line, Map.of(), null));
  }

  @Test
  void theLinesCreatedWithARecordAreFreeButLinesAddedLaterFollowTheLock() {
    long id =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        claim,
                        new LinkedHashMap<>(Map.of("title", "A")),
                        Map.of(),
                        created ->
                            data.create(
                                model,
                                claimLine,
                                new LinkedHashMap<>(Map.of("claim", created, "note", "first")),
                                Map.of(),
                                null))));

    Map<String, Object> line = new LinkedHashMap<>(Map.of("claim", id, "note", "later"));
    assertEquals(
        "RECORD_LOCKED",
        assertThrows(
                InvalidStateException.class,
                () -> tx(() -> data.create(model, claimLine, line, Map.of(), null)))
            .getReason());
    assertEquals(
        "RECORD_LOCKED",
        assertThrows(
                InvalidStateException.class,
                () -> tx(() -> data.create(model, claimExtra, line, Map.of(), null)))
            .getReason());

    officer("north", "NORTH");
    act(claim, id, "reject", "No");
    student("stu");
    tx(() -> data.create(model, claimExtra, line, Map.of(), null));
  }

  @Test
  void theInboxHoldsOnlyARecordAnActionOfTheRoleCanStillTake() {
    Model.Entity purchase = model.entities().get("purchase");
    List<Long> ids = new ArrayList<>();
    for (int amount : new int[] {3, 7, 50, 500}) {
      Map<String, Object> body = new LinkedHashMap<>(Map.of("title", "T", "amount", amount));
      ids.add(id(tx(() -> data.create(model, purchase, body))));
    }

    // Each of 7, 50 and 500 waits through one path only: by_field, the role and the approvals.
    signIn("boss", Set.of("SUPERVISOR"), Set.of());
    assertEquals(Set.of(ids.get(1), ids.get(2), ids.get(3)), waitingIds(purchase));
    officer("north", "NORTH");
    assertEquals(Set.copyOf(ids), waitingIds(purchase));

    // Records under rules that read a field since given another type, or since removed.
    Model then =
        ModelParser.parse(
            YAML.replace(
                    "amount: {type: number, label: Số tiền}",
                    "amount: {type: text}\n      gone: {type: number}")
                .replace("amount <= 5", "gone <= 5")
                .replace("amount == 50", "amount == abc")
                .replace("amount == 7", "gone == 7")
                .replace("amount > 100", "title == kept"));
    jdbc.update(
        "UPDATE " + table(purchase) + " SET process_version = 2 WHERE id IN (?, ?)",
        ids.get(2),
        ids.get(3));
    jdbc.update("UPDATE " + table(purchase) + " SET title = 'kept' WHERE id = ?", ids.get(3));
    // Constants no column can hold leave the record listed.
    Model unheld =
        ModelParser.parse(
            YAML.replace("amount == 50", "amount < 1e200000")
                .replace("amount > 100", "due > 0000-01-01"));
    when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0, 2));
    try {
      signIn("boss", Set.of("SUPERVISOR"), Set.of());
      doReturn(new RecordRules(then, then.entities().get("purchase").process()))
          .when(registry)
          .rulesOf(any(), any(), eq(2));
      assertEquals(Set.of(ids.get(1), ids.get(3)), waitingIds(purchase));
      doReturn(new RecordRules(unheld, unheld.entities().get("purchase").process()))
          .when(registry)
          .rulesOf(any(), any(), eq(2));
      assertEquals(Set.of(ids.get(1), ids.get(2), ids.get(3)), waitingIds(purchase));
    } finally {
      when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0));
    }
  }

  private static Set<Long> waitingIds(Model.Entity entity) {
    return tx(() -> data.waiting(model, entity, 20)).stream()
        .map(WorkflowIntegrationTest::id)
        .collect(java.util.stream.Collectors.toSet());
  }

  @Test
  void theInboxKeepsARecordWhoseConditionTheRoleFillsItself() {
    Model.Entity inspection = model.entities().get("inspection");
    tx(() -> data.create(model, inspection, new LinkedHashMap<>(Map.of("title", "T"))));

    signIn("boss", Set.of("SUPERVISOR"), Set.of());
    assertEquals(1L, tx(() -> data.countWaiting(model, inspection)));
    jdbc.execute("TRUNCATE " + table(inspection) + " RESTART IDENTITY CASCADE");
  }

  @Test
  void aRecordEscalatedToARoleWaitsInItsInboxUntilItIsDecided() {
    long id = submit("NORTH");
    signIn("boss", Set.of("SUPERVISOR"), Set.of());
    assertEquals(0L, tx(() -> data.countWaiting(model, request)));

    jdbc.update("UPDATE " + table(request) + " SET handle_by = now() - interval '2 hours'");
    jdbc.update(
        "INSERT INTO engine.record_event (model, entity, record_id, action, actor, actor_name, "
            + "from_status, to_status, detail) VALUES ('desk', 'request', ?, 'escalated', "
            + "'system', 'System', 'submitted', 'submitted', '1:0')",
        id);
    assertEquals(1L, tx(() -> data.countWaiting(model, request)));
    assertEquals(1, tx(() -> data.waiting(model, request, 10)).size());

    officer("north", "NORTH");
    act(request, id, "approve", null);
    signIn("boss", Set.of("SUPERVISOR"), Set.of());
    assertEquals(0L, tx(() -> data.countWaiting(model, request)));
  }

  @Test
  void anotherStudentCannotReachTheRecord() {
    long id = submit("NORTH");

    student("other");
    assertThrows(ResourceNotFoundException.class, () -> act(request, id, "withdraw", null));
  }

  @Test
  void theOwnerCannotApproveAndAnObserverCannotDecide() {
    long id = submit("NORTH");
    assertEquals("HANDLER_ONLY", refusal(request, id, "approve", null));

    signIn("boss", Set.of("SUPERVISOR"), Set.of());
    assertThrows(ActionNotAllowedException.class, () -> act(request, id, "approve", null));
    assertEquals("submitted", tx(() -> data.get(model, request, id)).get("status"));
  }

  @Test
  void theCreatorCannotDecideTheirOwnRecord() {
    signIn("both", Set.of("STUDENT", "OFFICER"), Set.of("NORTH"));
    long id = submit("NORTH");

    assertEquals("SELF_DECISION", refusal(request, id, "approve", null));
  }

  @Test
  void anApprovalClosesTheRecordAndNothingFollows() {
    long id = submit("NORTH");
    officer("north", "NORTH");

    Map<String, Object> approved = act(request, id, "approve", null);

    assertEquals("approved", approved.get("status"));
    assertEquals("north", approved.get("decided_by"));
    assertNull(approved.get("handle_by"));
    assertEquals("WRONG_STATE", refusal(request, id, "reject", "muộn"));
    assertEquals(List.of("created", "approve"), actions(request, id));
  }

  @Test
  void aReturnNeedsANoteAndComesBackOnResubmit() {
    long id = submit("NORTH");
    officer("north", "NORTH");
    assertThrows(ModelValidationException.class, () -> act(request, id, "return", " "));
    assertEquals("returned", act(request, id, "return", "Thiếu minh chứng").get("status"));
    assertEquals("OWNER_ONLY", refusal(request, id, "resubmit", null));

    student("stu");
    assertEquals(1L, tx(() -> data.countWaiting(model, request)));
    assertEquals("submitted", act(request, id, "resubmit", null).get("status"));
  }

  @Test
  void theOwnerWithdrawsAnOpenRecord() {
    long id = submit("NORTH");

    assertEquals("withdrawn", act(request, id, "withdraw", null).get("status"));
    assertEquals(0, engine.getRuntimeService().createProcessInstanceQuery().count());
  }

  @Test
  void anUnknownActionIsNotFound() {
    long id = submit("NORTH");

    assertThrows(ResourceNotFoundException.class, () -> act(request, id, "publish", null));
  }

  @Test
  void anActionOnAnOlderVersionIsRefused() {
    long id = submit("NORTH");
    officer("north", "NORTH");

    assertThrows(
        RuntimeException.class, () -> tx(() -> data.act(model, request, id, "approve", null, 99L)));
    assertEquals("submitted", tx(() -> data.get(model, request, id)).get("status"));
  }

  @Test
  void anAssignedRecordIsDecidedByItsAssigneeOnly() {
    long id = submit("NORTH");
    jdbc.update("UPDATE " + table(request) + " SET assignee = 'first' WHERE id = ?", id);

    officer("second", "NORTH");
    assertEquals("ASSIGNED_TO_OTHER", refusal(request, id, "approve", null));
    assertEquals(0L, tx(() -> data.countWaiting(model, request)));

    officer("first", "NORTH");
    assertEquals("approved", act(request, id, "approve", null).get("status"));
  }

  @Test
  void aRecordWithADesignatedPersonIsActedOnByThatPersonOnly() {
    long id = openMemo("boss");

    officer("other", "NORTH");
    assertEquals("NOT_DESIGNATED", refusal(memo, id, "pick", null));

    officer("boss", "NORTH");
    assertEquals("done", act(memo, id, "pick", null).get("status"));
  }

  @Test
  void aBookingIsMissedOnlyOnceItsTimeHasStarted() {
    Model.Entity booking = model.entities().get("booking");
    OffsetDateTime now = OffsetDateTime.now();
    officer("desk", "NORTH");
    long room =
        id(
            tx(
                () ->
                    data.create(
                        model,
                        model.entities().get("room"),
                        new LinkedHashMap<>(Map.of("title", "P101")))));
    Map<String, Object> slot =
        Map.of(
            "room",
            room,
            "starts",
            now.plusHours(1).toString(),
            "ends",
            now.plusHours(2).toString());
    student("stu");
    long id = id(tx(() -> data.create(model, booking, new LinkedHashMap<>(slot))));

    officer("desk", "NORTH");
    act(booking, id, "confirm", null);
    assertEquals("NOT_STARTED", refusal(booking, id, "no_show", null));
    assertEquals("confirmed", tx(() -> data.get(model, booking, id)).get("status"));
    InvalidStateException taken =
        assertThrows(
            InvalidStateException.class,
            () -> tx(() -> data.create(model, booking, new LinkedHashMap<>(slot))));
    assertEquals("SLOT_TAKEN", taken.getReason());

    jdbc.update("UPDATE " + table(booking) + " SET starts = now() WHERE id = ?", id);
    assertEquals("no_show", act(booking, id, "no_show", null).get("status"));
  }

  @Test
  void aRecordMovesOnlyWhenEveryPartyHasAgreedAndNobodyAgreesTwice() {
    long id = openMemo(null);

    officer("first", "NORTH");
    assertEquals("todo", act(memo, id, "sign", null).get("status"));
    assertEquals("ALREADY_APPROVED", refusal(memo, id, "sign", null));

    signIn("chief", Set.of("SUPERVISOR"), Set.of());
    assertEquals("done", act(memo, id, "sign", null).get("status"));
    assertEquals(2, actions(memo, id).stream().filter("approval"::equals).count());
  }

  @Test
  void anAgreementGivenBeforeTheRecordChangedNoLongerCounts() {
    long id = openMemo(null);
    officer("first", "NORTH");
    act(memo, id, "sign", null);

    student("stu");
    tx(() -> data.update(model, memo, id, new LinkedHashMap<>(Map.of("title", "Đề nghị"))));
    officer("first", "NORTH");
    assertEquals("ALREADY_APPROVED", refusal(memo, id, "sign", null));

    student("stu");
    tx(() -> data.update(model, memo, id, new LinkedHashMap<>(Map.of("title", "Khác"))));
    signIn("chief", Set.of("SUPERVISOR"), Set.of());
    assertEquals("todo", act(memo, id, "sign", null).get("status"));

    // The person who changes the record knows what it holds, so their own agreement stays.
    tx(() -> data.update(model, memo, id, new LinkedHashMap<>(Map.of("title", "Khác nữa"))));
    officer("first", "NORTH");
    assertEquals("done", act(memo, id, "sign", null).get("status"));
  }

  @Test
  void anActionOfSeveralPartiesAwaitsOnlyThoseWhoseAgreementStillCounts() {
    long id = openMemo("boss");
    officer("first", "NORTH");
    assertEquals(Map.of("sign", true, "settle", false), awaited(id));
    officer("boss", "NORTH");
    assertEquals(Map.of("sign", true, "settle", true), awaited(id));
    signIn("stu", Set.of("OFFICER", "SUPERVISOR"), Set.of());
    assertEquals(Map.of("sign", false, "settle", false), awaited(id));

    signIn("both", Set.of("OFFICER", "SUPERVISOR"), Set.of());
    act(memo, id, "sign", null);
    assertEquals(Map.of("sign", false, "settle", true), awaited(id));
    officer("first", "NORTH");
    assertEquals(Map.of("sign", false, "settle", false), awaited(id));
    assertEquals("NOT_A_PARTY", refusal(memo, id, "sign", null));
  }

  @Test
  void whoHasAgreedIsToldWhileTheAccountsCannotBeAsked() {
    long id = openMemo("boss");
    accountsAnswer = false;
    officer("first", "NORTH");
    assertEquals(Map.of("sign", true, "settle", true), awaited(id));
  }

  private static Map<String, Boolean> awaited(long id) {
    return tx(() -> data.waiting(model, memo, id)).stream()
        .collect(
            java.util.stream.Collectors.toMap(
                DataService.AwaitedAction::action, DataService.AwaitedAction::awaitsCaller));
  }

  private static long openMemo(String manager) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("title", "Đề nghị");
    body.put("manager", manager);
    return id(tx(() -> data.create(model, memo, body)));
  }

  @Test
  void aWorkItemGoesFromSubmittedToClosed() {
    long id = openTicket();
    officer("fixer", "NORTH");
    assertEquals("in_progress", act(ticket, id, "start", null).get("status"));
    assertEquals("resolved", act(ticket, id, "resolve", null).get("status"));

    student("stu");
    assertEquals("closed", act(ticket, id, "confirm", null).get("status"));
  }

  @Test
  void takingAWorkItemMakesTheCallerItsHolderUnlessALaterStepNeedsSomeoneElse() {
    long id = openTicket();
    officer("first", "NORTH");
    assertEquals("first", act(ticket, id, "start", null).get("assignee"));
    assertEquals("assigned", actions(ticket, id).getLast());
    officer("second", "NORTH");
    assertEquals("ASSIGNED_TO_OTHER", refusal(ticket, id, "resolve", null));

    // Only a supervisor rejects an incident, so the officer who takes one must not hold it.
    student("stu");
    long open =
        id(tx(() -> data.create(model, incident, new LinkedHashMap<>(Map.of("title", "A")))));
    officer("first", "NORTH");
    assertNull(act(incident, open, "start", null).get("assignee"));
  }

  @Test
  void aLateRecordIsReportedOnce() {
    long id = submit("NORTH");
    jdbc.update(
        "UPDATE " + table(request) + " SET handle_by = now() - interval '1 hour' WHERE id = ?", id);

    overdue.run();
    overdue.run();

    assertEquals(List.of("created", "overdue"), actions(request, id));
  }

  @Test
  void aRecordNearItsDeadlineIsAnnounced() {
    long id = submit("NORTH");
    jdbc.update(
        "UPDATE " + table(request) + " SET handle_by = now() + interval '1 hour' WHERE id = ?", id);

    overdue.run();

    assertEquals(List.of("created", "due_soon"), actions(request, id));
  }

  @Test
  void aResolvedWorkItemLeftAloneIsClosedByTheSystem() {
    long id = openTicket();
    long recent = openTicket();
    officer("fixer", "NORTH");
    for (long each : new long[] {id, recent}) {
      act(ticket, each, "start", null);
      act(ticket, each, "resolve", null);
    }
    jdbc.update(
        "UPDATE " + table(ticket) + " SET updated_at = now() - interval '8 days' WHERE id = ?", id);
    jdbc.update(
        "UPDATE engine.record_event SET at = now() - interval '8 days' WHERE record_id = ?", id);

    signIn(null, Set.of(), Set.of());
    autoClose.run();

    student("stu");
    assertEquals("closed", tx(() -> data.get(model, ticket, id)).get("status"));
    assertEquals("resolved", tx(() -> data.get(model, ticket, recent)).get("status"));
    assertEquals(
        List.of("completion_skipped system", "auto_closed system"),
        jdbc.queryForList(
            "SELECT action || ' ' || actor FROM engine.record_event WHERE entity = 'ticket' "
                + "AND record_id = ? AND actor = 'system' ORDER BY id",
            String.class,
            id));
  }

  @Test
  void aUnitFieldTakesOnlyTheUnitsOfTheCallerAndFillsTheOnlyOne() {
    signIn("stu", Set.of("STUDENT"), Set.of("NORTH"));
    Map<String, Object> away = new LinkedHashMap<>(Map.of("title", "A", "site", "SOUTH"));
    assertEquals(
        "UNIT_OUT_OF_REACH",
        assertThrows(
                ActionNotAllowedException.class, () -> tx(() -> data.create(model, leave, away)))
            .getReason());
    Map<String, Object> made =
        tx(() -> data.create(model, leave, new LinkedHashMap<>(Map.of("title", "A"))));
    assertEquals("NORTH", made.get("site"));
    long id = id(made);
    Map<String, Object> move = new LinkedHashMap<>(Map.of("site", "SOUTH"));
    assertThrows(
        ActionNotAllowedException.class, () -> tx(() -> data.update(model, leave, id, move)));

    signIn("stu2", Set.of("STUDENT"), Set.of("NORTH", "SOUTH"));
    assertEquals(
        "SOUTH",
        tx(() ->
                data.create(
                    model, leave, new LinkedHashMap<>(Map.of("title", "B", "site", "SOUTH"))))
            .get("site"));

    officer("north", "NORTH");
    assertEquals("SOUTH", tx(() -> data.update(model, leave, id, move)).get("site"));
    assertEquals(
        "NORTH",
        tx(() -> data.create(model, leave, new LinkedHashMap<>(Map.of("title", "C")))).get("site"));
  }

  @Test
  void aFieldIsFilledOnlyByItsRolesWhileTheStoredValueCanBeSentBack() {
    Map<String, Object> early = new LinkedHashMap<>(Map.of("title", "A", "fix", "reboot"));
    assertEquals(
        "FIELD_ROLE_ONLY",
        assertThrows(
                ActionNotAllowedException.class, () -> tx(() -> data.create(model, ticket, early)))
            .getReason());
    Map<String, Object> made =
        tx(() -> data.create(model, ticket, new LinkedHashMap<>(Map.of("title", "A"))));
    // The default the system sets is not a value the student filled.
    assertNotNull(made.get("stamped"));
    long id = id(made);
    Map<String, Object> fix = new LinkedHashMap<>(Map.of("fix", "reboot"));
    assertThrows(
        ActionNotAllowedException.class, () -> tx(() -> data.update(model, ticket, id, fix)));

    officer("north", "NORTH");
    tx(() -> data.update(model, ticket, id, fix));

    student("stu");
    Map<String, Object> same = new LinkedHashMap<>(Map.of("title", "B", "fix", "reboot"));
    assertEquals("B", tx(() -> data.update(model, ticket, id, same)).get("title"));
  }
}
