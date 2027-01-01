// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.engine.event.RecordEventPublisher;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

// The history of a record. An event is written in the transaction of the change it describes, so
// the two commit or roll back together; the same transaction links it into the history chain and
// puts it in the outbox for the webhook.
@Component
public class EventLog {

  private final JdbcTemplate jdbc;
  private final UserContext user;
  private final RecordEventPublisher publisher;
  private final HistoryChain chain;
  private final ObjectMapper json;

  // A value longer than this is cut, so one long text does not swell the history.
  private static final int VALUE_LIMIT = 200;

  public EventLog(
      JdbcTemplate jdbc,
      UserContext user,
      RecordEventPublisher publisher,
      HistoryChain chain,
      ObjectMapper json) {
    this.jdbc = jdbc;
    this.user = user;
    this.publisher = publisher;
    this.chain = chain;
    this.json = json;
  }

  // The detail of an update: a JSON object with, for each changed field, the value it held and the
  // value it holds now, both as text or null.
  public String changesOf(Map<String, Object> after, Map<String, Object> before) {
    return json.writeValueAsString(changedValues(after, before));
  }

  public static Map<String, List<String>> changedValues(
      Map<String, Object> after, Map<String, Object> before) {
    Map<String, List<String>> changed = new LinkedHashMap<>();
    after.forEach(
        (name, value) -> changed.put(name, Arrays.asList(shown(before.get(name)), shown(value))));
    return changed;
  }

  // What the lines of the person say of the agent that prepared the work: as the agent left it, or
  // changed by the person first.
  public static final String AS_PREPARED = "agent";
  public static final String EDITED = "edited";

  private final ThreadLocal<String> preparing = new ThreadLocal<>();

  // Every line written for the person by the work carries the mark.
  public <T> T prepared(String mark, Supplier<T> work) {
    preparing.set(mark);
    try {
      return work.get();
    } finally {
      preparing.remove();
    }
  }

  // The history of a record also says what happened to its lines: added, changed, removed.
  public static final String LINES_CHANGED = "lines_changed";

  private record Owner(Model model, Entity entity, long id) {}

  private static final class Lines {
    private String status;
    private final Map<String, Map<String, List<Object>>> byEntity = new LinkedHashMap<>();
  }

  private final ThreadLocal<Map<Owner, Lines>> gathering = new ThreadLocal<>();

  // The lines written by the work make one entry on each record they belong to. without names a
  // record that gets none, such as one the work creates, whose first entry covers its lines.
  public <T> T together(Supplier<T> work, Function<T, Long> without, Entity withoutEntity) {
    if (gathering.get() != null) {
      return work.get();
    }
    Map<Owner, Lines> gathered = new LinkedHashMap<>();
    gathering.set(gathered);
    T result;
    try {
      result = work.get();
    } finally {
      gathering.remove();
    }
    Long left = without == null ? null : without.apply(result);
    gathered.forEach(
        (owner, lines) -> {
          if (left == null
              || owner.id() != left
              || !owner.entity().name().equals(withoutEntity.name())) {
            write(owner, lines);
          }
        });
    return result;
  }

  // kind is added, changed or removed.
  public void line(
      Model model,
      Entity parent,
      long parentId,
      String status,
      String child,
      String kind,
      Map<String, Object> line) {
    Owner owner = new Owner(model, parent, parentId);
    Map<Owner, Lines> gathered = gathering.get();
    Lines lines =
        gathered == null ? new Lines() : gathered.computeIfAbsent(owner, o -> new Lines());
    lines.status = status;
    lines
        .byEntity
        .computeIfAbsent(child, c -> new LinkedHashMap<>())
        .computeIfAbsent(kind, k -> new ArrayList<>())
        .add(line);
    if (gathered == null) {
      write(owner, lines);
    }
  }

  private void write(Owner owner, Lines lines) {
    record(
        owner.model(),
        owner.entity(),
        owner.id(),
        LINES_CHANGED,
        lines.status,
        lines.status,
        null,
        json.writeValueAsString(lines.byEntity));
  }

  // The detail of a lines_changed entry with only the entities the reader may see, or null.
  @SuppressWarnings("unchecked")
  public String linesOf(String detail, Predicate<String> entity) {
    Map<String, Object> lines = new LinkedHashMap<>(json.readValue(detail, Map.class));
    lines.keySet().removeIf(entity.negate());
    return lines.isEmpty() ? null : json.writeValueAsString(lines);
  }

  private static String shown(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof java.sql.Array array) {
      try {
        value =
            String.join(
                ", ", Arrays.stream((Object[]) array.getArray()).map(String::valueOf).toList());
      } catch (java.sql.SQLException e) {
        throw new IllegalStateException("cannot read an array column", e);
      }
    }
    String text =
        value instanceof BigDecimal number
            ? number.stripTrailingZeros().toPlainString()
            : value instanceof Timestamp timestamp
                ? timestamp.toInstant().toString()
                : value instanceof OffsetDateTime time
                    ? time.toInstant().toString()
                    : value.toString();
    return text.codePointCount(0, text.length()) > VALUE_LIMIT
        ? text.substring(0, text.offsetByCodePoints(0, VALUE_LIMIT)) + "…"
        : text;
  }

  public void record(
      Model model,
      Entity entity,
      long id,
      String action,
      String fromStatus,
      String toStatus,
      String note,
      String detail) {
    insert(
        user.currentUserId(),
        user.currentFullName(),
        model,
        entity,
        id,
        action,
        fromStatus,
        toStatus,
        note,
        detail,
        preparing.get());
  }

  // A line about a step the system took by itself, when nobody is signed in.
  public void recordBySystem(
      Model model, Entity entity, long id, String action, String status, String detail) {
    insert("system", "System", model, entity, id, action, status, status, null, detail, null);
  }

  private void insert(
      String actor,
      String actorName,
      Model model,
      Entity entity,
      long id,
      String action,
      String fromStatus,
      String toStatus,
      String note,
      String detail,
      String prepared) {
    if (model.isTrial()) {
      jdbc.update(
          "INSERT INTO engine.trial_event (model, entity, record_id, action, actor, actor_name, "
              + "from_status, to_status, note, detail) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
          model.name(),
          entity.name(),
          id,
          action,
          actor,
          actorName,
          fromStatus,
          toStatus,
          note,
          detail);
      return;
    }
    chain.lock();
    Map<String, Object> row =
        jdbc.queryForMap(
            "INSERT INTO engine.record_event (model, entity, record_id, action, actor, actor_name, "
                + "from_status, to_status, note, detail, prepared) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id, at",
            model.name(),
            entity.name(),
            id,
            action,
            actor,
            actorName,
            fromStatus,
            toStatus,
            note,
            detail,
            prepared);
    long eventId = ((Number) row.get("id")).longValue();
    String hash = chain.link(eventId);
    publisher.publish(
        eventId,
        model.name(),
        entity.name(),
        id,
        action,
        fromStatus,
        toStatus,
        actor,
        actorName,
        instant(row.get("at")),
        hash,
        null,
        prepared);
  }

  private static java.time.Instant instant(Object at) {
    return at instanceof OffsetDateTime time
        ? time.toInstant()
        : ((java.sql.Timestamp) at).toInstant();
  }

  public List<Map<String, Object>> of(Model model, Entity entity, long id) {
    return jdbc.queryForList(
        "SELECT id, action, actor, actor_name, at, from_status, to_status, note, detail, "
            + (model.isTrial()
                ? "NULL AS prepared FROM engine.trial_event"
                : "prepared FROM engine.record_event")
            + " WHERE model = ? AND entity = ? AND record_id = ? "
            + "ORDER BY id",
        model.name(),
        entity.name(),
        id);
  }
}
