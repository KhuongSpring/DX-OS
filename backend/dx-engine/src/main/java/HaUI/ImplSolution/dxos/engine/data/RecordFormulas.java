// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import HaUI.ImplSolution.dxos.engine.apply.Sql;
import HaUI.ImplSolution.dxos.engine.process.OpenRecords;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

// Works out the calculated fields of a record from the fields it holds. The server decides the
// value; a client never sends it. A plain class: the apply of a model builds it over its own
// connection.
public class RecordFormulas {

  private static final int BATCH = 500;

  private final NamedParameterJdbcTemplate jdbc;
  private final OpenRecords openRecords;

  public RecordFormulas(NamedParameterJdbcTemplate jdbc, OpenRecords openRecords) {
    this.jdbc = jdbc;
    this.openRecords = openRecords;
  }

  // The calculated fields of the entity, in the order they are declared.
  public static List<Field> calculated(Entity entity) {
    return entity.fields().values().stream().filter(field -> field.formula() != null).toList();
  }

  // Puts the value of every calculated field into the record and returns them by field name. A
  // field read by a later formula is worked out first, since they run in declaration order.
  public static Map<String, BigDecimal> calculate(Entity entity, Map<String, Object> record) {
    return calculate(entity, record, false);
  }

  // With keepHeld, a field that already holds a number keeps it and only the empty ones are worked
  // out, from the numbers the record holds.
  private static Map<String, BigDecimal> calculate(
      Entity entity, Map<String, Object> record, boolean keepHeld) {
    Map<String, BigDecimal> values = new LinkedHashMap<>();
    for (Field field : calculated(entity)) {
      if (keepHeld && record.get(field.name()) != null) {
        continue;
      }
      BigDecimal value = field.formula().evaluate(record);
      record.put(field.name(), value);
      values.put(field.name(), value);
    }
    return values;
  }

  // Works the calculated fields out again for the records that were saved: those with no value yet
  // and, when the entity has a process, those that are still open. A record that is closed keeps
  // the number it was closed with. Returns the number of records that changed.
  public int recalculate(Model model, Entity entity) {
    String table = Sql.table(model, entity);
    String open = openRecords.openRows(model, entity, "");
    for (Field field : entity.fields().values()) {
      if (field.rollup() != null) {
        addUp(model, entity, field, table);
      }
    }
    List<Field> fields = calculated(entity);
    if (fields.isEmpty()) {
      return 0;
    }
    Set<String> columns = new LinkedHashSet<>();
    fields.forEach(
        field -> {
          columns.add(field.name());
          columns.addAll(field.formula().fields());
        });
    String empty =
        fields.stream()
            .map(field -> Sql.ident(field.name()) + " IS NULL")
            .collect(Collectors.joining(" OR "));
    String select =
        "SELECT id, "
            + columns.stream().map(Sql::ident).collect(Collectors.joining(", "))
            + ", ("
            + open
            + ") AS dx_open FROM "
            + table
            + " WHERE id > :last AND ("
            + empty
            + " OR "
            + open
            + ") ORDER BY id LIMIT "
            + BATCH;
    long last = 0;
    int changed = 0;
    while (true) {
      List<Map<String, Object>> rows =
          jdbc.queryForList(select, new MapSqlParameterSource("last", last));
      if (rows.isEmpty()) {
        return changed;
      }
      for (Map<String, Object> row : rows) {
        last = ((Number) row.get("id")).longValue();
        boolean stillOpen = !Boolean.FALSE.equals(row.get("dx_open"));
        row.remove("dx_open");
        Map<String, Object> record = new LinkedHashMap<>(row);
        MapSqlParameterSource params = new MapSqlParameterSource("id", last);
        List<String> sets = new java.util.ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry :
            calculate(entity, record, !stillOpen).entrySet()) {
          if (!same(row.get(entry.getKey()), entry.getValue())) {
            sets.add(Sql.ident(entry.getKey()) + " = :" + entry.getKey());
            params.addValue(entry.getKey(), entry.getValue());
          }
        }
        if (!sets.isEmpty()) {
          jdbc.update(
              "UPDATE " + table + " SET " + String.join(", ", sets) + " WHERE id = :id", params);
          changed++;
        }
      }
    }
  }

  // The rollup of every record that is open or has no number yet, in one statement.
  private void addUp(Model model, Entity entity, Field field, String table) {
    Model.Field.Rollup rollup = field.rollup();
    Entity child = model.entities().get(rollup.entity());
    String total =
        rollup.field() == null
            ? "count(*)"
            : "COALESCE(sum(c." + Sql.ident(rollup.field()) + "), 0)";
    String column = Sql.ident(field.name());
    jdbc.update(
        "UPDATE "
            + table
            + " p SET "
            + column
            + " = (SELECT "
            + total
            + " FROM "
            + Sql.table(model, child)
            + " c WHERE c."
            + Sql.ident(child.ownerVia())
            + " = p.id) WHERE p."
            + column
            + " IS NULL OR "
            + openRecords.openRows(model, entity, "p"),
        new MapSqlParameterSource());
  }

  // Whether the number a record holds is the one just worked out; none equals none.
  public static boolean same(Object held, BigDecimal worked) {
    if (held == null || worked == null) {
      return held == null && worked == null;
    }
    return new BigDecimal(held.toString()).compareTo(worked) == 0;
  }
}
