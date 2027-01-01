// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import HaUI.ImplSolution.dxos.model.AgentAccess;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.Model.Process;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.Scope;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// What changes between the running version of a model and a new one, and how risky it is. The
// names of fields only say what happened through renamed_from: a dropped field and a new one look
// the same as a rename, so that case stays a loss of data and asks the question.
public final class ModelDiff {

  public enum Level {
    SAFE,
    MIGRATION,
    LOSS
  }

  // An action of a process that now requires fields, with the states it is taken from.
  public record RequireGain(String entity, String action, List<String> from, List<String> fields) {}

  public record Change(Level level, String kind, String entity, String field, String detail) {}

  // Existing rows must satisfy this new rule before the change can run.
  public record RowCheck(
      String entity, String field, String column, Rule rule, List<String> options) {}

  public enum Rule {
    REQUIRED,
    REQUIRED_WHEN,
    VALID_WHEN,
    UNIQUE,
    UNIQUE_KEY,
    OPTIONS,
    ELEMENTS,
    MIN,
    MAX,
    PATTERN,
    NEW_REQUIRED
  }

  public final List<Change> changes = new ArrayList<>();
  public final List<String> rejections = new ArrayList<>();
  public final List<String> questions = new ArrayList<>();
  public final List<RowCheck> checks = new ArrayList<>();
  // Entity name to new field name to the column name it has now.
  public final Map<String, Map<String, String>> renames = new LinkedHashMap<>();
  // Entities whose process holds records that may be affected.
  public final Set<String> touchedProcesses = new LinkedHashSet<>();
  // The actions that now require fields they did not require before.
  public final List<RequireGain> requireGains = new ArrayList<>();
  // The tables and columns the schema tool may remove, as its plan names them.
  public final Set<String> allowedDrops = new LinkedHashSet<>();
  // The working calendars of the running model and of the new one, by name.
  private Map<String, Model.Calendar> calendarsBefore = Map.of();
  private Map<String, Model.Calendar> calendarsAfter = Map.of();

  private ModelDiff() {}

  // renamesOverride gives the renames from the outside, for a return to an earlier version.
  public static ModelDiff between(
      Model running, Model target, Map<String, Map<String, String>> renamesOverride) {
    return between(running, target, renamesOverride, Map.of());
  }

  // sharedUnits are the units other running models declare, by name: a unit is one group of the
  // whole system, so a new model that names one shares it and keeps the label it already has.
  public static ModelDiff between(
      Model running,
      Model target,
      Map<String, Map<String, String>> renamesOverride,
      Map<String, Model.Unit> sharedUnits) {
    ModelDiff diff = new ModelDiff();
    diff.calendarsBefore = running == null ? Map.of() : running.calendars();
    diff.calendarsAfter = target.calendars();
    Map<String, Entity> before = running == null ? Map.of() : running.entities();
    Set<String> roles = new LinkedHashSet<>();
    if (running != null) {
      running.roles().forEach(role -> roles.add(role.name()));
    }
    target.roles().stream()
        .filter(role -> !roles.contains(role.name()))
        .forEach(
            role -> diff.changes.add(new Change(Level.SAFE, "ADD_ROLE", null, null, role.name())));
    if (running != null) {
      diff.dropNames(running, target);
    }
    if (running != null && !Objects.equals(running.label(), target.label())) {
      diff.changes.add(new Change(Level.SAFE, "CHANGE_LABEL", null, null, target.label()));
    }
    Set<String> units = new LinkedHashSet<>();
    if (running != null) {
      running.units().forEach(unit -> units.add(unit.name()));
    }
    target.units().stream()
        .filter(unit -> !units.contains(unit.name()))
        .forEach(
            unit -> {
              Model.Unit shared = sharedUnits.get(unit.name());
              if (shared == null) {
                diff.changes.add(new Change(Level.SAFE, "ADD_UNIT", null, null, unit.name()));
                return;
              }
              diff.changes.add(new Change(Level.SAFE, "SHARE_UNIT", null, null, unit.name()));
              if (!Objects.equals(shared.label(), unit.label())) {
                diff.changes.add(
                    new Change(
                        Level.SAFE,
                        "UNIT_LABEL_KEPT",
                        null,
                        null,
                        unit.name() + ": " + shared.label()));
              }
            });
    for (Entity entity : target.entities().values()) {
      Entity old = before.get(entity.name());
      if (old == null) {
        diff.changes.add(new Change(Level.SAFE, "ADD_ENTITY", entity.name(), null, null));
      } else {
        diff.compare(target, old, entity, renamesOverride.getOrDefault(entity.name(), Map.of()));
      }
    }
    for (Entity old : before.values()) {
      if (!target.entities().containsKey(old.name())) {
        diff.changes.add(
            new Change(
                Level.LOSS,
                "DROP_ENTITY",
                old.name(),
                null,
                "An entity cannot be renamed; its table, rows and attached files are removed"));
        diff.allowedDrops.add(target.schema() + "." + old.name());
        diff.touchedProcesses.add(old.name());
      }
    }
    diff.compareCalendars(before.values(), target.entities().values());
    diff.compareAgents(running, target);
    return diff;
  }

  // A role or a unit the model no longer declares. Keycloak keeps both and who holds them.
  private void dropNames(Model running, Model target) {
    Set<String> roles = target.roles().stream().map(Model.Role::name).collect(Collectors.toSet());
    running.roles().stream()
        .filter(role -> !roles.contains(role.name()))
        .forEach(role -> changes.add(new Change(Level.SAFE, "DROP_ROLE", null, null, role.name())));
    Set<String> units = target.units().stream().map(Model.Unit::name).collect(Collectors.toSet());
    running.units().stream()
        .filter(unit -> !units.contains(unit.name()))
        .forEach(unit -> changes.add(new Change(Level.SAFE, "DROP_UNIT", null, null, unit.name())));
  }

  // What agents may do moves for the lines of a record too. Opening an entity that has records
  // takes effect at once for the agents of everyone who reads it, so it needs accept.
  private void compareAgents(Model running, Model target) {
    List<String> opened = new ArrayList<>();
    List<String> prepared = new ArrayList<>();
    for (Entity entity : target.entities().values()) {
      Entity old = running == null ? null : running.entities().get(entity.name());
      AgentAccess was = old == null ? AgentAccess.NONE : running.agentAccess(old);
      AgentAccess now = target.agentAccess(entity);
      if (was == now) {
        continue;
      }
      boolean gives = now.compareTo(was) > 0;
      changes.add(
          new Change(
              gives && old != null ? Level.MIGRATION : Level.SAFE,
              gives ? "OPEN_AGENTS" : "CLOSE_AGENTS",
              entity.name(),
              null,
              was.key() + " → " + now.key()));
      if (was == AgentAccess.NONE) {
        opened.add(entity.name());
      }
      if (now == AgentAccess.PREPARE) {
        prepared.add(entity.name());
      }
    }
    if (!prepared.isEmpty()) {
      questions.add(
          "the agents of the people who read "
              + String.join(", ", prepared)
              + " can prepare new records, changes and steps; each waits until that person submits it");
    }
    if (opened.isEmpty()) {
      return;
    }
    questions.add(
        "the agents of the people who read "
            + String.join(", ", opened)
            + " can read them too; what they read goes to the AI service each person uses");
    for (String name : opened) {
      target.entities().get(name).fields().values().stream()
          .filter(field -> field.type() == FieldType.REFERENCE)
          .map(field -> target.entities().get(field.to()))
          .filter(to -> target.agentAccess(to) == AgentAccess.NONE)
          .map(Entity::name)
          .distinct()
          .forEach(
              to ->
                  questions.add(
                      name
                          + " points to "
                          + to
                          + ", which agents do not read; they see only its id"));
    }
  }

  // A calendar that no process uses, before or after, would otherwise change the model without a
  // line in the plan; one a process uses is reported with that process.
  private void compareCalendars(Collection<Entity> was, Collection<Entity> now) {
    Set<String> used = new LinkedHashSet<>();
    Stream.concat(was.stream(), now.stream())
        .map(Entity::process)
        .filter(Objects::nonNull)
        .map(Process::calendar)
        .filter(Objects::nonNull)
        .forEach(used::add);
    Set<String> names = new LinkedHashSet<>(calendarsBefore.keySet());
    names.addAll(calendarsAfter.keySet());
    for (String name : names) {
      if (!used.contains(name)
          && !Objects.equals(calendarsBefore.get(name), calendarsAfter.get(name))) {
        changes.add(new Change(Level.SAFE, "CHANGE_CALENDAR", null, null, name));
      }
    }
  }

  public Level level() {
    return changes.stream().map(Change::level).max(Comparator.naturalOrder()).orElse(Level.SAFE);
  }

  private void compare(Model target, Entity old, Entity entity, Map<String, String> override) {
    Map<String, String> renamed = new LinkedHashMap<>();
    for (Field field : entity.fields().values()) {
      String from = override.get(field.name());
      if (from == null
          && !old.fields().containsKey(field.name())
          && field.renamedFrom() != null
          && old.fields().containsKey(field.renamedFrom())) {
        from = field.renamedFrom();
      }
      if (from != null) {
        renamed.put(field.name(), from);
      }
    }
    if (!renamed.isEmpty()) {
      renames.put(entity.name(), renamed);
    }
    Set<String> kept = new LinkedHashSet<>(renamed.values());
    List<Field> added = new ArrayList<>();
    for (Field field : entity.fields().values()) {
      String from = renamed.get(field.name());
      Field before = old.fields().get(from != null ? from : field.name());
      if (before == null) {
        added.add(field);
        addField(entity, field);
        continue;
      }
      kept.add(before.name());
      if (from != null) {
        changes.add(
            new Change(
                Level.MIGRATION,
                "RENAME_FIELD",
                entity.name(),
                field.name(),
                "Renamed from " + from + "; rows are kept, callers of the old name break"));
      }
      changeField(entity, before, field);
    }
    List<Field> dropped =
        old.fields().values().stream().filter(field -> !kept.contains(field.name())).toList();
    for (Field field : dropped) {
      changes.add(
          new Change(
              Level.LOSS,
              "DROP_FIELD",
              entity.name(),
              field.name(),
              "The column and its values are removed"));
      allowedDrops.add(target.schema() + "." + entity.name() + "." + field.name());
      for (Field candidate : added) {
        if (candidate.type() == field.type()) {
          questions.add(
              "Is "
                  + entity.name()
                  + "."
                  + candidate.name()
                  + " a rename of "
                  + field.name()
                  + "? Then declare renamed_from: "
                  + field.name()
                  + " to keep the values");
        }
      }
    }
    compareRest(old, entity);
    if (old.process() != null
        && changes.stream().anyMatch(change -> entity.name().equals(change.entity()))) {
      touchedProcesses.add(entity.name());
    }
  }

  private void addField(Entity entity, Field field) {
    boolean code = field.type() == FieldType.CODE;
    boolean filled = field.required() && field.type() != FieldType.FILE;
    Level level = filled || code ? Level.MIGRATION : Level.SAFE;
    changes.add(
        new Change(
            level,
            "ADD_FIELD",
            entity.name(),
            field.name(),
            code ? "Existing records receive a code" : null));
    if (filled && (field.defaultValue() == null || field.dynamicDefault())) {
      checks.add(new RowCheck(entity.name(), field.name(), null, Rule.NEW_REQUIRED, List.of()));
    }
    if (field.requiredWhen() != null) {
      checks.add(new RowCheck(entity.name(), field.name(), null, Rule.REQUIRED_WHEN, List.of()));
    }
    // An empty field breaks no valid_when, but a calculated one is filled by the change.
    if (field.validWhen() != null && (field.formula() != null || field.rollup() != null)) {
      checks.add(new RowCheck(entity.name(), field.name(), null, Rule.VALID_WHEN, List.of()));
    }
  }

  private void changeField(Entity entity, Field before, Field field) {
    String name = field.name();
    if (before.type() != field.type()) {
      rejections.add(
          "Field "
              + entity.name()
              + "."
              + name
              + " changes its type from "
              + before.type().key()
              + " to "
              + field.type().key()
              + ", which is not supported; add a new field instead");
      return;
    }
    if (before.multiple() != field.multiple()) {
      rejections.add(
          "Field "
              + entity.name()
              + "."
              + name
              + " changes between one value and"
              + " several, which is not supported; add a new field instead");
      return;
    }
    if (field.type() == FieldType.REFERENCE && !Objects.equals(before.to(), field.to())) {
      rejections.add(
          "Field "
              + entity.name()
              + "."
              + name
              + " refers to another entity, which is"
              + " not supported; add a new field instead");
    }
    String column = before.name();
    if (field.type() == FieldType.CODE && !Objects.equals(before.format(), field.format())) {
      changes.add(new Change(Level.SAFE, "CHANGE_FORMAT", entity.name(), name, field.format()));
    }
    if (field.required() && !before.required() && field.type() == FieldType.FILE) {
      changes.add(new Change(Level.SAFE, "ADD_REQUIRED", entity.name(), name, null));
    } else if (field.required() && !before.required()) {
      changes.add(new Change(Level.MIGRATION, "ADD_REQUIRED", entity.name(), name, null));
      checks.add(new RowCheck(entity.name(), name, column, Rule.REQUIRED, List.of()));
    } else if (before.required() && !field.required()) {
      changes.add(new Change(Level.SAFE, "DROP_REQUIRED", entity.name(), name, null));
    }
    if (field.unique() && !before.unique()) {
      changes.add(new Change(Level.MIGRATION, "ADD_UNIQUE", entity.name(), name, null));
      checks.add(new RowCheck(entity.name(), name, column, Rule.UNIQUE, List.of()));
    } else if (before.unique() && !field.unique()) {
      changes.add(new Change(Level.SAFE, "DROP_UNIQUE", entity.name(), name, null));
    }
    if (!before.options().equals(field.options())) {
      boolean narrower = !field.options().containsAll(before.options());
      changes.add(
          new Change(
              narrower ? Level.MIGRATION : Level.SAFE,
              "CHANGE_OPTIONS",
              entity.name(),
              name,
              String.join(", ", field.options())));
      if (narrower) {
        checks.add(
            new RowCheck(
                entity.name(),
                name,
                column,
                field.multiple() ? Rule.ELEMENTS : Rule.OPTIONS,
                field.options()));
      }
    }
    compareBound(entity, before, field, column, true);
    compareBound(entity, before, field, column, false);
    if (!Objects.equals(before.pattern(), field.pattern())) {
      boolean added = field.pattern() != null;
      changes.add(
          new Change(
              added ? Level.MIGRATION : Level.SAFE,
              added ? "CHANGE_PATTERN" : "DROP_PATTERN",
              entity.name(),
              name,
              field.pattern()));
      if (added) {
        checks.add(
            new RowCheck(entity.name(), name, column, Rule.PATTERN, List.of(field.pattern())));
      }
    }
    if (!Objects.equals(before.requiredWhen(), field.requiredWhen())) {
      boolean added = field.requiredWhen() != null;
      changes.add(
          new Change(
              added ? Level.MIGRATION : Level.SAFE,
              added ? "CHANGE_REQUIRED_WHEN" : "DROP_REQUIRED_WHEN",
              entity.name(),
              name,
              null));
      if (added) {
        checks.add(new RowCheck(entity.name(), name, column, Rule.REQUIRED_WHEN, List.of()));
      }
    }
    if (!Objects.equals(before.validWhen(), field.validWhen())) {
      boolean added = field.validWhen() != null;
      changes.add(
          new Change(
              added ? Level.MIGRATION : Level.SAFE,
              added ? "CHANGE_VALID_WHEN" : "DROP_VALID_WHEN",
              entity.name(),
              name,
              null));
      if (added) {
        checks.add(new RowCheck(entity.name(), name, column, Rule.VALID_WHEN, List.of()));
      }
    }
    if (!Objects.equals(before.formula(), field.formula())) {
      boolean added = field.formula() != null;
      changes.add(
          new Change(
              added ? Level.MIGRATION : Level.SAFE,
              added ? "CHANGE_FORMULA" : "DROP_FORMULA",
              entity.name(),
              name,
              field.formula() == null ? null : field.formula().text()));
    }
    if (!Objects.equals(before.rollup(), field.rollup())) {
      boolean added = field.rollup() != null;
      changes.add(
          new Change(
              added ? Level.MIGRATION : Level.SAFE,
              added ? "CHANGE_ROLLUP" : "DROP_ROLLUP",
              entity.name(),
              name,
              field.rollup() == null ? null : field.rollup().text()));
    }
    if (!Objects.equals(before.copy(), field.copy())) {
      boolean added = field.copy() != null;
      changes.add(
          new Change(
              Level.SAFE,
              added ? "CHANGE_COPY" : "DROP_COPY",
              entity.name(),
              name,
              field.copy() == null ? null : field.copy().text()));
    }
    compareFilledBy(entity, before, field);
    if (before.fromMyUnits() != field.fromMyUnits()) {
      boolean opened = before.fromMyUnits();
      changes.add(
          new Change(
              opened ? Level.MIGRATION : Level.SAFE,
              opened ? "DROP_FROM_MY_UNITS" : "CHANGE_FROM_MY_UNITS",
              entity.name(),
              name,
              null));
      if (opened) {
        questions.add(
            "field "
                + entity.name()
                + "."
                + name
                + " takes any unit again; applying lets everyone who writes it pick a unit they"
                + " do not belong to");
      }
    }
    if (!Objects.equals(before.label(), field.label())) {
      changes.add(new Change(Level.SAFE, "CHANGE_LABEL", entity.name(), name, field.label()));
    }
    if (!Objects.equals(before.defaultValue(), field.defaultValue())) {
      changes.add(new Change(Level.SAFE, "CHANGE_DEFAULT", entity.name(), name, null));
    }
  }

  // A lower or upper bound: lifting it applies at once, adding or tightening it needs the rows to
  // fit.
  private void compareBound(
      Entity entity, Field before, Field field, String column, boolean lower) {
    String was = lower ? before.min() : before.max();
    String now = lower ? field.min() : field.max();
    if (Objects.equals(was, now)) {
      return;
    }
    String kind = (now == null ? "DROP_" : "CHANGE_") + (lower ? "MIN" : "MAX");
    boolean tighter = now != null && (was == null || stricter(field, was, now, lower));
    changes.add(
        new Change(tighter ? Level.MIGRATION : Level.SAFE, kind, entity.name(), field.name(), now));
    if (tighter) {
      checks.add(
          new RowCheck(
              entity.name(), field.name(), column, lower ? Rule.MIN : Rule.MAX, List.of(now)));
    }
  }

  private static boolean stricter(Field field, String was, String now, boolean lower) {
    int order =
        field.type() == FieldType.DATE
            ? java.time.LocalDate.parse(now).compareTo(java.time.LocalDate.parse(was))
            : new java.math.BigDecimal(now).compareTo(new java.math.BigDecimal(was));
    return lower ? order > 0 : order < 0;
  }

  // No roles means every role that writes the entity fills the field. Naming fewer roles takes the
  // field from people, which is SAFE; opening it or naming a new role gives it to everyone who
  // holds
  // that role at once, so it needs accept.
  private void compareFilledBy(Entity entity, Field before, Field field) {
    if (Objects.equals(before.filledBy(), field.filledBy())) {
      return;
    }
    boolean opens = field.filledBy().isEmpty();
    boolean adds =
        !opens && !before.filledBy().isEmpty() && !before.filledBy().containsAll(field.filledBy());
    boolean gives = opens || adds;
    changes.add(
        new Change(
            gives ? Level.MIGRATION : Level.SAFE,
            opens ? "DROP_FILLED_BY" : "CHANGE_FILLED_BY",
            entity.name(),
            field.name(),
            opens ? null : String.join(", ", field.filledBy())));
    if (gives) {
      questions.add(
          "field "
              + entity.name()
              + "."
              + field.name()
              + " is filled by more roles; applying lets everyone who holds them fill it at once");
    }
  }

  // One change per role whose level moved, named by what it does to the rows the role reaches. No
  // data moves and the access is read from the model at run time, so a change is SAFE unless it
  // gives a role more: that takes effect for everyone who holds the role, so it needs accept.
  private void compareAccess(Entity old, Entity entity) {
    Set<String> roles = new LinkedHashSet<>(old.access().keySet());
    roles.addAll(entity.access().keySet());
    for (String role : roles) {
      Scope was = old.access().get(role);
      Scope now = entity.access().get(role);
      if (was == now) {
        continue;
      }
      String kind =
          was == null ? "GRANT_ACCESS" : now == null ? "REVOKE_ACCESS" : accessKind(was, now);
      String detail =
          role
              + ": "
              + (was == null ? "none" : was.key())
              + " → "
              + (now == null ? "none" : now.key());
      boolean gives = "GRANT_ACCESS".equals(kind) || "WIDEN_ACCESS".equals(kind);
      changes.add(
          new Change(gives ? Level.MIGRATION : Level.SAFE, kind, entity.name(), null, detail));
      if (gives) {
        questions.add(
            "role "
                + role
                + " gets wider access to "
                + entity.name()
                + " ("
                + detail.substring(role.length() + 2)
                + "); applying gives it at once to everyone who holds the role");
      }
    }
  }

  // The levels do not form a line, so they are compared on two counts: how many rows the role
  // reaches (own and assigned, then unit, then all and read) and whether it may write. Gaining on
  // either count without losing on the other widens the access, the reverse narrows it, and a move
  // that gains on one and loses on the other, or on neither, is only reported as a change.
  private static String accessKind(Scope was, Scope now) {
    boolean gains = reach(now) > reach(was) || (writes(now) && !writes(was));
    boolean loses = reach(now) < reach(was) || (!writes(now) && writes(was));
    return gains == loses ? "CHANGE_ACCESS" : gains ? "WIDEN_ACCESS" : "NARROW_ACCESS";
  }

  private static int reach(Scope scope) {
    return switch (scope) {
      case OWN, ASSIGNED -> 1;
      case UNIT -> 2;
      case ALL, READ -> 3;
    };
  }

  private static boolean writes(Scope scope) {
    return scope != Scope.READ;
  }

  // A key of several fields that is new needs the rows to hold no two with the same values; one
  // that is gone applies at once.
  private void compareUniques(Entity old, Entity entity) {
    Map<String, String> renamed = renames.getOrDefault(entity.name(), Map.of());
    for (List<String> key : entity.uniques()) {
      List<String> was = key.stream().map(name -> renamed.getOrDefault(name, name)).toList();
      if (old.uniques().stream()
          .noneMatch(other -> new HashSet<>(other).equals(new HashSet<>(was)))) {
        changes.add(
            new Change(
                Level.MIGRATION,
                "ADD_UNIQUE_KEY",
                entity.name(),
                key.get(0),
                String.join(", ", key)));
        checks.add(new RowCheck(entity.name(), key.get(0), null, Rule.UNIQUE_KEY, key));
      }
    }
    for (List<String> key : old.uniques()) {
      boolean kept =
          entity.uniques().stream()
              .anyMatch(
                  other ->
                      new HashSet<>(
                              other.stream().map(name -> renamed.getOrDefault(name, name)).toList())
                          .equals(new HashSet<>(key)));
      if (!kept) {
        changes.add(
            new Change(
                Level.SAFE, "DROP_UNIQUE_KEY", entity.name(), key.get(0), String.join(", ", key)));
      }
    }
  }

  private void compareRest(Entity old, Entity entity) {
    compareAccess(old, entity);
    if (!Objects.equals(old.ownerVia(), entity.ownerVia())) {
      changes.add(new Change(Level.SAFE, "CHANGE_OWNER_VIA", entity.name(), null, null));
    }
    compareUniques(old, entity);
    if (old.addsAfterClose() != entity.addsAfterClose()) {
      changes.add(new Change(Level.SAFE, "CHANGE_AFTER_CLOSE", entity.name(), null, null));
    }
    if (!Objects.equals(old.label(), entity.label())) {
      changes.add(new Change(Level.SAFE, "CHANGE_LABEL", entity.name(), null, entity.label()));
    }
    if (!Objects.equals(old.ui(), entity.ui())) {
      changes.add(new Change(Level.SAFE, "CHANGE_UI", entity.name(), null, null));
    }
    if (!old.documents().equals(entity.documents())) {
      changes.add(new Change(Level.SAFE, "CHANGE_DOCUMENTS", entity.name(), null, null));
    }
    if (!old.aiTasks().equals(entity.aiTasks())) {
      changes.add(new Change(Level.SAFE, "CHANGE_AI_TASKS", entity.name(), null, null));
    }
    Process before = old.process();
    Process after = entity.process();
    if (before == null && after == null) {
      return;
    }
    if (before == null || after == null) {
      checks.add(new RowCheck(entity.name(), null, null, Rule.REQUIRED, List.of()));
      changes.add(
          new Change(
              Level.MIGRATION,
              after == null ? "DROP_PROCESS" : "ADD_PROCESS",
              entity.name(),
              null,
              "Only for an entity without rows"));
      return;
    }
    if (before.family() != null
        && after.family() != null
        && !before.family().equals(after.family())) {
      rejections.add(
          "Entity "
              + entity.name()
              + " changes its process family, which is not"
              + " supported yet");
    }
    if (!before.handlers().equals(after.handlers())) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_HANDLER",
              entity.name(),
              null,
              String.join(", ", after.handlers())));
    }
    if (!before.editableIn().equals(after.editableIn())) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_EDITABLE_IN",
              entity.name(),
              null,
              after.editableIn().isEmpty()
                  ? "every open state"
                  : String.join(", ", after.editableIn())));
    }
    compareFlow(entity, before, after);
    if (before.allowSelfDecision() != after.allowSelfDecision()) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_SELF_DECISION",
              entity.name(),
              null,
              String.valueOf(after.allowSelfDecision())));
    }
    if (!Objects.equals(before.after(), after.after())) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_COMPLETION",
              entity.name(),
              null,
              String.join(", ", after.after().keySet())));
    }
    if (!Objects.equals(before.booking(), after.booking())) {
      changes.add(new Change(Level.SAFE, "CHANGE_BOOKING", entity.name(), null, null));
    }
    if (!Objects.equals(before.deadline(), after.deadline())
        || before.deadlineInDays() != after.deadlineInDays()
        || !before.due().equals(after.due())) {
      changes.add(new Change(Level.SAFE, "CHANGE_DEADLINE", entity.name(), null, describe(after)));
    }
    if (!Objects.equals(before.calendar(), after.calendar())
        || (after.calendar() != null
            && !Objects.equals(
                calendarsBefore.get(after.calendar()), calendarsAfter.get(after.calendar())))) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_CALENDAR",
              entity.name(),
              null,
              after.calendar() == null ? "none" : after.calendar()));
    }
    if (!Objects.equals(before.escalations(), after.escalations())) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_ESCALATION",
              entity.name(),
              null,
              after.escalations().isEmpty() ? "none" : String.valueOf(after.escalations().size())));
    }
    if (!Objects.equals(before.autoClose(), after.autoClose())
        || !Objects.equals(before.autoCloseAction(), after.autoCloseAction())) {
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_AUTO_CLOSE",
              entity.name(),
              null,
              after.autoClose() == null ? "none" : after.autoClose().toString()));
    }
  }

  // The states and actions of a process. A change of the steps reaches the records created after
  // it; the records that are open finish the steps they started with. Labels, the roles of an
  // action and the fields it requires apply at once.
  private void compareFlow(Entity entity, Process before, Process after) {
    ProcessFamily was = before.definition();
    ProcessFamily now = after.definition();
    if (!was.sameFlowAs(now)) {
      changes.add(
          new Change(Level.SAFE, "CHANGE_FLOW", entity.name(), null, flowSummary(was, now)));
    } else if (!was.equals(now)) {
      List<String> details = new ArrayList<>();
      for (ProcessFamily.Action action : now.actions()) {
        was.action(action.name())
            .ifPresent(earlier -> compareAction(entity, earlier, action, details));
      }
      changes.add(
          new Change(
              Level.SAFE,
              "CHANGE_ACTIONS",
              entity.name(),
              null,
              details.isEmpty() ? null : String.join("; ", details)));
    }
  }

  // What changed in one action whose steps stayed the same, as "name: what, what". A field that the
  // action newly requires is kept in requireGains for the plan to count the records it stops.
  private void compareAction(
      Entity entity,
      ProcessFamily.Action before,
      ProcessFamily.Action after,
      List<String> details) {
    if (before.equals(after)) {
      return;
    }
    List<String> parts = new ArrayList<>();
    if (!Objects.equals(before.label(), after.label())) {
      parts.add("label");
    }
    if (!before.roles().equals(after.roles())) {
      parts.add("roles " + before.roles() + " -> " + after.roles());
    }
    if (before.needsNote() != after.needsNote()) {
      parts.add(after.needsNote() ? "needs_note added" : "needs_note removed");
    }
    List<String> added =
        after.require().stream().filter(f -> !before.require().contains(f)).toList();
    List<String> removed =
        before.require().stream().filter(f -> !after.require().contains(f)).toList();
    if (!added.isEmpty()) {
      parts.add("require +" + String.join(", +", added));
      requireGains.add(new RequireGain(entity.name(), after.name(), after.from(), added));
    }
    if (!removed.isEmpty()) {
      parts.add("require -" + String.join(", -", removed));
    }
    if (!Objects.equals(before.check(), after.check())) {
      parts.add("check");
    }
    if (!Objects.equals(before.byField(), after.byField())) {
      parts.add("by_field " + before.byField() + " -> " + after.byField());
    }
    if (!before.approvals().equals(after.approvals())) {
      parts.add("approvals " + before.approvals() + " -> " + after.approvals());
    }
    if (!parts.isEmpty()) {
      details.add(after.name() + ": " + String.join(", ", parts));
    }
  }

  private static String flowSummary(ProcessFamily was, ProcessFamily now) {
    List<String> parts = new ArrayList<>();
    Set<String> oldStates =
        was.states().stream()
            .map(ProcessFamily.State::name)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> newStates =
        now.states().stream()
            .map(ProcessFamily.State::name)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> oldActions =
        was.actions().stream()
            .map(ProcessFamily.Action::name)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    Set<String> newActions =
        now.actions().stream()
            .map(ProcessFamily.Action::name)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    addDelta(parts, "states", oldStates, newStates);
    addDelta(parts, "actions", oldActions, newActions);
    return parts.isEmpty() ? "steps of existing actions" : String.join("; ", parts);
  }

  private static void addDelta(
      List<String> parts, String what, Set<String> before, Set<String> after) {
    List<String> added = after.stream().filter(name -> !before.contains(name)).toList();
    List<String> removed = before.stream().filter(name -> !after.contains(name)).toList();
    if (!added.isEmpty()) {
      parts.add(what + " added: " + String.join(", ", added));
    }
    if (!removed.isEmpty()) {
      parts.add(what + " removed: " + String.join(", ", removed));
    }
  }

  // The deadline of a process in one line.
  private static String describe(Model.Process process) {
    List<String> parts = new ArrayList<>();
    if (process.deadline() != null) {
      parts.add(process.deadline().toString());
    }
    if (process.due().by() != null) {
      parts.add("by " + process.due().by());
    }
    process.due().at().forEach((state, field) -> parts.add(state + " at " + field));
    return parts.isEmpty() ? "none" : String.join(", ", parts);
  }
}
