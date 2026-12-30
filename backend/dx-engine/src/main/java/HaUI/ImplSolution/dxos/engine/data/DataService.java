// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import static HaUI.ImplSolution.dxos.engine.apply.Sql.ident;
import static HaUI.ImplSolution.dxos.engine.apply.Sql.table;

import HaUI.ImplSolution.dxos.core.api.dto.PageResponse;
import HaUI.ImplSolution.dxos.core.api.exception.ActionNotAllowedException;
import HaUI.ImplSolution.dxos.core.api.exception.CheckUnavailableException;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Account;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Person;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.apply.DdlGenerator;
import HaUI.ImplSolution.dxos.engine.apply.Sql;
import HaUI.ImplSolution.dxos.engine.event.ActionCheck;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.files.AttachmentCleaner;
import HaUI.ImplSolution.dxos.engine.process.Approvals;
import HaUI.ImplSolution.dxos.engine.process.BookingGuard;
import HaUI.ImplSolution.dxos.engine.process.Deadlines;
import HaUI.ImplSolution.dxos.engine.process.ProcessRules;
import HaUI.ImplSolution.dxos.engine.process.ProcessService;
import HaUI.ImplSolution.dxos.engine.process.RecordStatus;
import HaUI.ImplSolution.dxos.engine.registry.ModelClient;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.model.Booking;
import HaUI.ImplSolution.dxos.model.Escalation;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.Model.Process;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Action;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Actor;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Condition;
import HaUI.ImplSolution.dxos.model.Scope;
import HaUI.ImplSolution.dxos.model.TrialPeople;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

// Reads and writes the records of any entity of any applied model. Which tables, columns, rules
// and roles apply all come from the model; the SQL text is built from its validated names and
// every value goes through a parameter.
@Service
public class DataService {

  // The scopes through which the roles of the caller read and write an entity.
  public record Access(Set<Scope> reads, Set<Scope> writes) {

    public boolean read() {
      return !reads.isEmpty();
    }

    public boolean write() {
      return !writes.isEmpty();
    }
  }

  // The most characters a text field takes, so one value cannot be megabytes long.
  private static final int MAX_TEXT_LENGTH = 10_000;
  private static final int MAX_PAGE_SIZE = 200;
  private static final int MAX_DIGITS = 1000;
  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int QUERY_TIMEOUT_MS = 10_000;
  private static final Set<String> SYSTEM_COLUMNS =
      Set.of(
          "id",
          "created_by",
          "created_at",
          "updated_at",
          "version",
          "assignee",
          "decided_by",
          "decided_at",
          "handle_by",
          "process_version",
          "overdue");
  private static final Map<String, String> OPERATORS =
      Map.of("eq", "=", "ne", "<>", "lt", "<", "lte", "<=", "gt", ">", "gte", ">=");

  private final NamedParameterJdbcTemplate jdbc;
  private final UserContext user;
  private final AgentCaller agents;
  private final ProcessService process;
  private final ProcessRules rules;
  // The record whose lines are being created with it, as entity#id.
  private final ThreadLocal<String> creating = new ThreadLocal<>();
  // The record written together with its lines. It adds them up once, after the last one, and its
  // conditions are judged on those totals.
  private final ThreadLocal<String> gathering = new ThreadLocal<>();
  private final BookingGuard bookings;
  private final EventLog events;
  private final KeycloakAdminClient keycloak;
  private final AttachmentCleaner attachments;
  private final ActionCheck checks;
  private final TransactionTemplate separate;
  private final RecordCodes codes;
  private final Deadlines deadlines;
  private final RecordStatus statuses;
  private final WebLinks links;
  private final ModelRegistry registry;
  private final Approvals approvals;

  public DataService(
      NamedParameterJdbcTemplate jdbc,
      UserContext user,
      AgentCaller agents,
      ProcessService process,
      ProcessRules rules,
      BookingGuard bookings,
      EventLog events,
      KeycloakAdminClient keycloak,
      AttachmentCleaner attachments,
      ActionCheck checks,
      RecordCodes codes,
      Deadlines deadlines,
      RecordStatus statuses,
      WebLinks links,
      ModelRegistry registry,
      PlatformTransactionManager transactions) {
    this.jdbc = jdbc;
    this.approvals = new Approvals(jdbc.getJdbcTemplate());
    this.user = user;
    this.agents = agents;
    this.process = process;
    this.rules = rules;
    this.bookings = bookings;
    this.events = events;
    this.keycloak = keycloak;
    this.attachments = attachments;
    this.checks = checks;
    this.codes = codes;
    this.deadlines = deadlines;
    this.statuses = statuses;
    this.registry = registry;
    this.links = links;
    this.separate = new TransactionTemplate(transactions);
    this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  // What the roles of the caller give on an entity. Every read asks here first, so an entity the
  // model keeps from agents is closed to them wherever it would show. An agent never writes.
  public Access access(Model model, Entity entity) {
    if (!agents.reaches(model, entity)) {
      return new Access(Set.of(), Set.of());
    }
    Access access = ownAccess(model, entity);
    return agents.isAgent() ? new Access(access.reads(), Set.of()) : access;
  }

  // What the roles give the person, also when their agent asks. It judges what an agent prepares
  // for them; every read and write of a record goes by access.
  private Access ownAccess(Model model, Entity entity) {
    Set<Scope> reads = EnumSet.noneOf(Scope.class);
    Set<Scope> writes = EnumSet.noneOf(Scope.class);
    Set<String> roles = user.clientRoles(ModelClient.of(model.name()));
    for (Map.Entry<String, Scope> grant : entity.access().entrySet()) {
      if (roles.contains(grant.getKey())) {
        reads.add(grant.getValue());
        if (grant.getValue().canWrite()) {
          writes.add(grant.getValue());
        }
      }
    }
    return new Access(reads, writes);
  }

  // Whether the caller holds a role that fills the field; a field no role is named for is filled by
  // everyone who writes the entity.
  public boolean canFill(Model model, Field field) {
    return field.filledBy().isEmpty()
        || !Collections.disjoint(user.clientRoles(ModelClient.of(model.name())), field.filledBy());
  }

  // Passes when the caller may give a value to the field.
  public void requireFillable(Model model, Entity entity, String name) {
    Field field = name == null ? null : entity.fields().get(name);
    if (field != null && !canFill(model, field)) {
      throw new ActionNotAllowedException(
          "Only " + String.join(" or ", field.filledBy()) + " can fill " + name, "FIELD_ROLE_ONLY");
    }
  }

  public boolean canHandle(Model model, Entity entity) {
    return entity.process() != null
        && !Collections.disjoint(
            user.clientRoles(ModelClient.of(model.name())), handlerRoles(model, entity));
  }

  // Every role that handles records of the entity under any version of its rules.
  private Set<String> handlerRoles(Model model, Entity entity) {
    Set<String> roles = new LinkedHashSet<>();
    for (int version : registry.versionsOf(model, entity)) {
      roles.addAll(ruled(model, entity, version).process().allRoles());
    }
    return roles;
  }

  // The entity as a record runs it: with the process rules of the version the record carries.
  private Entity ruled(Model model, Entity entity, int version) {
    if (entity.process() == null) {
      return entity;
    }
    return entity.withProcess(registry.rulesOf(model, entity, version).process());
  }

  private Entity ruled(Model model, Entity entity, Map<String, Object> row) {
    return row.get("process_version") instanceof Number version
        ? ruled(model, entity, version.intValue())
        : entity;
  }

  // The entity with the rules of the record, found before the record is locked.
  private Entity ruledOf(Model model, Entity entity, long id) {
    if (entity.process() == null) {
      return entity;
    }
    List<Integer> versions =
        jdbc.queryForList(
            "SELECT process_version FROM " + table(model, entity) + " WHERE id = :id",
            new MapSqlParameterSource("id", id),
            Integer.class);
    if (versions.isEmpty()) {
      throw notFound(entity, id);
    }
    return ruled(model, entity, versions.get(0));
  }

  // The handler role assigns records, and so does a role that coordinates by writing to all rows
  // or to those of its units.
  public boolean canAssign(Model model, Entity entity) {
    Set<Scope> writes = access(model, entity).writes();
    return entity.process() != null
        && (canHandle(model, entity) || writes.contains(Scope.ALL) || writes.contains(Scope.UNIT));
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(
      Model model, Entity entity, Map<String, String> params) {
    Access access = access(model, entity);
    requireRead(access);
    if (searching(params)) {
      // Applies to this transaction only: a search that runs longer is stopped.
      jdbc.getJdbcOperations().execute("SET LOCAL statement_timeout = " + QUERY_TIMEOUT_MS);
    }
    MapSqlParameterSource values = new MapSqlParameterSource();
    List<String> where = new ArrayList<>();
    where.add(scope(model, entity, access.reads(), values));
    filters(entity, params, where, values);

    String order = "id ASC";
    String sort = params.get("sort");
    if (sort != null && !sort.isBlank()) {
      columnType(entity, sort);
      String direction = "desc".equalsIgnoreCase(params.get("order")) ? "DESC" : "ASC";
      order = ident(sort) + " " + direction + ", id ASC";
    }
    int size = clamp(intParam(params, "size", DEFAULT_PAGE_SIZE), 1, MAX_PAGE_SIZE);
    int page = Math.max(intParam(params, "page", 0), 0);
    values.addValue("limit", size).addValue("offset", (long) page * size);

    String from = " FROM " + table(model, entity) + " WHERE " + String.join(" AND ", where);
    Long total = jdbc.queryForObject("SELECT count(*)" + from, values, Long.class);
    List<Map<String, Object>> rows =
        jdbc
            .queryForList(
                "SELECT "
                    + columns(entity)
                    + from
                    + " ORDER BY "
                    + order
                    + " LIMIT :limit OFFSET :offset",
                values)
            .stream()
            .map(row -> presentRecord(model, entity, row))
            .toList();
    long count = total == null ? 0 : total;
    return new PageResponse<>(rows, page, size, count, (int) ((count + size - 1) / size));
  }

  // The rows a measure covers: those the roles of the caller reach, or every row for an
  // administrator, narrowed by the filter.<field> parameters, as the tail of a query with its
  // parameters. A measure returns counts only, never a record.
  record Rows(String from, MapSqlParameterSource values) {}

  Rows rows(Model model, Entity entity, Map<String, String> params) {
    MapSqlParameterSource values = new MapSqlParameterSource();
    List<String> where = new ArrayList<>();
    if (user.hasRole("ADMIN")) {
      where.add("TRUE");
    } else {
      Access access = access(model, entity);
      requireRead(access);
      where.add(scope(model, entity, access.reads(), values));
    }
    filters(entity, params, where, values);
    return new Rows(
        " FROM " + table(model, entity) + " WHERE " + String.join(" AND ", where), values);
  }

  // The rows the roles of the caller reach, narrowed by the filter.<field> parameters, as the tail
  // of a query: what stats and report read. An administrator with no role in the model reaches
  // none.
  Rows readableRows(Model model, Entity entity, Map<String, String> params) {
    Access access = access(model, entity);
    requireRead(access);
    MapSqlParameterSource values = new MapSqlParameterSource();
    List<String> where = new ArrayList<>();
    where.add(scope(model, entity, access.reads(), values));
    filters(entity, params, where, values);
    return new Rows(
        " FROM " + table(model, entity) + " WHERE " + String.join(" AND ", where), values);
  }

  // Counts over the rows the caller can see, with the same filters as list: in all, per status,
  // past their deadline at computedAt (handle_by before it), and per unit when the entity has a
  // unit field. An entity with a deadline also counts the decided records that closed on time and
  // late.
  @Transactional(readOnly = true)
  public Map<String, Object> stats(Model model, Entity entity, Map<String, String> params) {
    Access access = access(model, entity);
    requireRead(access);
    // Applies to this transaction only: the counts below stop after the limit.
    jdbc.getJdbcOperations().execute("SET LOCAL statement_timeout = " + QUERY_TIMEOUT_MS);
    MapSqlParameterSource values = new MapSqlParameterSource();
    List<String> where = new ArrayList<>();
    where.add(scope(model, entity, access.reads(), values));
    filters(entity, params, where, values);
    java.time.OffsetDateTime at = java.time.OffsetDateTime.now();
    values.addValue("at", at);
    String from = " FROM " + table(model, entity) + " WHERE " + String.join(" AND ", where);
    boolean process = entity.process() != null;
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("total", jdbc.queryForObject("SELECT count(*)" + from, values, Long.class));
    if (process) {
      body.put(
          "byStatus",
          jdbc.queryForList(
              "SELECT status, count(*) AS count" + from + " GROUP BY status ORDER BY status",
              values));
      body.put(
          "overdue",
          jdbc.queryForObject(
              "SELECT count(*)" + from + " AND handle_by IS NOT NULL AND handle_by < :at",
              values,
              Long.class));
      body.putAll(timings(from, values));
      body.put("timeInStatus", timeInStatus(model, entity, from, values));
      if (entity.process().timed()) {
        body.putAll(closings(model, entity, from, values));
      }
    }
    entity
        .unitField()
        .ifPresent(
            field ->
                body.put(
                    "byUnit",
                    jdbc.queryForList(
                        "SELECT "
                            + ident(field.name())
                            + " AS unit, count(*) AS count"
                            + from
                            + " GROUP BY 1 ORDER BY 1",
                        values)));
    body.put("computedAt", at.toString());
    return body;
  }

  // Whole seconds from creation to the final state over the records that reached one, and the
  // mean and the largest age at computedAt over those that did not; null when there is no such
  // record.
  private Map<String, Object> timings(String from, MapSqlParameterSource values) {
    Map<String, Object> row =
        jdbc.queryForMap(
            "SELECT avg(EXTRACT(EPOCH FROM decided_at - created_at))"
                + " FILTER (WHERE decided_at IS NOT NULL) AS decision,"
                + " avg(EXTRACT(EPOCH FROM CAST(:at AS timestamptz) - created_at))"
                + " FILTER (WHERE decided_at IS NULL) AS open_avg,"
                + " max(EXTRACT(EPOCH FROM CAST(:at AS timestamptz) - created_at))"
                + " FILTER (WHERE decided_at IS NULL) AS open_max"
                + from,
            values);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("avgDecisionSeconds", seconds(row.get("decision")));
    out.put("avgOpenAgeSeconds", seconds(row.get("open_avg")));
    out.put("oldestOpenAgeSeconds", seconds(row.get("open_max")));
    return out;
  }

  // A visit runs from a state entry to the next entry or computedAt.
  // The last visit of a closed record is excluded.
  private List<Map<String, Object>> timeInStatus(
      Model model, Entity entity, String from, MapSqlParameterSource values) {
    values.addValue("event_model", model.name());
    values.addValue("event_entity", entity.name());
    String sql =
        "WITH visible AS (SELECT id, decided_at"
            + from
            + "),"
            + """
        visits AS (
          SELECT e.to_status AS status, e.at, v.decided_at,
                 lead(e.at) OVER (PARTITION BY e.record_id ORDER BY e.id) AS left_at
          FROM engine.record_event e
          JOIN visible v ON v.id = e.record_id
          WHERE e.model = :event_model AND e.entity = :event_entity
            AND e.to_status IS NOT NULL AND e.from_status IS DISTINCT FROM e.to_status
        ),
        durations AS (
          SELECT s.status,
                 EXTRACT(EPOCH FROM coalesce(s.left_at, CAST(:at AS timestamptz)) - s.at) AS elapsed
          FROM visits s
          WHERE s.left_at IS NOT NULL OR s.decided_at IS NULL
        )
        SELECT status, count(*) AS visits, avg(elapsed) AS avg_s, max(elapsed) AS max_s
        FROM durations
        GROUP BY status
        ORDER BY floor(avg(elapsed) + 0.5) DESC, status
        """;
    return jdbc.query(
        sql,
        values,
        (rs, row) -> {
          Map<String, Object> visit = new LinkedHashMap<>();
          visit.put("status", rs.getString("status"));
          visit.put("visits", rs.getLong("visits"));
          visit.put("avgSeconds", seconds(rs.getObject("avg_s")));
          visit.put("maxSeconds", seconds(rs.getObject("max_s")));
          return visit;
        });
  }

  // The records that were decided, a withdrawn one excluded, split by whether the history holds an
  // "overdue" line for them. A record that was overdue and later decided in time counts as late.
  private Map<String, Object> closings(
      Model model, Entity entity, String from, MapSqlParameterSource values) {
    values.addValue("event_model", model.name());
    values.addValue("event_entity", entity.name());
    values.addValue("withdrawn", ProcessFamily.WITHDRAWN_STATE);
    String decided = "decided_at IS NOT NULL AND status <> :withdrawn";
    String reported =
        "EXISTS (SELECT 1 FROM engine.record_event e WHERE e.model = :event_model"
            + " AND e.entity = :event_entity AND e.record_id = "
            + table(model, entity)
            + ".id AND e.action = 'overdue')";
    Map<String, Object> row =
        jdbc.queryForMap(
            "SELECT count(*) FILTER (WHERE "
                + decided
                + " AND NOT "
                + reported
                + ") AS on_time, count(*) FILTER (WHERE "
                + decided
                + " AND "
                + reported
                + ") AS late"
                + from,
            values);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("closedOnTime", ((Number) row.get("on_time")).longValue());
    out.put("closedLate", ((Number) row.get("late")).longValue());
    return out;
  }

  private static Long seconds(Object value) {
    return value == null ? null : Math.round(((Number) value).doubleValue());
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(Model model, Entity entity, long id) {
    Access access = access(model, entity);
    requireRead(access);
    MapSqlParameterSource values = new MapSqlParameterSource("id", id);
    String scope = scope(model, entity, access.reads(), values);
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT "
                + columns(entity)
                + " FROM "
                + table(model, entity)
                + " WHERE id = :id AND "
                + scope,
            values);
    if (rows.isEmpty()) {
      throw notFound(entity, id);
    }
    return presentRecord(model, entity, rows.get(0));
  }

  @Transactional
  public Map<String, Object> create(Model model, Entity entity, Map<String, Object> body) {
    return create(model, entity, body, Map.of(), null);
  }

  // The files that come with the record count for the fields they fill. withRecord writes them and
  // the lines of the record once it has an id and before its process starts.
  @Transactional
  public Map<String, Object> create(
      Model model,
      Entity entity,
      Map<String, Object> body,
      Map<String, String> files,
      LongConsumer withRecord) {
    Access access = access(model, entity);
    Map<String, Object> values = judgedNew(model, entity, access, body, files, null);
    for (Field field : entity.fields().values()) {
      if (field.type() == FieldType.CODE) {
        values.put(field.name(), codes.next(model, entity, field));
      }
    }
    MapSqlParameterSource params = new MapSqlParameterSource("created_by", user.currentUserId());
    List<String> names = new ArrayList<>(List.of("created_by"));
    List<String> markers = new ArrayList<>(List.of(":created_by"));
    values.forEach(
        (name, value) -> {
          names.add(ident(name));
          markers.add(marker(entity, name));
          params.addValue(name, value);
        });
    if (entity.process() != null) {
      names.add("process_version");
      markers.add(":process_version");
      params.addValue("process_version", registry.processVersion(model, entity));
    }
    Deadlines.Handle handle =
        entity.process() == null
            ? null
            : deadlines.of(
                model,
                entity.process(),
                entity.process().definition().initial(),
                name -> stored(entity.fields().get(name), values),
                null);
    if (handle != null) {
      names.add("handle_by");
      if (handle.at() == null) {
        markers.add("now() + make_interval(secs => :handle_secs)");
        params.addValue("handle_secs", handle.seconds());
      } else {
        markers.add(":handle_by");
        params.addValue("handle_by", handle.at());
      }
    }
    Map<String, Object> row;
    try {
      row =
          jdbc.queryForMap(
              "INSERT INTO "
                  + table(model, entity)
                  + " ("
                  + String.join(", ", names)
                  + ") VALUES ("
                  + String.join(", ", markers)
                  + ") RETURNING "
                  + columns(entity),
              params);
    } catch (DataIntegrityViolationException e) {
      throw translate(entity, e);
    }
    long id = ((Number) row.get("id")).longValue();
    if (entity.ownerVia() != null) {
      refreshOwners(model, entity, row.get(entity.ownerVia()));
    }
    if (withRecord != null) {
      String outer = creating.get();
      creating.set(entity.name() + "#" + id);
      try {
        gather(entity, id, () -> withRecord.accept(id));
      } finally {
        if (outer == null) {
          creating.remove();
        } else {
          creating.set(outer);
        }
      }
    }
    // Added up and judged with every line in, also when it joins a record that is closed.
    boolean addsUp = addsUp(entity);
    if (addsUp) {
      refreshCalculated(model, entity, id, true);
    }
    if (entity.process() != null) {
      process.start(model, entity, id, user.currentUserId());
    }
    if (entity.process() != null || withRecord != null || addsUp) {
      row =
          jdbc.queryForMap(
              "SELECT " + columns(entity) + " FROM " + table(model, entity) + " WHERE id = :id",
              new MapSqlParameterSource("id", id));
    }
    events.record(model, entity, id, "created", null, (String) row.get("status"), null, null);
    lineChanged(model, entity, "added", row, null);
    return presentRecord(model, entity, row);
  }

  // The values of a new record, once they pass every rule judged before it is written. missing
  // takes the fields that still need a value, which are refused when it is null.
  private Map<String, Object> judgedNew(
      Model model,
      Entity entity,
      Access access,
      Map<String, Object> body,
      Map<String, String> files,
      Set<String> missing) {
    requireRead(access);
    requireWrite(access);
    body.forEach(
        (name, value) -> {
          if (value != null) {
            requireFillable(model, entity, name);
          }
        });
    Map<String, Object> values =
        coerce(model, entity, withMyUnit(entity, body), true, files, missing);
    requireMyUnits(entity, access, values);
    requireExistingUsers(entity, values);
    if (missing == null) {
      requireExistingRecords(model, entity, values);
    } else {
      requireReadableRecords(model, entity, values);
    }
    requireReachableParent(model, entity, access, values);
    requireOpenParent(model, entity, access, values, entity.addsAfterClose());
    requireCreatableUnit(entity, access, values);
    bookings.check(model, entity, values, null);
    return values;
  }

  // Writes a record together with its lines, so that it is judged once, on the totals of all of
  // them. held names the lines it changes or removes: they are locked before the record, as a
  // change of one line alone locks them, and in one order, so two writes do not wait on each other.
  public void writeWithLines(
      Model model, Entity entity, long id, Map<Entity, List<Long>> held, Runnable write) {
    held.entrySet().stream()
        .filter(lines -> !lines.getValue().isEmpty())
        .sorted(Comparator.comparing(lines -> lines.getKey().name()))
        .forEach(lines -> lockLines(model, lines.getKey(), id, lines.getValue()));
    if (!addsUp(entity)) {
      write.run();
      return;
    }
    gather(entity, id, write);
    refreshCalculated(model, entity, id);
  }

  private void lockLines(Model model, Entity child, long owner, List<Long> ids) {
    Access access = access(model, child);
    requireRead(access);
    requireWrite(access);
    MapSqlParameterSource values = new MapSqlParameterSource("owner", owner).addValue("ids", ids);
    String scope = scope(model, child, access.writes(), values);
    jdbc.queryForList(
        "SELECT id FROM "
            + table(model, child)
            + " WHERE id IN (:ids) AND "
            + ident(child.ownerVia())
            + " = :owner AND "
            + scope
            + " ORDER BY id FOR UPDATE",
        values);
  }

  private void gather(Entity entity, long id, Runnable write) {
    String outer = gathering.get();
    gathering.set(entity.name() + "#" + id);
    try {
      write.run();
    } finally {
      if (outer == null) {
        gathering.remove();
      } else {
        gathering.set(outer);
      }
    }
  }

  private static boolean addsUp(Entity entity) {
    return entity.fields().values().stream().anyMatch(field -> field.rollup() != null);
  }

  // The fields and the formulas that read them.
  private static Set<String> withReaders(Entity entity, Set<String> fields) {
    Set<String> names = new HashSet<>(fields);
    RecordFormulas.calculated(entity).stream()
        .filter(field -> !Collections.disjoint(field.formula().fields(), names))
        .forEach(field -> names.add(field.name()));
    return names;
  }

  @Transactional
  public Map<String, Object> update(Model model, Entity entity, long id, Map<String, Object> body) {
    return update(model, entity, id, body, Map.of());
  }

  // files names the file fields that receive a file in the same request, so they count as filled.
  @Transactional
  public Map<String, Object> update(
      Model model, Entity entity, long id, Map<String, Object> body, Map<String, String> files) {
    Access access = access(model, entity);
    requireRead(access);
    requireWrite(access);
    Long baseVersion = baseVersion(body);
    Changed judged =
        judgedChange(model, entity, access, id, withoutVersion(body), baseVersion, files, null);
    Map<String, Object> changes = judged.values();
    Map<String, Object> before = judged.before();
    if (changes.isEmpty()) {
      return get(model, entity, id);
    }
    MapSqlParameterSource params = new MapSqlParameterSource("id", id);
    List<String> sets = new ArrayList<>();
    changes.forEach(
        (name, value) -> {
          sets.add(ident(name) + " = " + marker(entity, name));
          params.addValue(name, value);
        });
    String scope = scope(model, entity, access.writes(), params);
    String sameVersion = baseVersion == null ? "" : " AND version = :baseVersion";
    params.addValue("baseVersion", baseVersion);
    List<Map<String, Object>> rows;
    try {
      rows =
          jdbc.queryForList(
              "UPDATE "
                  + table(model, entity)
                  + " SET "
                  + String.join(", ", sets)
                  + ", updated_at = now(), version = version + 1 WHERE id = :id "
                  + "AND "
                  + scope
                  + sameVersion
                  + " RETURNING "
                  + columns(entity),
              params);
    } catch (DataIntegrityViolationException e) {
      throw translate(entity, e);
    }
    if (rows.isEmpty()) {
      boolean there =
          baseVersion != null
              && !jdbc.queryForList(
                      "SELECT 1 FROM " + table(model, entity) + " WHERE id = :id AND " + scope,
                      params)
                  .isEmpty();
      if (there) {
        throw new ObjectOptimisticLockingFailureException(entity.name(), id);
      }
      throw notFound(entity, id);
    }
    if (entity.ownerVia() != null) {
      refreshOwners(
          model, entity, rows.get(0).get(entity.ownerVia()), before.get(entity.ownerVia()));
    }
    if (entity.process() != null) {
      contentChanged(model, entity, id);
      // An agreement given for the person in a field does not pass to the one who replaces them.
      approvals.clearParties(
          model.name(),
          entity.name(),
          id,
          changes.keySet().stream().map(name -> Action.FIELD_PARTY + name).toList());
    }
    String status = (String) rows.get(0).get("status");
    if (entity.process() != null && statuses.retime(model, entity, id, changes.keySet())) {
      rows =
          jdbc.queryForList(
              "SELECT " + columns(entity) + " FROM " + table(model, entity) + " WHERE id = :id",
              params);
    }
    events.record(
        model,
        entity,
        id,
        "updated",
        status,
        status,
        null,
        events.changesOf(historyValues(entity, changes), before));
    updatedLine(model, entity, rows.get(0), historyValues(entity, changes), before);
    return presentRecord(model, entity, rows.get(0));
  }

  // What a change writes and what the record held there, once it passes every rule judged before
  // the
  // write; empty when nothing differs. missing is as in judgedNew.
  private Changed judgedChange(
      Model model,
      Entity entity,
      Access access,
      long id,
      Map<String, Object> body,
      Long baseVersion,
      Map<String, String> files,
      Set<String> missing) {
    Map<String, Object> values = coerce(model, entity, body, false, Map.of(), null);
    if (values.isEmpty()) {
      throw new ModelValidationException("body", "no field to update");
    }
    requireReachableParent(model, entity, access, values);
    if (entity.ownerVia() != null && values.containsKey(entity.ownerVia())) {
      // A line moved to another owner locks the line first, as any other write does, then both
      // owners in one order.
      MapSqlParameterSource line = new MapSqlParameterSource("id", id);
      List<Object> left =
          jdbc.queryForList(
              "SELECT "
                  + ident(entity.ownerVia())
                  + " FROM "
                  + table(model, entity)
                  + " WHERE id = :id AND "
                  + scope(model, entity, access.writes(), line)
                  + " FOR NO KEY UPDATE",
              line,
              Object.class);
      if (left.isEmpty()) {
        throw notFound(entity, id);
      }
      lockOwners(model, entity, left.get(0), values.get(entity.ownerVia()));
    }
    requireOpen(model, entity, access, id, false);
    requireOpenParent(model, entity, access, values, false);
    Changed changed = changes(model, entity, access, id, values, baseVersion);
    changed.values().keySet().forEach(name -> requireFillable(model, entity, name));
    Map<String, Object> changes = new LinkedHashMap<>(changed.values());
    Map<String, Object> before = new LinkedHashMap<>(changed.before());
    settleRecord(model, entity, id, values, files, changes, before, missing);
    if (changes.isEmpty()) {
      return new Changed(changes, before);
    }
    requireMyUnits(entity, access, changes);
    requireMovableUnit(model, entity, access, id, changes);
    requireExistingUsers(entity, changes);
    if (missing == null) {
      requireExistingRecords(model, entity, changes);
    } else {
      requireReadableRecords(model, entity, changes);
    }
    bookings.check(model, entity, changes, id);
    return new Changed(changes, before);
  }

  // Passes when the caller reads the record and it is still at the version of the body.
  @Transactional
  public void requireVersion(Model model, Entity entity, long id, Map<String, Object> body) {
    Access access = access(model, entity);
    requireRead(access);
    MapSqlParameterSource values = new MapSqlParameterSource("id", id);
    String scope = scope(model, entity, access.reads(), values);
    // Locked, as a change of the record locks it: the lines written next raise its version.
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT version FROM "
                + table(model, entity)
                + " WHERE id = :id AND "
                + scope
                + " FOR NO KEY UPDATE",
            values);
    if (rows.isEmpty()) {
      throw notFound(entity, id);
    }
    RecordPreconditions.check(entity.name(), baseVersion(body), rows.get(0));
  }

  // The record, as it is stored, has to keep a value in the field.
  public boolean needsValue(Model model, Entity entity, long id, Field field) {
    Condition condition = field.requiredWhen();
    return field.required()
        || condition != null
            && condition.test(
                jdbc.queryForMap(
                    "SELECT "
                        + columns(entity)
                        + " FROM "
                        + table(model, entity)
                        + " WHERE id = :id",
                    new MapSqlParameterSource("id", id)));
  }

  // The names a trial gives to the file fields of an entity.
  public Map<String, String> trialFiles(Entity entity) {
    Map<String, String> files = new LinkedHashMap<>();
    entity.fields().values().stream()
        .filter(field -> field.type() == FieldType.FILE)
        .forEach(field -> files.put(field.name(), "sample.pdf"));
    return files;
  }

  @Transactional
  public void fillTrialFiles(Model model, Entity entity, long id) {
    trialFiles(entity)
        .forEach(
            (field, name) ->
                jdbc.update(
                    "UPDATE "
                        + table(model, entity)
                        + " SET "
                        + ident(field)
                        + " = :name WHERE id = :id",
                    new MapSqlParameterSource("id", id).addValue("name", name)));
  }

  // The version the caller read the record at; an update with one only applies to that version.
  private static Long baseVersion(Map<String, Object> body) {
    Object value = body.get("version");
    if (value == null) {
      return null;
    }
    try {
      return value instanceof Number number ? number.longValue() : Long.parseLong(value.toString());
    } catch (NumberFormatException e) {
      throw new ModelValidationException("version", "must be a whole number");
    }
  }

  private static Map<String, Object> withoutVersion(Map<String, Object> body) {
    Map<String, Object> fields = new LinkedHashMap<>(body);
    fields.remove("version");
    return fields;
  }

  // Passes when the record is in a row the caller may write and is not closed.
  @Transactional
  public void requireChangeable(Model model, Entity entity, long id) {
    Access access = access(model, entity);
    requireRead(access);
    requireWrite(access);
    requireOpen(model, entity, access, id, false);
  }

  // A record that a field with several references still lists stays, as no key holds it.
  private void requireNotListed(Model model, Entity entity, long id) {
    for (Entity other : model.entities().values()) {
      for (Field field : other.fields().values()) {
        if (field.references() && entity.name().equals(field.to())) {
          Integer listed =
              jdbc.queryForObject(
                  "SELECT count(*) FROM "
                      + table(model, other)
                      + " WHERE :id = ANY("
                      + ident(field.name())
                      + ")",
                  new MapSqlParameterSource("id", id),
                  Integer.class);
          if (listed != null && listed > 0) {
            throw new InvalidStateException(
                "Other records still refer to this record", "STILL_REFERENCED");
          }
        }
      }
    }
  }

  @Transactional
  public void delete(Model model, Entity entity, long id) {
    Access access = access(model, entity);
    requireRead(access);
    requireWrite(access);
    if (entity.process() != null) {
      throw new InvalidStateException(
          "A record with a process is kept; its owner withdraws it instead", "KEPT_BY_PROCESS");
    }
    String status = requireOpen(model, entity, access, id, true);
    requireNotListed(model, entity, id);
    Map<String, Object> removed = isLine(entity) ? row(model, entity, id) : null;
    Object owner =
        rolledUpBy(model, entity) == null ? null : row(model, entity, id).get(entity.ownerVia());
    MapSqlParameterSource params = new MapSqlParameterSource("id", id);
    String scope = scope(model, entity, access.writes(), params);
    int deleted;
    try {
      deleted =
          jdbc.update(
              "DELETE FROM " + table(model, entity) + " WHERE id = :id AND " + scope, params);
    } catch (DataIntegrityViolationException e) {
      throw new InvalidStateException(
          "Other records still refer to this record", "STILL_REFERENCED");
    }
    if (deleted == 0) {
      throw notFound(entity, id);
    }
    attachments.purge(model, entity, id);
    refreshOwners(model, entity, owner);
    events.record(model, entity, id, "deleted", status, null, null, null);
    if (removed != null) {
      lineChanged(model, entity, "removed", removed, null);
    }
  }

  // Takes an action of the process of a record. The row stays locked until the transaction ends,
  // so two actions on one record run one after the other.
  @Transactional
  public Map<String, Object> act(
      Model model, Entity entity, long id, String actionName, String note) {
    return act(model, entity, id, actionName, note, null);
  }

  @Transactional
  public Map<String, Object> act(
      Model model, Entity base, long id, String actionName, String note, Long version) {
    Entity entity = ruledOf(model, base, id);
    Action action =
        processOf(entity)
            .definition()
            .action(actionName)
            .orElseThrow(
                () -> new ResourceNotFoundException("Action " + actionName + " not found"));
    List<String> judged = new ArrayList<>(action.require());
    if (action.when() != null) {
      for (String name : action.when().fields()) {
        if (!judged.contains(name)) {
          judged.add(name);
        }
      }
    }
    if (action.byField() != null && !judged.contains(action.byField())) {
      judged.add(action.byField());
    }
    for (String party : action.approvals()) {
      if (Action.isFieldParty(party) && !judged.contains(Action.fieldOf(party))) {
        judged.add(Action.fieldOf(party));
      }
    }
    boolean afterStart = waitsForStart(base, entity, action);
    if (afterStart && !judged.contains(base.process().booking().starts())) {
      judged.add(base.process().booking().starts());
    }
    Map<String, Object> record = lock(model, entity, access(model, entity), id, judged);
    RecordPreconditions.check(entity.name(), version, record);
    String me = user.currentUserId();
    Set<String> roles = user.clientRoles(ModelClient.of(model.name()));
    rules.checkAction(entity, action, record, me, roles, note);
    if (afterStart) {
      bookings.requireStarted(base, action, record);
    }
    String status = (String) record.get("status");
    requireDesignated(model, entity, action, record, me);
    Runnable agreement = null;
    if (!action.approvals().isEmpty()) {
      Agreement given = agree(model, entity, id, action, record, me, roles, note);
      if (!given.complete()) {
        given.line().run();
        return get(model, entity, id);
      }
      agreement = given.line();
    }
    if (action.check() != null) {
      checkWithService(model, entity, id, action, status, me, note, record);
    }
    // The last party's line is written after the check, which may write its own refusal in a
    // transaction apart while this one holds the history lock.
    if (agreement != null) {
      agreement.run();
    }
    if (ProcessFamily.WITHDRAW.equals(actionName)) {
      process.withdraw(model, entity, id, me);
    } else {
      process.act(model, entity, id, action, me);
    }
    Person holder = holderOf(model, entity, action, record, id, me, roles);
    if (holder != null) {
      jdbc.update(
          "UPDATE " + table(model, entity) + " SET assignee = :me WHERE id = :id",
          new MapSqlParameterSource("me", me).addValue("id", id));
      process.assign(model, entity, id, action.to(), me);
    }
    Map<String, Object> changed = get(model, entity, id);
    String after = (String) changed.get("status");
    events.record(model, entity, id, actionName, status, after, note, null);
    if (holder != null) {
      events.record(model, entity, id, "assigned", after, after, null, holder.name());
    }
    return changed;
  }

  // Only the holder of a record handles it, so the caller becomes one when nobody is, none of the
  // steps still to come is for a person named in the record, every one is open to the caller's
  // roles, and the caller is someone the record can be given to.
  private Person holderOf(
      Model model,
      Entity entity,
      Action taken,
      Map<String, Object> record,
      long id,
      String me,
      Set<String> roles) {
    if (!mayHold(entity, taken, record, roles)) {
      return null;
    }
    return handlers(model, entity, row(model, entity, id)).stream()
        .filter(person -> person.id().equals(me))
        .findFirst()
        .orElse(null);
  }

  // What the record and the roles of the caller say about it, before the accounts are asked.
  private static boolean mayHold(
      Entity entity, Action taken, Map<String, Object> record, Set<String> roles) {
    return entity.process().definition().takes(taken)
        && record.get("assignee") == null
        && entity.process().definition().handlerActionsFrom(taken.to()).stream()
            .allMatch(
                next ->
                    next.byField() == null
                        && !Collections.disjoint(roles, entity.process().rolesFor(next)));
  }

  // An action that names a user field is taken by the person in it. When the field is empty, or the
  // person no longer holds a role of the action, every holder of the roles may take it.
  private void requireDesignated(
      Model model, Entity entity, Action action, Map<String, Object> record, String me) {
    if (designatedElsewhere(model, entity, action, record, me)) {
      throw new ActionNotAllowedException(
          "Only the person named in " + action.byField() + " can do this", "NOT_DESIGNATED");
    }
  }

  private boolean designatedElsewhere(
      Model model, Entity entity, Action action, Map<String, Object> record, String me) {
    if (action.byField() == null) {
      return false;
    }
    Object named = record.get(action.byField());
    return named != null
        && !named.toString().isEmpty()
        && !me.equals(named.toString())
        && holds(model, entity.process().rolesFor(action), named.toString());
  }

  // Whether an action of the state that names a user field is open to the caller.
  public record Designation(String action, boolean allowed) {}

  @Transactional(readOnly = true)
  public List<Designation> designation(Model model, Entity base, long id) {
    Map<String, Object> record = get(model, base, id);
    if (base.process() == null) {
      return List.of();
    }
    Entity entity = ruledOf(model, base, id);
    String status = (String) record.get("status");
    String me = user.currentUserId();
    return entity.process().definition().actions().stream()
        .filter(action -> action.byField() != null && action.allowedIn(status))
        .map(
            action ->
                new Designation(
                    action.name(), !designatedElsewhere(model, entity, action, record, me)))
        .toList();
  }

  // A field an action needs that the record holds no value for.
  public record MissingField(String name, String label) {}

  // An action of the state of a record: whether the caller could take it now, and what stands in
  // the way. reason and message are null when nothing about the caller or the state does.
  public record ActionState(
      String name,
      String label,
      String to,
      Actor by,
      boolean allowed,
      String reason,
      String message,
      List<MissingField> missing,
      boolean needsNote,
      boolean checkedOutside) {}

  @Transactional(readOnly = true)
  public List<ActionState> actions(Model model, Entity base, long id) {
    get(model, base, id);
    if (base.process() == null) {
      return List.of();
    }
    Entity entity = ruledOf(model, base, id);
    Map<String, Object> record = row(model, entity, id);
    return entity.process().definition().actions().stream()
        .filter(action -> action.allowedIn((String) record.get("status")))
        .map(action -> stateOf(model, base, entity, id, action, record))
        .toList();
  }

  private ActionState stateOf(
      Model model, Entity base, Entity entity, long id, Action action, Map<String, Object> record) {
    String reason = null;
    String message = null;
    try {
      registry.requireWritable(model.name());
      requireTaker(model, base, entity, id, action, record);
    } catch (ActionNotAllowedException e) {
      reason = e.getReason();
      message = e.getMessage();
    } catch (InvalidStateException e) {
      reason = e.getReason();
      message = e.getMessage();
    } catch (KeycloakAdminException e) {
      reason = "ACCOUNTS_UNAVAILABLE";
      message = "The accounts could not be asked whether you can take this action";
    }
    List<MissingField> missing = named(entity, rules.missing(action, record));
    return new ActionState(
        action.name(),
        action.label(),
        action.to(),
        action.by(),
        reason == null && missing.isEmpty(),
        reason,
        message,
        missing,
        action.needsNote(),
        action.check() != null);
  }

  private static List<MissingField> named(Entity entity, java.util.Collection<String> fields) {
    return fields.stream()
        .map(name -> new MissingField(name, entity.fields().get(name).label()))
        .toList();
  }

  // The checks act makes of the caller and the state of the record, without taking the action or
  // asking the service it names.
  private void requireTaker(
      Model model, Entity base, Entity entity, long id, Action action, Map<String, Object> record) {
    String me = user.currentUserId();
    Set<String> roles = user.clientRoles(ModelClient.of(model.name()));
    rules.checkCaller(entity, action, record, me, roles);
    if (waitsForStart(base, entity, action)) {
      bookings.requireStarted(base, action, record);
    }
    requireDesignated(model, entity, action, record, me);
    if (action.approvals().isEmpty()) {
      // Whoever takes the record may become its holder, which asks the accounts too.
      if (mayHold(entity, action, record, roles)) {
        Map<String, Object> moved = new LinkedHashMap<>(record);
        moved.put("status", action.to());
        handlers(model, entity, moved);
      }
      return;
    }
    // An agreement for a party the action no longer has counts for nobody.
    List<Approvals.Given> given =
        approvals.of(model.name(), entity.name(), id).stream()
            .filter(item -> item.action().equals(action.name()))
            .filter(item -> action.approvals().contains(item.party()))
            .toList();
    requireNotAgreed(given, me);
    if (awaitedAs(model, entity, action, record, me, roles, given).findAny().isEmpty()) {
      throw notAParty();
    }
  }

  private static boolean waitsForStart(Entity base, Entity entity, Action action) {
    return entity.process().definition().waitsForStart(action)
        && base.process() != null
        && base.process().booking() != null;
  }

  // Whether the user still holds one of the roles of the model; a trial has no accounts to ask.
  private boolean holds(Model model, List<String> roles, String userId) {
    if (model.isTrial()) {
      return true;
    }
    for (String role : roles) {
      if (keycloak.enabledUsersWithClientRole(ModelClient.of(model.name()), role).stream()
          .anyMatch(person -> person.id().equals(userId))) {
        return true;
      }
    }
    return false;
  }

  // Counts the agreement of the caller to an action that needs several parties; true when it was
  // the last one, so the action goes on. Each person agrees once, and as one party still awaited.
  // The history line of an agreement is handed back to be written when the caller chooses.
  private record Agreement(boolean complete, Runnable line) {}

  private Agreement agree(
      Model model,
      Entity entity,
      long id,
      Action action,
      Map<String, Object> record,
      String me,
      Set<String> roles,
      String note) {
    // A party the action no longer has takes its agreement with it, so no row is left that counts
    // for nobody and still holds the person back.
    approvals.dropOutside(model.name(), entity.name(), id, action.name(), action.approvals());
    List<Approvals.Given> given =
        approvals.of(model.name(), entity.name(), id).stream()
            .filter(item -> item.action().equals(action.name()))
            .toList();
    requireNotAgreed(given, me);
    // A person who fits several parties agrees for the one only they can stand for first, the party
    // named by a field, so the others can still be met by other people.
    String party =
        awaitedAs(model, entity, action, record, me, roles, given)
            .min(Comparator.comparingInt(candidate -> rank(record, me, candidate)))
            .orElseThrow(DataService::notAParty);
    String status = (String) record.get("status");
    approvals.add(
        model.name(), entity.name(), id, action.name(), party, me, user.currentFullName());
    return new Agreement(
        given.size() + 1 == action.approvals().size(),
        () ->
            events.record(
                model, entity, id, "approval", status, status, note, action.name() + ": " + party));
  }

  private static ActionNotAllowedException notAParty() {
    return new ActionNotAllowedException(
        "You are not a party this action still waits for", "NOT_A_PARTY");
  }

  private static void requireNotAgreed(List<Approvals.Given> given, String me) {
    if (hasAgreed(given, me)) {
      throw new InvalidStateException("You have already agreed to this", "ALREADY_APPROVED");
    }
  }

  private static boolean hasAgreed(List<Approvals.Given> given, String me) {
    return given.stream().anyMatch(item -> item.by().equals(me));
  }

  // The parties an action still waits for that the caller can agree as.
  private Stream<String> awaitedAs(
      Model model,
      Entity entity,
      Action action,
      Map<String, Object> record,
      String me,
      Set<String> roles,
      List<Approvals.Given> given) {
    Set<String> done = given.stream().map(Approvals.Given::party).collect(Collectors.toSet());
    return action.approvals().stream()
        .filter(party -> !done.contains(party))
        .filter(party -> isParty(model, entity, action, record, me, roles, party));
  }

  // Whether the action still awaits the caller; yes while the accounts cannot be asked, so who has
  // agreed stays readable and the action itself judges the caller.
  private boolean awaits(
      Model model,
      Entity entity,
      Action action,
      Map<String, Object> record,
      String me,
      Set<String> roles,
      List<Approvals.Given> given) {
    try {
      return awaitedAs(model, entity, action, record, me, roles, given).findAny().isPresent();
    } catch (KeycloakAdminException e) {
      return true;
    }
  }

  // 0 for the party the caller is named for, 1 for a role they hold, 2 for a party they stand in
  // for.
  private static int rank(Map<String, Object> record, String me, String party) {
    if (!Action.isFieldParty(party)) {
      return 1;
    }
    Object named = record.get(Action.fieldOf(party));
    return named != null && me.equals(named.toString()) ? 0 : 2;
  }

  private boolean isParty(
      Model model,
      Entity entity,
      Action action,
      Map<String, Object> record,
      String me,
      Set<String> roles,
      String party) {
    if (!Action.isFieldParty(party)) {
      return roles.contains(party);
    }
    Object named = record.get(Action.fieldOf(party));
    if (named != null && me.equals(named.toString())) {
      return true;
    }
    List<String> base = action.roles().isEmpty() ? entity.process().handlers() : action.roles();
    return !Collections.disjoint(roles, base)
        && (named == null || !holds(model, base, named.toString()));
  }

  // Asks the service the action names whether it may go on, and writes the outcome to the history
  // when the service refused, could not be asked, or was skipped.
  private void checkWithService(
      Model model,
      Entity entity,
      long id,
      Action action,
      String status,
      String me,
      String note,
      Map<String, Object> locked) {
    String eventId =
        model.name()
            + ":"
            + entity.name()
            + ":"
            + id
            + ":"
            + action.name()
            + ":"
            + locked.get("version");
    ActionCheck.Verdict verdict =
        checks.ask(
            action,
            eventId,
            ActionCheck.body(
                model.name(), entity.name(), id, action, status, me, note, get(model, entity, id)));
    if (verdict.history() == null) {
      return;
    }
    String detail =
        verdict.detail() != null
            ? verdict.detail()
            : (verdict.code().isEmpty() ? "" : verdict.code() + ": ") + verdict.message();
    if (!verdict.stops()) {
      events.record(model, entity, id, verdict.history(), status, status, note, detail);
      return;
    }
    // The refusal undoes the request, so its line is written in a transaction of its own.
    separate.executeWithoutResult(
        tx -> events.record(model, entity, id, verdict.history(), status, status, note, detail));
    if (ActionCheck.DENIED.equals(verdict.history())) {
      throw new ActionNotAllowedException(
          verdict.message().isEmpty() ? "The action was refused by its check" : verdict.message(),
          "CHECK_DENIED",
          verdict.code().isEmpty() ? null : verdict.code());
    }
    throw new CheckUnavailableException("The check of " + action.name() + " could not be asked");
  }

  // Gives a record to a user who can handle it, or back to the handler role with null.
  @Transactional
  public Map<String, Object> assign(Model model, Entity entity, long id, String assignee) {
    return assign(model, entity, id, assignee, null);
  }

  @Transactional
  public Map<String, Object> assign(
      Model model, Entity base, long id, String assignee, Long version) {
    Entity entity = ruledOf(model, base, id);
    processOf(entity);
    Access access = access(model, entity);
    Map<String, Object> current = get(model, entity, id);
    requireAssigner(model, entity, (String) current.get("status"));
    // The caller taking the record is checked like anyone else: handler role, unit, creator rule.
    String holder = null;
    if (assignee != null) {
      holder =
          handlers(model, entity, current).stream()
              .filter(p -> p.id().equals(assignee))
              .findFirst()
              .map(Person::name)
              .orElseThrow(
                  () -> new ModelValidationException("assignee", "cannot handle this record"));
    }
    Map<String, Object> record = lock(model, entity, access, id);
    RecordPreconditions.check(entity.name(), version, record);
    String status = (String) record.get("status");
    if (entity.process().definition().isTerminal(status)) {
      throw new InvalidStateException("The record is closed", "RECORD_CLOSED");
    }
    jdbc.update(
        "UPDATE "
            + table(model, entity)
            + " SET assignee = :assignee, updated_at = now(), version = version + 1 WHERE id = :id",
        new MapSqlParameterSource("assignee", assignee).addValue("id", id));
    process.assign(model, entity, id, status, assignee);
    events.record(model, entity, id, "assigned", status, status, null, holder);
    // Read without the scope: giving a record away can take it out of the caller's reach.
    return presentRecord(
        model,
        entity,
        jdbc.queryForMap(
            "SELECT " + columns(entity) + " FROM " + table(model, entity) + " WHERE id = :id",
            new MapSqlParameterSource("id", id)));
  }

  // Who a record can be given to: the users with the handler role, of its unit when that role
  // reaches records by unit, except the creator unless the process allows it.
  @Transactional(readOnly = true)
  public List<Person> handlers(Model model, Entity base, long id) {
    Entity entity = ruledOf(model, base, id);
    processOf(entity);
    Map<String, Object> record = get(model, entity, id);
    requireAssigner(model, entity, (String) record.get("status"));
    return handlers(model, entity, record);
  }

  // The unit a record belongs to: the field of its own entity, or of the first record up the
  // owner_via chain that has one.
  private Object unitOf(Model model, Entity entity, Map<String, Object> record) {
    Entity at = entity;
    Map<String, Object> held = record;
    while (true) {
      if (at.unitField().isPresent()) {
        return held.get(at.unitField().get().name());
      }
      Object parentId = at.ownerVia() == null ? null : held.get(at.ownerVia());
      if (parentId == null) {
        return null;
      }
      at = model.entities().get(at.fields().get(at.ownerVia()).to());
      List<Map<String, Object>> rows =
          jdbc.queryForList(
              "SELECT " + columns(at) + " FROM " + table(model, at) + " WHERE id = :id",
              new MapSqlParameterSource("id", parentId));
      if (rows.isEmpty()) {
        return null;
      }
      held = rows.get(0);
    }
  }

  // The roles that handle a record in its state, or every handler role when no action leaves it.
  private static Set<String> rolesHandling(Entity entity, String status) {
    Set<String> roles = entity.process().rolesIn(status);
    return roles.isEmpty() ? Set.copyOf(entity.process().handlers()) : roles;
  }

  private List<Person> handlers(Model model, Entity entity, Map<String, Object> record) {
    Model.Process definition = entity.process();
    Set<String> roles = rolesHandling(entity, (String) record.get("status"));
    Map<String, Person> people = new LinkedHashMap<>();
    for (String role : roles) {
      if (model.isTrial()) {
        Object unit =
            entity.access().get(role) == Scope.UNIT ? unitOf(model, entity, record) : null;
        TrialPeople.of(model).stream()
            .filter(person -> person.role().equals(role))
            .filter(
                person ->
                    entity.access().get(role) != Scope.UNIT
                        || (unit == null
                            ? person.name().equals(role)
                            : person.units().contains(unit.toString())))
            .forEach(
                person ->
                    people.putIfAbsent(
                        Model.trialActor(person.name()),
                        new Person(Model.trialActor(person.name()), person.name())));
        continue;
      }
      List<Person> holders =
          keycloak.enabledUsersWithClientRole(ModelClient.of(model.name()), role);
      if (entity.access().get(role) == Scope.UNIT) {
        Object unit = unitOf(model, entity, record);
        Set<String> members =
            unit == null
                ? Set.of()
                : keycloak.enabledGroupMembers(unit.toString()).stream()
                    .map(Person::id)
                    .collect(Collectors.toSet());
        holders = holders.stream().filter(person -> members.contains(person.id())).toList();
      }
      holders.forEach(person -> people.putIfAbsent(person.id(), person));
    }
    return people.values().stream()
        .filter(
            person ->
                definition.allowSelfDecision() || !person.id().equals(record.get("created_by")))
        .toList();
  }

  // A party of an action that needs several parties: who it is, whether it has agreed and, for a
  // user field, who is expected.
  public record Party(
      String party,
      String label,
      boolean done,
      String by,
      String name,
      Instant at,
      String expected) {}

  // An action the record waits on from several parties in its state, with who has agreed and
  // whether an agreement of the caller would still count.
  public record AwaitedAction(
      String action, String label, boolean awaitsCaller, List<Party> parties) {}

  @Transactional(readOnly = true)
  public List<AwaitedAction> waiting(Model model, Entity base, long id) {
    Map<String, Object> record = get(model, base, id);
    if (base.process() == null) {
      return List.of();
    }
    Entity entity = ruledOf(model, base, id);
    String status = (String) record.get("status");
    String me = user.currentUserId();
    Set<String> roles = user.clientRoles(ModelClient.of(model.name()));
    boolean mayHandle =
        entity.process().allowSelfDecision() || !me.equals(record.get("created_by"));
    List<Approvals.Given> all = approvals.of(model.name(), entity.name(), id);
    List<AwaitedAction> waiting = new ArrayList<>();
    for (Action action : entity.process().definition().actions()) {
      if (action.approvals().isEmpty() || !action.allowedIn(status)) {
        continue;
      }
      // An agreement for a party the action no longer has counts for nobody.
      List<Approvals.Given> given =
          all.stream()
              .filter(item -> item.action().equals(action.name()))
              .filter(item -> action.approvals().contains(item.party()))
              .toList();
      boolean awaitsCaller =
          mayHandle
              && !Collections.disjoint(roles, entity.process().rolesFor(action))
              && !hasAgreed(given, me)
              && awaits(model, entity, action, record, me, roles, given);
      List<Party> parties = new ArrayList<>();
      for (String party : action.approvals()) {
        Approvals.Given found =
            given.stream().filter(item -> item.party().equals(party)).findFirst().orElse(null);
        boolean field = Action.isFieldParty(party);
        Object named = field ? record.get(Action.fieldOf(party)) : null;
        String label =
            field ? entity.fields().get(Action.fieldOf(party)).label() : model.roleLabel(party);
        parties.add(
            new Party(
                party,
                label,
                found != null,
                found == null ? null : found.by(),
                found == null ? null : found.name(),
                found == null ? null : found.at(),
                named == null ? null : named.toString()));
      }
      waiting.add(new AwaitedAction(action.name(), action.label(), awaitsCaller, parties));
    }
    return waiting;
  }

  // Whether what the caller submits would store something else than what was proposed for the
  // record, or for a new one when id is null. A field left out counts as what the record holds, or
  // as its default.
  @Transactional(readOnly = true)
  public boolean differs(
      Model model,
      Entity entity,
      Long id,
      Map<String, Object> submitted,
      Map<String, Object> proposed) {
    Map<String, Object> sent = id == null ? withMyUnit(entity, submitted) : submitted;
    Map<String, Object> offered = id == null ? withMyUnit(entity, proposed) : proposed;
    Map<String, Object> held = id == null ? null : get(model, entity, id);
    return entity.fields().values().stream()
        .filter(field -> sent.containsKey(field.name()) || offered.containsKey(field.name()))
        // The moment a form was opened is no edit of the moment the system would have filled in.
        .filter(
            field ->
                offered.containsKey(field.name())
                    || held != null
                    || field.type() != FieldType.DATETIME
                    || !field.dynamicDefault())
        .anyMatch(
            field ->
                !Objects.equals(comparable(field, sent, held), comparable(field, offered, held)));
  }

  private Object comparable(Field field, Map<String, Object> given, Map<String, Object> held) {
    Object value;
    if (given.containsKey(field.name())) {
      value = given.get(field.name());
    } else if (held != null) {
      value = held.get(field.name());
    } else {
      value = field.dynamicDefault() ? dynamicDefault(field) : field.defaultValue();
    }
    if (value == null || isEmpty(field, value)) {
      return null;
    }
    try {
      value = convertType(field, value);
    } catch (IllegalArgumentException e) {
      return String.valueOf(value);
    }
    return value instanceof BigDecimal number
        ? number.stripTrailingZeros()
        : value instanceof OffsetDateTime time ? time.toInstant() : value;
  }

  // The history of a record the caller can read.
  @Transactional(readOnly = true)
  public List<Map<String, Object>> events(Model model, Entity entity, long id) {
    get(model, entity, id);
    return events.of(model, entity, id).stream()
        .map(DataService::present)
        .map(event -> readableLines(model, event))
        .toList();
  }

  // The lines of an entity the caller does not read stay out of the history of the record above.
  private Map<String, Object> readableLines(Model model, Map<String, Object> event) {
    if (EventLog.LINES_CHANGED.equals(event.get("action")) && event.get("detail") != null) {
      event.put(
          "detail",
          events.linesOf(
              (String) event.get("detail"),
              name -> model.entity(name).map(line -> access(model, line).read()).orElse(false)));
    }
    return event;
  }

  // The lines written by the work make one history entry on the record above them.
  public <T> T oneEntry(Supplier<T> work) {
    return events.together(work, null, null);
  }

  // The same for work that creates a record: its creation already covers its lines.
  public Map<String, Object> oneEntryForNew(Entity entity, Supplier<Map<String, Object>> work) {
    return events.together(work, made -> ((Number) made.get("id")).longValue(), entity);
  }

  private static boolean isLine(Entity entity) {
    return entity.process() == null && entity.ownerVia() != null;
  }

  private Map<String, Object> row(Model model, Entity entity, long id) {
    return jdbc.queryForMap(
        "SELECT " + columns(entity) + " FROM " + table(model, entity) + " WHERE id = :id",
        new MapSqlParameterSource("id", id));
  }

  // What happened to a line goes to the history of the record it belongs to, and raises the version
  // of the records above it.
  private void lineChanged(
      Model model,
      Entity entity,
      String kind,
      Map<String, Object> line,
      Map<String, List<String>> changes) {
    if (!isLine(entity) || !(line.get(entity.ownerVia()) instanceof Number above)) {
      return;
    }
    raiseAbove(model, entity, line);
    Entity parent = ownerOf(model, entity);
    String status =
        parent.process() == null
            ? null
            : (String) row(model, parent, above.longValue()).get("status");
    Map<String, Object> shown = new LinkedHashMap<>();
    shown.put("id", line.get("id"));
    nameOfLine(model, entity, line).ifPresent(name -> shown.put("name", name));
    if (changes != null) {
      shown.put("changes", changes);
    }
    events.line(model, parent, above.longValue(), status, entity.name(), kind, shown);
  }

  // A record is decided on together with its lines, so a line that changes raises the version of
  // every record above it, up to the one with a process, unless that one is closed.
  private void raiseAbove(Model model, Entity entity, Map<String, Object> line) {
    Map<Entity, Long> above = new LinkedHashMap<>();
    Entity at = entity;
    Map<String, Object> held = line;
    while (isLine(at) && held.get(at.ownerVia()) instanceof Number id) {
      at = ownerOf(model, at);
      held = row(model, at, id.longValue());
      above.put(at, id.longValue());
    }
    if (!closed(model, at, held)) {
      above.forEach((owner, id) -> raise(model, owner, id));
    }
  }

  // Raises the version once in a transaction. A row this transaction created or already changed is
  // at its new version: xmin is the transaction that wrote it.
  private void raise(Model model, Entity entity, long id) {
    jdbc.update(
        "UPDATE "
            + table(model, entity)
            + " SET updated_at = now(), version = version + 1 WHERE id = :id"
            + " AND xmin <> CAST(pg_current_xact_id() AS xid)",
        new MapSqlParameterSource("id", id));
    contentChanged(model, entity, id);
  }

  // An agreement counts for what its person saw, so a change of the record takes away those of
  // everyone but the person who makes it.
  private void contentChanged(Model model, Entity entity, long id) {
    if (entity.process() != null) {
      approvals.clearOthers(model.name(), entity.name(), id, user.currentUserId());
    }
  }

  // Its own text, or without one the record it refers to, such as the item of an order line.
  private Optional<String> nameOfLine(Model model, Entity entity, Map<String, Object> line) {
    String title = displayField(entity);
    if (title != null) {
      return Optional.ofNullable(line.get(title)).map(String::valueOf);
    }
    return entity.fields().values().stream()
        .filter(field -> field.type() == FieldType.REFERENCE && !field.multiple())
        .filter(field -> !field.name().equals(entity.ownerVia()) && line.get(field.name()) != null)
        .findFirst()
        .flatMap(field -> shownName(model, field, line.get(field.name())));
  }

  // A line moved to another record is removed from one and added to the other.
  private void updatedLine(
      Model model,
      Entity entity,
      Map<String, Object> row,
      Map<String, Object> changes,
      Map<String, Object> before) {
    if (!isLine(entity)) {
      return;
    }
    if (changes.containsKey(entity.ownerVia())) {
      Map<String, Object> left = new LinkedHashMap<>(row);
      left.put(entity.ownerVia(), before.get(entity.ownerVia()));
      lineChanged(model, entity, "removed", left, null);
      lineChanged(model, entity, "added", row, null);
    } else {
      lineChanged(model, entity, "changed", row, EventLog.changedValues(changes, before));
    }
  }

  // A file added or removed changes its record, and the records above when it is a line.
  @Transactional
  public void fileChanged(
      Model model, Entity entity, long id, String field, String before, String after) {
    contentChanged(model, entity, id);
    if (isLine(entity)) {
      lineChanged(
          model,
          entity,
          "changed",
          row(model, entity, id),
          Map.of(field, Arrays.asList(before, after)));
    }
  }

  // The field that names a record to a person, as the screens pick it; null when it has no text.
  private static String displayField(Entity entity) {
    List<String> texts =
        entity.fields().values().stream()
            .filter(field -> field.type() == FieldType.TEXT)
            .map(Field::name)
            .toList();
    return Stream.of("name", "title", "code")
        .filter(texts::contains)
        .findFirst()
        .orElse(texts.isEmpty() ? null : texts.get(0));
  }

  // The display name of an account; empty when nobody holds the id.
  public Optional<String> accountName(String id) {
    return keycloak.findAccount(id).map(Account::name);
  }

  // The name a person reads for a unit, a referenced record or an account; empty when there is none
  // the caller may see.
  public Optional<String> shownName(Model model, Field field, Object value) {
    if (field.type() == FieldType.UNIT) {
      return Optional.of(registry.unitLabel(model, String.valueOf(value)));
    }
    if (field.type() == FieldType.USER) {
      return accountName(String.valueOf(value));
    }
    return shownNames(model, model.entities().get(field.to()), List.of(value)).values().stream()
        .findFirst();
  }

  // The names of the records with these ids; one the caller may not see, or with no name, is left
  // out.
  Map<Object, String> shownNames(Model model, Entity target, List<?> ids) {
    String title = displayField(target);
    Access access = access(model, target);
    Map<Object, String> names = new HashMap<>();
    if (title == null || !access.read() || ids.isEmpty()) {
      return names;
    }
    MapSqlParameterSource params = new MapSqlParameterSource("ids", ids);
    String scope = scope(model, target, access.reads(), params);
    jdbc.query(
        "SELECT id, "
            + ident(title)
            + " AS name FROM "
            + table(model, target)
            + " WHERE id IN (:ids) AND "
            + scope,
        params,
        row -> {
          if (row.getString("name") != null) {
            names.put(row.getLong("id"), row.getString("name"));
          }
        });
    return names;
  }

  // The records of an entity waiting for the caller: those its handler role can act on, the
  // condition of the action met or theirs to meet, and nobody else holds, and the caller's own
  // records waiting for them. Overdue first, then the most recently changed.
  @Transactional(readOnly = true)
  public List<Map<String, Object>> waiting(Model model, Entity entity, int limit) {
    MapSqlParameterSource values = new MapSqlParameterSource("limit", limit);
    String where = waitingCondition(model, entity, values);
    if (where == null) {
      return List.of();
    }
    return jdbc
        .queryForList(
            "SELECT "
                + columns(entity)
                + " FROM "
                + table(model, entity)
                + " WHERE "
                + where
                + " ORDER BY (handle_by IS NOT NULL AND handle_by < now()) DESC, updated_at DESC, id DESC"
                + " LIMIT :limit",
            values)
        .stream()
        .map(DataService::present)
        .toList();
  }

  // How many records of an entity wait for the caller.
  @Transactional(readOnly = true)
  public long countWaiting(Model model, Entity entity) {
    MapSqlParameterSource values = new MapSqlParameterSource();
    String where = waitingCondition(model, entity, values);
    return where == null ? 0 : count(model, entity, where, values);
  }

  // How many of the records waiting for the caller are past their deadline.
  @Transactional(readOnly = true)
  public long countWaitingOverdue(Model model, Entity entity) {
    MapSqlParameterSource values = new MapSqlParameterSource();
    String where = waitingCondition(model, entity, values);
    return where == null ? 0 : count(model, entity, where + " AND handle_by < now()", values);
  }

  // The records the caller created, of an entity with a process, the most recently changed first.
  @Transactional(readOnly = true)
  public List<Map<String, Object>> created(Model model, Entity entity, int limit) {
    MapSqlParameterSource values = new MapSqlParameterSource("limit", limit);
    String where = createdCondition(model, entity, values);
    if (where == null) {
      return List.of();
    }
    return jdbc
        .queryForList(
            "SELECT "
                + columns(entity)
                + " FROM "
                + table(model, entity)
                + " WHERE "
                + where
                + " ORDER BY updated_at DESC, id DESC LIMIT :limit",
            values)
        .stream()
        .map(DataService::present)
        .toList();
  }

  @Transactional(readOnly = true)
  public long countCreated(Model model, Entity entity) {
    MapSqlParameterSource values = new MapSqlParameterSource();
    String where = createdCondition(model, entity, values);
    return where == null ? 0 : count(model, entity, where, values);
  }

  private String createdCondition(Model model, Entity entity, MapSqlParameterSource values) {
    Access access = access(model, entity);
    if (entity.process() == null || !access.read()) {
      return null;
    }
    values.addValue("me", user.currentUserId());
    return "created_by = :me AND " + scope(model, entity, access.reads(), values);
  }

  private long count(Model model, Entity entity, String where, MapSqlParameterSource values) {
    Long count =
        jdbc.queryForObject(
            "SELECT count(*) FROM " + table(model, entity) + " WHERE " + where, values, Long.class);
    return count == null ? 0 : count;
  }

  // The condition of the records waiting for the caller; null when nothing can wait. Each version
  // of the rules that open records run says in which states its records wait.
  private String waitingCondition(Model model, Entity entity, MapSqlParameterSource values) {
    Access access = access(model, entity);
    if (entity.process() == null || !access.read()) {
      return null;
    }
    values.addValue("me", user.currentUserId());
    String reach = scope(model, entity, access.reads(), values);
    List<String> versions = new ArrayList<>();
    for (int version : registry.openVersionsOf(model, entity)) {
      String waiting = waitingUnder(model, ruled(model, entity, version), reach, values, version);
      if (waiting != null) {
        versions.add("(process_version = " + version + " AND " + waiting + ")");
      }
    }
    return versions.isEmpty() ? null : "(" + String.join(" OR ", versions) + ")";
  }

  private String waitingUnder(
      Model model, Entity entity, String reach, MapSqlParameterSource values, int version) {
    List<String> any = new ArrayList<>();
    Set<String> owner = fromStates(entity, Actor.OWNER);
    if (!owner.isEmpty()) {
      values.addValue("ownerStates" + version, owner);
      any.add("(status IN (:ownerStates" + version + ") AND created_by = :me AND " + reach + ")");
    }
    Set<String> mine = user.clientRoles(ModelClient.of(model.name()));
    Set<String> kept = keptFields(model, entity, version);
    Booking booking = model.entities().get(entity.name()).process().booking();
    Function<Action, String> when =
        action -> whenMet(entity, action, mine, kept) + started(entity, action, booking);
    Map<String, Set<String>> handler = handlerStates(model, entity, when);
    if (!handler.isEmpty()) {
      List<String> met = new ArrayList<>();
      for (Map.Entry<String, Set<String>> states : handler.entrySet()) {
        String key = "handlerStates" + version + "_" + met.size();
        values.addValue(key, states.getValue());
        met.add("status IN (:" + key + ")" + states.getKey());
      }
      String notMine = entity.process().allowSelfDecision() ? "" : " AND created_by <> :me";
      any.add(
          "(("
              + String.join(" OR ", met)
              + ") AND (assignee IS NULL OR assignee = :me)"
              + notMine
              + " AND "
              + reach
              + ")");
    }
    // An action for a person named in the record waits for that person (or anyone while it is
    // empty), and an action of several parties waits for each person who has not agreed yet.
    int named = 0;
    for (Action action : entity.process().definition().actions()) {
      String who = waitingFor(model, entity, action, values);
      if (who == null) {
        continue;
      }
      String key = "namedStates" + version + "_" + named++;
      values.addValue(key, action.from());
      String notMine = entity.process().allowSelfDecision() ? "" : " AND created_by <> :me";
      String assigned =
          action.approvals().isEmpty() ? " AND (assignee IS NULL OR assignee = :me)" : "";
      any.add(
          "(status IN (:"
              + key
              + ")"
              + assigned
              + notMine
              + " AND "
              + who
              + " AND "
              + reach
              + when.apply(action)
              + ")");
    }
    // A record escalated to a role the caller holds waits for the caller too, whoever else may act
    // on it, until its deadline is renewed or it is decided.
    List<Escalation> levels = entity.process().escalations();
    for (int level = 1; level <= levels.size(); level++) {
      if (!Collections.disjoint(mine, levels.get(level - 1).to())) {
        String table = Sql.table(model, entity);
        any.add(
            "("
                + table
                + ".handle_by IS NOT NULL AND EXISTS (SELECT 1 FROM engine.record_event e WHERE e.model = "
                + Sql.literal(model.name())
                + " AND e.entity = "
                + Sql.literal(entity.name())
                + " AND e.record_id = "
                + table
                + ".id AND e.action = 'escalated' AND e.at >= "
                + table
                + ".handle_by AND e.detail LIKE '"
                + level
                + ":%') AND "
                + reach
                + ")");
      }
    }
    return any.isEmpty() ? null : "(" + String.join(" OR ", any) + ")";
  }

  // The states in which a record waits for one of the roles the caller holds, by what the
  // condition of the action adds to the SQL.
  private Map<String, Set<String>> handlerStates(
      Model model, Entity entity, Function<Action, String> when) {
    Set<String> mine = user.clientRoles(ModelClient.of(model.name()));
    Map<String, Set<String>> states = new LinkedHashMap<>();
    entity.process().definition().actions().stream()
        .filter(
            action ->
                action.by() == Actor.HANDLER
                    && action.byField() == null
                    && action.approvals().isEmpty()
                    && !Collections.disjoint(mine, entity.process().rolesFor(action)))
        .forEach(
            action ->
                states
                    .computeIfAbsent(when.apply(action), key -> new LinkedHashSet<>())
                    .addAll(action.from()));
    return states;
  }

  // What the wait for the start of a booking adds to the SQL, over the fields the entity books with
  // now; nothing for an action that does not wait.
  private static String started(Entity entity, Action action, Booking booking) {
    if (booking == null || !entity.process().definition().waitsForStart(action)) {
      return "";
    }
    String starts = ident(booking.starts());
    return " AND (" + starts + " IS NULL OR " + starts + " <= now())";
  }

  // What the condition of an action adds to the SQL: nothing without one, when it reads a field a
  // role of the caller fills, as they can then meet it, or when the database cannot compare with a
  // constant of it, which the action itself still judges.
  private static String whenMet(Entity entity, Action action, Set<String> mine, Set<String> kept) {
    if (action.when() == null
        || action.when().fields().stream()
            .map(entity.fields()::get)
            .anyMatch(field -> field != null && !Collections.disjoint(mine, field.filledBy()))
        || !Sql.holds(action.when(), entity.fields())) {
      return "";
    }
    return " AND " + Sql.condition(action.when(), Map.of(), kept);
  }

  // The fields the rules of a version can compare: those the entity still holds with the type they
  // had then. A comparison of any other field meets nothing.
  private Set<String> keptFields(Model model, Entity entity, int version) {
    Entity then = registry.rulesOf(model, entity, version).model().entities().get(entity.name());
    return entity.fields().values().stream()
        .filter(
            field -> {
              Field was = then.fields().get(field.name());
              return was != null
                  && was.type() == field.type()
                  && was.multiple() == field.multiple();
            })
        .map(Field::name)
        .collect(Collectors.toSet());
  }

  // The SQL that says the caller is among those an action waits for, or null when the action is not
  // for a named person or several parties, or the caller has none of its roles.
  private String waitingFor(
      Model model, Entity entity, Action action, MapSqlParameterSource values) {
    if (action.by() != Actor.HANDLER
        || (action.byField() == null && action.approvals().isEmpty())) {
      return null;
    }
    Set<String> mine = user.clientRoles(ModelClient.of(model.name()));
    if (Collections.disjoint(mine, entity.process().rolesFor(action))) {
      return null;
    }
    if (action.byField() != null) {
      return open(model, action.byField(), entity.process().rolesFor(action), values);
    }
    // The caller counts for a party that has not agreed yet: a role they hold, or the person a
    // field names with the stand-in rule of the action, which uses its own roles and not those of
    // the parties.
    List<String> base = action.roles().isEmpty() ? entity.process().handlers() : action.roles();
    List<String> options = new ArrayList<>();
    for (String party : action.approvals()) {
      String notYet =
          "NOT EXISTS (SELECT 1 FROM engine.record_approval a WHERE a.model = "
              + Sql.literal(model.name())
              + " AND a.entity = "
              + Sql.literal(entity.name())
              + " AND a.record_id = id AND a.action = "
              + Sql.literal(action.name())
              + " AND a.party = "
              + Sql.literal(party)
              + ")";
      if (!Action.isFieldParty(party)) {
        if (mine.contains(party)) {
          options.add(notYet);
        }
      } else {
        String who =
            Collections.disjoint(mine, base)
                ? ident(Action.fieldOf(party)) + " = :me"
                : open(model, Action.fieldOf(party), base, values);
        options.add("(" + who + " AND " + notYet + ")");
      }
    }
    if (options.isEmpty()) {
      return null;
    }
    return "(("
        + String.join(" OR ", options)
        + ") AND NOT EXISTS (SELECT 1 FROM engine.record_approval a WHERE a.model = "
        + Sql.literal(model.name())
        + " AND a.entity = "
        + Sql.literal(entity.name())
        + " AND a.record_id = id AND a.action = "
        + Sql.literal(action.name())
        + " AND a.party IN ("
        + action.approvals().stream().map(Sql::literal).collect(Collectors.joining(", "))
        + ") AND a.approved_by = :me))";
  }

  // The SQL that says the caller may take the action by the user field: the field is empty or names
  // the caller, or names someone who is disabled or no longer holds a role of the action, as in
  // requireDesignated.
  private String open(Model model, String field, List<String> roles, MapSqlParameterSource values) {
    String column = ident(field);
    String own = column + " IS NULL OR " + column + " = '' OR " + column + " = :me";
    if (model.isTrial()) {
      return "(" + own + ")";
    }
    // The holders of one list of roles are asked for once per query, whatever the actions.
    String key = String.join(",", roles);
    int number = 0;
    while (values.hasValue("holders" + number)
        && !key.equals(values.getValue("holders" + number + "Roles"))) {
      number++;
    }
    String name = "holders" + number;
    if (!values.hasValue(name)) {
      Set<String> holders = new HashSet<>();
      for (String role : roles) {
        keycloak
            .enabledUsersWithClientRole(ModelClient.of(model.name()), role)
            .forEach(person -> holders.add(person.id()));
      }
      values.addValue(name, holders.isEmpty() ? List.of("") : holders);
      values.addValue(name + "Roles", key);
    }
    return "(" + own + " OR " + column + " NOT IN (:" + name + "))";
  }

  private static Set<String> fromStates(Entity entity, Actor by) {
    // Withdrawing is always open to the owner; it is not work waiting for them.
    return entity.process().definition().actions().stream()
        .filter(action -> action.by() == by)
        .filter(action -> !ProcessFamily.WITHDRAW.equals(action.name()))
        .flatMap(action -> action.from().stream())
        .collect(Collectors.toSet());
  }

  private static Model.Process processOf(Entity entity) {
    if (entity.process() == null) {
      throw new ResourceNotFoundException(entity.name() + " has no process");
    }
    return entity.process();
  }

  // Whoever writes to all rows or to those of its units may assign, and so may a role that handles
  // the record in its current state.
  private void requireAssigner(Model model, Entity entity, String status) {
    Set<Scope> writes = access(model, entity).writes();
    boolean coordinator = writes.contains(Scope.ALL) || writes.contains(Scope.UNIT);
    boolean handler =
        !Collections.disjoint(
            user.clientRoles(ModelClient.of(model.name())), rolesHandling(entity, status));
    if (!coordinator && !handler) {
      throw new ActionNotAllowedException("Your roles cannot assign this record", "NOT_ASSIGNER");
    }
  }

  // What is prepared for a person: the fields it still needs and the version of the record it was
  // judged on, null for a new one.
  public record Judged(List<MissingField> missing, Long version) {}

  // What the person may do on an entity open to preparing, when their roles reach it.
  private Access accessToPrepare(Model model, Entity entity) {
    requireRead(access(model, entity));
    if (!agents.prepares(model, entity)) {
      throw new ActionNotAllowedException(
          "The model does not let agents prepare " + entity.name(), "NOT_PREPARED_BY_AGENTS");
    }
    return ownAccess(model, entity);
  }

  // Judges a new record, or a line of one, as create does, without writing it. A total of its lines
  // and what reads it are judged when the record is written.
  @Transactional
  public Judged judgeNew(Model model, Entity entity, Map<String, Object> body, boolean line) {
    Set<String> missing = new LinkedHashSet<>();
    judgedNew(model, entity, accessToPrepare(model, entity), body, Map.of(), missing);
    if (line) {
      missing.remove(entity.ownerVia());
    }
    return new Judged(named(entity, missing), null);
  }

  // Judges a change of a record as update does, without writing it.
  @Transactional
  public Judged judgeChange(
      Model model, Entity entity, long id, Map<String, Object> body, Long version) {
    Access access = accessToPrepare(model, entity);
    requireWrite(access);
    Set<String> missing = new LinkedHashSet<>();
    if (judgedChange(model, entity, access, id, body, version, Map.of(), missing)
        .values()
        .isEmpty()) {
      throw new ModelValidationException("fields", "change nothing in the record");
    }
    return new Judged(named(entity, missing), versionOf(row(model, entity, id)));
  }

  // Judges an action on a record as act does, without taking it or asking the service it names.
  @Transactional(readOnly = true)
  public Judged judgeAction(
      Model model, Entity base, long id, String actionName, String note, Long version) {
    accessToPrepare(model, base);
    get(model, base, id);
    Entity entity = ruledOf(model, base, id);
    Action action =
        processOf(entity)
            .definition()
            .action(actionName)
            .orElseThrow(
                () -> new ResourceNotFoundException("Action " + actionName + " not found"));
    Map<String, Object> record = row(model, entity, id);
    RecordPreconditions.check(entity.name(), version, record);
    requireTaker(model, base, entity, id, action, record);
    if (action.needsNote() && (note == null || note.isBlank())) {
      throw new ModelValidationException("note", "is required");
    }
    return new Judged(named(entity, rules.missing(action, record)), versionOf(record));
  }

  private static Long versionOf(Map<String, Object> record) {
    return ((Number) record.get("version")).longValue();
  }

  // The version of a record something was prepared for; empty when agents no longer prepare it or
  // the person no longer reaches it, for a change as one who writes it.
  @Transactional(readOnly = true)
  public Optional<Long> versionPrepared(Model model, Entity entity, long id, boolean change) {
    if (!agents.prepares(model, entity)) {
      return Optional.empty();
    }
    Access access = ownAccess(model, entity);
    Set<Scope> scopes = change ? access.writes() : access.reads();
    MapSqlParameterSource values = new MapSqlParameterSource("id", id);
    if (scopes.isEmpty()) {
      return Optional.empty();
    }
    return jdbc
        .queryForList(
            "SELECT version FROM "
                + table(model, entity)
                + " WHERE id = :id AND "
                + scope(model, entity, scopes, values),
            values,
            Long.class)
        .stream()
        .findFirst();
  }

  // Whether the person could still create the record prepared for them, in the unit and under the
  // record it names.
  @Transactional(readOnly = true)
  public boolean mayCreatePrepared(Model model, Entity entity, Map<String, Object> body) {
    Access access = ownAccess(model, entity);
    if (!agents.prepares(model, entity) || !access.read() || !access.write()) {
      return false;
    }
    Map<String, Object> values = new LinkedHashMap<>(withMyUnit(entity, body));
    if (values.get(entity.ownerVia()) != null) {
      values.computeIfPresent(entity.ownerVia(), (name, id) -> Long.valueOf(id.toString()));
    }
    try {
      requireMyUnits(entity, access, values);
      requireReachableParent(model, entity, access, values);
      requireCreatableUnit(entity, access, values);
      return true;
    } catch (ActionNotAllowedException e) {
      return false;
    }
  }

  // Locks a row the caller can read until the transaction ends.
  private Map<String, Object> lock(Model model, Entity entity, Access access, long id) {
    return lock(model, entity, access, id, List.of());
  }

  // Locks the row and reads what the rules judge from, with the fields an action requires.
  private Map<String, Object> lock(
      Model model, Entity entity, Access access, long id, List<String> required) {
    requireRead(access);
    MapSqlParameterSource values = new MapSqlParameterSource("id", id);
    String scope = scope(model, entity, access.reads(), values);
    String extra = required.stream().map(name -> ", " + ident(name)).collect(Collectors.joining());
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT status, created_by, assignee, version"
                + extra
                + " FROM "
                + table(model, entity)
                + " WHERE id = :id AND "
                + scope
                + " FOR UPDATE",
            values);
    if (rows.isEmpty()) {
      throw notFound(entity, id);
    }
    return rows.get(0);
  }

  // A user who reaches records through a parent record cannot attach one to a parent out of reach.
  private void requireReachableParent(
      Model model, Entity entity, Access access, Map<String, Object> values) {
    String via = entity.ownerVia();
    if (via == null || values.get(via) == null || reachesAll(access.writes())) {
      return;
    }
    Entity parent = model.entities().get(entity.fields().get(via).to());
    MapSqlParameterSource params = new MapSqlParameterSource("id", values.get(via));
    String condition = reach(model, parent, access.writes(), params);
    Integer found =
        jdbc.queryForObject(
            "SELECT count(*) FROM " + table(model, parent) + " WHERE id = :id AND " + condition,
            params,
            Integer.class);
    if (found == null || found == 0) {
      throw new ActionNotAllowedException(
          "The " + via + " is out of your reach", "PARENT_OUT_OF_REACH");
    }
  }

  // A role that only reaches its units creates records in those units; one that reaches records
  // by assignment creates none.
  private void requireCreatableUnit(Entity entity, Access access, Map<String, Object> values) {
    Set<Scope> writes = access.writes();
    if (reachesAll(writes) || writes.contains(Scope.OWN) || entity.ownerVia() != null) {
      return;
    }
    if (!writes.contains(Scope.UNIT)) {
      throw new ActionNotAllowedException("Your roles cannot create this record", "CANNOT_CREATE");
    }
    requireOwnUnit(entity, values);
  }

  // Moving a record to another unit needs a role reaching all rows or being its creator.
  private void requireMovableUnit(
      Model model, Entity entity, Access access, long id, Map<String, Object> values) {
    if (entity.unitField().isEmpty()
        || !values.containsKey(entity.unitField().get().name())
        || reachesAll(access.writes())) {
      return;
    }
    List<String> creators =
        jdbc.queryForList(
            "SELECT created_by FROM " + table(model, entity) + " WHERE id = :id",
            new MapSqlParameterSource("id", id),
            String.class);
    if (creators.isEmpty() || !user.currentUserId().equals(creators.get(0))) {
      requireOwnUnit(entity, values);
    }
  }

  // Whether the caller may only give the units they belong to for the field.
  private static boolean limitsUnits(Field field, Access access) {
    return field.fromMyUnits() && !reachesAll(access.writes());
  }

  // The units a caller may give for a limited unit field, or null when any unit may be given.
  public List<String> writableUnits(Model model, Entity entity, Field field) {
    return limitsUnits(field, access(model, entity))
        ? field.options().stream().filter(user.groups()::contains).toList()
        : null;
  }

  // The options the model no longer offers that the closed records the caller reads still hold.
  public List<Model.Unit> formerOptions(Model model, Entity entity, Field field) {
    List<Model.Unit> former = registry.formerOptions(model, entity, field);
    Access access = access(model, entity);
    if (former.isEmpty() || !access.read()) {
      return List.of();
    }
    if (reachesAll(access.reads())) {
      return former;
    }
    MapSqlParameterSource values = new MapSqlParameterSource();
    String column = ident(field.name());
    Set<String> held =
        new HashSet<>(
            jdbc.queryForList(
                "SELECT DISTINCT "
                    + (field.multiple() ? "unnest(" + column + ")" : column)
                    + " FROM "
                    + table(model, entity)
                    + " WHERE "
                    + scope(model, entity, access.reads(), values),
                values,
                String.class));
    return former.stream().filter(option -> held.contains(option.name())).toList();
  }

  // A caller who belongs to one unit of the field and leaves it out is put in that unit.
  private Map<String, Object> withMyUnit(Entity entity, Map<String, Object> body) {
    Map<String, Object> given = body;
    for (Field field : entity.fields().values()) {
      if (field.fromMyUnits() && !body.containsKey(field.name())) {
        List<String> mine = field.options().stream().filter(user.groups()::contains).toList();
        if (mine.size() == 1) {
          given = given == body ? new LinkedHashMap<>(body) : given;
          given.put(field.name(), mine.get(0));
        }
      }
    }
    return given;
  }

  // The values the caller gives for a limited unit field must be units the caller belongs to.
  private void requireMyUnits(Entity entity, Access access, Map<String, Object> given) {
    for (Field field : entity.fields().values()) {
      Object unit = given.get(field.name());
      if (limitsUnits(field, access) && unit != null && !user.groups().contains(unit)) {
        throw new ActionNotAllowedException("The unit is out of your reach", "UNIT_OUT_OF_REACH");
      }
    }
  }

  private void requireOwnUnit(Entity entity, Map<String, Object> values) {
    Object unit = entity.unitField().map(field -> values.get(field.name())).orElse(null);
    if (unit == null || !user.groups().contains(unit)) {
      throw new ActionNotAllowedException("The unit is out of your reach", "UNIT_OUT_OF_REACH");
    }
  }

  // The values that changed and what the row held for them.
  private record Changed(Map<String, Object> values, Map<String, Object> before) {}

  // The given values that differ from what the row holds, compared by the database, with the
  // values the row held. The row stays locked until the transaction ends, so what is read here is
  // what the update replaces.
  private Changed changes(
      Model model,
      Entity entity,
      Access access,
      long id,
      Map<String, Object> values,
      Long expectedVersion) {
    MapSqlParameterSource params = new MapSqlParameterSource("id", id);
    List<String> columns = new ArrayList<>();
    columns.add("version");
    List<String> names = new ArrayList<>(values.keySet());
    for (int i = 0; i < names.size(); i++) {
      String name = names.get(i);
      params.addValue(name, values.get(name));
      columns.add(
          ident(name)
              + " IS DISTINCT FROM CAST(:"
              + name
              + " AS "
              + sqlType(entity.fields().get(name))
              + ") AS d"
              + i);
      columns.add(ident(name) + " AS o" + i);
    }
    String scope = scope(model, entity, access.writes(), params);
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT "
                + String.join(", ", columns)
                + " FROM "
                + table(model, entity)
                + " WHERE id = :id AND "
                + scope
                + " FOR NO KEY UPDATE",
            params);
    if (rows.isEmpty()) {
      throw notFound(entity, id);
    }
    RecordPreconditions.check(entity.name(), expectedVersion, rows.get(0));
    Map<String, Object> changed = new LinkedHashMap<>();
    Map<String, Object> before = new LinkedHashMap<>();
    for (int i = 0; i < names.size(); i++) {
      if (Boolean.TRUE.equals(rows.get(0).get("d" + i))) {
        changed.put(names.get(i), values.get(names.get(i)));
        before.put(names.get(i), rows.get(0).get("o" + i));
      }
    }
    return new Changed(changed, before);
  }

  // A line is frozen with the first record above it that has a process. values holds the parent it
  // is put in. Every record on the way is locked for writing, as its version is raised next.
  private void requireOpenParent(
      Model model, Entity entity, Access access, Map<String, Object> values, boolean afterClose) {
    Entity child = entity;
    Object parentId = child.ownerVia() == null ? null : values.get(child.ownerVia());
    while (child.process() == null && parentId != null) {
      Entity parent = ownerOf(model, child);
      List<Map<String, Object>> rows =
          jdbc.queryForList(
              "SELECT "
                  + ownColumns(parent)
                  + " FROM "
                  + table(model, parent)
                  + " WHERE id = :id FOR NO KEY UPDATE",
              new MapSqlParameterSource("id", parentId));
      if (rows.isEmpty()) {
        return;
      }
      if (parent.process() != null) {
        requireNotTerminal(model, parent, parentId, rows.get(0), access, afterClose);
        return;
      }
      parentId = parent.ownerVia() == null ? null : rows.get(0).get(parent.ownerVia());
      child = parent;
    }
  }

  // What tells whether a record is closed: its own status, or the record it belongs to.
  private static String ownColumns(Entity entity) {
    if (entity.process() != null) {
      return "status, process_version, created_by";
    }
    return entity.ownerVia() == null ? "NULL" : ident(entity.ownerVia());
  }

  private void requireNotTerminal(
      Model model,
      Entity entity,
      Object id,
      Map<String, Object> row,
      Access access,
      boolean afterClose) {
    String status = (String) row.get("status");
    Process process = ruled(model, entity, row).process();
    if (process.definition().isTerminal(status)) {
      if (afterClose) {
        return;
      }
      throw new InvalidStateException("The record is closed", "RECORD_CLOSED");
    }
    // The lines created together with a record are part of its creation, not an edit of it.
    if ((entity.name() + "#" + id).equals(creating.get())) {
      return;
    }
    // A person who writes only their own records, and whoever created the record while the process
    // does not let them decide it, change the record and its lines in the states its process lists;
    // anyone else who reaches the rows is not held to the list.
    boolean submitter =
        !process.allowSelfDecision() && user.currentUserId().equals(row.get("created_by"));
    if (!process.editableIn().isEmpty()
        && !process.editableIn().contains(status)
        && (submitter || access.writes().stream().allMatch(scope -> scope == Scope.OWN))) {
      throw new InvalidStateException("The record can no longer be edited", "RECORD_LOCKED");
    }
  }

  // A record in a terminal state is frozen, and so is one that belongs to it. The rows stay locked
  // so no action slips in before the write; only a delete keeps out the records that refer to it.
  private String requireOpen(Model model, Entity entity, Access access, long id, boolean deleting) {
    MapSqlParameterSource values = new MapSqlParameterSource("id", id);
    String scope = scope(model, entity, access.writes(), values);
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT "
                + ownColumns(entity)
                + " FROM "
                + table(model, entity)
                + " WHERE id = :id AND "
                + scope
                + (deleting ? " FOR UPDATE" : " FOR NO KEY UPDATE"),
            values);
    if (rows.isEmpty()) {
      throw notFound(entity, id);
    }
    if (entity.process() == null) {
      requireOpenParent(model, entity, access, rows.get(0), false);
      return null;
    }
    requireNotTerminal(model, entity, id, rows.get(0), access, false);
    return (String) rows.get(0).get("status");
  }

  // The records a field with several references names must all exist, as nothing else holds them.
  // They stay locked until the transaction ends, so a delete of one of them waits for this write
  // and then finds it listed.
  private void requireExistingRecords(Model model, Entity entity, Map<String, Object> values) {
    Map<String, String> errors = new LinkedHashMap<>();
    values.forEach(
        (name, value) -> {
          Field field = entity.fields().get(name);
          if (field == null || !field.references() || !(value instanceof String literal)) {
            return;
          }
          List<Long> ids = idsOf(literal);
          if (ids.isEmpty()) {
            return;
          }
          List<Long> found =
              jdbc.queryForList(
                  "SELECT id FROM "
                      + table(model, model.entities().get(field.to()))
                      + " WHERE id = ANY(CAST(:ids AS BIGINT[])) ORDER BY id FOR KEY SHARE",
                  new MapSqlParameterSource("ids", literal),
                  Long.class);
          if (found.size() != ids.size()) {
            errors.put(name, "refers to a record that does not exist");
          }
        });
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
  }

  // The records the values refer to must be ones the roles of the person reach, so nobody is handed
  // a proposal that points where they cannot look. It names no difference between a record out of
  // reach and one that is not there.
  private void requireReadableRecords(Model model, Entity entity, Map<String, Object> values) {
    Map<String, String> errors = new LinkedHashMap<>();
    values.forEach(
        (name, value) -> {
          Field field = entity.fields().get(name);
          if (field == null || field.type() != FieldType.REFERENCE || value == null) {
            return;
          }
          List<Long> ids =
              value instanceof String literal
                  ? idsOf(literal)
                  : List.of(((Number) value).longValue());
          if (ids.isEmpty()) {
            return;
          }
          Entity target = model.entities().get(field.to());
          MapSqlParameterSource params = new MapSqlParameterSource("ids", ids);
          String scope = scope(model, target, ownAccess(model, target).reads(), params);
          Integer found =
              jdbc.queryForObject(
                  "SELECT count(*) FROM "
                      + table(model, target)
                      + " WHERE id IN (:ids) AND "
                      + scope,
                  params,
                  Integer.class);
          if (found == null || found != ids.size()) {
            errors.put(name, "must refer to a record you can read");
          }
        });
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
  }

  private static List<Long> idsOf(String literal) {
    String inner = literal.substring(1, literal.length() - 1);
    return inner.isEmpty()
        ? List.of()
        : Arrays.stream(inner.split(",")).map(Long::valueOf).toList();
  }

  // A user field holds the id of a Keycloak user. Only the values being written are looked up, each
  // id once, so a value the record already holds is never checked again.
  private void requireExistingUsers(Entity entity, Map<String, Object> values) {
    Map<String, Boolean> known = new LinkedHashMap<>();
    Map<String, String> errors = new LinkedHashMap<>();
    values.forEach(
        (name, value) -> {
          Field field = entity.fields().get(name);
          if (field != null
              && field.type() == FieldType.USER
              && value != null
              && !known.computeIfAbsent((String) value, keycloak::userExists)) {
            errors.put(name, "must be the id of an existing user");
          }
        });
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
  }

  private void requireRead(Access access) {
    if (!access.read()) {
      throw new ActionNotAllowedException(
          "Your roles cannot reach this entity", "NO_ROLE_FOR_ENTITY");
    }
  }

  private void requireWrite(Access access) {
    if (!access.write()) {
      throw new ActionNotAllowedException("Your roles can only read this entity", "READ_ONLY");
    }
  }

  private static boolean reachesAll(Set<Scope> scopes) {
    return scopes.stream().anyMatch(Scope::reachesAll);
  }

  // The rows a request may touch: those any of the scopes reaches, on the entity itself or, for an
  // entity that belongs to another record, on that record.
  private String scope(
      Model model, Entity entity, Set<Scope> scopes, MapSqlParameterSource values) {
    if (reachesAll(scopes)) {
      return "TRUE";
    }
    return reach(model, entity, scopes, values);
  }

  // Follows owner_via up to the entity whose own columns decide who reaches a row.
  private String reach(
      Model model, Entity entity, Set<Scope> scopes, MapSqlParameterSource values) {
    if (entity.ownerVia() == null) {
      return rowCondition(entity, scopes, values);
    }
    Entity parent = model.entities().get(entity.fields().get(entity.ownerVia()).to());
    return ident(entity.ownerVia())
        + " IN (SELECT id FROM "
        + table(model, parent)
        + " WHERE "
        + reach(model, parent, scopes, values)
        + ")";
  }

  private String rowCondition(Entity entity, Set<Scope> scopes, MapSqlParameterSource values) {
    List<String> any = new ArrayList<>();
    if (scopes.contains(Scope.OWN)) {
      values.addValue("sub", user.currentUserId());
      any.add("created_by = :sub");
    }
    if (scopes.contains(Scope.ASSIGNED) && entity.process() != null) {
      values.addValue("sub", user.currentUserId());
      any.add("assignee = :sub");
    }
    Set<String> units = user.groups();
    if (scopes.contains(Scope.UNIT) && entity.unitField().isPresent() && !units.isEmpty()) {
      values.addValue("units", units);
      any.add(ident(entity.unitField().get().name()) + " IN (:units)");
    }
    return any.isEmpty() ? "FALSE" : "(" + String.join(" OR ", any) + ")";
  }

  private void filters(
      Entity entity, Map<String, String> params, List<String> where, MapSqlParameterSource values) {
    int index = 0;
    for (Map.Entry<String, String> param : params.entrySet()) {
      if (!param.getKey().startsWith("filter.")) {
        continue;
      }
      String spec = param.getKey().substring("filter.".length());
      String operator = "eq";
      int dot = spec.lastIndexOf('.');
      String field = spec;
      if (dot > 0) {
        operator = spec.substring(dot + 1);
        field = spec.substring(0, dot);
      }
      FieldType type = columnType(entity, field);
      String name = "f" + index++;
      String column = ident(field);
      boolean several = entity.fields().get(field) != null && entity.fields().get(field).multiple();
      if (several != "contains".equals(operator)) {
        throw new ModelValidationException(
            param.getKey(),
            several
                ? "a field with several values is filtered with contains"
                : "contains applies to a field with several values");
      }
      if (several) {
        values.addValue(
            name,
            type == FieldType.REFERENCE ? parse(field, type, param.getValue()) : param.getValue());
        where.add(":" + name + " = ANY(" + column + ")");
      } else if ("in".equals(operator)) {
        List<Object> items = new ArrayList<>();
        for (String raw : param.getValue().split(",")) {
          items.add(parse(field, type, raw.trim()));
        }
        if (items.isEmpty()) {
          throw new ModelValidationException(param.getKey(), "in needs at least one value");
        }
        values.addValue(name, items);
        where.add(column + " IN (:" + name + ")");
      } else if ("like".equals(operator)) {
        if (type != FieldType.TEXT
            && type != FieldType.CODE
            && type != FieldType.CHOICE
            && type != FieldType.USER
            && type != FieldType.UNIT) {
          throw new ModelValidationException(param.getKey(), "like applies to text fields");
        }
        values.addValue(
            name,
            "%"
                + param.getValue().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                + "%");
        where.add(column + " ILIKE :" + name);
      } else if (OPERATORS.containsKey(operator)) {
        values.addValue(name, parse(field, type, param.getValue()));
        where.add(column + " " + OPERATORS.get(operator) + " :" + name);
      } else {
        throw new ModelValidationException(param.getKey(), "unknown operator " + operator);
      }
    }
    if (searching(params)) {
      search(entity, params.get("q"), where, values);
    }
  }

  private static boolean searching(Map<String, String> params) {
    String q = params.get("q");
    return q != null && !q.isBlank();
  }

  // Every word of q must appear, ignoring case and diacritics, in at least one text, code or
  // single-choice field. The condition joins the row scope in the same query, so a search never
  // reaches a row the caller cannot read.
  private void search(Entity entity, String q, List<String> where, MapSqlParameterSource values) {
    if (q.length() > TextSearch.MAX_LENGTH) {
      throw new ModelValidationException(
          "q", "is longer than " + TextSearch.MAX_LENGTH + " characters");
    }
    List<String> columns =
        entity.fields().values().stream()
            .filter(
                field ->
                    !field.multiple()
                        && (field.type() == FieldType.TEXT
                            || field.type() == FieldType.CODE
                            || field.type() == FieldType.CHOICE))
            .map(field -> "lower(translate(" + ident(field.name()) + ", :qfrom, :qto))")
            .toList();
    if (columns.isEmpty()) {
      throw new ModelValidationException("q", "the entity has no text field to search");
    }
    String[] words = TextSearch.fold(q).trim().split("\\s+");
    if (words.length > TextSearch.MAX_WORDS) {
      throw new ModelValidationException("q", "has more than " + TextSearch.MAX_WORDS + " words");
    }
    values.addValue("qfrom", TextSearch.FROM).addValue("qto", TextSearch.TO);
    for (int i = 0; i < words.length; i++) {
      String name = "q" + i;
      values.addValue(name, TextSearch.contains(words[i]));
      where.add(
          "("
              + columns.stream()
                  .map(column -> column + " LIKE :" + name)
                  .collect(java.util.stream.Collectors.joining(" OR "))
              + ")");
    }
  }

  // The type of a column a request may filter or sort by; any other name is refused.
  private FieldType columnType(Entity entity, String column) {
    if ("id".equals(column) || "version".equals(column)) {
      return FieldType.REFERENCE;
    }
    boolean decision = entity.process() != null;
    if ("created_by".equals(column)
        || (decision && Set.of("status", "assignee", "decided_by").contains(column))) {
      return FieldType.TEXT;
    }
    if ("created_at".equals(column)
        || "updated_at".equals(column)
        || (decision && ("decided_at".equals(column) || "handle_by".equals(column)))) {
      return FieldType.DATETIME;
    }
    Field field = entity.fields().get(column);
    if (field == null) {
      throw new ModelValidationException(column, "unknown field");
    }
    return field.type();
  }

  private String columns(Entity entity) {
    List<String> columns =
        new ArrayList<>(
            List.of("id", "created_by", "created_at", "updated_at", "version").stream()
                .map(name -> ident(name))
                .toList());
    if (entity.process() != null) {
      columns.addAll(
          List.of("status", "assignee", "decided_by", "decided_at", "handle_by", "process_version")
              .stream()
              .map(name -> ident(name))
              .toList());
      columns.add("(handle_by IS NOT NULL AND handle_by < now()) AS " + ident("overdue"));
    }
    entity.fields().keySet().forEach(name -> columns.add(ident(name)));
    return String.join(", ", columns);
  }

  // Checks and converts the values of a request body to the types of the columns.
  private Map<String, Object> coerce(
      Model model,
      Entity entity,
      Map<String, Object> body,
      boolean creating,
      Map<String, String> files,
      Set<String> missing) {
    Map<String, String> errors = new LinkedHashMap<>();
    Map<String, Object> values = new LinkedHashMap<>();
    for (Map.Entry<String, Object> item : body.entrySet()) {
      String name = item.getKey();
      if ("status".equals(name) && entity.process() != null) {
        throw new ActionNotAllowedException(
            "The status is changed by the process only", "STATUS_BY_PROCESS_ONLY");
      }
      if (SYSTEM_COLUMNS.contains(name) || "status".equals(name)) {
        errors.put(name, "cannot be set");
        continue;
      }
      Field field = entity.fields().get(name);
      if (field == null) {
        errors.put(name, "unknown field");
        continue;
      }
      if (field.type() == FieldType.CODE) {
        errors.put(name, "is assigned by the system");
        continue;
      }
      if (field.calculated()) {
        errors.put(name, "is calculated by the system");
        continue;
      }
      Object value = item.getValue();
      if (value == null || isEmpty(field, value)) {
        if (!field.required()) {
          values.put(name, null);
        } else if (missing == null) {
          errors.put(name, "is required");
        } else {
          missing.add(name);
        }
        continue;
      }
      try {
        values.put(name, convert(field, value));
      } catch (IllegalArgumentException e) {
        errors.put(name, e.getMessage());
      }
    }
    if (creating) {
      for (Field field : entity.fields().values()) {
        if (field.required()
            && field.defaultValue() == null
            && !values.containsKey(field.name())
            && !files.containsKey(field.name())
            && !errors.containsKey(field.name())) {
          if (missing == null) {
            errors.put(field.name(), "is required");
          } else {
            missing.add(field.name());
          }
        }
      }
      for (Field field : entity.fields().values()) {
        if (field.dynamicDefault()
            && !values.containsKey(field.name())
            && !errors.containsKey(field.name())) {
          values.put(field.name(), dynamicDefault(field));
        }
      }
      Map<String, Object> record = new LinkedHashMap<>();
      for (Field field : entity.fields().values()) {
        record.put(
            field.name(),
            values.containsKey(field.name())
                ? values.get(field.name())
                : field.dynamicDefault() ? null : field.defaultValue());
      }
      record.putAll(files);
      Set<String> unknown = new HashSet<>();
      for (Field field : entity.fields().values()) {
        if (field.copy() != null && copyUnknown(model, entity, field, values)) {
          unknown.add(field.name());
        } else if (field.copy() != null) {
          Object copied = copiedValue(model, entity, field, values.get(field.copy().reference()));
          if (copied != null) {
            values.put(field.name(), copied);
            record.put(field.name(), copied);
          }
        }
        if (field.rollup() != null) {
          // No line yet; a line written with the record may copy this.
          values.put(field.name(), java.math.BigDecimal.ZERO);
          record.put(field.name(), java.math.BigDecimal.ZERO);
        }
      }
      RecordFormulas.calculate(entity, record)
          .forEach(
              (name, value) -> {
                if (value != null) {
                  values.put(name, value);
                }
              });
      // The totals are not known before the lines are written, so what reads them waits.
      entity.fields().values().stream()
          .filter(field -> field.rollup() != null)
          .forEach(field -> unknown.add(field.name()));
      conditionalErrors(entity, record, withReaders(entity, unknown), missing)
          .forEach(errors::putIfAbsent);
    }
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
    return values;
  }

  // The value the new record gets in the field: what the request left, else the default of the
  // column.
  private static Object stored(Field field, Map<String, Object> values) {
    if (values.containsKey(field.name())
        || field.defaultValue() == null
        || field.dynamicDefault()) {
      return values.get(field.name());
    }
    return convert(field, field.defaultValue());
  }

  // The day, the moment or the person of the request that creates the record.
  private Object dynamicDefault(Field field) {
    return switch (field.type()) {
      case DATE -> LocalDate.now();
      case DATETIME -> OffsetDateTime.now();
      default -> user.currentUserId();
    };
  }

  // No value: an empty string, which for a required text field includes one of only spaces.
  private static boolean isEmpty(Field field, Object value) {
    if (value instanceof List<?> list) {
      return list.isEmpty();
    }
    if (!(value instanceof String text)) {
      return false;
    }
    return field.type() == FieldType.TEXT
        ? (field.required() || field.requiredWhen() != null) && text.isBlank()
        : text.isEmpty();
  }

  // The value in the type of its column, within the bounds and the pattern of the field.
  private static Object convert(Field field, Object value) {
    Object converted = convertType(field, value);
    if (converted instanceof BigDecimal number) {
      if (field.min() != null && number.compareTo(new BigDecimal(field.min())) < 0) {
        throw new IllegalArgumentException("must be at least " + field.min());
      }
      if (field.max() != null && number.compareTo(new BigDecimal(field.max())) > 0) {
        throw new IllegalArgumentException("must be at most " + field.max());
      }
    } else if (converted instanceof LocalDate date) {
      if (field.min() != null && date.isBefore(LocalDate.parse(field.min()))) {
        throw new IllegalArgumentException("must be on or after " + field.min());
      }
      if (field.max() != null && date.isAfter(LocalDate.parse(field.max()))) {
        throw new IllegalArgumentException("must be on or before " + field.max());
      }
    } else if (converted instanceof String text && field.pattern() != null) {
      requireMatch(field, text);
    } else if (converted instanceof String text
        && field.type() == FieldType.TEXT
        && text.length() > MAX_TEXT_LENGTH) {
      throw new IllegalArgumentException("must be at most " + MAX_TEXT_LENGTH + " characters");
    }
    return converted;
  }

  private static void requireMatch(Field field, String text) {
    if (text.length() > PatternCheck.MAX_LENGTH) {
      throw new IllegalArgumentException(
          "must be at most " + PatternCheck.MAX_LENGTH + " characters");
    }
    boolean matches;
    try {
      matches = PatternCheck.matches(field.pattern(), text);
    } catch (PatternCheck.TooComplex e) {
      throw new IllegalArgumentException("is too complex to check against the pattern");
    }
    if (!matches) {
      throw new IllegalArgumentException("must match the pattern " + field.pattern());
    }
  }

  private static Object convertType(Field field, Object value) {
    if (field.references()) {
      return idsLiteral(value);
    }
    if (field.multiple()) {
      return arrayLiteral(field, value);
    }
    return switch (field.type()) {
      case TEXT, USER -> {
        if (!(value instanceof String text)) {
          throw new IllegalArgumentException("must be text");
        }
        yield text;
      }
      case CHOICE, UNIT -> {
        if (!(value instanceof String text) || !field.options().contains(text)) {
          throw new IllegalArgumentException("must be one of " + field.options());
        }
        yield text;
      }
      case NUMBER -> parseNumber(String.valueOf(value));
      case DATETIME -> parseDate(String.valueOf(value));
      case REFERENCE -> parseId(String.valueOf(value));
      case BOOLEAN -> parseBoolean(String.valueOf(value));
      case DATE -> parseLocalDate(String.valueOf(value));
      case FILE -> throw new IllegalArgumentException("is set by uploading a file");
      case CODE -> throw new IllegalArgumentException("is assigned by the system");
    };
  }

  // Several references go to the column as a PostgreSQL array literal of ids, in the order given
  // and
  // without repeats.
  private static String idsLiteral(Object value) {
    if (!(value instanceof List<?> listed)) {
      throw new IllegalArgumentException("must be a list of record ids");
    }
    if (listed.size() > Field.MAX_REFERENCES) {
      throw new IllegalArgumentException("must list at most " + Field.MAX_REFERENCES + " records");
    }
    Set<Long> ids = new LinkedHashSet<>();
    for (Object item : listed) {
      ids.add(parseId(String.valueOf(item)));
    }
    return ids.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
  }

  // Several choices go to the column as a PostgreSQL array literal, in the order of the options and
  // without repeats, so the same choices are always stored the same way.
  private static String arrayLiteral(Field field, Object value) {
    if (!(value instanceof List<?> chosen)) {
      throw new IllegalArgumentException("must be a list of choices from " + field.options());
    }
    for (Object item : chosen) {
      if (!(item instanceof String text) || !field.options().contains(text)) {
        throw new IllegalArgumentException("must be a list of choices from " + field.options());
      }
    }
    return field.options().stream()
        .filter(chosen::contains)
        .map(option -> "\"" + option.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
        .collect(Collectors.joining(",", "{", "}"));
  }

  // The values as the history shows them: several choices as the list of what was chosen.
  private static Map<String, Object> historyValues(Entity entity, Map<String, Object> values) {
    Map<String, Object> shown = new LinkedHashMap<>();
    values.forEach(
        (name, value) -> {
          Field field = entity.fields().get(name);
          shown.put(
              name,
              field != null && field.references() && value instanceof String literal
                  ? idsOf(literal)
                  : field != null && field.multiple() && value instanceof String literal
                      ? choicesOf(literal)
                      : value);
        });
    return shown;
  }

  // The choices of an array literal written by arrayLiteral, separated by commas.
  private static String choicesOf(String literal) {
    java.util.regex.Matcher item = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(literal);
    List<String> choices = new ArrayList<>();
    while (item.find()) {
      choices.add(item.group(1).replaceAll("\\\\(.)", "$1"));
    }
    return String.join(", ", choices);
  }

  // The SQL type a value is cast to when it is compared with a column.
  private static String sqlType(Field field) {
    return DdlGenerator.sqlType(field);
  }

  // The marker of a value in an INSERT or UPDATE; several choices need a cast to an array.
  private static String marker(Entity entity, String name) {
    Field field = entity.fields().get(name);
    if (field != null && field.references()) {
      return "CAST(:" + name + " AS BIGINT[])";
    }
    return field != null && field.multiple() ? "CAST(:" + name + " AS TEXT[])" : ":" + name;
  }

  private static boolean isBlank(Object value) {
    return value == null || value instanceof String text && text.isBlank();
  }

  // The fields that are required when another field of the record meets a condition and hold no
  // value, and the fields whose value breaks the condition they must meet; the record maps each
  // field to its value, null for none.
  private static Map<String, String> conditionalErrors(Entity entity, Map<String, Object> record) {
    return conditionalErrors(entity, record, Set.of(), null);
  }

  // A condition that reads a field in unknown is not judged. The fields that need a value go to
  // missing instead, when it is given.
  private static Map<String, String> conditionalErrors(
      Entity entity, Map<String, Object> record, Set<String> unknown, Set<String> missingFields) {
    Map<String, String> errors = new LinkedHashMap<>();
    for (Field field : entity.fields().values()) {
      Object value = record.get(field.name());
      boolean missing = isBlank(value);
      Condition condition = field.requiredWhen();
      if (condition != null
          && missing
          && Collections.disjoint(condition.fields(), unknown)
          && condition.test(record)) {
        if (missingFields == null) {
          errors.put(field.name(), "is required when " + condition.text());
        } else if (!unknown.contains(field.name())) {
          missingFields.add(field.name());
        }
      }
      Condition valid = field.validWhen();
      if (valid != null
          && !missing
          && Collections.disjoint(valid.fields(), unknown)
          && valid.fields().stream().noneMatch(name -> isBlank(record.get(name)))
          && !valid.test(record)) {
        errors.put(field.name(), "must satisfy " + valid.text());
      }
    }
    return errors;
  }

  // Whether the copied value is out of sight: of a record agents do not read, when one asks, or of
  // the record a line will belong to, before there is one.
  private boolean copyUnknown(Model model, Entity entity, Field field, Map<String, Object> values) {
    String reference = field.copy().reference();
    Entity source = model.entities().get(entity.fields().get(reference).to());
    return !agents.reaches(model, source)
        || agents.isAgent() && reference.equals(entity.ownerVia()) && values.get(reference) == null;
  }

  // The value a copy field takes from the record its reference names; null when there is none.
  private Object copiedValue(Model model, Entity entity, Field field, Object reference) {
    if (reference == null) {
      return null;
    }
    Field via = entity.fields().get(field.copy().reference());
    Entity source = model.entities().get(via.to());
    // The value is the caller's to take only from a record the caller may read.
    Access access = access(model, source);
    MapSqlParameterSource params = new MapSqlParameterSource("id", reference);
    String scope = access.read() ? scope(model, source, access.reads(), params) : "FALSE";
    List<Object> found =
        jdbc.queryForList(
            "SELECT "
                + ident(field.copy().field())
                + " FROM "
                + table(model, source)
                + " WHERE id = :id AND "
                + scope,
            params,
            Object.class);
    if (found.isEmpty()) {
      throw new ModelValidationException(
          field.copy().reference(), "must refer to a record you can read");
    }
    return found.get(0);
  }

  // The entity whose records the records of this one belong to, when there is one.
  private static Entity ownerOf(Model model, Entity child) {
    return child.ownerVia() == null
        ? null
        : model.entities().get(child.fields().get(child.ownerVia()).to());
  }

  // The entity that holds a rollup over the records of this one, when there is one.
  private static Entity rolledUpBy(Model model, Entity child) {
    Entity owner = ownerOf(model, child);
    return owner != null
            && owner.fields().values().stream()
                .anyMatch(
                    field -> field.rollup() != null && field.rollup().entity().equals(child.name()))
        ? owner
        : null;
  }

  // The owner of a record that was created, changed or removed adds up or counts again, and the
  // formulas that read the result follow. An owner that is closed keeps the numbers it was closed
  // with.
  private void refreshOwners(Model model, Entity child, Object... ownerIds) {
    Entity owner = rolledUpBy(model, child);
    if (owner == null) {
      return;
    }
    for (Object ownerId : new java.util.LinkedHashSet<>(java.util.Arrays.asList(ownerIds))) {
      if (ownerId != null
          && !(owner.name() + "#" + ((Number) ownerId).longValue()).equals(gathering.get())) {
        refreshCalculated(model, owner, ((Number) ownerId).longValue());
      }
    }
  }

  // The row is locked while it adds up, so two lines saved at once add up one after the other and
  // the second sees the first. The lock lets other lines refer to the row and be saved meanwhile.
  private void refreshCalculated(Model model, Entity entity, long id) {
    refreshCalculated(model, entity, id, false);
  }

  // A record being created has no number to keep yet, so it adds up even under a closed owner.
  private void refreshCalculated(Model model, Entity entity, long id, boolean created) {
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT "
                + columns(entity)
                + " FROM "
                + table(model, entity)
                + " WHERE id = :id FOR NO KEY UPDATE",
            new MapSqlParameterSource("id", id));
    if (rows.isEmpty() || !created && closed(model, entity, rows.get(0))) {
      return;
    }
    Map<String, Object> held = rows.get(0);
    Map<String, Object> record = new LinkedHashMap<>(held);
    for (Field field : entity.fields().values()) {
      Model.Field.Rollup rollup = field.rollup();
      if (rollup != null) {
        Entity child = model.entities().get(rollup.entity());
        String total =
            rollup.field() == null ? "count(*)" : "COALESCE(sum(" + ident(rollup.field()) + "), 0)";
        record.put(
            field.name(),
            jdbc.queryForObject(
                "SELECT "
                    + total
                    + " FROM "
                    + table(model, child)
                    + " WHERE "
                    + ident(child.ownerVia())
                    + " = :id",
                new MapSqlParameterSource("id", id),
                java.math.BigDecimal.class));
      }
    }
    RecordFormulas.calculate(entity, record);
    Map<String, String> errors = conditionalErrors(entity, record);
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
    MapSqlParameterSource params = new MapSqlParameterSource("id", id);
    List<String> sets = new ArrayList<>();
    for (Field field : entity.fields().values()) {
      if (field.rollup() != null || field.formula() != null) {
        Object now = record.get(field.name());
        if (!RecordFormulas.same(held.get(field.name()), (java.math.BigDecimal) now)) {
          sets.add(ident(field.name()) + " = :" + field.name());
          params.addValue(field.name(), now);
        }
      }
    }
    if (!sets.isEmpty()) {
      // Before the numbers are written, which would mark the row as changed at its old version.
      raise(model, entity, id);
      raiseAbove(model, entity, held);
      jdbc.update(
          "UPDATE " + table(model, entity) + " SET " + String.join(", ", sets) + " WHERE id = :id",
          params);
      // The owner of this record may add its numbers up in turn.
      if (entity.ownerVia() != null) {
        refreshOwners(model, entity, held.get(entity.ownerVia()));
      }
    }
  }

  // The record is closed, or belongs through its owners to one that is. Each owner is locked when
  // read, so none closes before the write that follows.
  private boolean closed(Model model, Entity entity, Map<String, Object> row) {
    Entity at = entity;
    Map<String, Object> held = row;
    while (true) {
      if (at.process() != null) {
        return ruled(model, at, held)
            .process()
            .definition()
            .isTerminal((String) held.get("status"));
      }
      Object parentId = at.ownerVia() == null ? null : held.get(at.ownerVia());
      if (parentId == null) {
        return false;
      }
      at = model.entities().get(at.fields().get(at.ownerVia()).to());
      List<Map<String, Object>> rows =
          jdbc.queryForList(
              "SELECT "
                  + columns(at)
                  + " FROM "
                  + table(model, at)
                  + " WHERE id = :id FOR NO KEY UPDATE",
              new MapSqlParameterSource("id", parentId));
      if (rows.isEmpty()) {
        return false;
      }
      held = rows.get(0);
    }
  }

  // The owners a record leaves and joins, and the records above them, are locked level by level in
  // one order, so two lines moved the other way round at once do not wait on each other.
  private void lockOwners(Model model, Entity child, Object... ownerIds) {
    Entity at = child;
    List<Long> ids =
        Arrays.stream(ownerIds)
            .filter(Objects::nonNull)
            .map(id -> ((Number) id).longValue())
            .distinct()
            .toList();
    while (!ids.isEmpty() && (isLine(at) || rolledUpBy(model, at) != null)) {
      Entity owner = ownerOf(model, at);
      String above = owner.ownerVia() == null ? "NULL" : ident(owner.ownerVia());
      ids =
          jdbc
              .queryForList(
                  "SELECT CAST("
                      + above
                      + " AS BIGINT) FROM "
                      + table(model, owner)
                      + " WHERE id IN (:ids) ORDER BY id FOR NO KEY UPDATE",
                  new MapSqlParameterSource("ids", ids),
                  Long.class)
              .stream()
              .filter(Objects::nonNull)
              .distinct()
              .toList();
      at = owner;
    }
  }

  // The record as it will be once the values are written: what it holds now, with the values over
  // it. Its calculated fields are worked out again and join the changes when they moved; then the
  // conditions of its fields are checked.
  private void settleRecord(
      Model model,
      Entity entity,
      long id,
      Map<String, Object> values,
      Map<String, String> files,
      Map<String, Object> changes,
      Map<String, Object> before,
      Set<String> missing) {
    boolean conditional =
        entity.fields().values().stream()
            .anyMatch(
                field ->
                    field.requiredWhen() != null
                        || field.validWhen() != null
                        || field.copy() != null);
    List<Field> calculated = RecordFormulas.calculated(entity);
    if (!conditional && calculated.isEmpty()) {
      return;
    }
    Map<String, Object> record =
        new LinkedHashMap<>(
            jdbc.queryForMap(
                "SELECT " + columns(entity) + " FROM " + table(model, entity) + " WHERE id = :id",
                new MapSqlParameterSource("id", id)));
    Map<String, Object> held = new LinkedHashMap<>(record);
    record.putAll(values);
    Set<String> unknown = new HashSet<>();
    for (Field field : entity.fields().values()) {
      Model.Field.Copy copy = field.copy();
      if (copy != null
          && values.containsKey(copy.reference())
          && !String.valueOf(held.get(copy.reference()))
              .equals(String.valueOf(values.get(copy.reference())))) {
        if (copyUnknown(model, entity, field, values)) {
          unknown.add(field.name());
          continue;
        }
        Object copied = copiedValue(model, entity, field, values.get(copy.reference()));
        record.put(field.name(), copied);
        if (!Objects.equals(held.get(field.name()), copied)) {
          changes.put(field.name(), copied);
          before.put(field.name(), held.get(field.name()));
        }
      }
    }
    RecordFormulas.calculate(entity, record)
        .forEach(
            (name, value) -> {
              if (!RecordFormulas.same(held.get(name), value)) {
                changes.put(name, value);
                before.put(name, held.get(name));
              }
            });
    record.putAll(files);
    Map<String, String> errors =
        conditionalErrors(entity, record, withReaders(entity, unknown), missing);
    // A record written with its lines is judged once they are all in.
    if (!errors.isEmpty() && !(entity.name() + "#" + id).equals(gathering.get())) {
      throw new ModelValidationException(errors);
    }
  }

  private static Object parse(String field, FieldType type, String raw) {
    try {
      return switch (type) {
        case NUMBER -> parseNumber(raw);
        case DATETIME -> parseDate(raw);
        case REFERENCE -> parseId(raw);
        case BOOLEAN -> parseBoolean(raw);
        case DATE -> parseLocalDate(raw);
        default -> raw;
      };
    } catch (IllegalArgumentException e) {
      throw new ModelValidationException("filter." + field, e.getMessage());
    }
  }

  // A short text such as 1e999999999 stands for a number whose digits would fill the memory once
  // written out, so the size is judged before the number is used.
  private static BigDecimal parseNumber(String raw) {
    BigDecimal number;
    try {
      number = new BigDecimal(raw);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("must be a number");
    }
    // The digits before the point when the exponent adds zeros to them, or those after it.
    long digits = Math.max((long) number.precision() - Math.min(number.scale(), 0), number.scale());
    if (digits > MAX_DIGITS) {
      throw new IllegalArgumentException("must have at most " + MAX_DIGITS + " digits");
    }
    return number;
  }

  private static Boolean parseBoolean(String raw) {
    if ("true".equals(raw) || "false".equals(raw)) {
      return Boolean.valueOf(raw);
    }
    throw new IllegalArgumentException("must be true or false");
  }

  private static LocalDate parseLocalDate(String raw) {
    try {
      return LocalDate.parse(raw);
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("must be a date like 2026-01-31");
    }
  }

  private static OffsetDateTime parseDate(String raw) {
    try {
      return OffsetDateTime.parse(raw);
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("must be an ISO-8601 date and time with an offset");
    }
  }

  private static Long parseId(String raw) {
    try {
      return Long.valueOf(raw);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("must be the id of a record");
    }
  }

  // A record as the API shows it: the row, and webUrl when there is a web app to open it.
  private Map<String, Object> presentRecord(Model model, Entity entity, Map<String, Object> row) {
    Map<String, Object> shown = present(row);
    if (!model.isTrial() && row.get("id") instanceof Number id) {
      String url = links.record(model.name(), entity.name(), id.longValue());
      if (url != null) {
        shown.put("webUrl", url);
      }
    }
    return shown;
  }

  // A row as the API shows it: timestamps as instants.
  private static Map<String, Object> present(Map<String, Object> row) {
    Map<String, Object> shown = new LinkedHashMap<>();
    row.forEach((key, value) -> shown.put(key, shownValue(value)));
    return shown;
  }

  private static Object shownValue(Object value) {
    if (value instanceof Timestamp timestamp) {
      return timestamp.toInstant();
    }
    if (value instanceof OffsetDateTime time) {
      return time.toInstant();
    }
    if (value instanceof java.sql.Date date) {
      return date.toLocalDate().toString();
    }
    if (value instanceof java.sql.Array array) {
      try {
        return List.of((Object[]) array.getArray());
      } catch (java.sql.SQLException e) {
        throw new IllegalStateException("cannot read an array column", e);
      }
    }
    return value;
  }

  private RuntimeException translate(Entity entity, DataIntegrityViolationException e) {
    if (e.getMostSpecificCause() instanceof PSQLException psql
        && psql.getServerErrorMessage() != null) {
      String constraint = psql.getServerErrorMessage().getConstraint();
      String state = psql.getSQLState();
      if (constraint != null && "23505".equals(state)) {
        for (List<String> key : entity.uniques()) {
          if (constraint.equals(DdlGenerator.uniqueName(entity, key, Map.of()))) {
            return new ModelValidationException(
                key.get(0),
                "already exists with the same " + String.join(", ", key.subList(1, key.size())));
          }
        }
      }
      if (constraint != null) {
        String prefix =
            switch (state == null ? "" : state) {
              case "23505" -> "uq_";
              case "23503" -> "fk_";
              case "23514" -> "ck_";
              default -> null;
            };
        DdlGenerator.Constrained on =
            prefix == null || !constraint.startsWith(prefix)
                ? null
                : DdlGenerator.constrained(entity, constraint).orElse(null);
        if (on != null) {
          boolean empty = on.suffix().equals(DdlGenerator.REQUIRED);
          String message =
              switch (prefix) {
                case "uq_" -> "already exists";
                case "fk_" -> "refers to a record that does not exist";
                default -> empty ? "is required" : "has a value that is not allowed";
              };
          return new ModelValidationException(on.field(), message);
        }
      }
    }
    return new ModelValidationException("record", "breaks a rule of the model");
  }

  private static ResourceNotFoundException notFound(Entity entity, long id) {
    return new ResourceNotFoundException(entity.name() + " " + id + " not found");
  }

  private static int intParam(Map<String, String> params, String name, int fallback) {
    try {
      return params.containsKey(name) ? Integer.parseInt(params.get(name)) : fallback;
    } catch (NumberFormatException e) {
      throw new ModelValidationException(name, "must be a number");
    }
  }

  private static int clamp(int value, int min, int max) {
    return Math.max(min, Math.min(max, value));
  }
}
