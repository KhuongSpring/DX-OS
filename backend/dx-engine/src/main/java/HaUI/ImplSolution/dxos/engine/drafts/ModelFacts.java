// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.drafts;

import HaUI.ImplSolution.dxos.model.Model;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// What a model file declares, in the terms a person checks before applying it: roles, units, and
// for every entity its fields and who reaches it. The steps of a process are read beside it.
public record ModelFacts(
    String label, List<Model.Role> roles, List<Model.Unit> units, List<EntityFacts> entities) {

  // access maps a role to its scope. calendar is the working calendar the deadline of the process
  // is counted in, null for round the clock; workingDays is true for a deadline in its days.
  // agents is what the agents of the people who reach it may do, none, read or prepare.
  public record EntityFacts(
      String name,
      String label,
      List<FieldFacts> fields,
      Map<String, String> access,
      String ownerVia,
      boolean addsAfterClose,
      String calendar,
      boolean workingDays,
      List<List<String>> uniques,
      String agents) {}

  // requiredWhen is the condition as written in a model file; to is the entity a reference names;
  // renamedFrom is the name the field takes its values over from.
  public record FieldFacts(
      String name,
      String label,
      String type,
      boolean required,
      String requiredWhen,
      boolean unique,
      boolean multiple,
      List<String> options,
      String to,
      String renamedFrom,
      String defaultValue,
      String min,
      String max,
      String pattern,
      String format,
      String validWhen,
      String formula,
      String rollup,
      String copy,
      List<String> filledBy,
      boolean fromMyUnits) {}

  public static ModelFacts of(Model model) {
    return new ModelFacts(
        model.label(),
        model.roles(),
        model.units(),
        model.entities().values().stream().map(entity -> entity(model, entity)).toList());
  }

  private static EntityFacts entity(Model model, Model.Entity entity) {
    Map<String, String> access = new LinkedHashMap<>();
    entity.access().forEach((role, scope) -> access.put(role, scope.key()));
    Model.Process process = entity.process();
    String calendar = process == null ? null : process.calendar();
    return new EntityFacts(
        entity.name(),
        entity.label(),
        entity.fields().values().stream().map(ModelFacts::field).toList(),
        access,
        entity.ownerVia(),
        entity.addsAfterClose(),
        calendar,
        calendar != null && process.deadlineInDays(),
        entity.uniques(),
        model.agentAccess(entity).key());
  }

  private static FieldFacts field(Model.Field field) {
    return new FieldFacts(
        field.name(),
        field.label(),
        field.type().key(),
        field.required(),
        field.requiredWhen() == null ? null : field.requiredWhen().text(),
        field.unique(),
        field.multiple(),
        field.options(),
        field.to(),
        field.renamedFrom(),
        field.defaultValue(),
        field.min(),
        field.max(),
        field.pattern(),
        field.format(),
        field.validWhen() == null ? null : field.validWhen().text(),
        field.formula() == null ? null : field.formula().text(),
        field.rollup() == null ? null : field.rollup().text(),
        field.copy() == null ? null : field.copy().text(),
        field.filledBy(),
        field.fromMyUnits());
  }
}
