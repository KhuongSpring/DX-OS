// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import HaUI.ImplSolution.dxos.engine.apply.ModelDiff.Change;
import HaUI.ImplSolution.dxos.model.Completion;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.ModelLinks;
import HaUI.ImplSolution.dxos.model.ModelLinks.Link;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Action;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Comparison;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Condition;
import HaUI.ImplSolution.dxos.model.ProcessFamily.FieldRef;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Group;
import HaUI.ImplSolution.dxos.model.Scope;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// Who and what the changes of a model reach, by the rules of BANG_LUAT_LAN.md. A record that breaks
// a new rule is reported by the plan itself, so nothing here says that something must be fixed.
public final class ModelEffects {

  // REVIEW: it still runs, but a decision or a right is different. NOTICE: somebody sees it
  // differently. UNRATED: the change has no rule yet.
  public enum Weight {
    REVIEW,
    NOTICE,
    UNRATED
  }

  // change and source say why: the kind of the model change and what it changed. via is the key of
  // the model file that ties the target to the source, when one does.
  public record Affected(
      Weight level,
      String change,
      String source,
      String target,
      String entity,
      String name,
      String via) {}

  // Something that may read the model from outside it, which the model file cannot describe.
  public record Unseen(String kind, String name) {}

  public record Report(List<Affected> affected, List<Unseen> unseen) {

    // The plan still stands when its effects cannot be worked out, and says so.
    static final Report FAILED = new Report(List.of(), List.of(new Unseen("failed", null)));
  }

  private static final Set<String> NO_EFFECT =
      Set.of(
          "ADD_ENTITY",
          "ADD_ROLE",
          "ADD_UNIT",
          "SHARE_UNIT",
          "DROP_UNIQUE",
          "DROP_UNIQUE_KEY",
          "CHANGE_UI",
          "CHANGE_DOCUMENTS",
          "CHANGE_AI_TASKS",
          "CHANGE_LABEL",
          "REPAIR_SCHEMA",
          "REPAIR_CLIENT",
          "REPAIR_ROLE",
          "REPAIR_UNIT");

  // Keys whose value is calculated from what they name.
  private static final Set<String> DERIVED =
      Set.of("fields.formula", "fields.rollup", "fields.copy");

  // Keys that decide something with what they name.
  private static final Set<String> DECIDING =
      Set.of(
          "fields.required_when",
          "fields.valid_when",
          "process.actions.when",
          "process.actions.by_field",
          "process.actions.approvals",
          "process.deadline.by",
          "process.due_at",
          "process.booking.resource",
          "process.booking.starts",
          "process.booking.ends",
          "process.after.user",
          "process.after.group_from",
          "owner_via");

  // A name in a formula, which its functions are not.
  private static final Pattern FORMULA_NAME = Pattern.compile("\\b[a-z][a-z0-9_]*+(?! *\\()");

  private final Model before;
  private final Model after;
  private final Map<String, Map<String, String>> renames;
  private final List<Link> links;
  private final List<Link> formerLinks;
  private final Map<List<String>, Affected> found = new LinkedHashMap<>();
  private Change change;

  private ModelEffects(Model before, Model after, Map<String, Map<String, String>> renames) {
    this.before = before;
    this.after = after;
    this.renames = renames;
    this.links = ModelLinks.of(after);
    this.formerLinks = ModelLinks.of(before);
  }

  // apps are the applications registered for the model, null when they could not be listed;
  // shared are the units other models declare.
  static List<Unseen> unseen(Model before, Model after, List<String> apps, Set<String> shared) {
    Set<Unseen> unseen = new LinkedHashSet<>();
    for (Model model : List.of(before, after)) {
      if (model.webhook() != null) {
        unseen.add(new Unseen("webhook", model.webhook()));
      }
      model.entities().values().stream()
          .filter(entity -> entity.process() != null)
          .flatMap(entity -> entity.process().definition().actions().stream())
          .filter(action -> action.check() != null)
          .forEach(action -> unseen.add(new Unseen("check", action.check())));
    }
    if (apps == null) {
      unseen.add(new Unseen("apps", null));
    } else {
      apps.forEach(app -> unseen.add(new Unseen("app", app)));
    }
    Stream.concat(before.units().stream(), after.units().stream())
        .filter(unit -> shared.contains(unit.name()))
        .forEach(unit -> unseen.add(new Unseen("unit", unit.name())));
    unseen.add(new Unseen("outside", null));
    return List.copyOf(unseen);
  }

  // Each target once, with the strongest level any change gives it; those to read again first.
  public static List<Affected> of(Model before, Model after, ModelDiff diff) {
    if (before == null) {
      return List.of();
    }
    ModelEffects effects = new ModelEffects(before, after, diff.renames);
    diff.changes.forEach(effects::follow);
    return effects.found.values().stream().sorted(Comparator.comparing(Affected::level)).toList();
  }

  private void follow(Change next) {
    change = next;
    String kind = change.kind();
    if (NO_EFFECT.contains(kind)) {
      return;
    }
    String name = change.field();
    Entity entity = change.entity() == null ? null : after.entities().get(change.entity());
    Entity former = change.entity() == null ? null : before.entities().get(change.entity());
    switch (kind) {
      case "ADD_FIELD" -> {
        if (entity.fields().get(name).required()) {
          writers(entity, name);
        }
      }
      case "DROP_FIELD" -> gone(change.entity(), name);
      case "RENAME_FIELD" -> gone(change.entity(), formerName(change.entity(), name));
      case "ADD_REQUIRED",
          "ADD_UNIQUE",
          "DROP_VALID_WHEN",
          "CHANGE_MIN",
          "DROP_MIN",
          "CHANGE_MAX",
          "DROP_MAX",
          "CHANGE_PATTERN",
          "DROP_PATTERN",
          "CHANGE_FROM_MY_UNITS" ->
          writers(entity, name);
      // Every field of the key is typed, and each may have writers of its own.
      case "ADD_UNIQUE_KEY" -> {
        for (String field : change.detail().split(", ")) {
          writers(entity, field);
        }
      }
      case "DROP_REQUIRED", "DROP_REQUIRED_WHEN" -> emptied(entity.name(), name);
      case "CHANGE_REQUIRED_WHEN", "CHANGE_VALID_WHEN" -> condition(former, entity, name);
      case "CHANGE_OPTIONS" -> readers(entity.name(), name);
      case "CHANGE_FORMAT" -> printed(entity.name(), name);
      case "CHANGE_FORMULA", "CHANGE_ROLLUP", "CHANGE_COPY" -> {
        if (!sameSource(former, entity, name)) {
          readers(entity.name(), name);
        }
      }
      case "DROP_FORMULA", "DROP_ROLLUP", "DROP_COPY" -> {
        readers(entity.name(), name);
        writers(entity, name);
      }
      case "CHANGE_DEFAULT" -> deciders(entity.name(), name, Weight.NOTICE);
      case "CHANGE_FILLED_BY", "DROP_FILLED_BY" -> filledBy(former, entity, name);
      case "DROP_FROM_MY_UNITS" -> {
        writers(entity, name);
        // Rows are shared by unit through this field, so another unit may now reach them.
        if (entity.unitField().filter(field -> field.name().equals(name)).isPresent()
            && entity.access().containsValue(Scope.UNIT)) {
          add(Weight.REVIEW, "field", entity.name(), name, null);
          entity.access().entrySet().stream()
              .filter(grant -> grant.getValue() == Scope.UNIT)
              .forEach(grant -> role(Weight.NOTICE, grant.getKey()));
        }
      }
      case "DROP_ENTITY" -> dropped(change.entity());
      case "CHANGE_OWNER_VIA" -> {
        owners(before, former);
        owners(after, entity);
      }
      case "CHANGE_AFTER_CLOSE" -> writers(entity, null);
      case "GRANT_ACCESS", "WIDEN_ACCESS", "REVOKE_ACCESS", "NARROW_ACCESS", "CHANGE_ACCESS" ->
          access(entity);
      case "OPEN_AGENTS", "CLOSE_AGENTS" ->
          entity.access().keySet().forEach(role -> role(Weight.NOTICE, role));
      case "CHANGE_FLOW", "CHANGE_ACTIONS" -> actions(former, entity);
      case "CHANGE_HANDLER" -> handlersChanged(former, entity);
      case "CHANGE_EDITABLE_IN" -> editableIn(former, entity);
      case "CHANGE_SELF_DECISION" -> {
        boolean opens = entity.process().allowSelfDecision();
        add(opens ? Weight.REVIEW : Weight.NOTICE, "process", entity.name(), null, null);
        entity.process().definition().actions().forEach(action -> takers(entity, action));
      }
      case "CHANGE_COMPLETION" -> completions(former, entity);
      case "CHANGE_BOOKING" -> {
        add(Weight.REVIEW, "booking", entity.name(), null, null);
        writers(entity, null);
      }
      case "CHANGE_DEADLINE" -> {
        handlers(entity);
        escalatedTo(entity);
      }
      case "CHANGE_CALENDAR" -> {
        // A calendar that no process uses has no record type.
        if (entity != null) {
          handlers(entity);
        }
      }
      case "CHANGE_ESCALATION" -> {
        escalatedTo(former);
        escalatedTo(entity);
      }
      case "CHANGE_AUTO_CLOSE" -> {
        handlers(entity);
        add(Weight.NOTICE, "submitter", entity.name(), null, null);
      }
      case "ADD_PROCESS", "DROP_PROCESS" -> lines(entity.name());
      case "DROP_ROLE" -> role(Weight.NOTICE, change.detail());
      case "DROP_UNIT", "UNIT_LABEL_KEPT" ->
          add(Weight.NOTICE, "unit", null, change.detail().split(":")[0], null);
      default -> add(Weight.UNRATED, "change", change.entity(), name, null);
    }
  }

  // The places that read the field, and on through the values calculated from it: one that decides
  // something is to be read again, one that only shows or takes the value is news.
  private void readers(String entity, String field) {
    walk(entity, field, Weight.REVIEW, true, true, new HashSet<>());
  }

  // An empty value meets no comparison, which matters only where something is decided.
  private void emptied(String entity, String field) {
    walk(entity, field, Weight.REVIEW, true, false, new HashSet<>());
  }

  private void deciders(String entity, String field, Weight level) {
    walk(entity, field, level, false, false, new HashSet<>());
  }

  private void walk(
      String entity,
      String field,
      Weight deciding,
      boolean calculated,
      boolean shown,
      Set<String> seen) {
    if (!seen.add(entity + "." + field)) {
      return;
    }
    for (Link link : links) {
      if (!reads(link, entity, field)) {
        continue;
      }
      if (DERIVED.contains(key(link))) {
        if (calculated) {
          add(Weight.NOTICE, "field", link.fromEntity(), link.from(), link.key());
        }
        walk(link.fromEntity(), link.from(), deciding, calculated, shown, seen);
      } else if (DECIDING.contains(key(link))) {
        add(deciding, link);
      } else if (shown) {
        add(Weight.NOTICE, link);
      }
    }
  }

  private void printed(String entity, String field) {
    links.stream()
        .filter(link -> reads(link, entity, field) && key(link).startsWith("documents."))
        .forEach(link -> add(Weight.NOTICE, link));
  }

  private void condition(Entity former, Entity entity, String name) {
    Field old = former.fields().get(formerName(entity.name(), name));
    Field field = entity.fields().get(name);
    boolean required = "CHANGE_REQUIRED_WHEN".equals(change.kind());
    Condition was = required ? old.requiredWhen() : old.validWhen();
    Condition now = required ? field.requiredWhen() : field.validWhen();
    // Renaming a field the condition reads changes its words and nothing else.
    if (was != null && renamed(was, entity.name()).equals(now)) {
      return;
    }
    writers(entity, name);
    if (required && was != null) {
      emptied(entity.name(), name);
    }
  }

  private static boolean reads(Link link, String entity, String field) {
    return link.kind() == ModelLinks.Kind.FIELD
        && entity.equals(link.entity())
        && field.equals(link.name());
  }

  // A name that is gone was already taken out of the new file, or the file would be refused.
  private void gone(String entity, String field) {
    formerLinks.stream()
        .filter(link -> reads(link, entity, field))
        .forEach(link -> add(Weight.NOTICE, link));
  }

  private void dropped(String entity) {
    formerLinks.stream()
        .filter(link -> link.kind() == ModelLinks.Kind.ENTITY && entity.equals(link.name()))
        .filter(link -> after.entities().containsKey(link.fromEntity()))
        .forEach(link -> add(Weight.NOTICE, link));
  }

  private void writers(Entity entity, String field) {
    List<String> named = field == null ? List.of() : entity.fields().get(field).filledBy();
    typists(entity, named).forEach(role -> role(Weight.NOTICE, role));
  }

  // The roles a field names, or every role that writes the record when it names none.
  private static Set<String> typists(Entity entity, List<String> named) {
    if (!named.isEmpty()) {
      return new LinkedHashSet<>(named);
    }
    return entity.access().entrySet().stream()
        .filter(entry -> entry.getValue() != Scope.READ)
        .map(Map.Entry::getKey)
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  private void filledBy(Entity former, Entity entity, String name) {
    Set<String> was =
        typists(former, former.fields().get(formerName(entity.name(), name)).filledBy());
    Set<String> now = typists(entity, entity.fields().get(name).filledBy());
    now.stream().filter(r -> !was.contains(r)).forEach(r -> role(Weight.NOTICE, r));
    Set<String> lost = new LinkedHashSet<>(was);
    lost.removeAll(now);
    lost.forEach(r -> role(Weight.NOTICE, r));
    if (!was.containsAll(now)) {
      deciders(entity.name(), name, Weight.REVIEW);
    }
    if (entity.process() != null) {
      entity.process().definition().actions().stream()
          .filter(action -> action.require().contains(name))
          .filter(action -> rolesOf(entity.process(), action).stream().anyMatch(lost::contains))
          .forEach(action -> add(Weight.REVIEW, "action", entity.name(), action.name(), null));
    }
  }

  // Rows taken from a parent record are reached by those who reach the parent.
  private void owners(Model model, Entity entity) {
    entity.access().keySet().forEach(role -> role(Weight.NOTICE, role));
    if (entity.ownerVia() != null) {
      String parent = entity.fields().get(entity.ownerVia()).to();
      model.entities().get(parent).access().keySet().forEach(role -> role(Weight.NOTICE, role));
    }
  }

  private void access(Entity entity) {
    String role = change.detail().substring(0, change.detail().indexOf(':'));
    role(Weight.NOTICE, role);
    if ("GRANT_ACCESS".equals(change.kind()) || "WIDEN_ACCESS".equals(change.kind())) {
      return;
    }
    // A form offers the records a role reads in the field that points to them.
    for (Link link : links) {
      if ("fields.to".equals(key(link))
          && entity.name().equals(link.name())
          && after.entities().get(link.fromEntity()).access().containsKey(role)) {
        add(Weight.NOTICE, link);
      }
    }
  }

  private void actions(Entity former, Entity entity) {
    ProcessFamily was = former.process().definition();
    ProcessFamily now = entity.process().definition();
    Set<String> names = new LinkedHashSet<>();
    now.actions().forEach(action -> names.add(action.name()));
    was.actions().forEach(action -> names.add(action.name()));
    for (String name : names) {
      Action old = was.action(name).orElse(null);
      Action action = now.action(name).orElse(null);
      if (old == null || action == null) {
        Action one = old == null ? action : old;
        takers(old == null ? entity : former, one);
        add(Weight.NOTICE, "action", entity.name(), name, null);
        Condition reads = old == null ? action.when() : renamed(old.when(), entity.name());
        siblings(entity, one.from(), name, fields(reads));
      } else {
        compare(former, entity, old, action);
      }
    }
    was.states().stream()
        .filter(state -> now.states().stream().noneMatch(s -> s.name().equals(state.name())))
        .forEach(
            state ->
                formerLinks.stream()
                    .filter(link -> link.kind() == ModelLinks.Kind.STATE)
                    .filter(link -> entity.name().equals(link.entity()))
                    .filter(link -> state.name().equals(link.name()))
                    .forEach(link -> add(Weight.NOTICE, link)));
  }

  private void compare(Entity former, Entity entity, Action old, Action action) {
    String on = entity.name();
    String name = action.name();
    List<String> wasRoles = rolesOf(former.process(), old);
    List<String> roles = rolesOf(entity.process(), action);
    Condition wasWhen = renamed(old.when(), on);
    boolean moved =
        !old.from().equals(action.from())
            || !old.to().equals(action.to())
            || old.by() != action.by()
            || !Objects.equals(wasWhen, action.when());
    boolean otherwise =
        old.needsNote() != action.needsNote()
            || !Objects.equals(old.check(), action.check())
            || !renamedAll(old.require(), on).equals(action.require());
    if (moved || otherwise) {
      takers(entity, action);
      add(Weight.NOTICE, "action", on, name, null);
    }
    // A change to one branch is a reason to read the others.
    if (moved) {
      Set<String> read = fields(wasWhen);
      read.addAll(fields(action.when()));
      List<String> from = new ArrayList<>(old.from());
      from.addAll(action.from());
      siblings(entity, from, name, read);
    }
    roleChanges(on, name, wasRoles, roles);
    // The decision passes between a role and the submitter.
    if (old.by() != action.by()) {
      takers(former, old);
      add(Weight.REVIEW, "action", on, name, null);
    }
    renamedAll(old.require(), on).stream()
        .filter(field -> !action.require().contains(field))
        .filter(field -> entity.fields().containsKey(field))
        .forEach(field -> emptied(on, field));
    // Who decides: naming a field narrows it, any other move lets somebody new in.
    String wasBy = newName(old.byField(), on);
    if (!Objects.equals(wasBy, action.byField())) {
      roles.forEach(r -> role(Weight.NOTICE, r));
      add(wasBy == null ? Weight.NOTICE : Weight.REVIEW, "action", on, name, null);
    }
    if (!renamedAll(old.approvals(), on).equals(action.approvals())) {
      roles.forEach(r -> role(Weight.NOTICE, r));
      add(Weight.REVIEW, "action", on, name, null);
    }
  }

  private void roleChanges(String entity, String action, List<String> was, List<String> now) {
    for (String role : now) {
      if (!was.contains(role)) {
        role(Weight.NOTICE, role);
        add(Weight.REVIEW, "action", entity, action, null);
      }
    }
    was.stream().filter(r -> !now.contains(r)).forEach(r -> role(Weight.NOTICE, r));
  }

  // An action without roles of its own is for the handlers, so a new handler may take it.
  private void handlersChanged(Entity former, Entity entity) {
    List<String> was = former.process().handlers();
    List<String> now = entity.process().handlers();
    Stream.concat(was.stream(), now.stream())
        .filter(r -> !was.contains(r) || !now.contains(r))
        .forEach(r -> role(Weight.NOTICE, r));
    for (Action action : entity.process().definition().actions()) {
      former
          .process()
          .definition()
          .action(action.name())
          .ifPresent(
              old ->
                  roleChanges(
                      entity.name(),
                      action.name(),
                      rolesOf(former.process(), old),
                      rolesOf(entity.process(), action)));
    }
  }

  // The other actions from the same states that branch on the same fields.
  private void siblings(Entity entity, List<String> from, String changed, Set<String> read) {
    entity.process().definition().actions().stream()
        .filter(action -> !action.name().equals(changed))
        .filter(action -> action.from().stream().anyMatch(from::contains))
        .filter(action -> action.when() != null)
        .filter(action -> action.when().fields().stream().anyMatch(read::contains))
        .forEach(
            action ->
                add(
                    Weight.REVIEW,
                    "action",
                    entity.name(),
                    action.name(),
                    "entities.process.actions.when"));
  }

  private static Set<String> fields(Condition condition) {
    return condition == null ? new LinkedHashSet<>() : new LinkedHashSet<>(condition.fields());
  }

  private void takers(Entity entity, Action action) {
    if (action.by() == ProcessFamily.Actor.OWNER) {
      add(Weight.NOTICE, "submitter", entity.name(), null, null);
    } else {
      rolesOf(entity.process(), action).forEach(r -> role(Weight.NOTICE, r));
    }
  }

  private static List<String> rolesOf(Model.Process process, Action action) {
    if (action.by() != ProcessFamily.Actor.HANDLER) {
      return List.of();
    }
    return process.rolesFor(action);
  }

  // A submitter who may edit a record that somebody is deciding on changes what is decided.
  private void editableIn(Entity former, Entity entity) {
    add(Weight.NOTICE, "submitter", entity.name(), null, null);
    Set<String> was = editable(former);
    for (String state : editable(entity)) {
      if (was.contains(state)) {
        continue;
      }
      entity.process().definition().actions().stream()
          .filter(action -> action.by() == ProcessFamily.Actor.HANDLER)
          .filter(action -> action.from().contains(state))
          .forEach(
              action -> {
                rolesOf(entity.process(), action).forEach(r -> role(Weight.NOTICE, r));
                add(
                    Weight.REVIEW,
                    "action",
                    entity.name(),
                    action.name(),
                    "entities.process.editable_in");
              });
    }
  }

  // Without a list the submitter edits a record in every state that is not final.
  private static Set<String> editable(Entity entity) {
    List<String> listed = entity.process().editableIn();
    Stream<String> states =
        listed.isEmpty()
            ? entity.process().definition().states().stream()
                .filter(state -> !state.terminal())
                .map(ProcessFamily.State::name)
            : listed.stream();
    return states.collect(Collectors.toCollection(LinkedHashSet::new));
  }

  // Joining a group gives access, so a new step that adds to one is read again.
  private void completions(Entity former, Entity entity) {
    Set<String> states = new LinkedHashSet<>(entity.process().after().keySet());
    states.addAll(former.process().after().keySet());
    for (String state : states) {
      List<Completion> was =
          former.process().after().getOrDefault(state, List.of()).stream()
              .map(step -> renamed(step, entity.name()))
              .toList();
      List<Completion> now = entity.process().after().getOrDefault(state, List.of());
      if (!was.equals(now)) {
        boolean joins =
            now.stream()
                .anyMatch(
                    step ->
                        Completion.ADD_TO_GROUP.equals(step.operation()) && !was.contains(step));
        add(joins ? Weight.REVIEW : Weight.NOTICE, "completion", entity.name(), state, null);
        entity.process().definition().actions().stream()
            .filter(action -> action.to().equals(state))
            .forEach(
                action -> rolesOf(entity.process(), action).forEach(r -> role(Weight.NOTICE, r)));
      }
    }
  }

  private Completion renamed(Completion step, String entity) {
    return new Completion(
        step.operation(),
        newName(step.user(), entity),
        step.group(),
        newName(step.groupField(), entity));
  }

  private void handlers(Entity entity) {
    entity.process().handlers().forEach(role -> role(Weight.NOTICE, role));
  }

  private void escalatedTo(Entity entity) {
    entity
        .process()
        .escalations()
        .forEach(level -> level.to().forEach(role -> role(Weight.NOTICE, role)));
  }

  // The record types whose rows close with a record of this one.
  private void lines(String owner) {
    for (Entity child : after.entities().values()) {
      if (child.ownerVia() != null
          && owner.equals(child.fields().get(child.ownerVia()).to())
          && !child.name().equals(owner)
          && child.process() == null) {
        add(Weight.NOTICE, "lines", child.name(), null, "entities.owner_via");
        lines(child.name());
      }
    }
  }

  // Whether the formula, sum or copy is the same once the names it reads are the new ones. A sum
  // and a copy read another record type, whose renames alone apply to what they read there.
  private boolean sameSource(Entity former, Entity entity, String name) {
    Field was = former.fields().get(formerName(entity.name(), name));
    Field now = entity.fields().get(name);
    if (was.formula() != null) {
      return now.formula() != null
          && renamed(was.formula().text(), entity.name()).equals(now.formula().text());
    }
    if (was.rollup() != null) {
      Field.Rollup sum = was.rollup();
      return new Field.Rollup(sum.function(), sum.entity(), newName(sum.field(), sum.entity()))
          .equals(now.rollup());
    }
    if (was.copy() != null) {
      Field.Copy copy = was.copy();
      String source = former.fields().get(copy.reference()).to();
      return new Field.Copy(newName(copy.reference(), entity.name()), newName(copy.field(), source))
          .equals(now.copy());
    }
    return false;
  }

  private String formerName(String entity, String field) {
    return renames.getOrDefault(entity, Map.of()).getOrDefault(field, field);
  }

  // The name a field of the record type carries now.
  private String newName(String old, String entity) {
    return renames.getOrDefault(entity, Map.of()).entrySet().stream()
        .filter(rename -> rename.getValue().equals(old))
        .map(Map.Entry::getKey)
        .findFirst()
        .orElse(old);
  }

  private String renamed(String formula, String entity) {
    return FORMULA_NAME.matcher(formula).replaceAll(found -> newName(found.group(), entity));
  }

  // A value that is not a FieldRef stays as it is, also when it is spelled like a field.
  private Condition renamed(Condition condition, String entity) {
    return switch (condition) {
      case null -> null;
      case Comparison one ->
          new Comparison(
              newName(one.field(), entity),
              one.op(),
              one.value() instanceof FieldRef other
                  ? new FieldRef(newName(other.field(), entity))
                  : one.value());
      case Group group ->
          new Group(
              group.op(), group.conditions().stream().map(part -> renamed(part, entity)).toList());
    };
  }

  private List<String> renamedAll(List<String> names, String entity) {
    return names.stream().map(name -> newName(name, entity)).toList();
  }

  private void role(Weight level, String role) {
    add(level, "role", null, role, null);
  }

  private void add(Weight level, Link link) {
    String key = key(link);
    String target;
    String name = null;
    if (key.startsWith("fields.")) {
      target = "field";
      name = link.from();
    } else if (key.startsWith("process.actions.")) {
      target = "action";
      name = link.from();
    } else if (key.startsWith("process.deadline") || key.startsWith("process.due_at")) {
      target = "deadline";
    } else if (key.startsWith("process.booking")) {
      target = "booking";
    } else if (key.startsWith("process.after")) {
      target = "completion";
      name = link.from();
    } else if (key.startsWith("ui.")) {
      target = "screen";
    } else if (key.startsWith("documents.")) {
      target = "document";
      name = link.from();
    } else if (key.startsWith("ai.")) {
      target = "assistant";
      name = link.from();
    } else if (key.equals("unique") || key.equals("owner_via")) {
      target = key.equals("unique") ? "unique" : "owner";
    } else {
      target = "process";
    }
    add(level, target, link.fromEntity(), name, link.key());
  }

  // The key of the link without the part every key starts with.
  private static String key(Link link) {
    return link.key().substring("entities.".length());
  }

  private void add(Weight level, String target, String entity, String name, String via) {
    List<String> at = Arrays.asList(target, entity, name);
    Affected held = found.get(at);
    if (held == null || level.compareTo(held.level()) < 0) {
      found.put(at, new Affected(level, change.kind(), changed(), target, entity, name, via));
    }
  }

  private String changed() {
    if (change.entity() == null) {
      return change.detail();
    }
    return change.field() == null ? change.entity() : change.entity() + "." + change.field();
  }
}
