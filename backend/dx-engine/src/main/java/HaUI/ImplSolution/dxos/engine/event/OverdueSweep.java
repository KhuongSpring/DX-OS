// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.event;

import HaUI.ImplSolution.dxos.core.api.scheduling.JobLock;
import HaUI.ImplSolution.dxos.engine.apply.Sql;
import HaUI.ImplSolution.dxos.engine.data.HistoryChain;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Process;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Writes one "overdue" line to the history of each record whose handler ran out of time, and one
// "due_soon" line when the time left falls under the warning period. A deadline that is not longer
// than the warning period gets no "due_soon" line. A record that waits for a handler again gets a
// new deadline and can be reported again. Each line is linked into the history chain and goes to
// the outbox in the transaction that writes it. A record whose deadline has passed and that leaves
// it before the sweep ran gets the line from reportBeforeLeaving, in the transaction of the change.
@Component
public class OverdueSweep {

  private final JdbcTemplate jdbc;
  private final ModelRegistry registry;
  private final JobLock lock;
  private final RecordEventPublisher publisher;
  private final TransactionTemplate transaction;
  private final HistoryChain chain;
  private final Duration dueSoonBefore;

  public OverdueSweep(
      JdbcTemplate jdbc,
      ModelRegistry registry,
      JobLock lock,
      RecordEventPublisher publisher,
      PlatformTransactionManager transactions,
      HistoryChain chain,
      @Value("${engine.due-soon.before:24h}") Duration dueSoonBefore) {
    this.jdbc = jdbc;
    this.dueSoonBefore = dueSoonBefore;
    this.chain = chain;
    this.registry = registry;
    this.lock = lock;
    this.publisher = publisher;
    this.transaction = new TransactionTemplate(transactions);
  }

  @Scheduled(fixedDelayString = "${engine.overdue.sweep-ms:60000}")
  public void run() {
    lock.runIfFree("engine-overdue", this::sweep);
  }

  void sweep() {
    for (Model model : registry.all()) {
      if (registry.isRetired(model.name())) {
        continue;
      }
      for (Entity entity : model.entities().values()) {
        Entity timed = withDeadline(model, entity);
        if (timed != null) {
          report(model, timed);
        }
      }
    }
  }

  // The entity as its newest rules that have a deadline run it; null when no record has one.
  private Entity withDeadline(Model model, Entity entity) {
    if (entity.process() == null) {
      return null;
    }
    if (entity.process().timed()) {
      return entity;
    }
    return registry.versionsOf(model, entity).stream()
        .sorted(Comparator.reverseOrder())
        .map(version -> entity.withProcess(registry.rulesOf(model, entity, version).process()))
        .filter(ruled -> ruled.process().timed())
        .findFirst()
        .orElse(null);
  }

  private void report(Model model, Entity entity) {
    transaction.executeWithoutResult(
        status -> {
          chain.lock();
          List<Map<String, Object>> rows =
              new ArrayList<>(
                  insert(
                      model,
                      entity,
                      "overdue",
                      "t.handle_by < now()",
                      "e.at >= t.handle_by",
                      List.of(),
                      null));
          String warned = warned(model, entity);
          if (warned != null) {
            double seconds = dueSoonBefore.toSeconds();
            rows.addAll(
                insert(
                    model,
                    entity,
                    "due_soon",
                    "t.handle_by >= now() AND t.handle_by <= now() + make_interval(secs => ?)"
                        + warned,
                    "e.at >= t.handle_by - make_interval(secs => ?)",
                    List.of(seconds, seconds),
                    null));
          }
          publish(model, entity, rows);
        });
  }

  // The condition that leaves out the records given no more than the warning window, which would be
  // announced as due soon at once. Each record follows the rules of the version it carries; null
  // when none of them warns. The names in the text are checked identifiers.
  private String warned(Model model, Entity entity) {
    if (dueSoonBefore.isZero()) {
      return null;
    }
    Entity latest = model.entities().get(entity.name());
    List<String> never = new ArrayList<>();
    List<String> measured = new ArrayList<>();
    boolean any = false;
    for (int version : registry.versionsOf(model, latest)) {
      Process process = registry.rulesOf(model, latest, version).process();
      if (process.due().by() != null || !process.due().at().isEmpty()) {
        measured.add(Integer.toString(version));
        any = true;
      } else if (process.deadline() != null && process.deadline().compareTo(dueSoonBefore) > 0) {
        any = true;
      } else {
        never.add(Integer.toString(version));
      }
    }
    if (!any) {
      return null;
    }
    StringBuilder sql = new StringBuilder();
    if (!never.isEmpty()) {
      sql.append(" AND t.process_version NOT IN (").append(String.join(", ", never)).append(')');
    }
    if (!measured.isEmpty()) {
      sql.append(" AND (t.process_version NOT IN (")
          .append(String.join(", ", measured))
          .append(") OR t.handle_by - COALESCE((SELECT max(h.at) FROM engine.record_event h ")
          .append("WHERE h.model = '")
          .append(model.name())
          .append("' AND h.entity = '")
          .append(entity.name())
          .append("' AND h.record_id = t.id AND h.to_status = t.status ")
          .append("AND h.from_status IS DISTINCT FROM h.to_status), t.created_at) ")
          .append("> make_interval(secs => ")
          .append(dueSoonBefore.toSeconds())
          .append("))");
    }
    return sql.toString();
  }

  // Writes the "overdue" line of a record whose deadline has passed and that has none for this
  // deadline yet, in the transaction of the caller. A change of the record calls it before it
  // replaces or clears the deadline, so the line comes before the line of the change.
  public void reportBeforeLeaving(Model model, Entity entity, long recordId) {
    if (model.isTrial() || !entity.process().timed()) {
      return;
    }
    chain.lock();
    publish(
        model,
        entity,
        insert(
            model,
            entity,
            "overdue",
            "t.handle_by < now()",
            "e.at >= t.handle_by",
            List.of(),
            recordId));
  }

  private void publish(Model model, Entity entity, List<Map<String, Object>> rows) {
    List<Map<String, Object>> ordered = new ArrayList<>(rows);
    ordered.sort(Comparator.comparingLong(row -> ((Number) row.get("id")).longValue()));
    for (Map<String, Object> row : ordered) {
      long id = ((Number) row.get("id")).longValue();
      String hash = chain.link(id);
      publisher.publish(
          id,
          model.name(),
          entity.name(),
          ((Number) row.get("record_id")).longValue(),
          (String) row.get("action"),
          (String) row.get("from_status"),
          (String) row.get("to_status"),
          "system",
          "System",
          instant(row.get("at")),
          hash);
    }
  }

  // Writes the line of the records that meet the time condition and have no such line since the
  // given moment, of one record when recordId is given. The seconds are the parameters of the two
  // conditions, in the order they appear.
  private List<Map<String, Object>> insert(
      Model model,
      Entity entity,
      String action,
      String due,
      String reported,
      List<Double> seconds,
      Long recordId) {
    List<Object> args = new ArrayList<>(List.of(model.name(), entity.name()));
    if (seconds.size() == 2) {
      args.add(seconds.get(0));
    }
    args.add(model.name());
    args.add(entity.name());
    if (seconds.size() == 2) {
      args.add(seconds.get(1));
    }
    if (recordId != null) {
      args.add(recordId);
    }
    return jdbc.queryForList(
        "INSERT INTO engine.record_event (model, entity, record_id, action, actor, actor_name, "
            + "from_status, to_status) SELECT ?, ?, t.id, '"
            + action
            + "', 'system', 'System', "
            + "t.status, t.status FROM "
            + Sql.table(model, entity)
            + " t "
            + "WHERE t.handle_by IS NOT NULL AND "
            + due
            + " AND NOT EXISTS (SELECT 1 "
            + "FROM engine.record_event e WHERE e.model = ? AND e.entity = ? "
            + "AND e.record_id = t.id AND e.action = '"
            + action
            + "' AND "
            + reported
            + ")"
            + (recordId == null ? " " : " AND t.id = ? ")
            + "RETURNING id, record_id, action, from_status, to_status, at",
        args.toArray());
  }

  private static Instant instant(Object at) {
    return at instanceof OffsetDateTime time
        ? time.toInstant()
        : ((java.sql.Timestamp) at).toInstant();
  }
}
