// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import HaUI.ImplSolution.dxos.model.Model.Calendar;
import HaUI.ImplSolution.dxos.model.Model.Document;
import HaUI.ImplSolution.dxos.model.Model.Due;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.Model.Process;
import HaUI.ImplSolution.dxos.model.Model.Role;
import HaUI.ImplSolution.dxos.model.Model.Span;
import HaUI.ImplSolution.dxos.model.Model.TimeRange;
import HaUI.ImplSolution.dxos.model.Model.Ui;
import HaUI.ImplSolution.dxos.model.Model.Ui.FormGroup;
import HaUI.ImplSolution.dxos.model.Model.Ui.FormView;
import HaUI.ImplSolution.dxos.model.Model.Ui.ListView;
import HaUI.ImplSolution.dxos.model.Model.Ui.Menu;
import HaUI.ImplSolution.dxos.model.Model.Unit;
import HaUI.ImplSolution.dxos.model.ModelException.Problem;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Action;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Actor;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Comparison;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Condition;
import HaUI.ImplSolution.dxos.model.ProcessFamily.FieldRef;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Group;
import HaUI.ImplSolution.dxos.model.ProcessFamily.State;
import java.io.StringReader;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;

// Reads a model file and checks it. Every problem carries its line and column; nothing outside the
// file is touched.
public final class ModelParser {

  public static final int FORMAT = ModelUpgrader.CURRENT_FORMAT;

  private static final int MAX_UNIQUE_FIELDS = 5;
  private static final int MAX_UNIQUES = 10;
  private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]{0,39}");
  private static final Pattern DEADLINE = Pattern.compile("([0-9]{1,6})([mhd])");
  private static final Pattern SPAN =
      Pattern.compile("([0-9]{2}):([0-9]{2})-([0-9]{2}):([0-9]{2})");
  private static final Pattern ROLE = Pattern.compile("[A-Z][A-Z0-9_]{0,39}");
  // Roles the platform owns: a model that declared one would hand platform rights to its users.
  private static final Set<String> RESERVED_ROLES = Set.of("ADMIN");
  private static final Set<String> RESERVED_FIELDS =
      Set.of(
          "id",
          "created_by",
          "created_at",
          "updated_at",
          "version",
          "status",
          "assignee",
          "decided_by",
          "decided_at",
          "handle_by",
          "overdue");

  // The columns a record of an entity with a process has besides its fields.
  private static final List<String> PROCESS_COLUMNS =
      List.of("id", "status", "created_by", "created_at", "updated_at", "decided_at");

  private final List<Problem> problems = new ArrayList<>();
  // The problems that a stored file is read with anyway, because the parser drops the part at
  // fault.
  private final List<Problem> tolerated = new ArrayList<>();

  private final Set<String> unitNames = new LinkedHashSet<>();
  private final Set<String> calendarNames = new LinkedHashSet<>();
  private final Map<String, Node> accessNodes = new LinkedHashMap<>();
  private final Map<String, Node> derivedNodes = new LinkedHashMap<>();
  private final List<PrintedLines> printedLines = new ArrayList<>();
  // The entity being read.
  private String reading;

  private record PrintedLines(
      String owner, Document.Lines lines, Node entity, Node fields, Node total) {}

  private ModelParser() {}

  public static Model parse(String yaml) {
    ModelParser parser = new ModelParser();
    Model model = parser.read(ModelUpgrader.upgrade(yaml).content());
    if (!parser.problems.isEmpty()) {
      throw new ModelException(parser.problems);
    }
    return model;
  }

  // A file that was stored before a check was tightened. It is read without the problems that the
  // parser can drop or read as before (listed in tolerated, the model then keeps running) and
  // refused with every problem when any other is left. New files go through parse.
  public static ParsedStored parseStored(String yaml) {
    ModelParser parser = new ModelParser();
    Model model = parser.read(ModelUpgrader.upgrade(yaml).content());
    if (model == null || parser.problems.size() > parser.tolerated.size()) {
      throw new ModelException(parser.problems);
    }
    return new ParsedStored(model, List.copyOf(parser.tolerated));
  }

  public record ParsedStored(Model model, List<Problem> tolerated) {}

  private Model read(String yaml) {
    Node root;
    try {
      LoaderOptions options = new LoaderOptions();
      options.setMaxAliasesForCollections(0);
      options.setAllowDuplicateKeys(false);
      root = new Yaml(new SafeConstructor(options)).compose(new StringReader(yaml));
    } catch (MarkedYAMLException e) {
      int line = e.getProblemMark() == null ? 0 : e.getProblemMark().getLine() + 1;
      int column = e.getProblemMark() == null ? 0 : e.getProblemMark().getColumn() + 1;
      problems.add(new Problem(line, column, "invalid YAML: " + e.getProblem()));
      return null;
    }
    if (!(root instanceof MappingNode top)) {
      problem(root, "the file must be a mapping with format, name, roles and entities");
      return null;
    }
    // A key written twice keeps only the last, which can drop a line the author wrote, such as a
    // role of an access. A new file is refused; a stored one runs as it always did.
    List<Problem> repeated = new ArrayList<>();
    ModelExtends.repeated(top, repeated);
    problems.addAll(repeated);
    tolerated.addAll(repeated);
    Map<String, Node> keys =
        mapping(
            top,
            Set.of(
                "format", "name", "label", "webhook", "roles", "units", "calendars", "entities"));

    int format = readFormat(top, keys.get("format"));
    String name = readName(top, keys.get("name"), "model name");
    if (name != null && name.startsWith(Model.TRIAL_PREFIX)) {
      problem(keys.get("name"), "model name must not start with " + Model.TRIAL_PREFIX);
    }
    String label = readModelLabel(keys.get("label"));
    String webhook =
        keys.get("webhook") == null ? null : readName(top, keys.get("webhook"), "webhook");
    List<Role> roles = readRoles(top, keys.get("roles"));
    Set<String> roleNames = new LinkedHashSet<>();
    roles.forEach(role -> roleNames.add(role.name()));
    List<Unit> units = readUnits(keys.get("units"));
    units.forEach(unit -> unitNames.add(unit.name()));
    Map<String, Calendar> calendars = readCalendars(keys.get("calendars"));

    Map<String, Entity> entities = new LinkedHashMap<>();
    Node entitiesNode = keys.get("entities");
    if (entitiesNode == null) {
      problem(top, "entities is required");
    } else if (!(entitiesNode instanceof MappingNode entityMap) || entityMap.getValue().isEmpty()) {
      problem(entitiesNode, "entities must be a mapping with at least one entity");
    } else {
      Set<String> entityNames = new LinkedHashSet<>();
      for (NodeTuple tuple : entityMap.getValue()) {
        entityNames.add(scalar(tuple.getKeyNode()));
      }
      for (NodeTuple tuple : entityMap.getValue()) {
        Entity entity = readEntity(tuple, roleNames, entityNames);
        if (entity != null) {
          entities.put(entity.name(), entity);
        }
      }
    }
    checkScopes(entities);
    checkDerived(entities);
    checkLines(entities);
    if (problems.size() > tolerated.size()) {
      return null;
    }
    return new Model(
        format, name, webhook, List.copyOf(roles), List.copyOf(units), calendars, entities, label);
  }

  private String readModelLabel(Node node) {
    if (node == null) {
      return null;
    }
    if (node instanceof ScalarNode scalar
        && Tag.STR.equals(scalar.getTag())
        && !scalar.getValue().isBlank()) {
      return scalar.getValue().strip();
    }
    problem(node, "label is a text");
    return null;
  }

  private List<Unit> readUnits(Node node) {
    List<Unit> units = new ArrayList<>();
    if (node == null) {
      return units;
    }
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node, "units must be a list with at least one unit");
      return units;
    }
    Set<String> seen = new LinkedHashSet<>();
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode map)) {
        problem(item, "a unit is a mapping with name and label");
        continue;
      }
      Map<String, Node> keys = mapping(map, Set.of("name", "label"));
      Node nameNode = keys.get("name");
      String unitName = nameNode instanceof ScalarNode s ? s.getValue() : null;
      if (unitName == null || !ROLE.matcher(unitName).matches()) {
        problem(
            nameNode == null ? map : nameNode,
            "unit name must match [A-Z][A-Z0-9_]* and be at most 40 characters");
        continue;
      }
      if (!seen.add(unitName)) {
        problem(nameNode, "unit " + unitName + " is declared twice");
        continue;
      }
      Node label = keys.get("label");
      units.add(new Unit(unitName, label == null ? unitName : scalar(label)));
    }
    return units;
  }

  // The working calendars: a mapping of a name to the days, hours and holidays it works.
  private Map<String, Calendar> readCalendars(Node node) {
    Map<String, Calendar> calendars = new LinkedHashMap<>();
    if (node == null) {
      return calendars;
    }
    if (!(node instanceof MappingNode map) || map.getValue().isEmpty()) {
      problem(node, "calendars is a mapping of a calendar name to its days, hours and holidays");
      return calendars;
    }
    for (NodeTuple tuple : map.getValue()) {
      String name = scalar(tuple.getKeyNode());
      if (name == null || !NAME.matcher(name).matches()) {
        problem(
            tuple.getKeyNode(),
            "calendar name must match [a-z][a-z0-9_]* and be at most 40 characters");
        continue;
      }
      calendarNames.add(name);
      Calendar calendar = readCalendar(tuple.getValueNode());
      if (calendar != null) {
        calendars.put(name, calendar);
      }
    }
    return calendars;
  }

  private Calendar readCalendar(Node node) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "a calendar is a mapping with days, hours and holidays");
      return null;
    }
    Map<String, Node> keys = mapping(map, ProcessSyntax.CALENDAR);
    int before = problems.size();
    Set<DayOfWeek> days = readDays(map, keys.get("days"));
    List<TimeRange> hours = readHours(keys.get("hours"));
    Set<LocalDate> holidays = readHolidays(keys.get("holidays"));
    return problems.size() == before ? new Calendar(days, hours, holidays) : null;
  }

  // The days of the week, written mon, tue, wed, thu, fri, sat and sun.
  private Set<DayOfWeek> readDays(Node parent, Node node) {
    Set<DayOfWeek> days = new LinkedHashSet<>();
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node == null ? parent : node, "days is a list such as [mon, tue, wed, thu, fri]");
      return days;
    }
    for (Node item : sequence.getValue()) {
      String text = scalar(item);
      DayOfWeek day = null;
      for (DayOfWeek candidate : DayOfWeek.values()) {
        if (candidate.name().substring(0, 3).toLowerCase().equals(text)) {
          day = candidate;
        }
      }
      if (day == null) {
        problem(item, "a day is one of mon, tue, wed, thu, fri, sat, sun");
      } else if (!days.add(day)) {
        problem(item, "day " + text + " is listed twice");
      }
    }
    return days;
  }

  // Spans such as 08:00-12:00 and 13:30-17:30, in time order and apart; none means the whole day.
  private List<TimeRange> readHours(Node node) {
    if (node == null) {
      return List.of(new TimeRange(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT));
    }
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node, "hours is a list of spans such as ['08:00-12:00', '13:30-17:30']");
      return List.of();
    }
    List<TimeRange> hours = new ArrayList<>();
    for (Node item : sequence.getValue()) {
      Matcher matcher = SPAN.matcher(scalar(item) == null ? "" : scalar(item));
      if (!matcher.matches()) {
        problem(item, "a span of hours is written 08:00-17:00");
        continue;
      }
      LocalTime start = clock(matcher.group(1), matcher.group(2), false);
      LocalTime end = clock(matcher.group(3), matcher.group(4), true);
      if (start == null || end == null) {
        problem(item, "an hour is 00 to 23 and a minute 00 to 59 (24:00 ends a day)");
      } else if (!end.equals(LocalTime.MIDNIGHT) && !end.isAfter(start)
          || end.equals(LocalTime.MIDNIGHT) && start.equals(LocalTime.MIDNIGHT)) {
        problem(item, "a span of hours must end after it starts");
      } else if (!hours.isEmpty() && !startsAfter(hours.get(hours.size() - 1), start)) {
        problem(item, "the spans of hours must be in time order and not touch or overlap");
      } else {
        hours.add(new TimeRange(start, end));
      }
    }
    return hours;
  }

  private static boolean startsAfter(TimeRange previous, LocalTime start) {
    return !previous.end().equals(LocalTime.MIDNIGHT) && previous.end().isBefore(start);
  }

  private static LocalTime clock(String hour, String minute, boolean mayEndDay) {
    int h = Integer.parseInt(hour);
    int m = Integer.parseInt(minute);
    if (mayEndDay && h == 24 && m == 0) {
      return LocalTime.MIDNIGHT;
    }
    return h > 23 || m > 59 ? null : LocalTime.of(h, m);
  }

  private Set<LocalDate> readHolidays(Node node) {
    Set<LocalDate> holidays = new LinkedHashSet<>();
    if (node == null) {
      return holidays;
    }
    if (!(node instanceof SequenceNode sequence)) {
      problem(node, "holidays is a list of dates such as [2026-12-25]");
      return holidays;
    }
    if (sequence.getValue().size() > ProcessSyntax.MAX_HOLIDAYS) {
      problem(node, "holidays has at most " + ProcessSyntax.MAX_HOLIDAYS + " dates");
      return holidays;
    }
    for (Node item : sequence.getValue()) {
      try {
        if (!holidays.add(LocalDate.parse(scalar(item)))) {
          problem(item, "holiday " + scalar(item) + " is listed twice");
        }
      } catch (DateTimeParseException e) {
        problem(item, "a holiday is a date written 2026-12-25");
      }
    }
    return holidays;
  }

  // The entities a rollup or a copy names, now that every entity is known.
  private void checkDerived(Map<String, Entity> entities) {
    for (Entity entity : entities.values()) {
      for (Field field : entity.fields().values()) {
        Node node = derivedNodes.get(entity.name() + "." + field.name());
        if (node == null) {
          continue;
        }
        if (field.rollup() != null) {
          checkRollup(entities, entity, field, node);
        }
        if (field.copy() != null) {
          checkCopy(entities, entity, field, node);
        }
      }
    }
  }

  private void checkRollup(Map<String, Entity> entities, Entity entity, Field field, Node node) {
    Model.Field.Rollup rollup = field.rollup();
    Entity child = entities.get(rollup.entity());
    if (child == null) {
      problem(node, "rollup names " + rollup.entity() + ", which is not an entity of this model");
      return;
    }
    Field via = child.ownerVia() == null ? null : child.fields().get(child.ownerVia());
    if (via == null || !entity.name().equals(via.to())) {
      problem(
          node,
          "rollup needs "
              + child.name()
              + " to belong to "
              + entity.name()
              + " through its owner_via");
      return;
    }
    if (rollup.field() == null) {
      return;
    }
    Field summed = child.fields().get(rollup.field());
    if (summed == null || summed.type() != FieldType.NUMBER || summed.multiple()) {
      problem(
          node,
          "rollup adds up " + rollup.field() + ", which is not a number field of " + child.name());
    }
  }

  private void checkCopy(Map<String, Entity> entities, Entity entity, Field field, Node node) {
    Model.Field.Copy copy = field.copy();
    Field reference = entity.fields().get(copy.reference());
    if (reference == null || reference.type() != FieldType.REFERENCE || reference.multiple()) {
      problem(
          node,
          "copy needs "
              + copy.reference()
              + " to be a reference field of "
              + entity.name()
              + " with one record");
      return;
    }
    Entity target = entities.get(reference.to());
    Field source = target == null ? null : target.fields().get(copy.field());
    if (source == null || source.multiple()) {
      problem(node, "copy reads " + copy.field() + ", which is not a field of " + reference.to());
    } else if (source.type() != field.type()) {
      problem(
          node,
          "copy reads "
              + copy.field()
              + ", a "
              + source.type().key()
              + " field, into a "
              + field.type().key()
              + " field");
    }
  }

  // A scope needs what it filters on, on the entity or on the record at the end of its owner_via
  // chain.
  private void checkScopes(Map<String, Entity> entities) {
    for (Entity entity : entities.values()) {
      Entity holder = holder(entities, entity);
      if (entity.ownerVia() != null && loops(entities, entity)) {
        problem(
            accessNodes.get(entity.name()),
            "owner_via of " + entity.name() + " leads back to " + entity.name());
        continue;
      }
      if (entity.fields().values().stream().filter(f -> f.type() == FieldType.UNIT).count() > 1) {
        problem(
            accessNodes.get(entity.name()),
            "entity " + entity.name() + " has more than one unit field");
      }
      if (holder == null) {
        continue;
      }
      for (Map.Entry<String, Scope> grant : entity.access().entrySet()) {
        if (grant.getValue() == Scope.UNIT && holder.unitField().isEmpty()) {
          problem(
              accessNodes.get(entity.name()),
              "access unit of " + grant.getKey() + " needs a unit field on " + holder.name());
        }
        if (grant.getValue() == Scope.ASSIGNED && holder.process() == null) {
          problem(
              accessNodes.get(entity.name()),
              "access assigned of " + grant.getKey() + " needs a process on " + holder.name());
        }
      }
    }
  }

  private static boolean loops(Map<String, Entity> entities, Entity entity) {
    Set<String> seen = new HashSet<>();
    Entity current = entity;
    while (current != null && current.ownerVia() != null) {
      if (!seen.add(current.name())) {
        return true;
      }
      Field via = current.fields().get(current.ownerVia());
      current = via == null ? null : entities.get(via.to());
    }
    return false;
  }

  // The entity whose own columns decide who reaches a record of this entity; null when the chain
  // is broken or loops back on itself.
  private static Entity holder(Map<String, Entity> entities, Entity entity) {
    Set<String> seen = new HashSet<>();
    Entity current = entity;
    while (current.ownerVia() != null) {
      if (!seen.add(current.name())) {
        return null;
      }
      Field via = current.fields().get(current.ownerVia());
      current = via == null ? null : entities.get(via.to());
      if (current == null) {
        return null;
      }
    }
    return current;
  }

  private int readFormat(Node parent, Node node) {
    if (node == null) {
      problem(parent, "format is required");
      return -1;
    }
    if (!(node instanceof ScalarNode scalar) || !String.valueOf(FORMAT).equals(scalar.getValue())) {
      problem(node, "unsupported format, this version reads format " + FORMAT);
      return -1;
    }
    return FORMAT;
  }

  private String readName(Node parent, Node node, String what) {
    if (node == null) {
      problem(parent, what + " is required");
      return null;
    }
    String value = node instanceof ScalarNode scalar ? scalar.getValue() : null;
    if (value == null || !NAME.matcher(value).matches()) {
      problem(node, what + " must match [a-z][a-z0-9_]* and be at most 40 characters");
      return null;
    }
    return value;
  }

  private List<Role> readRoles(Node parent, Node node) {
    List<Role> roles = new ArrayList<>();
    if (node == null) {
      problem(parent, "roles is required");
      return roles;
    }
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node, "roles must be a list with at least one role");
      return roles;
    }
    Set<String> seen = new LinkedHashSet<>();
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode map)) {
        problem(item, "a role is a mapping with name, description and staff");
        continue;
      }
      Map<String, Node> keys = mapping(map, Set.of("name", "description", "staff"));
      Node nameNode = keys.get("name");
      String roleName = nameNode instanceof ScalarNode s ? s.getValue() : null;
      if (roleName == null || !ROLE.matcher(roleName).matches()) {
        problem(
            nameNode == null ? map : nameNode,
            "role name must match [A-Z][A-Z0-9_]* and be at most 40 characters");
        continue;
      }
      if (RESERVED_ROLES.contains(roleName)) {
        problem(nameNode, "role " + roleName + " is reserved for the platform");
        continue;
      }
      if (!seen.add(roleName)) {
        problem(nameNode, "role " + roleName + " is declared twice");
        continue;
      }
      Node staff = keys.get("staff");
      boolean isStaff = false;
      if (staff != null) {
        String value = scalar(staff);
        if (!"true".equals(value) && !"false".equals(value)) {
          problem(staff, "staff must be true or false");
        }
        isStaff = "true".equals(value);
      }
      Node description = keys.get("description");
      roles.add(new Role(roleName, description == null ? "" : scalar(description), isStaff));
    }
    return roles;
  }

  private Entity readEntity(NodeTuple tuple, Set<String> roleNames, Set<String> entityNames) {
    Node keyNode = tuple.getKeyNode();
    String name = scalar(keyNode);
    if (!NAME.matcher(name).matches()) {
      problem(keyNode, "entity name must match [a-z][a-z0-9_]* and be at most 40 characters");
      return null;
    }
    if (!(tuple.getValueNode() instanceof MappingNode map)) {
      problem(tuple.getValueNode(), "an entity is a mapping with fields and access");
      return null;
    }
    Map<String, Node> keys =
        mapping(
            map,
            Set.of(
                "label",
                "fields",
                "access",
                "process",
                "owner_via",
                "after_close",
                "ui",
                "documents",
                "unique",
                "ai"));

    Map<String, Field> fields = readFields(map, keys.get("fields"), entityNames, name, roleNames);
    if (fields.values().stream().filter(field -> field.type() == FieldType.CODE).count() > 1) {
      problem(keys.get("fields"), "an entity has one code field at most");
    }
    Map<String, Scope> access = readAccess(map, keys.get("access"), roleNames);
    accessNodes.put(name, keys.get("access"));
    fields.values().stream()
        .filter(field -> !field.filledBy().isEmpty())
        .forEach(
            field ->
                field.filledBy().stream()
                    .filter(role -> access.get(role) == null || !access.get(role).canWrite())
                    .forEach(
                        role ->
                            problem(
                                keys.get("fields"),
                                "role "
                                    + role
                                    + " fills "
                                    + field.name()
                                    + " but has no access to write "
                                    + name)));
    reading = name;
    Process process = readProcess(keys.get("process"), roleNames, access, fields);

    String ownerVia = null;
    Node ownerNode = keys.get("owner_via");
    if (ownerNode != null) {
      ownerVia = scalar(ownerNode);
      Field target = fields.get(ownerVia);
      if (target == null || target.type() != FieldType.REFERENCE || target.multiple()) {
        problem(ownerNode, "owner_via must name a reference field of " + name + " with one record");
      } else if (!target.filledBy().isEmpty()) {
        problem(
            ownerNode,
            "owner_via names " + ownerVia + ", which the record sets, so it has no filled_by");
      }
    }
    boolean addsAfterClose = readAfterClose(keys.get("after_close"), ownerNode, process);
    for (Field field : fields.values()) {
      if (field.renamedFrom() != null && fields.containsKey(field.renamedFrom())) {
        problem(
            keys.get("fields"),
            "field "
                + field.name()
                + " is renamed from "
                + field.renamedFrom()
                + ", which still exists");
      }
    }
    Ui ui = readUi(keys.get("ui"), fields, process != null);
    List<Document> documents = readDocuments(keys.get("documents"), fields, process);
    List<List<String>> uniques = readUniques(keys.get("unique"), fields);
    Map<String, Node> ai = readAi(keys.get("ai"));
    Node label = keys.get("label");
    return new Entity(
        name,
        label == null ? name : scalar(label),
        fields,
        access,
        process,
        ownerVia,
        ui,
        documents,
        readAiTasks(ai.get("tasks"), fields, process),
        readAgents(ai.get("agents"), name, ownerVia, fields),
        addsAfterClose,
        uniques);
  }

  // The keys of several fields: a list of lists of field names, each list two to five fields of
  // the entity whose values together occur once.
  private List<List<String>> readUniques(Node node, Map<String, Field> fields) {
    if (node == null) {
      return List.of();
    }
    if (!(node instanceof SequenceNode keys)) {
      problem(node, "unique is a list of keys, each a list of two or more fields");
      return List.of();
    }
    List<List<String>> uniques = new ArrayList<>();
    for (Node key : keys.getValue()) {
      if (!(key instanceof SequenceNode names) || names.getValue().size() < 2) {
        problem(key, "a key of several fields lists two or more fields");
        continue;
      }
      if (names.getValue().size() > MAX_UNIQUE_FIELDS) {
        problem(key, "a key has at most " + MAX_UNIQUE_FIELDS + " fields");
        continue;
      }
      List<String> list = new ArrayList<>();
      for (Node item : names.getValue()) {
        String field = scalar(item);
        Field found = fields.get(field);
        if (found == null) {
          problem(item, "unique names " + field + ", which is not a field of the entity");
        } else if (found.multiple()
            || found.calculated()
            || found.type() == FieldType.FILE
            || found.type() == FieldType.BOOLEAN) {
          problem(
              item,
              "a key of several fields cannot hold "
                  + field
                  + ", a field with several values, calculated or filled by uploading, or a"
                  + " boolean");
        } else if (list.contains(field)) {
          problem(item, "field " + field + " is listed twice in a key");
        } else {
          list.add(field);
        }
      }
      if (list.size() == names.getValue().size()) {
        if (uniques.stream().anyMatch(other -> new HashSet<>(other).equals(new HashSet<>(list)))) {
          problem(key, "this key is listed twice");
        } else {
          uniques.add(list);
        }
      }
    }
    if (uniques.size() > MAX_UNIQUES) {
      problem(node, "an entity has at most " + MAX_UNIQUES + " keys of several fields");
    }
    return uniques;
  }

  // Only a record that belongs to another one and has no process of its own is closed with it.
  private boolean readAfterClose(Node node, Node ownerVia, Process process) {
    if (node == null) {
      return false;
    }
    if (!"add".equals(scalar(node))) {
      problem(node, "after_close is add");
    } else if (ownerVia == null || process != null) {
      problem(node, "after_close needs owner_via on an entity without a process");
    }
    return true;
  }

  private Map<String, Node> readAi(Node node) {
    if (node == null) {
      return Map.of();
    }
    if (!(node instanceof MappingNode ai) || ai.getValue().isEmpty()) {
      problem(node, "ai must be a mapping with tasks or agents");
      return Map.of();
    }
    return mapping(ai, Set.of("tasks", "agents"));
  }

  // The lines of a record are read with it, so only the record at the top says what agents may do.
  private AgentAccess readAgents(
      Node node, String name, String ownerVia, Map<String, Field> fields) {
    if (node == null) {
      return AgentAccess.NONE;
    }
    AgentAccess agents = AgentAccess.of(scalar(node));
    if (agents == null) {
      problem(node, "ai.agents is read or prepare");
      return AgentAccess.NONE;
    }
    if (ownerVia != null) {
      Field owner = fields.get(ownerVia);
      problem(
          node,
          "ai.agents of "
              + name
              + " follows the record it belongs to; declare it on "
              + (owner == null ? "that record" : owner.to()));
    }
    return agents;
  }

  private Map<String, Model.AiTask> readAiTasks(
      Node node, Map<String, Field> fields, Process process) {
    if (node == null) return Map.of();
    if (!(node instanceof MappingNode tasks)
        || tasks.getValue().isEmpty()
        || tasks.getValue().size() > 8) {
      problem(node, "ai.tasks must contain between 1 and 8 tasks");
      return Map.of();
    }
    Map<String, Model.AiTask> result = new LinkedHashMap<>();
    for (NodeTuple tuple : tasks.getValue()) {
      String name = readName(tuple.getKeyNode(), tuple.getKeyNode(), "task name");
      if (name == null) continue;
      if (!(tuple.getValueNode() instanceof MappingNode task)) {
        problem(tuple.getValueNode(), "a task must be a mapping");
        continue;
      }
      Map<String, Node> keys =
          mapping(task, Set.of("label", "classifier", "input_fields", "output_field"));
      String classifier = readName(task, keys.get("classifier"), "classifier");
      if (classifier != null && !Tag.STR.equals(keys.get("classifier").getTag())) {
        problem(task, "classifier must be a name in a string");
      }
      List<String> input = inputNames(task, keys.get("input_fields"));
      for (String field : input) {
        Field f = fields.get(field);
        if (f == null || f.type() != FieldType.TEXT) {
          problem(task, "classifier input_fields must name text fields of this entity");
        }
      }
      String output = keys.get("output_field") == null ? "" : scalar(keys.get("output_field"));
      Field target = fields.get(output);
      if (target == null || target.multiple() || target.type() != FieldType.CHOICE) {
        problem(task, "classifier output_field must name a single choice field");
      }
      if (process != null
          && process.after() != null
          && process.after().values().stream()
              .flatMap(List::stream)
              .anyMatch(effect -> output.equals(effect.groupField()))) {
        problem(task, "output_field must not supply a membership group");
      }
      String label = keys.get("label") == null ? name : scalar(keys.get("label"));
      if (label.isBlank() || label.length() > 200) {
        problem(task, "a task needs a label up to 200 characters");
      }
      if (result.containsKey(name))
        problem(tuple.getKeyNode(), "task " + name + " is declared twice");
      result.put(name, new Model.AiTask(label, input, output, classifier));
    }
    return result;
  }

  private List<String> inputNames(Node parent, Node node) {
    if (!(node instanceof SequenceNode sequence)
        || sequence.getValue().isEmpty()
        || sequence.getValue().size() > 12) {
      problem(parent, "input_fields must contain between 1 and 12 names");
      return List.of();
    }
    List<String> names = new ArrayList<>();
    for (Node item : sequence.getValue()) {
      String value = scalar(item);
      if (!NAME.matcher(value).matches() || names.contains(value))
        problem(item, "input_fields requires unique valid names");
      names.add(value);
    }
    return names;
  }

  // The print templates of an entity. A placeholder names a field of the entity or one of the
  // columns every record has, so a template never reaches data outside the record.
  private List<Document> readDocuments(Node node, Map<String, Field> fields, Process process) {
    if (node == null) {
      return List.of();
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "documents is a mapping of document names to templates");
      return List.of();
    }
    Set<String> known = new LinkedHashSet<>(fields.keySet());
    known.addAll(
        process == null
            ? List.of("id", "created_by", "created_at", "updated_at")
            : PROCESS_COLUMNS);
    // A number can also be written as words, {{name|words}}.
    fields.values().stream()
        .filter(field -> field.type() == FieldType.NUMBER)
        .forEach(field -> known.add(field.name() + "|words"));
    if (map.getValue().size() > Document.MAX_PER_ENTITY) {
      problem(node, "an entity has at most " + Document.MAX_PER_ENTITY + " documents");
    }
    List<Document> documents = new ArrayList<>();
    Set<String> names = new LinkedHashSet<>();
    for (NodeTuple tuple : map.getValue()) {
      String name = scalar(tuple.getKeyNode());
      if (!NAME.matcher(name).matches()) {
        problem(
            tuple.getKeyNode(),
            "document name must match [a-z][a-z0-9_]* and be at most 40 characters");
      } else if (!names.add(name)) {
        problem(tuple.getKeyNode(), "document " + name + " is declared twice");
      } else {
        Document document = readDocument(name, tuple.getValueNode(), known, process);
        if (document != null) {
          documents.add(document);
        }
      }
    }
    return documents;
  }

  private Document readDocument(String name, Node node, Set<String> known, Process process) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "a document is a mapping with label, file, when, title and body");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("label", "file", "when", "title", "body"));
    String label = readDocumentText(keys.get("label"), name, known);
    if (Document.PLACEHOLDER.matcher(label).find()) {
      problem(keys.get("label"), "label holds no placeholders");
    }
    String file = readDocumentText(keys.get("file"), name, known);
    if (!Document.PLACEHOLDER.matcher(file).replaceAll("").matches("[A-Za-z0-9._-]*")) {
      problem(
          keys.get("file"),
          "file may hold letters, digits, dot, dash, underscore and placeholders only");
    }
    if (file.length() > Document.MAX_FILE) {
      problem(keys.get("file"), "file is at most " + Document.MAX_FILE + " characters");
    }
    List<String> when = List.of();
    Node whenNode = keys.get("when");
    if (whenNode != null) {
      if (process == null) {
        problem(whenNode, "when names states, and this entity has no process");
      } else {
        when = readNames(whenNode, "when");
        List<String> states =
            process.definition().states().stream().map(ProcessFamily.State::name).toList();
        for (String state : when) {
          if (!states.contains(state)) {
            problem(
                whenNode,
                "when names the state "
                    + state
                    + " that the process does not have, use "
                    + String.join(", ", states));
          }
        }
      }
    }
    String title =
        keys.get("title") == null ? null : readDocumentText(keys.get("title"), null, known);
    List<Document.Block> body = readBlocks(keys.get("body"), known);
    if (keys.get("body") == null) {
      problem(node, "document " + name + " needs a body");
    }
    return new Document(
        name, label.isEmpty() ? name : label, file.isEmpty() ? name : file, when, title, body);
  }

  private List<Document.Block> readBlocks(Node node, Set<String> known) {
    if (node == null) {
      return List.of();
    }
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node, "body is a list of blocks: heading, text, fields, lines or signatures");
      return List.of();
    }
    if (sequence.getValue().size() > Document.MAX_BLOCKS) {
      problem(node, "body has at most " + Document.MAX_BLOCKS + " blocks");
    }
    List<Document.Block> blocks = new ArrayList<>();
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode block) || block.getValue().size() != 1) {
        problem(
            item, "a block is a mapping with one key: heading, text, fields, lines or signatures");
        continue;
      }
      NodeTuple tuple = block.getValue().get(0);
      Node value = tuple.getValueNode();
      switch (scalar(tuple.getKeyNode())) {
        case "heading" -> blocks.add(new Document.Heading(readDocumentText(value, null, known)));
        case "text" -> blocks.add(new Document.Text(readDocumentText(value, null, known)));
        case "fields" -> {
          List<String> names = readDocumentNames(value, known, "fields", Integer.MAX_VALUE);
          if (!names.isEmpty()) {
            blocks.add(new Document.Fields(names));
          }
        }
        case "lines" -> readLines(value).ifPresent(blocks::add);
        case "signatures" -> {
          List<String> captions = new ArrayList<>();
          if (value instanceof SequenceNode list
              && !list.getValue().isEmpty()
              && list.getValue().size() <= Document.MAX_SIGNATURES) {
            list.getValue()
                .forEach(caption -> captions.add(readDocumentText(caption, null, known)));
            blocks.add(new Document.Signatures(captions));
          } else {
            problem(value, "signatures is a list of 1 to " + Document.MAX_SIGNATURES + " captions");
          }
        }
        default ->
            problem(
                tuple.getKeyNode(),
                "unknown block "
                    + scalar(tuple.getKeyNode())
                    + ", use heading, text, fields, lines or signatures");
      }
    }
    return blocks;
  }

  // The entity and its fields are checked once every entity has been read.
  private Optional<Document.Lines> readLines(Node node) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "lines is a mapping with entity and fields");
      return Optional.empty();
    }
    Map<String, Node> keys = mapping(map, Set.of("entity", "fields", "total"));
    Node entity = keys.get("entity");
    Node fields = keys.get("fields");
    if (entity == null
        || !(fields instanceof SequenceNode list)
        || list.getValue().isEmpty()
        || list.getValue().size() > Document.MAX_COLUMNS) {
      problem(node, "lines is a mapping with entity and 1 to " + Document.MAX_COLUMNS + " fields");
      return Optional.empty();
    }
    List<String> names = list.getValue().stream().map(ModelParser::scalar).distinct().toList();
    List<String> total = new ArrayList<>();
    Node totalNode = keys.get("total");
    if (totalNode != null) {
      if (totalNode instanceof SequenceNode columns && !columns.getValue().isEmpty()) {
        columns.getValue().stream().map(ModelParser::scalar).distinct().forEach(total::add);
      } else {
        problem(totalNode, "total is a list of columns to add up");
      }
    }
    Document.Lines lines = new Document.Lines(scalar(entity), names, total);
    printedLines.add(new PrintedLines(reading, lines, entity, fields, totalNode));
    return Optional.of(lines);
  }

  private void checkLines(Map<String, Entity> entities) {
    for (PrintedLines printed : printedLines) {
      Entity child = entities.get(printed.lines().entity());
      Field via = child == null ? null : child.fields().get(child.ownerVia());
      if (via == null || !printed.owner().equals(via.to()) || child.process() != null) {
        problem(
            printed.entity(),
            "lines names an entity without a process whose owner_via leads to " + printed.owner());
        continue;
      }
      for (String field : printed.lines().fields()) {
        if (!child.fields().containsKey(field)) {
          problem(
              printed.fields(),
              "lines names " + field + ", which is not a field of " + child.name());
        }
      }
      for (String column : printed.lines().total()) {
        Field field = child.fields().get(column);
        // The first column holds the word that names the row.
        if (printed.lines().fields().indexOf(column) < 1
            || field == null
            || field.type() != FieldType.NUMBER) {
          problem(
              printed.total(),
              "total names " + column + ", which is not a number column after the first one");
        }
      }
    }
  }

  private List<String> readDocumentNames(Node node, Set<String> known, String key, int max) {
    if (!(node instanceof SequenceNode list)
        || list.getValue().isEmpty()
        || list.getValue().size() > max) {
      problem(node, key + " is a list of field names");
      return List.of();
    }
    List<String> names = new ArrayList<>();
    for (Node item : list.getValue()) {
      String field = scalar(item);
      if (!known.contains(field) || field.endsWith("|words")) {
        problem(item, key + " names " + field + ", which is not a field of this entity");
      } else if (!names.contains(field)) {
        names.add(field);
      }
    }
    return names;
  }

  // A text of a template: a scalar without control characters other than line breaks whose
  // placeholders name known fields.
  private String readDocumentText(Node node, String fallback, Set<String> known) {
    if (node == null) {
      return fallback == null ? "" : fallback;
    }
    if (!(node instanceof ScalarNode scalar)) {
      problem(node, "this is a text");
      return fallback == null ? "" : fallback;
    }
    String text = scalar.getValue();
    if (text.length() > Document.MAX_TEXT) {
      problem(node, "a text is at most " + Document.MAX_TEXT + " characters");
    }
    if (text.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n')) {
      problem(node, "a text holds no control characters other than line breaks");
    }
    var placeholder = Document.PLACEHOLDER.matcher(text);
    while (placeholder.find()) {
      String named = placeholder.group(1);
      String field = named.replace("|words", "");
      if (!known.contains(named) && !field.equals(named) && known.contains(field)) {
        problem(
            node,
            "placeholder {{"
                + named
                + "}} writes a number as words, and this is not a number field");
      } else if (!known.contains(named)) {
        problem(
            node,
            "placeholder {{" + named + "}} is not a field of this entity or one of its columns");
      }
    }
    String rest = Document.PLACEHOLDER.matcher(text).replaceAll("");
    if (rest.contains("{{") || rest.contains("}}")) {
      problem(node, "a placeholder is written {{field_name}}");
    }
    return text;
  }

  private Map<String, Field> readFields(
      Node parent, Node node, Set<String> entityNames, String entity, Set<String> roleNames) {
    Map<String, Field> fields = new LinkedHashMap<>();
    if (node == null) {
      problem(parent, "fields is required");
      return fields;
    }
    if (!(node instanceof MappingNode map) || map.getValue().isEmpty()) {
      problem(node, "fields must be a mapping with at least one field");
      return fields;
    }
    Map<String, Node> requiredWhen = new LinkedHashMap<>();
    Map<String, Node> validWhen = new LinkedHashMap<>();
    Map<String, Node> formulas = new LinkedHashMap<>();
    Map<String, Node> rollups = new LinkedHashMap<>();
    Map<String, Node> copies = new LinkedHashMap<>();
    for (NodeTuple tuple : map.getValue()) {
      Node keyNode = tuple.getKeyNode();
      String name = scalar(keyNode);
      if (!NAME.matcher(name).matches()) {
        problem(keyNode, "field name must match [a-z][a-z0-9_]* and be at most 40 characters");
        continue;
      }
      if (RESERVED_FIELDS.contains(name)) {
        problem(keyNode, "field name " + name + " is reserved");
        continue;
      }
      if (!(tuple.getValueNode() instanceof MappingNode spec)) {
        problem(tuple.getValueNode(), "a field is a mapping with at least a type");
        continue;
      }
      Field field = readField(name, spec, entityNames, roleNames);
      if (field != null) {
        fields.put(name, field);
        for (NodeTuple part : spec.getValue()) {
          String key = scalar(part.getKeyNode());
          if ("required_when".equals(key)) {
            requiredWhen.put(name, part.getValueNode());
          } else if ("valid_when".equals(key)) {
            validWhen.put(name, part.getValueNode());
          } else if ("formula".equals(key)) {
            formulas.put(name, part.getValueNode());
          } else if ("rollup".equals(key)) {
            rollups.put(name, part.getValueNode());
          } else if ("copy".equals(key)) {
            copies.put(name, part.getValueNode());
          }
        }
      }
    }
    // The conditions and formulas name other fields of the entity, so they are read once every
    // field is known.
    for (String name : List.copyOf(fields.keySet())) {
      Field field = fields.get(name);
      Condition required =
          requiredWhen.containsKey(name)
              ? readRequiredWhen(requiredWhen.get(name), field, fields)
              : null;
      Condition valid =
          validWhen.containsKey(name) ? readValidWhen(validWhen.get(name), field, fields) : null;
      Formula formula =
          formulas.containsKey(name)
              ? readFormula(formulas.get(name), field, fields, formulas.keySet())
              : null;
      Model.Field.Rollup rollup =
          rollups.containsKey(name) ? readRollup(rollups.get(name), field) : null;
      Model.Field.Copy copy = copies.containsKey(name) ? readCopy(copies.get(name), field) : null;
      if (rollup != null) {
        derivedNodes.put(entity + "." + name, rollups.get(name));
      }
      if (copy != null) {
        derivedNodes.put(entity + "." + name, copies.get(name));
      }
      if (required != null && !field.filledBy().isEmpty()) {
        problem(
            requiredWhen.get(name),
            "required_when does not go with filled_by, the person who creates the record cannot"
                + " fill the field");
      }
      if (required != null || valid != null || formula != null || rollup != null || copy != null) {
        fields.put(name, field.withRules(required, valid, formula, rollup, copy));
      }
    }
    return fields;
  }

  private Field readField(
      String name, MappingNode spec, Set<String> entityNames, Set<String> roleNames) {
    Map<String, Node> keys =
        mapping(
            spec,
            Set.of(
                "type",
                "label",
                "required",
                "unique",
                "options",
                "to",
                "renamed_from",
                "default",
                "multiple",
                "min",
                "max",
                "pattern",
                "required_when",
                "valid_when",
                "formula",
                "rollup",
                "copy",
                "format",
                "filled_by",
                "from_my_units"));
    Node typeNode = keys.get("type");
    if (typeNode == null) {
      problem(spec, "field " + name + " has no type");
      return null;
    }
    FieldType type = FieldType.of(scalar(typeNode)).orElse(null);
    if (type == null) {
      problem(
          typeNode,
          "unknown type "
              + scalar(typeNode)
              + ", use text, number, datetime, date, boolean, choice, reference, user, unit, file"
              + " or code");
      return null;
    }
    if (keys.get("formula") != null || keys.get("rollup") != null || keys.get("copy") != null) {
      checkCalculated(type, keys);
    }
    List<String> options = List.of();
    if (type == FieldType.CHOICE) {
      options = readOptions(spec, keys.get("options"));
    } else if (keys.get("options") != null) {
      problem(keys.get("options"), "options only applies to a choice field");
    } else if (type == FieldType.UNIT) {
      options = List.copyOf(unitNames);
      if (options.isEmpty()) {
        problem(typeNode, "a unit field needs units declared in the model");
      }
    }
    String to = null;
    if (type == FieldType.REFERENCE) {
      Node toNode = keys.get("to");
      to = toNode == null ? null : scalar(toNode);
      if (to == null || !entityNames.contains(to)) {
        problem(
            toNode == null ? spec : toNode,
            "a reference field needs `to` naming an entity of this model");
      }
    } else if (keys.get("to") != null) {
      problem(keys.get("to"), "to only applies to a reference field");
    }
    String format = null;
    if (type == FieldType.CODE) {
      format = readCodeFormat(spec, keys);
    } else if (keys.get("format") != null) {
      problem(keys.get("format"), "format only applies to a code field");
    }
    boolean required = flag(keys.get("required"), "required");
    boolean unique = flag(keys.get("unique"), "unique") || type == FieldType.CODE;
    boolean multiple = flag(keys.get("multiple"), "multiple");
    boolean fromMyUnits = flag(keys.get("from_my_units"), "from_my_units");
    if (fromMyUnits && type != FieldType.UNIT) {
      problem(keys.get("from_my_units"), "from_my_units only applies to a unit field");
      fromMyUnits = false;
    }
    if (multiple && type != FieldType.CHOICE && type != FieldType.REFERENCE) {
      problem(keys.get("multiple"), "multiple only applies to a choice or reference field");
      multiple = false;
    }
    if (multiple && unique) {
      problem(keys.get("unique"), "a field with several values cannot be unique");
    }
    if (type == FieldType.FILE && unique) {
      problem(spec, "a file field is filled by uploading, so it cannot be unique");
    }
    if (type == FieldType.BOOLEAN && (required || unique)) {
      problem(
          spec,
          "a boolean field is always true or false, so it cannot be required or unique;"
              + " give it a default instead");
    }
    String renamedFrom = readRenamedFrom(name, keys.get("renamed_from"));
    String defaultValue =
        type == FieldType.CODE
            ? null
            : readDefault(type, options, unique, multiple, keys.get("default"));

    String min = readBound(type, keys.get("min"), "min");
    String max = readBound(type, keys.get("max"), "max");
    if (min != null && max != null && compareBounds(type, min, max) > 0) {
      problem(keys.get("min"), "min is above max");
    }
    String pattern = readPattern(type, keys.get("pattern"));
    checkDefault(keys.get("default"), type, defaultValue, min, max, pattern);
    if (fromMyUnits && defaultValue != null) {
      problem(
          keys.get("default"),
          "default does not go with from_my_units, the default unit may not be one of the caller's");
    }
    Node label = keys.get("label");
    List<String> filledBy = readFilledBy(keys.get("filled_by"), roleNames);
    if (!filledBy.isEmpty() && type == FieldType.CODE) {
      problem(keys.get("filled_by"), "a code field is assigned by the system, so nobody fills it");
    }
    if (!filledBy.isEmpty() && required) {
      problem(
          keys.get("filled_by"),
          "filled_by does not go with required, the person who creates the record cannot fill the"
              + " field; make the action that needs the value require it");
    }
    return new Field(
            name,
            type,
            label == null ? name : scalar(label),
            required,
            unique,
            options,
            to,
            renamedFrom,
            defaultValue,
            multiple,
            min,
            max,
            pattern,
            null,
            format)
        .withFilledBy(filledBy)
        .withFromMyUnits(fromMyUnits);
  }

  // The roles that fill a field: one role or a list, each declared in roles.
  private List<String> readFilledBy(Node node, Set<String> roleNames) {
    if (node == null) {
      return List.of();
    }
    List<Node> items;
    if (node instanceof SequenceNode sequence && !sequence.getValue().isEmpty()) {
      items = sequence.getValue();
    } else if (node instanceof ScalarNode) {
      items = List.of(node);
    } else {
      problem(node, "filled_by is one role or a list of roles");
      return List.of();
    }
    List<String> roles = new ArrayList<>();
    for (Node item : items) {
      String role = scalar(item);
      if (!roleNames.contains(role)) {
        problem(
            item,
            "role "
                + role
                + " in filled_by is not declared in roles, declared: "
                + String.join(", ", roleNames));
      } else if (roles.contains(role)) {
        problem(item, "role " + role + " is listed twice");
      } else {
        roles.add(role);
      }
    }
    return roles;
  }

  // A calculated field is filled by the system, so nothing that describes a value given by a person
  // applies, and it has one way of being worked out.
  private void checkCalculated(FieldType type, Map<String, Node> keys) {
    List<String> ways =
        List.of("formula", "rollup", "copy").stream().filter(key -> keys.get(key) != null).toList();
    if (ways.size() > 1) {
      problem(keys.get(ways.get(1)), "a field has one of formula, rollup and copy");
    }
    if (keys.get("formula") != null && type != FieldType.NUMBER) {
      problem(keys.get("formula"), "formula only applies to a number field");
      return;
    }
    if (keys.get("rollup") != null && type != FieldType.NUMBER) {
      problem(keys.get("rollup"), "rollup only applies to a number field");
      return;
    }
    if (keys.get("copy") != null && !COPYABLE.contains(type)) {
      problem(keys.get("copy"), "copy applies to a text, number, date, datetime or boolean field");
      return;
    }
    for (String key :
        List.of(
            "required",
            "unique",
            "default",
            "min",
            "max",
            "pattern",
            "required_when",
            "valid_when",
            "multiple",
            "filled_by")) {
      if (keys.get(key) != null) {
        problem(keys.get(key), key + " does not apply to a calculated field");
      }
    }
  }

  private static final Set<FieldType> COPYABLE =
      Set.of(
          FieldType.TEXT, FieldType.NUMBER, FieldType.DATE, FieldType.DATETIME, FieldType.BOOLEAN);

  private static final Pattern ROLLUP =
      Pattern.compile(
          "(sum)\\(([a-z][a-z0-9_]*)\\.([a-z][a-z0-9_]*)\\)|(count)\\(([a-z][a-z0-9_]*)\\)");
  private static final Pattern COPY = Pattern.compile("([a-z][a-z0-9_]*)\\.([a-z][a-z0-9_]*)");

  // rollup adds up or counts the records of another entity that belong to this one through its
  // owner_via, as in sum(claim_line.amount) or count(claim_line). The entity is checked once every
  // entity is known.
  private Model.Field.Rollup readRollup(Node node, Field field) {
    if (field.type() != FieldType.NUMBER) {
      return null;
    }
    Matcher match = ROLLUP.matcher(scalar(node).trim());
    if (!match.matches()) {
      problem(node, "rollup is sum(entity.field) or count(entity), as in sum(claim_line.amount)");
      return null;
    }
    return match.group(1) != null
        ? new Model.Field.Rollup("sum", match.group(2), match.group(3))
        : new Model.Field.Rollup("count", match.group(5), null);
  }

  // copy takes the value of a field of the record that a reference field names, once, when the
  // record is created or the reference changes, as in item.unit_price.
  private Model.Field.Copy readCopy(Node node, Field field) {
    if (!COPYABLE.contains(field.type())) {
      return null;
    }
    Matcher match = COPY.matcher(scalar(node).trim());
    if (!match.matches()) {
      problem(node, "copy is reference_field.field, as in item.unit_price");
      return null;
    }
    return new Model.Field.Copy(match.group(1), match.group(2));
  }

  // formula works a number out from other fields of the record: + - * / and parentheses over
  // number fields and numbers, round(x, 2), and ends - starts for the days between two date fields.
  // A formula may read a calculated field only when it is declared before this one.
  private Formula readFormula(
      Node node, Field field, Map<String, Field> fields, Set<String> calculated) {
    if (field.type() != FieldType.NUMBER) {
      return null;
    }
    List<String> order = List.copyOf(fields.keySet());
    int self = order.indexOf(field.name());
    try {
      return Formula.parse(
          scalar(node),
          name -> {
            Field read = fields.get(name);
            if (read == null || read.multiple()) {
              return null;
            }
            if (name.equals(field.name())) {
              throw new IllegalArgumentException("formula cannot read its own field");
            }
            if (calculated.contains(name) && order.indexOf(name) > self) {
              throw new IllegalArgumentException(
                  "formula reads " + name + ", a calculated field declared after it");
            }
            return read.type();
          });
    } catch (IllegalArgumentException e) {
      problem(node, e.getMessage());
      return null;
    }
  }

  // valid_when lets a field hold a value only for the records that meet a condition, usually a
  // comparison with another field, as in ends >= starts.
  private Condition readValidWhen(Node node, Field field, Map<String, Field> fields) {
    if (field.type() == FieldType.FILE
        || field.type() == FieldType.BOOLEAN
        || field.type() == FieldType.CODE) {
      problem(node, "valid_when does not apply to a " + field.type().key() + " field");
      return null;
    }
    return readCondition(node, fields, "valid_when");
  }

  // The format of a code field. The system assigns the value, so nothing that describes a value
  // given by a person applies.
  private String readCodeFormat(MappingNode spec, Map<String, Node> keys) {
    for (String key :
        List.of(
            "required",
            "unique",
            "options",
            "to",
            "renamed_from",
            "default",
            "multiple",
            "min",
            "max",
            "pattern",
            "required_when",
            "valid_when",
            "formula",
            "rollup",
            "copy")) {
      if (keys.get(key) != null) {
        problem(keys.get(key), key + " does not apply to a code field, which the system assigns");
      }
    }
    Node node = keys.get("format");
    if (node == null) {
      problem(spec, "a code field needs a format such as HS-{year}-{seq:5}");
      return null;
    }
    try {
      return CodeFormat.parse(scalar(node)).text();
    } catch (IllegalArgumentException e) {
      problem(node, e.getMessage());
      return null;
    }
  }

  // The bound of a number or date field, in the canonical text of the value.
  private String readBound(FieldType type, Node node, String key) {
    if (node == null) {
      return null;
    }
    String value = scalar(node);
    if (type == FieldType.NUMBER) {
      try {
        return new java.math.BigDecimal(value).stripTrailingZeros().toPlainString();
      } catch (NumberFormatException e) {
        problem(node, key + " of a number field must be a number");
        return null;
      }
    }
    if (type == FieldType.DATE) {
      try {
        return LocalDate.parse(value).toString();
      } catch (DateTimeParseException e) {
        problem(node, key + " of a date field must be a date like 2026-01-31");
        return null;
      }
    }
    problem(node, key + " only applies to a number or date field");
    return null;
  }

  private static int compareBounds(FieldType type, String left, String right) {
    return type == FieldType.NUMBER
        ? new java.math.BigDecimal(left).compareTo(new java.math.BigDecimal(right))
        : LocalDate.parse(left).compareTo(LocalDate.parse(right));
  }

  // A default has to meet the bounds and the pattern of its own field.
  private void checkDefault(
      Node node, FieldType type, String value, String min, String max, String pattern) {
    if (node == null || value == null || type == FieldType.DATE && Field.TODAY.equals(value)) {
      return;
    }
    if (type == FieldType.NUMBER || type == FieldType.DATE) {
      String canonical = type == FieldType.NUMBER ? canonicalNumber(value) : value;
      if (canonical == null) {
        return;
      }
      if (min != null && compareBounds(type, canonical, min) < 0) {
        problem(node, "the default is below min");
      }
      if (max != null && compareBounds(type, canonical, max) > 0) {
        problem(node, "the default is above max");
      }
    } else if (type == FieldType.TEXT && pattern != null && !Pattern.matches(pattern, value)) {
      problem(node, "the default does not match the pattern");
    }
  }

  private static String canonicalNumber(String value) {
    try {
      return new java.math.BigDecimal(value).stripTrailingZeros().toPlainString();
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static final int PATTERN_LIMIT = 200;
  // PostgreSQL refuses a repeat count above this.
  private static final int PATTERN_REPEAT = 255;

  private String readPattern(FieldType type, Node node) {
    if (node == null) {
      return null;
    }
    if (type != FieldType.TEXT) {
      problem(node, "pattern only applies to a text field");
      return null;
    }
    String pattern = scalar(node);
    String reason = patternProblem(pattern);
    if (reason != null) {
      problem(node, reason);
      return null;
    }
    return pattern;
  }

  // The patterns Java and PostgreSQL read the same way: literal characters, a dot, bracket classes
  // of characters and ranges, groups, alternation and the quantifiers * + ? {n} {n,m} with counts
  // up
  // to 255. The pattern has to match the whole value, so it carries no ^ or $. A group that holds a
  // quantifier is not itself repeated by * + or {n,m}, which keeps a match from backtracking
  // without
  // end.
  static String patternProblem(String pattern) {
    if (pattern.isEmpty() || pattern.length() > PATTERN_LIMIT) {
      return "pattern is 1 to " + PATTERN_LIMIT + " characters";
    }
    boolean inClass = false;
    // One entry per open group: whether a quantifier sits inside it.
    java.util.ArrayDeque<Boolean> groups = new java.util.ArrayDeque<>();
    boolean afterQuantifiedGroup = false;
    for (int i = 0; i < pattern.length(); i++) {
      char c = pattern.charAt(i);
      char next = i + 1 < pattern.length() ? pattern.charAt(i + 1) : 0;
      if (c == '\\') {
        if (next == 0 || Character.isLetterOrDigit(next)) {
          return "pattern may escape only punctuation; write [0-9] instead of \\d";
        }
        i++;
        afterQuantifiedGroup = false;
        continue;
      }
      if (inClass) {
        if (c == '[') {
          return "pattern has a bracket class inside a bracket class";
        }
        if (c == '&' && next == '&') {
          return "pattern has && inside a bracket class";
        }
        inClass = c != ']';
        continue;
      }
      boolean repeats = false;
      boolean quantifier = true;
      switch (c) {
        case '*', '+' -> repeats = true;
        case '?' -> repeats = false;
        case '{' -> {
          int close = pattern.indexOf('}', i);
          java.util.regex.Matcher count =
              close < 0
                  ? null
                  : Pattern.compile("([0-9]{1,4})(?:(,)([0-9]{0,4}))?")
                      .matcher(pattern.substring(i + 1, close));
          if (count == null || !count.matches()) {
            return "pattern has a { that is not a repeat like {3} or {2,5}";
          }
          int low = Integer.parseInt(count.group(1));
          Integer high =
              count.group(2) == null
                  ? Integer.valueOf(low)
                  : count.group(3).isEmpty() ? null : Integer.valueOf(count.group(3));
          if (low > PATTERN_REPEAT || high != null && high > PATTERN_REPEAT) {
            return "a repeat in pattern counts up to " + PATTERN_REPEAT;
          }
          if (high != null && high < low) {
            return "a repeat in pattern has its upper count below the lower";
          }
          repeats = high == null || high > 1;
          i = close;
          next = i + 1 < pattern.length() ? pattern.charAt(i + 1) : 0;
        }
        default -> quantifier = false;
      }
      if (quantifier) {
        if (next == '?' || next == '+') {
          return "pattern has no lazy or possessive quantifiers";
        }
        if (repeats && afterQuantifiedGroup) {
          return "pattern repeats a group that holds a repeat; write the group without the inner"
              + " repeat or leave the outer repeat out";
        }
        if (!groups.isEmpty()) {
          groups.pop();
          groups.push(true);
        }
        afterQuantifiedGroup = false;
        continue;
      }
      afterQuantifiedGroup = false;
      switch (c) {
        case '[' -> inClass = true;
        case '(' -> {
          if (next == '?') {
            return "pattern has no (? groups, lookarounds or flags";
          }
          groups.push(false);
        }
        case ')' -> {
          if (groups.isEmpty()) {
            return "pattern has a ) without a (";
          }
          boolean held = groups.pop();
          if (held && !groups.isEmpty()) {
            groups.pop();
            groups.push(true);
          }
          afterQuantifiedGroup = held;
        }
        case '^', '$' -> {
          return "pattern matches the whole value, so leave out ^ and $";
        }
        default -> {}
      }
    }
    if (inClass) {
      return "pattern has a [ without a ]";
    }
    if (!groups.isEmpty()) {
      return "pattern has a ( without a )";
    }
    try {
      Pattern.compile(pattern);
    } catch (PatternSyntaxException e) {
      return "pattern is not a valid expression: " + e.getDescription();
    }
    return null;
  }

  // required_when makes a field required for the records that meet one comparison on another field.
  private Condition readRequiredWhen(Node node, Field field, Map<String, Field> fields) {
    if (field.required()) {
      problem(node, "required_when and required cannot both be set");
      return null;
    }
    if (field.type() == FieldType.BOOLEAN) {
      problem(node, "required_when does not apply to a boolean field");
      return null;
    }
    Condition condition = readCondition(node, fields, "required_when");
    if (condition != null && condition.fields().contains(field.name())) {
      problem(node, "required_when cannot compare the field with itself");
      return null;
    }
    return condition;
  }

  private String readRenamedFrom(String name, Node node) {
    if (node == null) {
      return null;
    }
    String value = scalar(node);
    if (!NAME.matcher(value).matches() || value.equals(name)) {
      problem(node, "renamed_from must be the earlier name of field " + name);
      return null;
    }
    return value;
  }

  private String readDefault(
      FieldType type, List<String> options, boolean unique, boolean multiple, Node node) {
    if (node == null) {
      return null;
    }
    if (multiple) {
      if (type == FieldType.REFERENCE) {
        problem(node, "a reference field has no default");
        return null;
      }
      return readChoicesDefault(options, unique, node);
    }
    String value = scalar(node);
    if (unique) {
      problem(node, "a unique field cannot have a default");
    } else if (type == FieldType.USER) {
      if (!Field.ME.equals(value)) {
        problem(node, "the default of a user field is me, the person who creates the record");
      }
    } else if (type == FieldType.DATETIME) {
      if (!Field.NOW.equals(value)) {
        problem(node, "the default of a datetime field is now, the moment the record is created");
      }
    } else if (type == FieldType.DATE && Field.TODAY.equals(value)) {
      return value;
    } else if (type == FieldType.NUMBER) {
      try {
        new java.math.BigDecimal(value);
      } catch (NumberFormatException e) {
        problem(node, "the default of a number field must be a number");
      }
    } else if (type == FieldType.CHOICE || type == FieldType.UNIT) {
      if (!options.contains(value)) {
        problem(node, "the default must be one of the options");
      }
    } else if (type == FieldType.BOOLEAN) {
      if (!"true".equals(value) && !"false".equals(value)) {
        problem(node, "the default of a boolean field is true or false");
      }
    } else if (type == FieldType.DATE) {
      try {
        LocalDate.parse(value);
      } catch (DateTimeParseException e) {
        problem(
            node,
            "the default of a date field must be a date like 2026-01-31, or today for the day the"
                + " record is created");
      }
    } else if (type != FieldType.TEXT) {
      problem(
          node,
          "only text, number, choice, unit, boolean, date, datetime and user fields can have a"
              + " default");
    }
    return value;
  }

  // The default of a field with several choices: a non-empty list of its options in the order of
  // the options, kept as a JSON array of text so that no option can be mistaken for a separator.
  private String readChoicesDefault(List<String> options, boolean unique, Node node) {
    if (unique) {
      problem(node, "a unique field cannot have a default");
      return null;
    }
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node, "the default of a field with several choices is a non-empty list of options");
      return null;
    }
    Set<String> chosen = new LinkedHashSet<>();
    for (Node item : sequence.getValue()) {
      String value = scalar(item);
      if (!options.contains(value)) {
        problem(item, "the default must be options of the field");
      } else if (!chosen.add(value)) {
        problem(item, "option " + value + " is listed twice in the default");
      }
    }
    StringBuilder json = new StringBuilder("[");
    for (String value : options.stream().filter(chosen::contains).toList()) {
      json.append(json.length() > 1 ? "," : "")
          .append('"')
          .append(
              value
                  .replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t"))
          .append('"');
    }
    return json.append(']').toString();
  }

  // The ui block of an entity: the icon, the menu entry, the columns of the list, the groups of the
  // form and the hints. It only chooses among the fields the entity has and changes no access.
  private Ui readUi(Node node, Map<String, Field> fields, boolean hasProcess) {
    if (node == null) {
      return null;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "ui is a mapping with icon, menu, list, form or hints");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("icon", "menu", "list", "form", "hints"));
    String icon = null;
    Node iconNode = keys.get("icon");
    if (iconNode != null) {
      icon = scalar(iconNode);
      if (!Ui.ICONS.contains(icon)) {
        problem(iconNode, "unknown icon " + icon + ", use " + String.join(", ", Ui.ICONS));
        icon = null;
      }
    }
    Set<String> columns = new LinkedHashSet<>(fields.keySet());
    Ui.LIST_COLUMNS.stream()
        .filter(column -> hasProcess || !List.of("status", "assignee").contains(column))
        .forEach(columns::add);
    return new Ui(
        icon,
        readMenu(keys.get("menu")),
        readListView(keys.get("list"), columns),
        readFormView(keys.get("form"), fields),
        readHints(keys.get("hints"), fields));
  }

  private Menu readMenu(Node node) {
    if (node == null) {
      return null;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "menu is a mapping with group and order");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("group", "order"));
    String group = null;
    if (keys.get("group") != null) {
      group = scalar(keys.get("group"));
      if (group.isBlank() || group.length() > 40) {
        problem(keys.get("group"), "the menu group is text of 1 to 40 characters");
        group = null;
      }
    }
    int order = 0;
    if (keys.get("order") != null) {
      String text = scalar(keys.get("order"));
      if (text.matches("[0-9]{1,4}")) {
        order = Integer.parseInt(text);
      } else {
        problem(keys.get("order"), "the menu order is a whole number from 0 to 9999");
      }
    }
    return new Menu(group, order);
  }

  private ListView readListView(Node node, Set<String> columns) {
    if (node == null) {
      return null;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "list is a mapping with columns and sort");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("columns", "sort"));
    List<String> shown = new ArrayList<>();
    Node columnsNode = keys.get("columns");
    if (columnsNode != null) {
      if (!(columnsNode instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
        problem(columnsNode, "columns is a non-empty list of field names");
      } else {
        for (Node item : sequence.getValue()) {
          String column = scalar(item);
          if (!columns.contains(column)) {
            problem(
                item,
                "column "
                    + column
                    + " is not a field of this entity, use: "
                    + String.join(", ", columns));
          } else if (shown.contains(column)) {
            problem(item, "column " + column + " is listed twice");
          } else {
            shown.add(column);
          }
        }
      }
    }
    String sort = null;
    Node sortNode = keys.get("sort");
    if (sortNode != null) {
      String text = scalar(sortNode);
      String column = text.startsWith("-") ? text.substring(1) : text;
      if (columns.contains(column)) {
        sort = text;
      } else {
        problem(
            sortNode,
            "sort is a column name, with a leading minus for descending, use: "
                + String.join(", ", columns));
      }
    }
    return new ListView(List.copyOf(shown), sort);
  }

  private FormView readFormView(Node node, Map<String, Field> fields) {
    if (node == null) {
      return null;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "form is a mapping with groups");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("groups"));
    Node groupsNode = keys.get("groups");
    if (!(groupsNode instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(
          groupsNode == null ? node : groupsNode,
          "groups is a non-empty list of groups with a label and fields");
      return null;
    }
    List<FormGroup> groups = new ArrayList<>();
    Set<String> placed = new HashSet<>();
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode group)) {
        problem(item, "a group is a mapping with label and fields");
        continue;
      }
      Map<String, Node> parts = mapping(group, Set.of("label", "fields"));
      String label = parts.get("label") == null ? "" : scalar(parts.get("label"));
      if (label.isBlank() || label.length() > 60) {
        problem(
            parts.get("label") == null ? item : parts.get("label"),
            "a group has a label of 1 to 60 characters");
      }
      List<String> names = new ArrayList<>();
      Node fieldsNode = parts.get("fields");
      if (!(fieldsNode instanceof SequenceNode list) || list.getValue().isEmpty()) {
        problem(
            fieldsNode == null ? item : fieldsNode, "a group has a non-empty list of field names");
        continue;
      }
      for (Node field : list.getValue()) {
        String name = scalar(field);
        if (!fields.containsKey(name)) {
          problem(field, "field " + name + " is not a field of this entity");
        } else if (fields.get(name).type() == FieldType.CODE) {
          problem(field, "field " + name + " is a code the system assigns, so it has no input");
        } else if (!placed.add(name)) {
          problem(field, "field " + name + " is in two groups");
        } else {
          names.add(name);
        }
      }
      groups.add(new FormGroup(label, List.copyOf(names)));
    }
    return new FormView(List.copyOf(groups));
  }

  private Map<String, String> readHints(Node node, Map<String, Field> fields) {
    Map<String, String> hints = new LinkedHashMap<>();
    if (node == null) {
      return hints;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "hints maps a field name to a line of help");
      return hints;
    }
    for (NodeTuple tuple : map.getValue()) {
      String name = scalar(tuple.getKeyNode());
      String text = scalar(tuple.getValueNode());
      if (!fields.containsKey(name)) {
        problem(tuple.getKeyNode(), "field " + name + " is not a field of this entity");
      } else if (text.isBlank() || text.length() > 200) {
        problem(tuple.getValueNode(), "a hint is text of 1 to 200 characters");
      } else {
        hints.put(name, text);
      }
    }
    return hints;
  }

  private List<String> readOptions(Node parent, Node node) {
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node == null ? parent : node, "a choice field needs options, a non-empty list");
      return List.of();
    }
    Set<String> options = new LinkedHashSet<>();
    for (Node item : sequence.getValue()) {
      String value = scalar(item);
      if (value.isBlank() || value.length() > 60) {
        problem(item, "an option is text of 1 to 60 characters");
      } else if (!options.add(value)) {
        problem(item, "option " + value + " is listed twice");
      }
    }
    return List.copyOf(options);
  }

  private Map<String, Scope> readAccess(Node parent, Node node, Set<String> roleNames) {
    Map<String, Scope> access = new LinkedHashMap<>();
    if (node == null) {
      problem(parent, "access is required");
      return access;
    }
    if (!(node instanceof MappingNode map) || map.getValue().isEmpty()) {
      problem(node, "access maps at least one role to all, own, read, unit or assigned");
      return access;
    }
    for (NodeTuple tuple : map.getValue()) {
      String role = scalar(tuple.getKeyNode());
      if (!roleNames.contains(role)) {
        problem(tuple.getKeyNode(), "role " + role + " is not declared in roles");
        continue;
      }
      Scope scope = Scope.of(scalar(tuple.getValueNode()));
      if (scope == null) {
        problem(
            tuple.getValueNode(),
            "access of " + role + " must be all, own, read, unit or assigned");
        continue;
      }
      access.put(role, scope);
    }
    return access;
  }

  // An action while the declarations of a model are applied to a family, with the nodes it was
  // declared at so that a problem can point to them.
  private static final class ActionDraft {

    String label;
    List<String> from = new ArrayList<>();
    String to;
    Actor by = Actor.HANDLER;
    boolean needsNote;
    List<String> roles = List.of();
    List<String> require = List.of();
    Condition when;
    String check;
    String byField;
    List<String> approvals = List.of();
    Node node;
    Node fromNode;
    Node toNode;

    static ActionDraft of(Action action) {
      ActionDraft draft = new ActionDraft();
      draft.label = action.label();
      draft.from = new ArrayList<>(action.from());
      draft.to = action.to();
      draft.by = action.by();
      draft.needsNote = action.needsNote();
      draft.roles = action.roles();
      draft.require = action.require();
      draft.when = action.when();
      draft.check = action.check();
      draft.byField = action.byField();
      draft.approvals = action.approvals();
      return draft;
    }
  }

  private Process readProcess(
      Node node, Set<String> roleNames, Map<String, Scope> access, Map<String, Field> fields) {
    if (node == null) {
      return null;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "process is a mapping with handler and a family or states and actions");
      return null;
    }
    Map<String, Node> keys = mapping(map, ProcessSyntax.PROCESS);
    Node familyNode = keys.get("family");
    String family = familyNode == null ? null : scalar(familyNode);
    ProcessFamily template = family == null ? null : ProcessFamily.find(family).orElse(null);
    if (family != null && template == null) {
      problem(
          familyNode,
          "unknown process family, available: " + String.join(", ", ProcessFamily.names()));
      return null;
    }
    List<String> handlers =
        readRoles(map, keys.get("handler"), "handler", "handler role", roleNames, access);
    if (handlers == null) {
      return null;
    }
    ProcessFamily definition = readDefinition(map, keys, template, roleNames, access, fields);
    if (definition == null) {
      return null;
    }
    AutoClose autoClose = readAutoClose(keys.get("auto_close"), family, definition);
    Timing timing = readDeadline(keys.get("deadline"), fields);
    Duration deadline = timing.deadline() == null ? null : timing.deadline().length();
    Due due =
        new Due(timing.by(), timing.values(), readDueAt(keys.get("due_at"), definition, fields));
    return new Process(
        family,
        handlers,
        flag(keys.get("allow_self_decision"), "allow_self_decision"),
        readEditableIn(keys.get("editable_in"), definition),
        deadline,
        timing.deadline() != null && timing.deadline().inDays(),
        readCalendarName(map, keys.get("calendar"), deadline),
        due,
        readEscalations(
            keys.get("escalate"), deadline != null || !due.at().isEmpty(), roleNames, access),
        autoClose.after(),
        autoClose.action(),
        readAfter(keys.get("after"), definition, fields),
        readBooking(map, keys.get("booking"), family, fields),
        definition);
  }

  // The states in which the submitter may edit: one state or a list of states of the process that
  // are not final.
  private List<String> readEditableIn(Node node, ProcessFamily definition) {
    if (node == null) {
      return List.of();
    }
    List<Node> items = node instanceof SequenceNode sequence ? sequence.getValue() : List.of(node);
    if (items.isEmpty()) {
      problem(node, "editable_in needs at least one state");
      return List.of();
    }
    List<String> states = new ArrayList<>();
    for (Node item : items) {
      String name = scalar(item);
      boolean declared = definition.states().stream().anyMatch(state -> state.name().equals(name));
      if (!declared) {
        problem(item, "editable_in names " + name + ", which is not a state of the process");
      } else if (definition.isTerminal(name)) {
        problem(item, "editable_in names " + name + ", a final state, where no record changes");
      } else if (!states.contains(name)) {
        states.add(name);
      }
    }
    return List.copyOf(states);
  }

  // One role or a list of roles, each declared in roles and able to read the records of the entity.
  private List<String> readRoles(
      Node parent,
      Node node,
      String key,
      String what,
      Set<String> roleNames,
      Map<String, Scope> access) {
    if (node == null) {
      problem(parent, key + " must be a role declared in roles");
      return null;
    }
    List<Node> items;
    if (node instanceof SequenceNode sequence) {
      items = sequence.getValue();
      if (items.isEmpty()) {
        problem(node, key + " needs at least one role");
        return null;
      }
    } else if (node instanceof ScalarNode text) {
      String value = text.getValue();
      if (value.contains(",") || value.trim().contains(" ")) {
        problem(node, key + " is one role or a list like [MANAGER, SELLER], got '" + value + "'");
        return null;
      }
      items = List.of(node);
    } else {
      problem(node, key + " is one role or a list of roles");
      return null;
    }
    List<String> roles = new ArrayList<>();
    for (Node item : items) {
      String role = scalar(item);
      if (!roleNames.contains(role)) {
        problem(
            item,
            node instanceof SequenceNode
                ? "role "
                    + role
                    + " in "
                    + key
                    + " is not declared in roles, declared: "
                    + String.join(", ", roleNames)
                : key + " must be a role declared in roles");
      } else if (roles.contains(role)) {
        problem(item, "role " + role + " is listed twice");
      } else if (access.get(role) == null || access.get(role) == Scope.OWN) {
        problem(item, "the " + what + " " + role + " must have access all, read, unit or assigned");
      } else {
        roles.add(role);
      }
    }
    return roles.size() == items.size() ? roles : null;
  }

  // The states and actions of the family with the declarations of the model applied, checked as a
  // whole. Null when something is wrong.
  private ProcessFamily readDefinition(
      MappingNode process,
      Map<String, Node> keys,
      ProcessFamily template,
      Set<String> roleNames,
      Map<String, Scope> access,
      Map<String, Field> fields) {
    int before = problems.size();
    int toleratedBefore = tolerated.size();
    Map<String, State> states = new LinkedHashMap<>();
    Map<String, ActionDraft> actions = new LinkedHashMap<>();
    Map<String, Node> nodes = new HashMap<>();
    String initial = null;
    if (template != null) {
      template.states().stream()
          .filter(state -> !ProcessFamily.WITHDRAWN_STATE.equals(state.name()))
          .forEach(state -> states.put(state.name(), state));
      template.actions().forEach(action -> actions.put(action.name(), ActionDraft.of(action)));
      initial = template.initial();
    }
    readStates(process, keys.get("states"), template != null, states, nodes);
    readActions(
        process, keys.get("actions"), template != null, actions, nodes, roleNames, access, fields);
    Node initialNode = keys.get("initial");
    if (initialNode != null) {
      initial = scalar(initialNode);
    } else if (template == null && !states.isEmpty()) {
      initial = states.keySet().iterator().next();
    }
    if (problems.size() - before > tolerated.size() - toleratedBefore) {
      return null;
    }
    checkDefinition(process, initialNode, initial, states, actions, nodes);
    if (problems.size() - before > tolerated.size() - toleratedBefore) {
      return null;
    }
    List<Action> built = new ArrayList<>();
    actions.forEach(
        (name, draft) ->
            built.add(
                new Action(
                    name,
                    draft.label,
                    List.copyOf(draft.from),
                    draft.to,
                    draft.by,
                    draft.needsNote,
                    List.copyOf(draft.roles),
                    List.copyOf(draft.require),
                    draft.when,
                    draft.check,
                    draft.byField,
                    List.copyOf(draft.approvals))));
    List<State> builtStates = new ArrayList<>(states.values());
    if (actions.containsKey(ProcessFamily.WITHDRAW)) {
      builtStates.add(ProcessFamily.WITHDRAWN);
    }
    return new ProcessFamily(
        template == null ? "custom" : template.name(),
        initial,
        List.copyOf(builtStates),
        List.copyOf(built));
  }

  private void readStates(
      MappingNode process,
      Node node,
      boolean fromFamily,
      Map<String, State> states,
      Map<String, Node> nodes) {
    if (node == null) {
      if (!fromFamily) {
        problem(process, "a process without a family needs states");
      }
      return;
    }
    if (!(node instanceof MappingNode map) || map.getValue().isEmpty()) {
      problem(node, "states is a mapping from a state name to its label and whether it is final");
      return;
    }
    for (NodeTuple tuple : map.getValue()) {
      Node keyNode = tuple.getKeyNode();
      String name = scalar(keyNode);
      if (!NAME.matcher(name).matches()) {
        problem(keyNode, "state name must match [a-z][a-z0-9_]* and be at most 40 characters");
        continue;
      }
      if (ProcessFamily.WITHDRAWN_STATE.equals(name)) {
        problem(keyNode, "state " + name + " is added by the platform for the action withdraw");
        continue;
      }
      if (isNull(tuple.getValueNode())) {
        if (states.remove(name) == null) {
          problem(keyNode, "there is no state " + name + " to remove");
        }
        continue;
      }
      if (!(tuple.getValueNode() instanceof MappingNode spec)) {
        problem(
            tuple.getValueNode(),
            "a state is a mapping with label and terminal, or null to remove it");
        continue;
      }
      Map<String, Node> parts = mapping(spec, ProcessSyntax.STATE);
      State existing = states.get(name);
      String label =
          parts.get("label") != null
              ? scalar(parts.get("label"))
              : existing != null ? existing.label() : name;
      boolean terminal =
          parts.get("terminal") != null
              ? flag(parts.get("terminal"), "terminal")
              : existing != null && existing.terminal();
      states.put(name, new State(name, label, terminal));
      nodes.put("state:" + name, keyNode);
    }
  }

  private void readActions(
      MappingNode process,
      Node node,
      boolean fromFamily,
      Map<String, ActionDraft> actions,
      Map<String, Node> nodes,
      Set<String> roleNames,
      Map<String, Scope> access,
      Map<String, Field> fields) {
    if (node == null) {
      if (!fromFamily) {
        problem(process, "a process without a family needs actions");
      }
      return;
    }
    if (!(node instanceof MappingNode map) || map.getValue().isEmpty()) {
      problem(node, "actions is a mapping from an action name to what it does");
      return;
    }
    for (NodeTuple tuple : map.getValue()) {
      Node keyNode = tuple.getKeyNode();
      String name = scalar(keyNode);
      if (!NAME.matcher(name).matches()) {
        problem(keyNode, "action name must match [a-z][a-z0-9_]* and be at most 40 characters");
        continue;
      }
      if (ProcessSyntax.HISTORY_NAMES.contains(name)) {
        // A stored file that already has such an action keeps it, as it ran before the name was
        // taken; a new file is refused.
        tolerated(
            keyNode,
            "action name "
                + name
                + " is used by the history of a record, choose "
                + "another name");
      }
      if (isNull(tuple.getValueNode())) {
        if (actions.remove(name) == null) {
          problem(keyNode, "there is no action " + name + " to remove");
        }
        continue;
      }
      if (!(tuple.getValueNode() instanceof MappingNode spec)) {
        problem(
            tuple.getValueNode(), "an action is a mapping with from and to, or null to remove it");
        continue;
      }
      ActionDraft draft = actions.get(name);
      boolean added = draft == null;
      if (added) {
        draft = new ActionDraft();
        draft.label = ProcessFamily.WITHDRAW.equals(name) ? ProcessFamily.WITHDRAW_LABEL : name;
      }
      draft.node = keyNode;
      if (readAction(name, spec, draft, added, roleNames, access, fields)) {
        actions.put(name, draft);
      }
    }
  }

  private boolean readAction(
      String name,
      MappingNode spec,
      ActionDraft draft,
      boolean added,
      Set<String> roleNames,
      Map<String, Scope> access,
      Map<String, Field> fields) {
    int before = problems.size();
    boolean withdraw = ProcessFamily.WITHDRAW.equals(name);
    Map<String, Node> parts = mapping(spec, ProcessSyntax.ACTION);
    if (parts.get("label") != null) {
      draft.label = scalar(parts.get("label"));
    }
    if (parts.get("from") != null) {
      draft.fromNode = parts.get("from");
      draft.from = readNames(draft.fromNode, "from");
    }
    if (withdraw) {
      if (parts.get("to") != null || parts.get("by") != null || parts.get("role") != null) {
        problem(
            spec,
            "withdraw is always taken by the owner and ends in " + ProcessFamily.WITHDRAWN_STATE);
      }
      draft.by = Actor.OWNER;
      draft.to = ProcessFamily.WITHDRAWN_STATE;
    } else {
      if (parts.get("to") != null) {
        draft.toNode = parts.get("to");
        draft.to = scalar(draft.toNode);
      }
      if (parts.get("by") != null) {
        String by = scalar(parts.get("by"));
        if ("handler".equals(by)) {
          draft.by = Actor.HANDLER;
        } else if ("owner".equals(by)) {
          draft.by = Actor.OWNER;
        } else {
          problem(parts.get("by"), "by is handler or owner");
        }
      }
      if (parts.get("role") != null) {
        if (draft.by != Actor.HANDLER) {
          problem(parts.get("role"), "role only applies to an action of the handler");
        } else {
          List<String> roles =
              readRoles(
                  spec, parts.get("role"), "role", "role of action " + name, roleNames, access);
          draft.roles = roles == null ? List.of() : roles;
        }
      }
    }
    if (parts.get("needs_note") != null) {
      draft.needsNote = flag(parts.get("needs_note"), "needs_note");
    }
    if (parts.get("require") != null) {
      draft.require = readRequire(parts.get("require"), fields);
    }
    if (parts.get("when") != null) {
      if (isNull(parts.get("when"))) {
        draft.when = null;
      } else if (withdraw || draft.by != Actor.HANDLER) {
        problem(parts.get("when"), "when only applies to an action of the handler");
      } else {
        draft.when = readCondition(parts.get("when"), fields, "when");
      }
    }
    if (parts.get("check") != null) {
      if (isNull(parts.get("check"))) {
        draft.check = null;
      } else {
        draft.check = readName(spec, parts.get("check"), "check");
      }
    }
    if (parts.get("by_field") != null) {
      if (isNull(parts.get("by_field"))) {
        draft.byField = null;
      } else if (withdraw || draft.by != Actor.HANDLER) {
        problem(parts.get("by_field"), "by_field only applies to an action of the handler");
      } else {
        draft.byField = readUserField(parts.get("by_field"), fields, "by_field");
      }
    }
    if (parts.get("approvals") != null) {
      if (isNull(parts.get("approvals"))) {
        draft.approvals = List.of();
      } else if (withdraw || draft.by != Actor.HANDLER) {
        problem(parts.get("approvals"), "approvals only applies to an action of the handler");
      } else {
        List<String> parties = readApprovals(parts.get("approvals"), roleNames, access, fields);
        draft.approvals = parties == null ? List.of() : parties;
      }
    }
    if (draft.byField != null && !draft.approvals.isEmpty()) {
      problem(spec, "by_field and approvals do not go together; name the field in approvals");
    }
    if (added && (draft.from.isEmpty() || (!withdraw && draft.to == null))) {
      problem(spec, "action " + name + " needs " + (withdraw ? "from" : "from and to"));
    }
    return problems.size() == before;
  }

  // The name of a field of this entity that holds a user.
  private String readUserField(Node node, Map<String, Field> fields, String key) {
    String value = scalar(node);
    Field field = fields.get(value);
    if (field == null || field.type() != FieldType.USER) {
      problem(
          node,
          key
              + " must name a field of type user of this entity, fields: "
              + fields.values().stream()
                  .filter(f -> f.type() == FieldType.USER)
                  .map(Field::name)
                  .collect(java.util.stream.Collectors.joining(", ")));
      return null;
    }
    return value;
  }

  // The parties of an approval: a role that can handle the entity, or "field:" and a user field.
  private List<String> readApprovals(
      Node node, Set<String> roleNames, Map<String, Scope> access, Map<String, Field> fields) {
    String example =
        "approvals is a list of at least two parties, each a role or field:<user field>, such as"
            + " [ROLE_A, field:reviewer]";
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().size() < 2) {
      problem(node, example);
      return null;
    }
    List<String> parties = new ArrayList<>();
    for (Node item : sequence.getValue()) {
      String value = scalar(item);
      if (parties.contains(value)) {
        problem(item, "party " + value + " is listed twice");
      } else if (Action.isFieldParty(value)) {
        Field field = fields.get(Action.fieldOf(value));
        if (field == null || field.type() != FieldType.USER) {
          problem(item, "party " + value + " must name a field of type user of this entity");
        } else {
          parties.add(value);
        }
      } else if (!roleNames.contains(value)) {
        problem(item, "party " + value + " is not a role declared in roles; " + example);
      } else if (access.get(value) == null || access.get(value) == Scope.OWN) {
        problem(item, "the party " + value + " must have access all, read, unit or assigned");
      } else {
        parties.add(value);
      }
    }
    return parties.size() == sequence.getValue().size() ? parties : null;
  }

  private List<String> readNames(Node node, String key) {
    List<Node> items = node instanceof SequenceNode sequence ? sequence.getValue() : List.of(node);
    List<String> names = new ArrayList<>();
    for (Node item : items) {
      String value = scalar(item);
      if (value.isBlank() || value.contains(",")) {
        problem(item, key + " is a state name or a list of state names");
      } else if (!names.contains(value)) {
        names.add(value);
      }
    }
    if (names.isEmpty()) {
      problem(node, key + " needs at least one state");
    }
    return names;
  }

  private List<String> readRequire(Node node, Map<String, Field> fields) {
    List<Node> items = node instanceof SequenceNode sequence ? sequence.getValue() : List.of(node);
    List<String> names = new ArrayList<>();
    for (Node item : items) {
      String value = scalar(item);
      Field field = fields.get(value);
      if (field == null) {
        problem(
            item,
            "require must name fields of this entity, fields: "
                + fields.values().stream()
                    .filter(f -> f.type() != FieldType.FILE)
                    .map(Field::name)
                    .collect(java.util.stream.Collectors.joining(", ")));
      } else if (!names.contains(value)) {
        names.add(value);
      }
    }
    return names;
  }

  private static final Pattern CONDITION =
      Pattern.compile("^\\s*([a-z][a-z0-9_]*)\\s*(==|!=|<=|>=|<|>)\\s*(.+?)\\s*$");

  // A condition that joins comparisons: and, or, not or a parenthesis outside quotes.
  private static final Pattern JOINED = Pattern.compile("(^|[\\s(])(and|or|not)(?=[\\s(]|$)|[()]");

  // A condition: one comparison of a field with a value, written as in "amount > 5000000", or
  // comparisons joined by and, or and not with parentheses, as in
  // "amount > 5000000 and (kind == book or kind == pen)". A value that has spaces, parentheses or
  // is and, or or not goes in quotes when comparisons are joined.
  private Condition readCondition(Node node, Map<String, Field> fields, String key) {
    String example =
        key
            + " is a comparison like amount > 5000000, with ==, !=, <, <=, > or >=,"
            + " or comparisons joined by and, or, not and parentheses";
    if (!(node instanceof ScalarNode text)) {
      problem(node, example);
      return null;
    }
    String source = text.getValue();
    if (!JOINED.matcher(source).find()) {
      return readComparison(node, fields, key, source, example);
    }
    Condition parsed;
    try {
      parsed = new ConditionText(source).parse(Comparison::new);
    } catch (ConditionText.Syntax syntax) {
      // One comparison whose value has the word and or or in it, as in "kind == Rock and roll".
      int mark = problems.size();
      Condition single = readComparison(node, fields, key, source, example);
      if (single != null) {
        return single;
      }
      problems.subList(mark, problems.size()).clear();
      problem(node, key + ": " + syntax.getMessage() + "; " + example);
      return null;
    }
    boolean[] failed = {false};
    Condition checked = checkComparisons(parsed, node, fields, key, failed);
    return failed[0] ? null : checked;
  }

  // Each comparison of a condition checked against the type of its field.
  private Condition checkComparisons(
      Condition condition, Node node, Map<String, Field> fields, String key, boolean[] failed) {
    if (condition instanceof Group group) {
      return new Group(
          group.op(),
          group.conditions().stream()
              .map(part -> checkComparisons(part, node, fields, key, failed))
              .toList());
    }
    Comparison leaf = (Comparison) condition;
    Comparison checked =
        comparison(node, fields, key, leaf.field(), leaf.op(), String.valueOf(leaf.value()));
    failed[0] |= checked == null;
    return checked != null ? checked : leaf;
  }

  private Condition readComparison(
      Node node, Map<String, Field> fields, String key, String source, String example) {
    Matcher match = CONDITION.matcher(source);
    if (!match.matches()) {
      problem(node, example);
      return null;
    }
    String value = match.group(3);
    if (value.length() > 1
        && (value.startsWith("\"") && value.endsWith("\"")
            || value.startsWith("'") && value.endsWith("'"))) {
      value = value.substring(1, value.length() - 1);
    }
    return comparison(node, fields, key, match.group(1), match.group(2), value);
  }

  // One comparison of a field of this entity with a value, checked against the type of the field.
  private Comparison comparison(
      Node node, Map<String, Field> fields, String key, String name, String op, String value) {
    Field field = fields.get(name);
    if (field == null || !comparable(field)) {
      problem(
          node,
          key
              + " must name a number, date, choice, text or boolean field of this entity, fields: "
              + fields.values().stream()
                  .filter(ModelParser::comparable)
                  .map(Field::name)
                  .collect(java.util.stream.Collectors.joining(", ")));
      return null;
    }
    if (Condition.ordering(op)
        && field.type() != FieldType.NUMBER
        && field.type() != FieldType.DATE) {
      problem(
          node,
          key
              + " compares "
              + field.name()
              + " with "
              + op
              + ", which only works on a number or date field");
      return null;
    }
    Field other = fields.get(value);
    if (other != null && (field.type() == FieldType.NUMBER || field.type() == FieldType.DATE)) {
      if (other.type() != field.type() || other.multiple()) {
        problem(
            node,
            key
                + " compares "
                + field.name()
                + " with the field "
                + other.name()
                + ", which is not a "
                + field.type().key()
                + " field");
        return null;
      }
      if (other.name().equals(field.name())) {
        problem(node, key + " cannot compare a field with itself");
        return null;
      }
      return new Comparison(field.name(), op, new FieldRef(other.name()));
    }
    if (field.type() == FieldType.DATE) {
      try {
        LocalDate.parse(value);
      } catch (DateTimeParseException notDate) {
        problem(
            node,
            key
                + " compares the date field "
                + field.name()
                + " with '"
                + value
                + "', which is not a date like 2026-01-31");
        return null;
      }
    }
    if (field.type() == FieldType.BOOLEAN && !"true".equals(value) && !"false".equals(value)) {
      problem(
          node,
          key
              + " compares the boolean field "
              + field.name()
              + " with '"
              + value
              + "', which is not true or false");
      return null;
    }
    if (field.type() == FieldType.NUMBER) {
      try {
        return new Comparison(field.name(), op, new java.math.BigDecimal(value));
      } catch (NumberFormatException notNumber) {
        problem(
            node,
            key
                + " compares the number field "
                + field.name()
                + " with '"
                + value
                + "', which is not a number");
        return null;
      }
    }
    if (field.type() == FieldType.CHOICE && !field.options().contains(value)) {
      problem(
          node,
          key
              + " compares "
              + field.name()
              + " with '"
              + value
              + "', which is not one of its options: "
              + String.join(", ", field.options()));
      return null;
    }
    return new Comparison(field.name(), op, value);
  }

  // The fields a condition can compare: a number, a date, a text, a choice of one value or a
  // boolean.
  private static boolean comparable(Field field) {
    return !field.multiple()
        && (field.type() == FieldType.NUMBER
            || field.type() == FieldType.DATE
            || field.type() == FieldType.CHOICE
            || field.type() == FieldType.TEXT
            || field.type() == FieldType.BOOLEAN);
  }

  // The rules that make a set of states and actions a process a record can run through.
  private void checkDefinition(
      MappingNode process,
      Node initialNode,
      String initial,
      Map<String, State> states,
      Map<String, ActionDraft> actions,
      Map<String, Node> nodes) {
    int before = problems.size();
    if (states.isEmpty()) {
      problem(process, "a process needs at least one state");
      return;
    }
    State start = states.get(initial);
    if (start == null) {
      problem(
          initialNode == null ? process : initialNode,
          "initial must be one of the states: " + String.join(", ", states.keySet()));
    } else if (start.terminal()) {
      problem(initialNode == null ? process : initialNode, "the initial state cannot be final");
    }
    if (states.values().stream().noneMatch(State::terminal)) {
      problem(process, "a process needs at least one final state, with terminal: true");
    }
    Set<String> leaving = new HashSet<>();
    Set<String> leavingFreely = new HashSet<>();
    for (Map.Entry<String, ActionDraft> entry : actions.entrySet()) {
      ActionDraft draft = entry.getValue();
      Node at = draft.node == null ? process : draft.node;
      for (String from : draft.from) {
        State state = states.get(from);
        if (state == null) {
          problem(
              draft.fromNode == null ? at : draft.fromNode,
              "action "
                  + entry.getKey()
                  + " leaves "
                  + from
                  + ", which is not a state, states: "
                  + String.join(", ", states.keySet()));
        } else if (state.terminal()) {
          problem(
              draft.fromNode == null ? at : draft.fromNode,
              "action " + entry.getKey() + " leaves the final state " + from);
        } else if (!ProcessFamily.WITHDRAW.equals(entry.getKey())) {
          leaving.add(from);
          if (draft.when == null) {
            leavingFreely.add(from);
          }
        }
      }
      if (!ProcessFamily.WITHDRAW.equals(entry.getKey()) && !states.containsKey(draft.to)) {
        problem(
            draft.toNode == null ? at : draft.toNode,
            "action "
                + entry.getKey()
                + " ends in "
                + draft.to
                + ", which is not a state, states: "
                + String.join(", ", states.keySet()));
      }
      if (draft.by == Actor.OWNER && !draft.roles.isEmpty()) {
        problem(at, "action " + entry.getKey() + " is taken by the owner, so it takes no role");
      }
    }
    if (start == null || problems.size() > before) {
      return;
    }
    for (State state : states.values()) {
      if (!state.terminal() && !leaving.contains(state.name())) {
        problem(
            nodes.getOrDefault("state:" + state.name(), process),
            "state " + state.name() + " has no action leaving it, so a record would stay there");
      } else if (!state.terminal() && !leavingFreely.contains(state.name())) {
        problem(
            nodes.getOrDefault("state:" + state.name(), process),
            "state "
                + state.name()
                + " needs an action leaving it without when, or a record could stay there");
      }
    }
    Set<String> reached = new HashSet<>(Set.of(initial));
    boolean grown = true;
    while (grown) {
      grown = false;
      for (Map.Entry<String, ActionDraft> entry : actions.entrySet()) {
        ActionDraft draft = entry.getValue();
        if (!ProcessFamily.WITHDRAW.equals(entry.getKey())
            && draft.from.stream().anyMatch(reached::contains)
            && reached.add(draft.to)) {
          grown = true;
        }
      }
    }
    for (State state : states.values()) {
      if (!reached.contains(state.name())) {
        problem(
            nodes.getOrDefault("state:" + state.name(), process),
            "state " + state.name() + " can never be reached from " + initial);
      }
    }
  }

  private static boolean isNull(Node node) {
    return node instanceof ScalarNode scalar && Tag.NULL.equals(scalar.getTag());
  }

  private Booking readBooking(
      MappingNode process, Node node, String family, Map<String, Field> fields) {
    boolean reservation = "reservation".equals(family);
    if (node == null) {
      if (reservation) {
        problem(process, "the reservation family needs a booking block");
      }
      return null;
    }
    if (!reservation) {
      problem(node, "booking only applies to the reservation family");
      return null;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "booking is a mapping with resource, starts, ends and capacity");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("resource", "starts", "ends", "capacity"));
    String resource =
        bookingField(map, keys.get("resource"), "resource", FieldType.REFERENCE, fields);
    String starts = bookingField(map, keys.get("starts"), "starts", FieldType.DATETIME, fields);
    String ends = bookingField(map, keys.get("ends"), "ends", FieldType.DATETIME, fields);
    if (starts != null && starts.equals(ends)) {
      problem(keys.get("ends"), "starts and ends must be different fields");
    }
    int capacity = 1;
    Node capacityNode = keys.get("capacity");
    if (capacityNode != null) {
      String text = scalar(capacityNode);
      if (!text.matches("[0-9]{1,6}") || Integer.parseInt(text) < 1) {
        problem(capacityNode, "capacity is a positive whole number");
      } else {
        capacity = Integer.parseInt(text);
      }
    }
    return resource == null || starts == null || ends == null
        ? null
        : new Booking(resource, starts, ends, capacity);
  }

  private String bookingField(
      MappingNode booking, Node node, String key, FieldType type, Map<String, Field> fields) {
    String name = node == null ? null : scalar(node);
    Field field = name == null ? null : fields.get(name);
    if (field == null || field.type() != type || field.multiple()) {
      problem(
          node == null ? booking : node,
          key + " must name a " + type.key() + " field of this entity");
      return null;
    }
    return name;
  }

  private Map<String, List<Completion>> readAfter(
      Node node, ProcessFamily family, Map<String, Field> fields) {
    Map<String, List<Completion>> after = new LinkedHashMap<>();
    if (node == null) {
      return after;
    }
    if (!(node instanceof MappingNode states)) {
      problem(node, "after maps a final state to a list of actions");
      return after;
    }
    for (NodeTuple tuple : states.getValue()) {
      String state = scalar(tuple.getKeyNode());
      if (!family.isTerminal(state)) {
        problem(tuple.getKeyNode(), state + " is not a final state of the process");
        continue;
      }
      if (!(tuple.getValueNode() instanceof SequenceNode list)) {
        problem(tuple.getValueNode(), "a list of actions is required");
        continue;
      }
      List<Completion> items = new ArrayList<>();
      for (Node item : list.getValue()) {
        Completion completion = readCompletion(item, fields);
        if (completion != null) {
          items.add(completion);
        }
      }
      after.put(state, items);
    }
    return after;
  }

  private Completion readCompletion(Node node, Map<String, Field> fields) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "an action is a mapping with do, user and group or group_from");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("do", "user", "group", "group_from"));
    Node doNode = keys.get("do");
    String operation = doNode == null ? null : scalar(doNode);
    if (operation == null || !Completion.OPERATIONS.contains(operation)) {
      problem(
          doNode == null ? map : doNode,
          "unknown action, available: "
              + String.join(", ", Completion.OPERATIONS.stream().sorted().toList()));
      return null;
    }
    Node userNode = keys.get("user");
    String user = userNode == null ? null : scalar(userNode);
    Field userField = user == null ? null : fields.get(user);
    if (user == null
        || (!Completion.CREATOR.equals(user)
            && (userField == null || userField.type() != FieldType.USER))) {
      problem(userNode == null ? map : userNode, "user must be created_by or a user field");
      return null;
    }
    Node groupNode = keys.get("group");
    Node groupFieldNode = keys.get("group_from");
    if ((groupNode == null) == (groupFieldNode == null)) {
      problem(map, "give either group or group_from");
      return null;
    }
    String groupField = groupFieldNode == null ? null : scalar(groupFieldNode);
    if (groupField != null) {
      Field field = fields.get(groupField);
      if (field == null || (field.type() != FieldType.CHOICE && field.type() != FieldType.TEXT)) {
        problem(groupFieldNode, "group_from must be a choice or text field");
        return null;
      }
    }
    return new Completion(
        operation, user, groupNode == null ? null : scalar(groupNode), groupField);
  }

  // The calendar a deadline is counted in: one declared in calendars, on a process with a deadline.
  private String readCalendarName(Node parent, Node node, Duration deadline) {
    if (node == null) {
      return null;
    }
    String name = scalar(node);
    if (deadline == null) {
      problem(node, "calendar counts the deadline, so the process needs a deadline");
      return null;
    }
    if (name == null || !calendarNames.contains(name)) {
      problem(
          node,
          "unknown calendar, declared in calendars: "
              + (calendarNames.isEmpty() ? "none" : String.join(", ", calendarNames)));
      return null;
    }
    return name;
  }

  // The deadline of a process: one length of time, or one per value of a choice field with the
  // length used for any other value.
  private record Timing(Span deadline, String by, Map<String, Span> values) {}

  private Timing readDeadline(Node node, Map<String, Field> fields) {
    Timing none = new Timing(null, null, Map.of());
    if (!(node instanceof MappingNode map)) {
      return new Timing(span(node, "deadline"), null, Map.of());
    }
    Map<String, Node> keys = mapping(map, Set.of("by", "values", "otherwise"));
    Node byNode = keys.get("by");
    Field by = byNode == null ? null : fields.get(scalar(byNode));
    if (by == null || by.type() != FieldType.CHOICE || by.multiple()) {
      problem(byNode == null ? node : byNode, "deadline.by names a choice field with one value");
      return none;
    }
    if (!(keys.get("values") instanceof MappingNode valuesNode)
        || valuesNode.getValue().isEmpty()) {
      problem(node, "deadline.values gives a time to options of " + by.name());
      return none;
    }
    Map<String, Span> values = new LinkedHashMap<>();
    mapping(valuesNode, Set.copyOf(by.options()))
        .forEach(
            (option, value) -> {
              Span span = span(value, "deadline.values." + option);
              if (span != null) {
                values.put(option, span);
              }
            });
    if (keys.get("otherwise") == null) {
      problem(node, "deadline.otherwise is the time for a record with none of the listed values");
      return none;
    }
    return new Timing(
        span(keys.get("otherwise"), "deadline.otherwise"),
        by.name(),
        Collections.unmodifiableMap(values));
  }

  // A number followed by m (minutes), h (hours) or d (days), such as 90m, 72h or 3d.
  private Span span(Node node, String key) {
    Duration length = duration(node, key, "72h");
    return length == null ? null : new Span(length, scalar(node).endsWith("d"));
  }

  // The datetime field that is the deadline of a record while it waits for a handler in a state.
  private Map<String, String> readDueAt(
      Node node, ProcessFamily definition, Map<String, Field> fields) {
    if (node == null) {
      return Map.of();
    }
    if (!(node instanceof MappingNode map) || map.getValue().isEmpty()) {
      problem(node, "due_at is a mapping of a waiting state to a datetime field");
      return Map.of();
    }
    Map<String, String> at = new LinkedHashMap<>();
    for (NodeTuple tuple : map.getValue()) {
      String state = scalar(tuple.getKeyNode());
      Field field = fields.get(scalar(tuple.getValueNode()));
      if (!definition.awaitsHandler(state)) {
        problem(
            tuple.getKeyNode(),
            "due_at names " + state + ", which is not a state that waits for the handler");
      } else if (field == null || field.type() != FieldType.DATETIME) {
        problem(tuple.getValueNode(), "due_at." + state + " names a datetime field");
      } else {
        at.put(state, field.name());
      }
    }
    return Collections.unmodifiableMap(at);
  }

  // The notices sent to other roles while an overdue record stays unhandled: a list of levels,
  // each with the time past the deadline, the roles to tell and how often to repeat.
  private List<Escalation> readEscalations(
      Node node, boolean timed, Set<String> roleNames, Map<String, Scope> access) {
    if (node == null) {
      return List.of();
    }
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(node, "escalate is a list of {after: 24h, to: MANAGER}");
      return List.of();
    }
    if (!timed) {
      problem(node, "escalate counts from the deadline, so the process needs a deadline or due_at");
      return List.of();
    }
    if (sequence.getValue().size() > ProcessSyntax.MAX_ESCALATIONS) {
      problem(node, "escalate has at most " + ProcessSyntax.MAX_ESCALATIONS + " levels");
      return List.of();
    }
    List<Escalation> levels = new ArrayList<>();
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode map)) {
        problem(item, "a level of escalate is {after: 24h, to: MANAGER}");
        continue;
      }
      Map<String, Node> keys = mapping(map, ProcessSyntax.ESCALATION);
      if (keys.get("after") == null) {
        problem(map, "an escalation level needs after, the time past the deadline");
      }
      Duration after =
          keys.get("after") == null ? null : duration(keys.get("after"), "after", "24h");
      List<String> to = readRoles(map, keys.get("to"), "to", "escalation role", roleNames, access);
      int before = problems.size();
      Duration every = null;
      int times = 1;
      if (keys.get("repeat") != null) {
        if (keys.get("repeat") instanceof MappingNode repeat) {
          Map<String, Node> parts = mapping(repeat, ProcessSyntax.REPEAT);
          every = duration(parts.get("every"), "every", "12h");
          times = repeatTimes(repeat, parts.get("times"));
          if (parts.get("every") == null) {
            problem(repeat, "repeat needs every, the time between two notices");
          }
        } else {
          problem(keys.get("repeat"), "repeat is {every: 12h, times: 3}");
        }
      }
      if (after != null && to != null && problems.size() == before) {
        levels.add(new Escalation(after, to, times > 1 ? every : null, times));
      }
    }
    return levels.size() == sequence.getValue().size() ? List.copyOf(levels) : List.of();
  }

  private int repeatTimes(Node repeat, Node node) {
    if (node == null) {
      problem(repeat, "repeat needs times, how many notices a level sends");
      return 1;
    }
    String text = scalar(node);
    try {
      int times = Integer.parseInt(text);
      if (times >= 1 && times <= ProcessSyntax.MAX_REPEATS) {
        return times;
      }
    } catch (NumberFormatException e) {
      // reported below
    }
    problem(node, "times is a whole number from 1 to " + ProcessSyntax.MAX_REPEATS);
    return 1;
  }

  // How long a record waits for its owner before the system takes an action for them: a time
  // alone, for a family that has such an action, or a mapping with the time and the action.
  private AutoClose readAutoClose(Node node, String family, ProcessFamily definition) {
    if (node == null) {
      return new AutoClose(null, null);
    }
    if (node instanceof MappingNode map) {
      Map<String, Node> keys = mapping(map, ProcessSyntax.AUTO_CLOSE);
      Duration after =
          keys.get("after") == null ? null : duration(keys.get("after"), "after", "7d");
      if (keys.get("after") == null) {
        problem(map, "auto_close needs after, the time to wait");
      }
      String action = keys.get("action") == null ? null : scalar(keys.get("action"));
      if (action == null) {
        problem(map, "auto_close needs action, an action of the owner");
        return new AutoClose(null, null);
      }
      return checkedAutoClose(after, action, keys.get("action"), definition);
    }
    Duration after = duration(node, "auto_close", "7d");
    String action =
        family == null ? null : ProcessFamily.defaultAutoCloseAction(family).orElse(null);
    if (action == null) {
      problem(
          node, "auto_close needs an action here, as auto_close: {after: 7d, action: <action>}");
      return new AutoClose(null, null);
    }
    return checkedAutoClose(after, action, node, definition);
  }

  private AutoClose checkedAutoClose(
      Duration after, String action, Node node, ProcessFamily definition) {
    Action found = definition.action(action).orElse(null);
    if (found == null || found.by() != Actor.OWNER || ProcessFamily.WITHDRAW.equals(action)) {
      problem(node, "the action of auto_close must be an action of the owner other than withdraw");
      return new AutoClose(null, null);
    }
    if (found.needsNote()) {
      tolerated(node, "the action of auto_close cannot need a note, as the system writes none");
      return new AutoClose(null, null);
    }
    return new AutoClose(after, action);
  }

  private record AutoClose(Duration after, String action) {}

  private Duration duration(Node node, String key, String example) {
    if (node == null) {
      return null;
    }
    String text = scalar(node);
    Matcher matcher = DEADLINE.matcher(text == null ? "" : text);
    if (!matcher.matches() || Long.parseLong(matcher.group(1)) == 0) {
      problem(node, key + " is a positive number followed by m, h or d, such as " + example);
      return null;
    }
    long amount = Long.parseLong(matcher.group(1));
    return switch (matcher.group(2)) {
      case "m" -> Duration.ofMinutes(amount);
      case "h" -> Duration.ofHours(amount);
      default -> Duration.ofDays(amount);
    };
  }

  private boolean flag(Node node, String what) {
    if (node == null) {
      return false;
    }
    String value = scalar(node);
    if (!"true".equals(value) && !"false".equals(value)) {
      problem(node, what + " must be true or false");
    }
    return "true".equals(value);
  }

  // The values of a mapping by key; unknown keys are problems.
  private Map<String, Node> mapping(MappingNode node, Set<String> allowed) {
    Map<String, Node> keys = new LinkedHashMap<>();
    for (NodeTuple tuple : node.getValue()) {
      String key = scalar(tuple.getKeyNode());
      if (!allowed.contains(key)) {
        problem(tuple.getKeyNode(), unknownKey(node, tuple, key, allowed));
        continue;
      }
      keys.put(key, tuple.getValueNode());
    }
    return keys;
  }

  // Inside { } a comma ends a value, so the rest of an unquoted text reads as a key of its own,
  // one without a value or with spaces in it.
  static String unknownKey(MappingNode node, NodeTuple tuple, String key, Set<String> allowed) {
    String message =
        "unknown key "
            + key
            + ", allowed: "
            + String.join(", ", allowed.stream().sorted().toList());
    boolean leftOfText =
        node.getFlowStyle() == DumperOptions.FlowStyle.FLOW
            && key != null
            && (key.contains(" ")
                || tuple.getValueNode() instanceof ScalarNode value && value.getValue().isEmpty());
    return leftOfText ? message + "; a text with a comma inside { } must be quoted" : message;
  }

  private static String scalar(Node node) {
    return node instanceof ScalarNode scalar ? scalar.getValue() : "";
  }

  // A problem that a stored file may keep: the caller drops the part at fault.
  private void tolerated(Node node, String message) {
    problem(node, message);
    tolerated.add(problems.get(problems.size() - 1));
  }

  private void problem(Node node, String message) {
    if (node == null || node.getStartMark() == null) {
      problems.add(new Problem(0, 0, message));
      return;
    }
    problems.add(
        new Problem(
            node.getStartMark().getLine() + 1, node.getStartMark().getColumn() + 1, message));
  }
}
