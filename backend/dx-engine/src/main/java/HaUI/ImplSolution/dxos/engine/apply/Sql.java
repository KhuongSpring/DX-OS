// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Comparison;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Condition;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Group;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

// Quoting of the identifiers that reach SQL text. Names come from a validated model; the check
// here refuses anything else.
public final class Sql {

  private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
  // A constraint name may carry a $ that no field name has, so two names never meet.
  private static final Pattern CONSTRAINT = Pattern.compile("[a-z_][a-z0-9_$]{0,62}");

  private static final int MAX_DIGITS = 1000;

  private Sql() {}

  public static String ident(String name) {
    if (!IDENTIFIER.matcher(name).matches()) {
      throw new IllegalStateException("Not a safe identifier: " + name);
    }
    return "\"" + name + "\"";
  }

  public static String constraint(String name) {
    if (!CONSTRAINT.matcher(name).matches()) {
      throw new IllegalStateException("Not a safe constraint name: " + name);
    }
    return "\"" + name + "\"";
  }

  public static String table(Model model, Entity entity) {
    return ident(model.schema()) + "." + ident(entity.name());
  }

  public static String literal(String value) {
    return "'" + value.replace("'", "''") + "'";
  }

  // The condition as SQL over the columns the table has now; a comparison on a field that has no
  // column yet is false, and every comparison is true or false so that and, or and not combine
  // them as they do on a record.
  public static String condition(
      Condition condition, Map<String, String> renames, Set<String> columns) {
    return switch (condition) {
      case Comparison comparison -> {
        String source = renames.getOrDefault(comparison.field(), comparison.field());
        if (!columns.contains(source)) {
          yield "FALSE";
        }
        String operator =
            switch (comparison.op()) {
              case "==" -> "=";
              case "!=" -> "<>";
              default -> comparison.op();
            };
        if (comparison.value() instanceof ProcessFamily.FieldRef ref) {
          String other = renames.getOrDefault(ref.field(), ref.field());
          yield columns.contains(other)
              ? "COALESCE(" + ident(source) + " " + operator + " " + ident(other) + ", FALSE)"
              : "FALSE";
        }
        String value =
            comparison.value() instanceof Number number
                ? new java.math.BigDecimal(number.toString()).toPlainString()
                : literal(String.valueOf(comparison.value()));
        yield "COALESCE(" + ident(source) + " " + operator + " " + value + ", FALSE)";
      }
      case Group group -> {
        List<String> parts =
            group.conditions().stream().map(part -> condition(part, renames, columns)).toList();
        yield "not".equals(group.op())
            ? "(NOT " + parts.get(0) + ")"
            : "(" + String.join("and".equals(group.op()) ? " AND " : " OR ", parts) + ")";
      }
    };
  }

  // Whether the database can compare with every constant of the condition. A model file may write
  // a date or a number outside what a column holds, and a query that carries one fails.
  public static boolean holds(Condition condition, Map<String, Model.Field> fields) {
    return switch (condition) {
      case Group group -> group.conditions().stream().allMatch(part -> holds(part, fields));
      case Comparison comparison -> {
        Model.Field field = fields.get(comparison.field());
        if (comparison.value() instanceof BigDecimal number) {
          yield number.scale() <= MAX_DIGITS && number.precision() - number.scale() <= MAX_DIGITS;
        }
        if (field == null
            || field.type() != FieldType.DATE
            || !(comparison.value() instanceof String date)) {
          yield true;
        }
        int year = LocalDate.parse(date).getYear();
        yield year >= 1 && year <= 9999;
      }
    };
  }
}
