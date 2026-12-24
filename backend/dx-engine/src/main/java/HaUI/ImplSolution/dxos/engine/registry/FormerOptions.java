// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.registry;

import HaUI.ImplSolution.dxos.engine.apply.Sql;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.Model.Unit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.JdbcTemplate;

// The choices and units that closed records hold though the model no longer offers them, by entity
// and field, each with the label people read. No write takes one, so the tables are read once for
// an applied version, when first asked.
final class FormerOptions {

  private final JdbcTemplate jdbc;
  private final ProcessVersions versions;
  private final Map<String, Map<String, List<Unit>>> known = new ConcurrentHashMap<>();

  FormerOptions(JdbcTemplate jdbc, ProcessVersions versions) {
    this.jdbc = jdbc;
    this.versions = versions;
  }

  void clear() {
    known.clear();
  }

  // Keyed by "entity.field"; a field whose rows hold only current options is left out.
  Map<String, List<Unit>> of(Model model, int running) {
    if (model.isTrial() || running <= 1) {
      return Map.of();
    }
    String key = model.name() + "#" + running;
    Map<String, List<Unit>> former = known.get(key);
    if (former == null) {
      former = read(model, running);
      known.put(key, former);
    }
    return former;
  }

  private Map<String, List<Unit>> read(Model model, int running) {
    Map<String, List<Unit>> former = new LinkedHashMap<>();
    for (Entity entity : model.entities().values()) {
      for (Field field : entity.fields().values()) {
        if (field.type() != FieldType.CHOICE && field.type() != FieldType.UNIT) {
          continue;
        }
        String column = Sql.ident(field.name());
        List<String> values =
            jdbc
                .queryForList(
                    "SELECT DISTINCT "
                        + (field.multiple() ? "unnest(" + column + ")" : column)
                        + " AS value FROM "
                        + Sql.table(model, entity)
                        + " ORDER BY value",
                    String.class)
                .stream()
                .filter(value -> value != null && !field.options().contains(value))
                .toList();
        if (!values.isEmpty()) {
          former.put(
              entity.name() + "." + field.name(),
              values.stream()
                  .map(
                      value ->
                          new Unit(
                              value,
                              field.type() == FieldType.UNIT
                                  ? unitLabel(model, value, running)
                                  : value))
                  .toList());
        }
      }
    }
    return former;
  }

  // The label of a unit in the latest version of the model that had it.
  String unitLabel(Model model, String unit, int running) {
    Optional<String> label = labelIn(model, unit);
    for (int version = running - 1; label.isEmpty() && version > 0; version--) {
      Model earlier = versions.stored(model.name(), version);
      label = earlier == null ? label : labelIn(earlier, unit);
    }
    return label.orElse(unit);
  }

  private static Optional<String> labelIn(Model model, String unit) {
    return model.units().stream()
        .filter(known -> known.name().equals(unit))
        .map(Unit::label)
        .findFirst();
  }
}
