// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.process;

import HaUI.ImplSolution.dxos.engine.apply.Sql;
import HaUI.ImplSolution.dxos.engine.data.EventLog;
import HaUI.ImplSolution.dxos.engine.event.CompletionHandler;
import HaUI.ImplSolution.dxos.engine.event.Outbox;
import HaUI.ImplSolution.dxos.engine.event.OverdueSweep;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.registry.RecordRules;
import HaUI.ImplSolution.dxos.model.Completion;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.flowable.engine.delegate.DelegateExecution;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// The only writer of the status column, and of who decided it and when. A process calls it from
// its own steps, inside the transaction of the step.
@Component("recordStatus")
public class RecordStatus {

  private static final Logger log = LoggerFactory.getLogger(RecordStatus.class);

  private final JdbcTemplate jdbc;
  private final ModelRegistry registry;
  private final Outbox outbox;
  private final EventLog events;
  private final OverdueSweep overdue;
  private final Deadlines deadlines;
  private final Approvals approvals;

  public RecordStatus(
      JdbcTemplate jdbc,
      ModelRegistry registry,
      Outbox outbox,
      EventLog events,
      OverdueSweep overdue,
      Deadlines deadlines) {
    this.approvals = new Approvals(jdbc);
    this.jdbc = jdbc;
    this.registry = registry;
    this.outbox = outbox;
    this.events = events;
    this.overdue = overdue;
    this.deadlines = deadlines;
  }

  public void set(DelegateExecution execution, String status) {
    Model model = registry.require((String) execution.getVariable("model"));
    Entity entity = model.entity((String) execution.getVariable("entity")).orElseThrow();
    long id = ((Number) execution.getVariable("recordId")).longValue();
    write(model, entity, id, status, (String) execution.getVariable("actor"));
  }

  // Writes the status, who decided it and when once it is final, and the deadline of the handler
  // while the record waits for one. A deadline that has passed without a line in the history gets
  // its "overdue" line first, because the write replaces or clears it.
  public void write(Model model, Entity entity, long id, String status, String actor) {
    approvals.clear(model.name(), entity.name(), id);
    RecordRules rules = rulesOf(model, entity, id);
    ProcessFamily family = rules.process().definition();
    boolean terminal = family.isTerminal(status);
    overdue.reportBeforeLeaving(model, entity.withProcess(rules.process()), id);
    List<Object> args = new ArrayList<>();
    args.add(status);
    StringBuilder sql = new StringBuilder("UPDATE " + Sql.table(model, entity) + " SET status = ?");
    if (terminal) {
      sql.append(", decided_by = ?, decided_at = now()");
      args.add(actor);
    }
    Deadlines.Handle handle =
        rules.process().timed() && family.awaitsHandler(status)
            ? deadlines.of(rules.model(), rules.process(), status, fields(model, entity, id), null)
            : null;
    handleBy(handle, sql, args);
    sql.append(", updated_at = now(), version = version + 1 WHERE id = ?");
    args.add(id);
    jdbc.update(sql.toString(), args.toArray());
    if (terminal) {
      publishCompletions(model, entity, id, status, rules);
    }
  }

  // Writes handle_by again after a change of a field it comes from, counted from the moment the
  // record entered its state. Returns whether the record was written.
  public boolean retime(Model model, Entity entity, long id, Set<String> changed) {
    RecordRules rules = rulesOf(model, entity, id);
    Model.Process process = rules.process();
    boolean drives =
        changed.stream()
            .map(name -> entity.fields().get(name))
            .filter(Objects::nonNull)
            .anyMatch(
                field ->
                    Stream.of(field.name(), field.renamedFrom())
                        .anyMatch(
                            name ->
                                name != null
                                    && (name.equals(process.due().by())
                                        || process.due().at().containsValue(name))));
    if (!drives) {
      return false;
    }
    Map<String, Object> row =
        jdbc.queryForMap(
            "SELECT status, created_at FROM " + Sql.table(model, entity) + " WHERE id = ?", id);
    String status = (String) row.get("status");
    if (!process.definition().awaitsHandler(status)) {
      return false;
    }
    overdue.reportBeforeLeaving(model, entity.withProcess(process), id);
    Timestamp entered =
        jdbc.queryForObject(
            "SELECT max(at) FROM engine.record_event WHERE model = ? AND entity = ? "
                + "AND record_id = ? AND to_status = ? AND from_status IS DISTINCT FROM to_status",
            Timestamp.class,
            model.name(),
            entity.name(),
            id,
            status);
    Instant since = (entered == null ? (Timestamp) row.get("created_at") : entered).toInstant();
    List<Object> args = new ArrayList<>();
    StringBuilder sql =
        new StringBuilder("UPDATE " + Sql.table(model, entity) + " SET updated_at = updated_at");
    handleBy(
        deadlines.of(rules.model(), process, status, fields(model, entity, id), since), sql, args);
    args.add(id);
    jdbc.update(sql.append(" WHERE id = ?").toString(), args.toArray());
    return true;
  }

  private static void handleBy(Deadlines.Handle handle, StringBuilder sql, List<Object> args) {
    if (handle == null) {
      sql.append(", handle_by = NULL");
    } else if (handle.at() == null) {
      sql.append(", handle_by = now() + make_interval(secs => ?)");
      args.add(handle.seconds());
    } else {
      sql.append(", handle_by = ?");
      args.add(handle.at());
    }
  }

  // Reads a field of the record by the name the rules of its version know it by.
  private Function<String, Object> fields(Model model, Entity entity, long id) {
    Map<String, Object> row =
        jdbc.queryForMap("SELECT * FROM " + Sql.table(model, entity) + " WHERE id = ?", id);
    return name ->
        row.containsKey(name)
            ? row.get(name)
            : entity.fields().values().stream()
                .filter(field -> name.equals(field.renamedFrom()))
                .findFirst()
                .map(field -> row.get(field.name()))
                .orElse(null);
  }

  // The rules the record runs: those of the version it carries.
  private RecordRules rulesOf(Model model, Entity entity, long id) {
    List<Integer> versions =
        jdbc.queryForList(
            "SELECT process_version FROM " + Sql.table(model, entity) + " WHERE id = ?",
            Integer.class,
            id);
    return registry.rulesOf(model, entity, versions.isEmpty() ? 0 : versions.get(0));
  }

  // The actions a model asks for in a final state go to the outbox in this transaction, so they
  // are sent once the decision has committed and never when it rolls back.
  private void publishCompletions(
      Model model, Entity entity, long id, String status, RecordRules rules) {
    List<Completion> completions = rules.process().after().getOrDefault(status, List.of());
    if (completions.isEmpty()) {
      return;
    }
    Map<String, Object> row =
        jdbc.queryForMap("SELECT * FROM " + Sql.table(model, entity) + " WHERE id = ?", id);
    for (int i = 0; i < completions.size(); i++) {
      Completion completion = completions.get(i);
      Object user = row.get(completion.user());
      Object group =
          completion.group() != null ? completion.group() : row.get(completion.groupField());
      if (user == null || group == null || group.toString().isBlank()) {
        String missing =
            user == null
                ? "user in field " + completion.user()
                : completion.group() != null
                    ? "group"
                    : "group in field " + completion.groupField();
        log.warn(
            "Completion {} skipped for {}.{} record {} in {}: the record has no {}",
            completion.operation(),
            model.name(),
            entity.name(),
            id,
            status,
            missing);
        events.record(
            model,
            entity,
            id,
            "completion_skipped",
            status,
            status,
            null,
            completion.operation() + " skipped: the record has no " + missing);
        continue;
      }
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("operation", completion.operation());
      payload.put("user", user.toString());
      payload.put("group", group.toString());
      outbox.publish(
          CompletionHandler.TOPIC,
          "completion:" + model.name() + "." + entity.name() + "." + id + ":" + status + ":" + i,
          model.name(),
          entity.name(),
          id,
          payload);
    }
  }
}
