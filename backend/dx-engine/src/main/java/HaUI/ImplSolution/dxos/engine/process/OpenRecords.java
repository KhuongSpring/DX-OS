// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.process;

import HaUI.ImplSolution.dxos.engine.apply.Sql;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// The records of an entity that are still moving through their process. Whether a state is final
// depends on the rules the record runs, so the rows are counted by the version of their rules.
@Component
public class OpenRecords {

  // The column that holds a field, which an apply may be renaming; null when it is gone.
  public interface Columns {
    String of(Entity entity, String field);
  }

  private final JdbcTemplate jdbc;
  private final ModelRegistry registry;

  public OpenRecords(JdbcTemplate jdbc, ModelRegistry registry) {
    this.jdbc = jdbc;
    this.registry = registry;
  }

  // The open records of the entity under each version of its rules; empty for an entity without a
  // process.
  public Map<Integer, Long> byVersion(Model model, Entity entity) {
    Map<Integer, Long> open = new LinkedHashMap<>();
    if (entity.process() == null) {
      return open;
    }
    jdbc.query(
        "SELECT process_version, status, count(*) AS rows FROM "
            + Sql.table(model, entity)
            + " GROUP BY process_version, status",
        row -> {
          int version = row.getInt("process_version");
          String status = row.getString("status");
          if (!registry.rulesOf(model, entity, version).process().definition().isTerminal(status)) {
            open.merge(version, row.getLong("rows"), Long::sum);
          }
        });
    return open;
  }

  public long count(Model model, Entity entity) {
    return byVersion(model, entity).values().stream().mapToLong(Long::longValue).sum();
  }

  // The SQL condition of the rows that are still moving through their process: for each version of
  // the rules that rows carry, the rows of that version in a state that is not final under it.
  // alias is the alias of the table, or empty.
  public String condition(Model model, Entity entity, String alias) {
    String prefix = alias == null || alias.isEmpty() ? "" : alias + ".";
    List<String> parts = new ArrayList<>();
    for (int version : registry.versionsOf(model, entity)) {
      String states =
          registry.rulesOf(model, entity, version).process().definition().states().stream()
              .filter(state -> !state.terminal())
              .map(state -> Sql.literal(state.name()))
              .collect(Collectors.joining(", "));
      if (!states.isEmpty()) {
        parts.add(
            "("
                + prefix
                + "process_version = "
                + version
                + " AND "
                + prefix
                + "status IN ("
                + states
                + "))");
      }
    }
    return parts.isEmpty() ? "FALSE" : "(" + String.join(" OR ", parts) + ")";
  }

  // The SQL condition of the rows that can still change: those still moving through their process
  // or, for an entity without one, those whose nearest owner with a process is open. "TRUE" when
  // nothing closes the rows. The process rules are those of the running model, also while a new one
  // is being applied, as they are the rules the rows carry.
  public String openRows(Model model, Entity entity, String alias) {
    return openRows(model, entity, alias, (owned, field) -> field);
  }

  public String openRows(Model model, Entity entity, String alias, Columns columns) {
    return openRows(model, entity, alias, columns, 0);
  }

  private String openRows(Model model, Entity entity, String alias, Columns columns, int depth) {
    if (entity.process() != null) {
      Model running = registry.find(model.name()).orElse(model);
      Entity known = running.entities().get(entity.name());
      return known == null || known.process() == null
          ? condition(model, entity, alias)
          : condition(running, known, alias);
    }
    String column = entity.ownerVia() == null ? null : columns.of(entity, entity.ownerVia());
    if (column == null) {
      return "TRUE";
    }
    Entity owner = model.entities().get(entity.fields().get(entity.ownerVia()).to());
    String table = "o" + depth;
    String open = openRows(model, owner, table, columns, depth + 1);
    if ("TRUE".equals(open)) {
      return open;
    }
    String via = (alias == null || alias.isEmpty() ? "" : alias + ".") + Sql.ident(column);
    return "("
        + via
        + " IS NULL OR "
        + via
        + " IN (SELECT "
        + table
        + ".id FROM "
        + Sql.table(model, owner)
        + " "
        + table
        + " WHERE "
        + open
        + "))";
  }

  // The statuses that rows of the entity hold, which the status constraint has to accept.
  public List<String> statusesInUse(Model model, Entity entity) {
    Set<String> held = new LinkedHashSet<>();
    if (entity.process() != null) {
      held.addAll(
          jdbc.queryForList(
              "SELECT DISTINCT status FROM " + Sql.table(model, entity), String.class));
    }
    return List.copyOf(held);
  }
}
