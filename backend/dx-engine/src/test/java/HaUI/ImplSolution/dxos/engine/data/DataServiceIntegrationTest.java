// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.core.api.audit.AuditEvent;
import HaUI.ImplSolution.dxos.core.api.dto.PageResponse;
import HaUI.ImplSolution.dxos.core.api.exception.ActionNotAllowedException;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.storage.FileStore;
import HaUI.ImplSolution.dxos.core.api.storage.ObjectStorage;
import HaUI.ImplSolution.dxos.core.api.time.BusinessTime;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.agents.AgentRecordsPolicy;
import HaUI.ImplSolution.dxos.engine.apply.DdlGenerator;
import HaUI.ImplSolution.dxos.engine.event.ActionCheck;
import HaUI.ImplSolution.dxos.engine.event.RecordEventPublisher;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.files.AttachmentCleaner;
import HaUI.ImplSolution.dxos.engine.files.AttachmentService;
import HaUI.ImplSolution.dxos.engine.meta.MetaController;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Preparation;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Proposal;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Target;
import HaUI.ImplSolution.dxos.engine.process.Approvals;
import HaUI.ImplSolution.dxos.engine.process.BookingGuard;
import HaUI.ImplSolution.dxos.engine.process.Deadlines;
import HaUI.ImplSolution.dxos.engine.process.ProcessRules;
import HaUI.ImplSolution.dxos.engine.process.ProcessService;
import HaUI.ImplSolution.dxos.engine.process.RecordStatus;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.registry.RecordRules;
import HaUI.ImplSolution.dxos.engine.trial.TrialExecutor;
import HaUI.ImplSolution.dxos.engine.write.RecordWriter;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.ModelParser;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

// The data service on a real PostgreSQL: the tables come from the DDL of the system itself, the
// history is the real chain, and the signed-in user is the only thing that is set in the test.
@Testcontainers
class DataServiceIntegrationTest {

  private static final String YAML =
      """
      format: 1
      name: shop
      roles:
        - name: STAFF
          staff: true
        - name: BUYER
        - name: AUDITOR
      entities:
        order:
          label: Đơn hàng
          fields:
            title: {type: text, label: Tiêu đề, required: true}
            amount: {type: number, label: Số tiền, min: 0, max: 1000}
            kind: {type: choice, label: Loại, options: [Lẻ, Sỉ], default: Lẻ}
            sku: {type: text, label: Mã hàng, unique: true}
            code: {type: code, format: "DH-{year}-{seq:3}"}
          access: {STAFF: all, BUYER: own, AUDITOR: read}
          ai: {agents: read}
        claim:
          fields:
            title: {type: text, required: true}
            total: {type: number, rollup: "sum(claim_line.amount)"}
            paid: {type: number, rollup: "sum(claim_payment.amount)"}
            scan: {type: file}
          access: {STAFF: all}
          process: {family: approval, handler: STAFF}
          ai: {agents: prepare}
        claim_line:
          owner_via: claim
          fields:
            claim: {type: reference, to: claim, required: true}
            checked: {type: number, rollup: "sum(claim_check.amount)"}
            title: {type: text}
            amount: {type: number}
            proof: {type: file}
          access: {STAFF: all}
        claim_payment:
          owner_via: claim
          fields:
            claim: {type: reference, to: claim, required: true}
            amount: {type: number}
          access: {STAFF: all}
          process: {family: approval, handler: STAFF}
        claim_check:
          owner_via: line
          fields:
            line: {type: reference, to: claim_line, required: true}
            amount: {type: number}
          access: {STAFF: all}
          process: {family: approval, handler: STAFF}
        claim_part:
          owner_via: line
          fields:
            line: {type: reference, to: claim_line, required: true}
          access: {STAFF: all}
        claim_note:
          owner_via: claim
          after_close: add
          fields:
            claim: {type: reference, to: claim, required: true}
            title: {type: text}
          access: {STAFF: all}
        purchase:
          fields:
            title: {type: text, required: true}
            quote: {type: file, required: true}
          access: {STAFF: all}
        purchase_line:
          owner_via: purchase
          fields:
            purchase: {type: reference, to: purchase, required: true}
            item: {type: text, required: true}
          access: {STAFF: all}
        purchase_paper:
          owner_via: purchase
          fields:
            purchase: {type: reference, to: purchase, required: true}
            scan: {type: file, required: true}
          access: {STAFF: all}
        receipt:
          fields:
            kind: {type: choice, options: [cash, bank]}
            proof: {type: file, required_when: "kind == bank"}
            total: {type: number, rollup: "sum(receipt_line.amount)"}
            invoice: {type: file, required_when: "total > 100"}
          access: {STAFF: all}
        receipt_line:
          owner_via: receipt
          fields:
            receipt: {type: reference, to: receipt, required: true}
            amount: {type: number}
          access: {STAFF: all}
        fund:
          fields:
            name: {type: text}
          access: {STAFF: all, BUYER: own}
        spend:
          fields:
            fund: {type: reference, to: fund}
            amount: {type: number}
          access: {STAFF: all, BUYER: read, AUDITOR: read}
          ai: {agents: read}
        tariff:
          fields:
            rate: {type: number}
          access: {STAFF: all}
        bill:
          fields:
            starts: {type: date}
            ends: {type: date, valid_when: "ends >= starts"}
            days: {type: number, formula: "ends - starts"}
            total: {type: number, rollup: "sum(bill_line.amount)"}
            reason: {type: text, required_when: "total > 100"}
            deposit: {type: number, valid_when: "deposit <= total"}
          access: {STAFF: all}
          ai: {agents: prepare}
        bill_line:
          owner_via: bill
          fields:
            bill: {type: reference, to: bill, required: true}
            tariff: {type: reference, to: tariff}
            rate: {type: number, copy: "tariff.rate"}
            total_then: {type: number, copy: "bill.total"}
            amount: {type: number}
          access: {STAFF: all}
        bill_note:
          owner_via: bill
          fields:
            bill: {type: reference, to: bill, required: true}
            note: {type: text}
            reply_to: {type: reference, to: bill_note}
            noted: {type: datetime, default: now}
          access: {STAFF: all}
      """;

  @Container
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  private static JdbcTemplate jdbc;
  private static Model model;
  private static Model.Entity order;
  private static HistoryChain chain;
  private static DataService data;
  private static ModelRegistry registry;
  private static RecordWriter writer;
  private static AttachmentService attachments;
  private static PreparationService preparations;
  private static TransactionTemplate tx;
  private static final TestUser USER = new TestUser();
  private static final List<AuditEvent> READS = new ArrayList<>();
  private static final AgentCaller AGENTS =
      new AgentCaller(new AgentRecordsPolicy("agent-door"), USER, READS::add);

  // The person who is signed in and the roles they hold in the model.
  private static final class TestUser implements UserContext {
    String id = "u-staff";
    String client = "dxos-web";
    Set<String> roles = Set.of("STAFF");

    @Override
    public String currentUserId() {
      return id;
    }

    @Override
    public String currentFullName() {
      return "Test " + id;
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
      return Set.of();
    }

    @Override
    public boolean isStaff() {
      return roles.contains("STAFF");
    }
  }

  private static void signIn(String id, String... roles) {
    USER.id = id;
    USER.roles = Set.of(roles);
    USER.client = "dxos-web";
  }

  @BeforeAll
  static void start() {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .schemas("engine")
        .locations("classpath:db/migration/engine")
        .table("flyway_schema_history_engine")
        .load()
        .migrate();
    DriverManagerDataSource source =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    jdbc = new JdbcTemplate(source);
    model = ModelParser.parse(YAML);
    order = model.entities().get("order");
    jdbc.execute(
        "DO $$ BEGIN CREATE ROLE report_ro; EXCEPTION WHEN duplicate_object THEN NULL; END $$");
    jdbc.execute(DdlGenerator.createSchema(model));
    jdbc.execute("SET search_path TO \"" + model.schema() + "\"");
    DriverManagerDataSource inSchema =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl() + "&currentSchema=" + model.schema(),
            POSTGRES.getUsername(),
            POSTGRES.getPassword());
    new JdbcTemplate(inSchema).execute(DdlGenerator.desiredState(model, Map.of()));
    registry = mock(ModelRegistry.class);
    when(registry.rulesOf(any(), any(), anyInt()))
        .thenAnswer(
            call ->
                new RecordRules(
                    call.getArgument(0), ((Model.Entity) call.getArgument(1)).process()));
    when(registry.versionsOf(any(), any())).thenReturn(Set.of(0));
    when(registry.openVersionsOf(any(), any())).thenReturn(Set.of(0));
    when(registry.requireWritable(any())).thenReturn(model);
    when(registry.find(any())).thenReturn(Optional.of(model));
    DataSourceTransactionManager transactions = new DataSourceTransactionManager(source);
    chain = new HistoryChain(jdbc, transactions);
    EventLog events =
        new EventLog(jdbc, USER, mock(RecordEventPublisher.class), chain, new ObjectMapper());
    Clock clock = Clock.fixed(Instant.parse("2026-06-15T03:00:00Z"), BusinessTime.ZONE);
    data =
        new DataService(
            new NamedParameterJdbcTemplate(source),
            USER,
            AGENTS,
            mock(ProcessService.class),
            mock(ProcessRules.class),
            mock(BookingGuard.class),
            events,
            mock(KeycloakAdminClient.class),
            mock(AttachmentCleaner.class),
            mock(ActionCheck.class),
            new RecordCodes(new NamedParameterJdbcTemplate(source), clock),
            new Deadlines(clock),
            mock(RecordStatus.class),
            new WebLinks("", "core"),
            registry,
            transactions);
    FileStore files = mock(FileStore.class);
    when(files.store(any(), any(), any(), any())).thenAnswer(call -> UUID.randomUUID().toString());
    attachments =
        new AttachmentService(
            jdbc,
            data,
            files,
            mock(ObjectStorage.class),
            events,
            USER,
            mock(AttachmentCleaner.class),
            20);
    writer = new RecordWriter(data, attachments);
    preparations =
        new PreparationService(
            jdbc,
            registry,
            data,
            writer,
            AGENTS,
            events,
            new WebLinks("https://dxos.test", "full"),
            USER,
            new ObjectMapper());
    // Outside Spring the annotations of a transaction do nothing, so the tests open one.
    tx = new TransactionTemplate(transactions);
  }

  @BeforeEach
  void emptyTables() {
    jdbc.execute(
        "TRUNCATE \""
            + model.schema()
            + "\".\"order\" RESTART IDENTITY; TRUNCATE engine.record_event"
            + " RESTART IDENTITY; TRUNCATE engine.record_counter, engine.record_preparation");
    READS.clear();
    signIn("u-staff", "STAFF");
  }

  private static Map<String, Object> body(Object... pairs) {
    Map<String, Object> body = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      body.put((String) pairs[i], pairs[i + 1]);
    }
    return body;
  }

  private static Map<String, Object> create(Object... pairs) {
    return data.create(model, order, body(pairs));
  }

  private static Map<String, String> params(String... pairs) {
    Map<String, String> params = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      params.put(pairs[i], pairs[i + 1]);
    }
    return params;
  }

  private static Map<String, String> errors(Runnable action) {
    return assertThrows(ModelValidationException.class, action::run).fieldErrors();
  }

  private static List<Object> titles(PageResponse<Map<String, Object>> page) {
    return page.items().stream().map(row -> row.get("title")).toList();
  }

  // --- creating -----------------------------------------------------------------------------

  @Test
  void aCreatedRecordKeepsWhoMadeItItsDefaultsItsCodeAndVersionZero() {
    Map<String, Object> record = create("title", "Đơn đầu", "amount", 250);

    assertTrue(((Number) record.get("id")).longValue() > 0);
    assertEquals("u-staff", record.get("created_by"));
    assertEquals(0L, ((Number) record.get("version")).longValue());
    assertEquals("Lẻ", record.get("kind"));
    assertEquals(
        "DH-"
            + LocalDate.now(Clock.fixed(Instant.parse("2026-06-15T03:00:00Z"), BusinessTime.ZONE))
                .getYear()
            + "-001",
        record.get("code"));
    assertEquals(
        0,
        new java.math.BigDecimal("250")
            .compareTo(new java.math.BigDecimal(record.get("amount").toString())));
    assertNull(record.get("sku"));
  }

  @Test
  void eachNewRecordTakesTheNextCode() {
    create("title", "A");
    Map<String, Object> second = create("title", "B");

    assertTrue(second.get("code").toString().endsWith("-002"), second.get("code").toString());
  }

  @Test
  void aTextOverTheDefaultLengthIsRefusedWithTheFieldNamed() {
    assertEquals(
        "must be at most 10000 characters",
        errors(() -> create("title", "A".repeat(10_001))).get("title"));
    assertEquals(10_000, create("title", "A".repeat(10_000)).get("title").toString().length());
  }

  @Test
  void aRecordWithoutARequiredFieldIsRefusedWithTheFieldNamed() {
    assertEquals("is required", errors(() -> create("amount", 5)).get("title"));
  }

  @Test
  void aFieldTheModelDoesNotHaveIsRefused() {
    assertEquals("unknown field", errors(() -> create("title", "A", "ghost", 1)).get("ghost"));
  }

  @Test
  void theColumnsTheSystemOwnsCannotBeSetByTheCaller() {
    Map<String, String> errors =
        errors(() -> create("title", "A", "created_by", "someone-else", "id", 99));

    assertEquals("cannot be set", errors.get("created_by"));
    assertEquals("cannot be set", errors.get("id"));
  }

  @Test
  void aCodeIsAssignedBySystemAndCannotBeWritten() {
    assertEquals(
        "is assigned by the system", errors(() -> create("title", "A", "code", "X")).get("code"));
  }

  @Test
  void aValueOfTheWrongTypeOrOutsideTheBoundsIsRefused() {
    assertEquals(
        "must be a number", errors(() -> create("title", "A", "amount", "many")).get("amount"));
    // One digit and a thousand zeros.
    assertEquals(
        "must have at most 1000 digits",
        errors(() -> create("title", "A", "amount", "1e1000")).get("amount"));
    assertTrue(errors(() -> create("title", "A", "amount", -1)).containsKey("amount"));
    assertTrue(errors(() -> create("title", "A", "amount", 1001)).containsKey("amount"));
    assertTrue(errors(() -> create("title", "A", "kind", "Khác")).containsKey("kind"));
  }

  @Test
  void aValueUsedTwiceInAUniqueFieldIsRefused() {
    create("title", "A", "sku", "X-1");

    assertEquals("already exists", errors(() -> create("title", "B", "sku", "X-1")).get("sku"));
  }

  @Test
  void aRoleThatCanOnlyReadCannotCreateAndOneWithNoAccessCannotEvenRead() {
    signIn("u-auditor", "AUDITOR");
    ActionNotAllowedException readOnly =
        assertThrows(ActionNotAllowedException.class, () -> create("title", "A"));
    assertEquals("READ_ONLY", readOnly.getReason());

    signIn("u-nobody", "GHOST");
    assertEquals(
        "NO_ROLE_FOR_ENTITY",
        assertThrows(ActionNotAllowedException.class, () -> data.list(model, order, Map.of()))
            .getReason());
    // Nor learn how the entity is set up.
    when(registry.require(model.name())).thenReturn(model);
    MetaController meta = new MetaController(registry, data, USER, AGENTS);
    assertEquals(
        "NO_ROLE_FOR_ENTITY",
        assertThrows(ActionNotAllowedException.class, () -> meta.entity(model.name(), order.name()))
            .getReason());
  }

  @Test
  void anAgentReadsWhatItsOwnerReadsAndOnlyWhatTheModelOpens() {
    Model.Entity fund = model.entities().get("fund");
    Model.Entity spend = model.entities().get("spend");
    signIn("u-ann", "BUYER");
    Map<String, Object> mine = create("title", "Của Ann");
    signIn("u-staff", "STAFF");
    create("title", "Của người khác");
    long money =
        ((Number)
                tx.execute(s -> data.create(model, fund, new HashMap<>(Map.of("name", "Quỹ kín"))))
                    .get("id"))
            .longValue();
    assertEquals(1, data.shownNames(model, fund, List.of(money)).size());

    USER.client = "agent-door";
    assertEquals(2, data.list(model, order, Map.of()).totalElements());
    assertTrue(data.access(model, spend).read());
    assertFalse(data.access(model, order).write());
    assertThrows(ActionNotAllowedException.class, () -> data.get(model, fund, money));
    assertThrows(ActionNotAllowedException.class, () -> data.list(model, fund, Map.of()));
    assertThrows(ActionNotAllowedException.class, () -> data.events(model, fund, money));
    assertTrue(data.shownNames(model, fund, List.of(money)).isEmpty());

    signIn("u-ann", "BUYER");
    USER.client = "agent-door";
    assertEquals(
        List.of(mine.get("id")),
        data.list(model, order, Map.of()).items().stream().map(row -> row.get("id")).toList());
    AGENTS.readRows(model, order, "list", 1);
    USER.client = "dxos-web";
    AGENTS.readRows(model, order, "list", 1);
    assertEquals(List.of("shop/order"), READS.stream().map(AuditEvent::targetId).toList());
  }

  // --- what an agent prepares ---------------------------------------------------------------

  private static Preparation prepare(String entity, Long id, Map<String, Object> fields) {
    return tx.execute(
        status ->
            preparations.save(
                new Target(id == null ? "create" : "change", "shop", entity, id, null),
                new Proposal(fields, null, "Theo trường title", null, null)));
  }

  private static List<String> missing(Preparation prepared) {
    return prepared.missing().stream().map(DataService.MissingField::name).toList();
  }

  @Test
  void whatAnAgentPreparesIsJudgedAsTheWriteAndWritesNoRecord() {
    long claim =
        ((Number) data.create(model, model.entities().get("claim"), body("title", "A")).get("id"))
            .longValue();
    long tariff =
        ((Number) data.create(model, model.entities().get("tariff"), body("rate", 7)).get("id"))
            .longValue();
    List<Long> before =
        List.of(count("claim"), count("claim_line"), count("bill"), count("bill_line"));
    Long history = jdbc.queryForObject("SELECT count(*) FROM engine.record_event", Long.class);
    USER.client = "agent-door";

    assertEquals(List.of("title"), missing(prepare("claim", null, body())));
    assertEquals(
        List.of("_lines.bill_line.create.1.tariff"),
        errors(
                () ->
                    prepare(
                        "bill",
                        null,
                        body(
                            "_lines",
                            Map.of(
                                "bill_line",
                                Map.of(
                                    "create",
                                    List.of(body("tariff", tariff), body("tariff", 999)))))))
            .keySet()
            .stream()
            .toList());
    // The rate it would copy is of a type agents do not read, so nothing is said about it.
    assertEquals(
        List.of(),
        missing(
            prepare(
                "bill",
                null,
                body(
                    "deposit",
                    5,
                    "_lines",
                    Map.of("bill_line", Map.of("create", List.of(body("tariff", tariff))))))));
    assertEquals(
        Map.of("ends", "must satisfy ends >= starts"),
        errors(() -> prepare("bill", null, body("starts", "2026-02-02", "ends", "2026-02-01"))));
    assertEquals(
        Map.of("nope", "unknown field"), errors(() -> prepare("claim", claim, body("nope", 1))));
    assertEquals(
        Map.of("fields", "change nothing in the record"),
        errors(() -> prepare("claim", claim, body("title", "A"))));
    prepare("claim", claim, body("title", "B"));
    // A required value sent empty is one the person still fills in.
    assertEquals(List.of("title"), missing(prepare("claim", claim, body("title", ""))));
    assertEquals(
        List.of("claim"), missing(prepare("claim_line", null, body("claim", "", "title", "Lamp"))));

    assertEquals("A", data.get(model, model.entities().get("claim"), claim).get("title"));
    assertEquals(
        before, List.of(count("claim"), count("claim_line"), count("bill"), count("bill_line")));
    assertEquals(
        history, jdbc.queryForObject("SELECT count(*) FROM engine.record_event", Long.class));
    assertThrows(
        ActionNotAllowedException.class,
        () -> data.update(model, model.entities().get("claim"), claim, body("title", "B")));
  }

  @Test
  void aPreparationIsItsOwnersWhileTheyReachTheRecordAndGoesOutOfDateWithIt() {
    long claim =
        ((Number) data.create(model, model.entities().get("claim"), body("title", "A")).get("id"))
            .longValue();
    assertThrows(AccessDeniedException.class, () -> prepare("claim", claim, body("title", "B")));
    USER.client = "agent-door";
    assertThrows(ActionNotAllowedException.class, () -> prepare("order", null, body("title", "B")));
    long id = prepare("claim", claim, body("title", "B")).id();
    long fresh = prepare("claim", null, body("title", "C")).id();

    signIn("u-other", "STAFF");
    assertTrue(preparations.list(null, null, null).isEmpty());
    assertThrows(ResourceNotFoundException.class, () -> preparations.discard(id));
    signIn("u-staff", "AUDITOR");
    assertTrue(preparations.list(null, null, null).isEmpty());
    assertThrows(ResourceNotFoundException.class, () -> preparations.get(fresh));

    signIn("u-staff", "STAFF");
    assertFalse(preparations.get(id).outdated());
    data.update(model, model.entities().get("claim"), claim, body("title", "D"));
    assertTrue(preparations.get(id).outdated());
    assertFalse(preparations.get(fresh).outdated());
    preparations.discard(id);
    assertEquals(
        List.of(fresh),
        preparations.list("shop", "claim", null).stream().map(Preparation::id).toList());
  }

  private static Map<String, Object> press(
      long preparation, String entity, Long id, Map<String, Object> fields) {
    Model.Entity of = model.entities().get(entity);
    return tx.execute(
        status ->
            preparations.submit(
                preparation,
                new Target(id == null ? "create" : "change", "shop", entity, id, null),
                fields,
                false,
                () ->
                    id == null
                        ? writer.create(model, of, fields, Map.of())
                        : writer.update(model, of, id, fields, Map.of())));
  }

  @Test
  void aMomentTheSystemFillsInIsAnEditOnlyWhenThePersonGivesOne() {
    long bill =
        ((Number) data.create(model, model.entities().get("bill"), body()).get("id")).longValue();
    USER.client = "agent-door";
    long left = prepare("bill_note", null, body("bill", bill, "note", "A")).id();
    long given = prepare("bill_note", null, body("bill", bill, "note", "A")).id();
    signIn("u-staff", "STAFF");

    press(left, "bill_note", null, body("bill", bill, "note", "A"));
    press(
        given, "bill_note", null, body("bill", bill, "note", "A", "noted", "2030-01-01T08:00:00Z"));

    assertEquals(List.of("agent", "edited"), marks("bill_note"));
  }

  private static List<Object> marks(String entity) {
    return jdbc.queryForList(
        "SELECT prepared FROM engine.record_event WHERE entity = ? ORDER BY id",
        Object.class,
        entity);
  }

  @Test
  void whatThePersonSubmitsFromAPreparationIsMarkedInTheHistoryAndUsesItOnce() {
    USER.client = "agent-door";
    Map<String, Object> lines =
        Map.of("claim_line", Map.of("create", List.of(body("title", "Lamp"))));
    long fresh = prepare("claim", null, body("title", "A", "_lines", lines)).id();
    signIn("u-staff", "STAFF");
    // What a form sends besides, an empty field, is no edit.
    Map<String, Object> sent =
        Map.of("claim_line", Map.of("create", List.of(body("title", "Lamp", "amount", ""))));
    Map<String, Object> made = press(fresh, "claim", null, body("title", "A", "_lines", sent));
    long claim = ((Number) made.get("id")).longValue();
    assertEquals(List.of("agent"), marks("claim"));
    assertEquals(List.of("agent"), marks("claim_line"));
    assertEquals(
        "PREPARATION_USED",
        assertThrows(
                InvalidStateException.class,
                () -> press(fresh, "claim", null, body("title", "A", "_lines", lines)))
            .getReason());

    USER.client = "agent-door";
    long change = prepare("claim", claim, body("title", "B")).id();
    signIn("u-other", "STAFF");
    assertThrows(
        ResourceNotFoundException.class, () -> press(change, "claim", claim, body("title", "B")));
    signIn("u-staff", "STAFF");
    assertEquals(
        "PREPARATION_FOR_ANOTHER",
        assertThrows(
                InvalidStateException.class, () -> press(change, "claim", null, body("title", "B")))
            .getReason());
    // The write refuses as it does by hand, and the preparation stays open.
    assertThrows(
        ModelValidationException.class, () -> press(change, "claim", claim, body("title", " ")));
    assertEquals("open", preparations.get(change).status());
    press(change, "claim", claim, body("title", "C"));
    assertEquals("used", preparations.get(change).status());
    data.update(model, model.entities().get("claim"), claim, body("title", "D"));

    assertEquals(Arrays.asList("agent", "edited", null), marks("claim"));
    assertEquals(
        "edited", data.events(model, model.entities().get("claim"), claim).get(1).get("prepared"));
  }

  // --- reading ------------------------------------------------------------------------------

  @Test
  void aRoleWithOwnAccessSeesOnlyTheRecordsItCreated() {
    signIn("u-ann", "BUYER");
    Map<String, Object> mine = create("title", "Của Ann");
    signIn("u-staff", "STAFF");
    create("title", "Của nhân viên");

    signIn("u-ann", "BUYER");
    assertEquals(List.of("Của Ann"), titles(data.list(model, order, Map.of())));
    assertEquals(
        "Của Ann", data.get(model, order, ((Number) mine.get("id")).longValue()).get("title"));

    signIn("u-bob", "BUYER");
    assertEquals(List.of(), titles(data.list(model, order, Map.of())));
    assertThrows(
        ResourceNotFoundException.class,
        () -> data.get(model, order, ((Number) mine.get("id")).longValue()));
  }

  // The list of dropped options comes from the records, so it says no more than the list does.
  @Test
  void theDroppedOptionsACallerIsToldAreThoseOfTheRecordsTheyRead() {
    Model.Field kind = order.fields().get("kind");
    List<Model.Unit> former = List.of(new Model.Unit("Lẻ", "Lẻ"), new Model.Unit("Sỉ", "Sỉ"));
    when(registry.formerOptions(model, order, kind)).thenReturn(former);
    create("title", "Của nhân viên", "kind", "Lẻ");
    signIn("u-ann", "BUYER");
    create("title", "Của Ann", "kind", "Sỉ");

    assertEquals(List.of(former.get(1)), data.formerOptions(model, order, kind));
    signIn("u-bob", "BUYER");
    assertEquals(List.of(), data.formerOptions(model, order, kind));
    signIn("u-none");
    assertEquals(List.of(), data.formerOptions(model, order, kind));
    signIn("u-staff", "STAFF");
    assertEquals(former, data.formerOptions(model, order, kind));
  }

  @Test
  void aRoleThatReadsEverythingSeesEveryRecord() {
    create("title", "A");
    create("title", "B");

    signIn("u-auditor", "AUDITOR");

    assertEquals(2, data.list(model, order, Map.of()).totalElements());
  }

  @Test
  void aListIsPagedAndCountsAllTheRecords() {
    for (int i = 1; i <= 5; i++) {
      create("title", "T" + i);
    }

    PageResponse<Map<String, Object>> second =
        data.list(model, order, params("size", "2", "page", "1"));

    assertEquals(List.of("T3", "T4"), titles(second));
    assertEquals(5, second.totalElements());
    assertEquals(3, second.totalPages());
    assertEquals(2, second.size());
    assertEquals(1, second.page());
  }

  @Test
  void aPageSizeIsKeptBetweenOneAndTwoHundred() {
    create("title", "A");

    assertEquals(200, data.list(model, order, params("size", "9999")).size());
    assertEquals(1, data.list(model, order, params("size", "0")).size());
    assertEquals(
        "must be a number", errors(() -> data.list(model, order, params("size", "x"))).get("size"));
  }

  @Test
  void aListIsSortedByAFieldInEitherDirection() {
    create("title", "B");
    create("title", "A");
    create("title", "C");

    assertEquals(List.of("A", "B", "C"), titles(data.list(model, order, params("sort", "title"))));
    assertEquals(
        List.of("C", "B", "A"),
        titles(data.list(model, order, params("sort", "title", "order", "desc"))));
    assertEquals(
        "unknown field",
        errors(() -> data.list(model, order, params("sort", "ghost"))).get("ghost"));
  }

  @Test
  void aListIsFilteredByEqualityOrderingOrSetOrText() {
    create("title", "Nhỏ", "amount", 10, "kind", "Lẻ");
    create("title", "Lớn", "amount", 500, "kind", "Sỉ");
    create("title", "Vừa", "amount", 100, "kind", "Sỉ");

    assertEquals(
        List.of("Lớn", "Vừa"),
        titles(data.list(model, order, params("filter.kind", "Sỉ", "sort", "title"))).stream()
            .sorted(java.util.Comparator.comparing(Object::toString))
            .toList());
    assertEquals(
        List.of("Lớn"), titles(data.list(model, order, params("filter.amount.gt", "100"))));
    assertEquals(2, data.list(model, order, params("filter.amount.lte", "100")).totalElements());
    assertEquals(2, data.list(model, order, params("filter.title.in", "Nhỏ,Lớn")).totalElements());
    assertEquals(1, data.list(model, order, params("filter.title.like", "ừa")).totalElements());
    assertTrue(
        errors(() -> data.list(model, order, params("filter.title.near", "x")))
            .containsKey("filter.title.near"));
    assertTrue(
        errors(() -> data.list(model, order, params("filter.amount.like", "x")))
            .containsKey("filter.amount.like"));
    assertTrue(
        errors(() -> data.list(model, order, params("filter.title.contains", "x")))
            .containsKey("filter.title.contains"));
  }

  @Test
  void aSearchMeetsWordsWithoutMarksAndInAnyCase() {
    create("title", "Sốt xuất huyết", "sku", "S-1");
    create("title", "Hoãn thi", "sku", "S-2");

    assertEquals(
        List.of("Sốt xuất huyết"), titles(data.list(model, order, params("q", "SOT xuat"))));
    assertEquals(List.of("Hoãn thi"), titles(data.list(model, order, params("q", "hoan s-2"))));
    assertEquals(0, data.list(model, order, params("q", "không có")).totalElements());
  }

  @Test
  void aSearchIsBoundedInLengthAndWords() {
    create("title", "A");

    assertTrue(
        errors(() -> data.list(model, order, params("q", "x".repeat(201)))).containsKey("q"));
    assertTrue(
        errors(() -> data.list(model, order, params("q", "a b c d e f g h i"))).containsKey("q"));
  }

  @Test
  void aSearchTakesTheWildcardsOfTheTextLiterally() {
    create("title", "100% sale");
    create("title", "100 sale");

    assertEquals(List.of("100% sale"), titles(data.list(model, order, params("q", "100%"))));
  }

  // --- changing -----------------------------------------------------------------------------

  @Test
  void anUpdateChangesTheFieldsRaisesTheVersionAndKeepsTheRest() {
    long id = ((Number) create("title", "Cũ", "amount", 5).get("id")).longValue();

    Map<String, Object> updated = data.update(model, order, id, body("title", "Mới"));

    assertEquals("Mới", updated.get("title"));
    assertEquals(1L, ((Number) updated.get("version")).longValue());
    assertEquals(
        0,
        new java.math.BigDecimal("5")
            .compareTo(new java.math.BigDecimal(updated.get("amount").toString())));
  }

  @Test
  void anUpdateThatChangesNothingKeepsTheVersion() {
    long id = ((Number) create("title", "A").get("id")).longValue();

    Map<String, Object> same = data.update(model, order, id, body("title", "A"));

    assertEquals(0L, ((Number) same.get("version")).longValue());
  }

  @Test
  void anUpdateOfAnOldVersionIsRefusedAndNeedsAtLeastOneField() {
    long id = ((Number) create("title", "A").get("id")).longValue();
    data.update(model, order, id, body("title", "B"));

    assertThrows(
        ObjectOptimisticLockingFailureException.class,
        () -> data.update(model, order, id, body("title", "C", "version", 0)));
    assertEquals("B", data.get(model, order, id).get("title"));
    assertEquals("C", data.update(model, order, id, body("title", "C", "version", 1)).get("title"));
    assertEquals(
        "no field to update",
        errors(() -> data.update(model, order, id, body("version", 2))).get("body"));
    assertEquals(
        "must be a whole number",
        errors(() -> data.update(model, order, id, body("title", "D", "version", "x")))
            .get("version"));
  }

  @Test
  void aRoleOfOwnAccessChangesItsOwnRecordsButNotThoseOfOthers() {
    signIn("u-ann", "BUYER");
    long mine = ((Number) create("title", "Của Ann").get("id")).longValue();
    signIn("u-staff", "STAFF");
    long others = ((Number) create("title", "Của nhân viên").get("id")).longValue();

    signIn("u-ann", "BUYER");
    assertEquals("Đã sửa", data.update(model, order, mine, body("title", "Đã sửa")).get("title"));
    assertThrows(
        ResourceNotFoundException.class,
        () -> data.update(model, order, others, body("title", "X")));
  }

  @Test
  void aValueUsedTwiceIsRefusedByAnUpdateToo() {
    create("title", "A", "sku", "X-1");
    long other = ((Number) create("title", "B", "sku", "X-2").get("id")).longValue();

    assertEquals(
        "already exists",
        errors(() -> data.update(model, order, other, body("sku", "X-1"))).get("sku"));
  }

  // --- deleting -----------------------------------------------------------------------------

  @Test
  void aDeletedRecordIsGoneAndAMissingOneIsNotFound() {
    long id = ((Number) create("title", "A").get("id")).longValue();

    data.delete(model, order, id);

    assertThrows(ResourceNotFoundException.class, () -> data.get(model, order, id));
    assertThrows(ResourceNotFoundException.class, () -> data.delete(model, order, id));
  }

  @Test
  void aRoleThatCanOnlyReadCannotDelete() {
    long id = ((Number) create("title", "A").get("id")).longValue();

    signIn("u-auditor", "AUDITOR");

    assertThrows(ActionNotAllowedException.class, () -> data.delete(model, order, id));
    assertNotNull(data.get(model, order, id));
  }

  // --- history ------------------------------------------------------------------------------

  @Test
  void everyChangeLeavesALineOfHistoryAndTheChainStaysIntact() {
    long id = ((Number) create("title", "A").get("id")).longValue();
    data.update(model, order, id, body("title", "B"));
    data.delete(model, order, id);

    List<Object> actions =
        jdbc
            .query("SELECT action FROM engine.record_event ORDER BY id", (rs, i) -> rs.getString(1))
            .stream()
            .map(a -> (Object) a)
            .toList();

    assertEquals(List.of("created", "updated", "deleted"), actions);
    assertNull(chain.firstBreak());
    assertFalse(chain.head() == null);
  }

  @Test
  void theHistoryOfARecordIsReadBackWithTheActorAndTheChange() {
    long id = ((Number) create("title", "A").get("id")).longValue();
    data.update(model, order, id, body("title", "B"));

    List<Map<String, Object>> events = data.events(model, order, id);

    assertEquals(2, events.size());
    assertEquals("created", events.get(0).get("action"));
    assertEquals("updated", events.get(1).get("action"));
    assertEquals("u-staff", events.get(1).get("actor"));
  }

  @Test
  void aTrialModelKeepsItsHistoryApartFromTheChain() {
    Model trial = model.renamed(Model.TRIAL_PREFIX + "ab12cd34");
    jdbc.execute(DdlGenerator.createSchema(trial));
    new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl() + "&currentSchema=" + trial.schema(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword()))
        .execute(DdlGenerator.desiredState(trial, Map.of()));
    Model.Entity entity = trial.entities().get("order");
    try {
      long id = ((Number) data.create(trial, entity, body("title", "T")).get("id")).longValue();

      assertEquals(
          0, jdbc.queryForObject("SELECT count(*) FROM engine.record_event", Integer.class));
      List<Map<String, Object>> events = data.events(trial, entity, id);
      assertEquals(1, events.size());
      assertEquals("created", events.get(0).get("action"));
    } finally {
      jdbc.execute("DROP SCHEMA \"" + trial.schema() + "\" CASCADE");
      jdbc.update("DELETE FROM engine.trial_event WHERE model = ?", trial.name());
      jdbc.update("DELETE FROM engine.record_counter WHERE model = ?", trial.name());
    }
  }

  // --- records that belong to a closed one ---------------------------------------------------

  private static long add(String entity, Object... pairs) {
    return ((Number) data.create(model, model.entities().get(entity), body(pairs)).get("id"))
        .longValue();
  }

  private static void refusedAsClosed(Runnable write) {
    assertEquals(
        "RECORD_CLOSED", assertThrows(InvalidStateException.class, write::run).getReason());
  }

  @Test
  void theRecordsOfAClosedRecordAreFrozenWithItAcrossLevels() {
    Model.Entity line = model.entities().get("claim_line");
    Model.Entity note = model.entities().get("claim_note");
    long closed = add("claim", "title", "C");
    long open = add("claim", "title", "O");
    long kept = add("claim_line", "claim", closed);
    long moving = add("claim_line", "claim", open);
    add("claim_part", "line", kept);
    jdbc.update(
        "UPDATE \"" + model.schema() + "\".claim SET status = 'approved' WHERE id = ?", closed);

    refusedAsClosed(() -> add("claim_line", "claim", closed));
    refusedAsClosed(() -> add("claim_part", "line", kept));
    refusedAsClosed(() -> data.update(model, line, kept, body("title", "x")));
    refusedAsClosed(() -> data.update(model, line, kept, body("claim", open)));
    refusedAsClosed(() -> data.update(model, line, moving, body("claim", closed)));
    refusedAsClosed(() -> data.delete(model, line, kept));
    refusedAsClosed(() -> data.requireChangeable(model, line, kept));
    long added = add("claim_note", "claim", closed);
    refusedAsClosed(() -> data.update(model, note, added, body("title", "x")));
    refusedAsClosed(() -> data.delete(model, note, added));
    data.update(model, line, moving, body("title", "still open"));
  }

  private static long version(String entity, long id) {
    return ((Number) read(entity, id).get("version")).longValue();
  }

  // The change raises the version of the claim once, a decision on the old one is refused, and an
  // agreement someone else gave before it no longer counts.
  private static void outdates(long claim, Runnable change) {
    long read = version("claim", claim);
    Approvals approvals = new Approvals(jdbc);
    approvals.add(model.name(), "claim", claim, "approve", "STAFF", "someone-else", "Someone");
    tx.executeWithoutResult(status -> change.run());
    assertEquals(read + 1, version("claim", claim));
    assertEquals(List.of(), approvals.of(model.name(), "claim", claim));
    Model.Entity entity = model.entities().get("claim");
    assertThrows(
        ObjectOptimisticLockingFailureException.class,
        () -> tx.execute(status -> data.act(model, entity, claim, "approve", null, read)));
  }

  @Test
  void aDecisionOnWhatTheRecordHeldBeforeAChangeIsRefused() {
    Model.Entity claim = model.entities().get("claim");
    Model.Entity line = model.entities().get("claim_line");
    Map<String, Object> first = Map.of("create", List.of(body("title", "A", "amount", 100)));
    Map<String, Object> request = body("title", "C", "_lines", Map.of("claim_line", first));
    Map<String, Object> created =
        tx.execute(status -> writer.create(model, claim, request, Map.of()));
    long id = ((Number) created.get("id")).longValue();
    assertEquals(0, version("claim", id));
    long item =
        jdbc.queryForObject(
            "SELECT id FROM \"" + model.schema() + "\".claim_line WHERE claim = ?", Long.class, id);

    outdates(id, () -> data.update(model, claim, id, body("title", "C2")));
    MockMultipartFile scan = new MockMultipartFile("s", "s.pdf", null, new byte[] {1});
    outdates(id, () -> attachments.add(model, claim, id, "scan", scan));
    outdates(id, () -> data.update(model, line, item, body("amount", 9000)));
    outdates(id, () -> data.update(model, line, item, body("title", "B")));
    outdates(id, () -> add("claim_part", "line", item));
    outdates(id, () -> add("claim_note", "claim", id, "title", "N"));
    outdates(id, () -> add("claim_payment", "claim", id, "amount", 5));
    MockMultipartFile proof = new MockMultipartFile("f", "f.pdf", null, new byte[] {1});
    outdates(id, () -> attachments.add(model, line, item, "proof", proof));
    // A field and several lines in one save.
    List<Map<String, Object>> more = List.of(body("amount", 1), body("amount", 2));
    Map<String, Object> lines =
        Map.of("create", more, "update", List.of(body("id", item, "amount", 3)));
    Map<String, Object> change = body("title", "D", "_lines", Map.of("claim_line", lines));
    outdates(id, () -> writer.update(model, claim, id, change, Map.of()));

    long other = add("claim", "title", "O");
    long before = version("claim", other);
    outdates(id, () -> data.update(model, line, item, body("claim", other)));
    assertEquals(before + 1, version("claim", other));
    long left =
        jdbc.queryForObject(
            "SELECT min(id) FROM \"" + model.schema() + "\".claim_line WHERE claim = ?",
            Long.class,
            id);
    outdates(id, () -> data.delete(model, line, left));
  }

  @Test
  void aLineThatChangesNothingOrJoinsAClosedRecordKeepsTheVersion() {
    long id = add("claim", "title", "C");
    long note = add("claim_note", "claim", id, "title", "N");
    long read = version("claim", id);
    data.update(model, model.entities().get("claim_note"), note, body("title", "N"));
    jdbc.update("UPDATE \"" + model.schema() + "\".claim SET status = 'approved' WHERE id = ?", id);
    add("claim_note", "claim", id, "title", "late");
    assertEquals(read, version("claim", id));
  }

  @Test
  void aRecordIsWrittenWithItsLinesAndFilesOrNotAtAll() {
    Model.Entity purchase = model.entities().get("purchase");
    Map<String, List<MultipartFile>> quote =
        Map.of("quote", List.of(new MockMultipartFile("quote", "quote.pdf", null, new byte[] {1})));
    long before = count("purchase");

    assertEquals("is required", errors(() -> write(purchase, Map.of(), line("A"))).get("quote"));
    assertEquals(
        "is required",
        errors(() -> write(purchase, quote, line("A"), line("")))
            .get("_lines.purchase_line.create.1.item"));
    assertEquals(before, count("purchase"));

    Map<String, Object> written = write(purchase, quote, line("A"), line("B"));
    long id = ((Number) written.get("id")).longValue();
    assertEquals("quote.pdf", written.get("quote"));
    List<Long> lines =
        jdbc.queryForList(
            "SELECT id FROM \""
                + model.schema()
                + "\".purchase_line WHERE purchase = ? ORDER BY id",
            Long.class,
            id);
    assertEquals(2, lines.size());

    Map<String, Object> change =
        body(
            "_lines",
            Map.of(
                "purchase_line",
                Map.of(
                    "create", List.of(line("C")),
                    "update", List.of(body("id", lines.get(0).intValue(), "item", "A2")),
                    "delete", List.of(lines.get(1).intValue()))));
    tx.execute(status -> writer.update(model, purchase, id, change, Map.of()));
    assertEquals(
        List.of("A2", "C"),
        jdbc.queryForList(
            "SELECT item FROM \""
                + model.schema()
                + "\".purchase_line WHERE purchase = ? ORDER BY id",
            String.class,
            id));
    // Creation covers the first lines; one save makes one entry that says what happened to them.
    List<Map<String, Object>> history = data.events(model, purchase, id);
    assertEquals(
        List.of("created", "lines_changed"),
        history.stream().map(event -> event.get("action")).toList());
    String detail = history.get(1).get("detail").toString();
    assertTrue(detail.contains("\"added\"") && detail.contains("\"removed\""), detail);
    assertTrue(detail.contains("[\"A\",\"A2\"]"), detail);
  }

  @Test
  void aFileRequiredByAConditionIsAskedForAtEveryWriteAndKeptWhileItHolds() {
    Model.Entity receipt = model.entities().get("receipt");
    List<MultipartFile> pdf = List.of(new MockMultipartFile("f", "f.pdf", null, new byte[] {1}));
    assertEquals(
        "is required when kind == bank",
        errors(() -> make("receipt", "kind", "bank")).get("proof"));

    long id = ((Number) make("receipt", "kind", "cash").get("id")).longValue();
    Map<String, Object> bank = body("kind", "bank");
    assertEquals(
        "is required when kind == bank",
        errors(() -> tx.execute(status -> writer.update(model, receipt, id, bank, Map.of())))
            .get("proof"));
    tx.execute(status -> writer.update(model, receipt, id, bank, Map.of("proof", pdf)));

    long file = ((Number) attachments.list(model, receipt, id).get(0).get("id")).longValue();
    Runnable remove =
        () -> tx.executeWithoutResult(status -> attachments.remove(model, receipt, id, file));
    assertEquals(
        "FILE_REQUIRED", assertThrows(InvalidStateException.class, remove::run).getReason());
    data.update(model, receipt, id, body("kind", "cash"));
    remove.run();

    // A total of the lines asks for the file once the lines take it over the limit, and the refused
    // line leaves nothing behind.
    assertEquals(
        "is required when total > 100",
        errors(() -> tx.execute(status -> make("receipt_line", "receipt", id, "amount", 150)))
            .get("invoice"));
    assertEquals(0, ((Number) read("receipt", id).get("total")).intValue());
  }

  private static Map<String, Object> line(String item) {
    return body("item", item);
  }

  @SafeVarargs
  private static Map<String, Object> write(
      Model.Entity entity, Map<String, List<MultipartFile>> files, Map<String, Object>... lines) {
    Map<String, Object> request =
        body("title", "P", "_lines", Map.of("purchase_line", Map.of("create", List.of(lines))));
    return tx.execute(status -> writer.create(model, entity, request, files));
  }

  // --- fields the system works out and the checks between fields ---------------------------

  private static Map<String, Object> make(String entity, Object... pairs) {
    return data.create(model, model.entities().get(entity), body(pairs));
  }

  private static Map<String, Object> read(String entity, Object id) {
    return data.get(model, model.entities().get(entity), ((Number) id).longValue());
  }

  @Test
  void aFieldMustSatisfyItsConditionAndCalculatedFieldsCannotBeWritten() {
    assertEquals(
        "must satisfy ends >= starts",
        errors(() -> make("bill", "starts", "2026-12-05", "ends", "2026-12-01")).get("ends"));
    assertEquals(
        "is calculated by the system", errors(() -> make("bill", "total", 9)).get("total"));

    Map<String, Object> bill = make("bill", "starts", "2026-12-01", "ends", "2026-12-05");
    assertEquals(
        0, new java.math.BigDecimal("4").compareTo((java.math.BigDecimal) bill.get("days")));
  }

  @Test
  void aTotalFollowsItsLinesAndACopiedValueKeepsWhatItWasWhenCopied() {
    Object bill = make("bill").get("id");
    make("bill_line", "bill", bill, "amount", 10);
    make("bill_line", "bill", bill, "amount", 5);
    assertEquals(
        0,
        new java.math.BigDecimal("15")
            .compareTo((java.math.BigDecimal) read("bill", bill).get("total")));

    Object tariff = make("tariff", "rate", 7).get("id");
    Object line = make("bill_line", "bill", bill, "tariff", tariff).get("id");
    data.update(
        model, model.entities().get("tariff"), ((Number) tariff).longValue(), body("rate", 9));
    assertEquals(
        0,
        new java.math.BigDecimal("7")
            .compareTo((java.math.BigDecimal) read("bill_line", line).get("rate")));
  }

  @Test
  void aRecordWrittenWithItsLinesIsJudgedOnTheTotalOfAllOfThem() {
    Model.Entity bill = model.entities().get("bill");
    // Neither line needs a reason alone; the two together do, and the problem is the record's.
    assertEquals("is required when total > 100", errors(() -> bill(body(), 60, 60)).get("reason"));
    // A deposit within the total holds, although the record is stored before its lines.
    long id = ((Number) bill(body("deposit", 30), 80, 10).get("id")).longValue();
    List<Long> lines =
        jdbc.queryForList(
            "SELECT id FROM \"" + model.schema() + "\".bill_line WHERE bill = ? ORDER BY id",
            Long.class,
            id);

    // Money moved between lines passes 100 halfway and ends at 90.
    change(
        bill,
        id,
        body(),
        Map.of(
            "update",
            List.of(
                body("id", lines.get(1).intValue(), "amount", 70),
                body("id", lines.get(0).intValue(), "amount", 20))));
    Map<String, Object> more = Map.of("create", List.of(body("amount", 40)));
    assertEquals(
        "is required when total > 100", errors(() -> change(bill, id, body(), more)).get("reason"));
    change(bill, id, body("reason", "big"), more);
    // A line and the reason it needed go in one save.
    change(bill, id, body("reason", null), Map.of("delete", List.of(lines.get(1).intValue())));

    Map<String, Object> left = read("bill", id);
    assertEquals(
        0, new java.math.BigDecimal("60").compareTo((java.math.BigDecimal) left.get("total")));
  }

  @Test
  void aLineCreatedWithItsRecordCopiesTheTotalTheRecordStartsWith() {
    long id = ((Number) bill(body(), 80).get("id")).longValue();
    assertEquals(
        java.math.BigDecimal.ZERO,
        jdbc.queryForObject(
                "SELECT total_then FROM \"" + model.schema() + "\".bill_line WHERE bill = ?",
                java.math.BigDecimal.class,
                id)
            .stripTrailingZeros());
  }

  @Test
  void aTotalUnderARecordBeingClosedKeepsItsNumberAndTheVersion() throws Exception {
    long id = add("claim", "title", "C");
    long line = add("claim_line", "claim", id);
    long read = version("claim", id);
    // The check has its own process, so nothing but the total of the line leads to the claim.
    saveDuring(
        () -> add("claim_check", "line", line, "amount", 5),
        lock("claim", "UPDATE", id),
        () ->
            jdbc.update(
                "UPDATE \"" + model.schema() + "\".claim SET status = 'approved' WHERE id = ?",
                id));
    assertEquals(read, version("claim", id));
    assertEquals(
        0,
        java.math.BigDecimal.ZERO.compareTo(
            (java.math.BigDecimal) read("claim_line", line).get("checked")));
  }

  @Test
  void savingLinesThatAreNotAddedUpDoesNotDeadlockWithAnotherSave() throws Exception {
    long id = ((Number) make("bill").get("id")).longValue();
    Map<String, Object> lines = Map.of("bill_note", Map.of("create", List.of(body("note", "x"))));
    // Another writer reads the record under a shared lock before it writes it.
    saveDuring(
        () -> changeBill(id, lines), lock("bill", "SHARE", id), lock("bill", "NO KEY UPDATE", id));
    saveDuring(
        () -> add("bill_note", "bill", id, "note", "y"),
        lock("bill", "SHARE", id),
        lock("bill", "NO KEY UPDATE", id));
    assertEquals(2, version("bill", id));
  }

  @Test
  void changingALineDoesNotDeadlockWithANewLineThatRefersToIt() throws Exception {
    long id = add("bill");
    long note = add("bill_note", "bill", id, "note", "x");
    // The new line holds the record and then refers to the line being changed.
    saveDuring(
        () -> data.update(model, model.entities().get("bill_note"), note, body("note", "y")),
        lock("bill", "NO KEY UPDATE", id),
        () -> add("bill_note", "bill", id, "reply_to", note));
  }

  @Test
  void movingALineDoesNotDeadlockWithALineMovedTheOtherWay() throws Exception {
    long first = add("bill");
    long second = add("bill");
    long note = add("bill_note", "bill", second);
    // The other move holds the first of the two records and then takes the second.
    saveDuring(
        () -> data.update(model, model.entities().get("bill_note"), note, body("bill", first)),
        lock("bill", "NO KEY UPDATE", first),
        lock("bill", "NO KEY UPDATE", second));
  }

  @Test
  void savingARecordWithItsLinesDoesNotDeadlockWithAChangeOfOneLine() throws Exception {
    long id = ((Number) make("bill").get("id")).longValue();
    long line = ((Number) make("bill_line", "bill", id, "amount", 1).get("id")).longValue();
    Map<String, Object> lines =
        Map.of("bill_line", Map.of("update", List.of(body("id", line, "amount", 2))));
    // A change of the line alone holds the line first and then the record.
    saveDuring(
        () -> changeBill(id, lines),
        lock("bill_line", "UPDATE", line),
        lock("bill", "NO KEY UPDATE", id));
  }

  private static void changeBill(long id, Map<String, Object> lines) {
    writer.update(model, model.entities().get("bill"), id, body("_lines", lines), Map.of());
  }

  private static Runnable lock(String table, String strength, long id) {
    return () ->
        jdbc.queryForList(
            "SELECT id FROM \"" + model.schema() + "\"." + table + " WHERE id = ? FOR " + strength,
            Long.class,
            id);
  }

  // Runs a save while another transaction holds its first lock and then takes the next.
  private static void saveDuring(Runnable write, Runnable first, Runnable next) throws Exception {
    CompletableFuture<Void> save =
        tx.execute(
            status -> {
              first.run();
              CompletableFuture<Void> saving =
                  CompletableFuture.runAsync(() -> tx.executeWithoutResult(other -> write.run()));
              Awaitility.await()
                  .until(
                      () ->
                          jdbc.queryForObject(
                                  "SELECT count(*) FROM pg_locks WHERE NOT granted", Long.class)
                              > 0);
              next.run();
              return saving;
            });
    save.get(10, TimeUnit.SECONDS);
  }

  @Test
  @SuppressWarnings("unchecked")
  void aReportByReferenceNamesOnlyTheRecordsTheCallerMayRead() {
    Model.Entity fund = model.entities().get("fund");
    Model.Entity spend = model.entities().get("spend");
    Object theirs = data.create(model, fund, body("name", "Của phòng khác")).get("id");
    signIn("u-buyer", "STAFF", "BUYER");
    Object mine = data.create(model, fund, body("name", "Của mình")).get("id");
    data.create(model, spend, body("fund", theirs, "amount", 5));
    data.create(model, spend, body("fund", theirs, "amount", 7));
    data.create(model, spend, body("fund", mine, "amount", 1));
    data.create(model, spend, body("amount", 2));
    ReportService reports =
        new ReportService(
            data,
            new NamedParameterJdbcTemplate(jdbc),
            mock(KeycloakAdminClient.class),
            tx.getTransactionManager());
    signIn("u-buyer", "BUYER");

    Map<String, Object> report =
        reports.report(model, spend, params("groupBy", "fund", "metrics", "sum(amount)"));

    List<Map<String, Object>> groups = (List<Map<String, Object>>) report.get("groups");
    assertEquals(
        java.util.Arrays.asList(theirs, mine, null),
        groups.stream().map(g -> g.get("key")).toList());
    assertEquals(
        java.util.Arrays.asList(null, "Của mình", null),
        groups.stream().map(g -> g.get("name")).toList());

    signIn("u-auditor", "AUDITOR");
    groups =
        (List<Map<String, Object>>)
            reports.report(model, spend, params("groupBy", "fund")).get("groups");
    assertEquals(
        java.util.Arrays.asList(null, null, null),
        groups.stream().map(g -> g.get("name")).toList());
  }

  private static Map<String, Object> bill(Map<String, Object> fields, int... amounts) {
    fields.put(
        "_lines",
        Map.of(
            "bill_line",
            Map.of(
                "create",
                java.util.Arrays.stream(amounts)
                    .mapToObj(amount -> body("amount", amount))
                    .toList())));
    return tx.execute(
        status -> writer.create(model, model.entities().get("bill"), fields, Map.of()));
  }

  private static void change(
      Model.Entity entity, long id, Map<String, Object> fields, Map<String, Object> lines) {
    fields.put("_lines", Map.of("bill_line", lines));
    tx.executeWithoutResult(status -> writer.update(model, entity, id, fields, Map.of()));
  }

  private static long count(String table) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM \"" + model.schema() + "\"." + table, Long.class);
  }

  private static TrialExecutor.Result tried(
      Model trial, String operation, Map<String, String> params, Map<String, Object> body) {
    TrialExecutor executor = new TrialExecutor(data, writer);
    return tx.execute(
        status -> {
          TrialExecutor.Result result = executor.call(trial, "STAFF", operation, params, body);
          if (!result.ok()) {
            status.setRollbackOnly();
          }
          return result;
        });
  }

  @Test
  void aTrialWritesLinesAndRefusesAsTheApiDoes() {
    Model trial = model.renamed(Model.TRIAL_PREFIX + "shop");
    jdbc.execute(DdlGenerator.createSchema(trial));
    new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl() + "&currentSchema=" + trial.schema(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword()))
        .execute(DdlGenerator.desiredState(trial, Map.of()));

    // Neither the record nor its lines bring a file, and each needs one.
    Map<String, Object> lines =
        Map.of(
            "purchase_line", Map.of("create", List.of(body("item", "Pen"))),
            "purchase_paper", Map.of("create", List.of(body())));
    TrialExecutor.Result made =
        tried(trial, "createPurchase", Map.of(), body("title", "P", "_lines", lines));
    assertEquals(201, made.status(), made.message());
    Map<String, String> at = params("id", String.valueOf(((Map<?, ?>) made.data()).get("id")));
    Map<String, Object> more = Map.of("purchase_paper", Map.of("create", List.of(body())));
    assertEquals(200, tried(trial, "updatePurchase", at, body("_lines", more)).status());
    assertEquals(
        List.of("sample.pdf", "sample.pdf"),
        jdbc.queryForList(
            "SELECT scan FROM \"" + trial.schema() + "\".purchase_paper", String.class));

    TrialExecutor.Result refused = tried(trial, "createPurchase", Map.of(), body());
    assertEquals(400, refused.status());
    assertEquals(Map.of("title", "is required"), refused.data());
    tried(trial, "updatePurchase", at, body("title", "Q"));
    assertEquals(
        409, tried(trial, "updatePurchase", at, body("title", "R", "version", 0)).status());

    TrialExecutor.Result claim = tried(trial, "createClaim", Map.of(), body("title", "C"));
    Map<String, String> on = params("id", String.valueOf(((Map<?, ?>) claim.data()).get("id")));
    tried(trial, "updateClaim", on, body("title", "D"));
    assertEquals(409, tried(trial, "actionClaimApprove", on, body("version", "0")).status());
  }
}
