// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

// A parsed and validated model file.
// webhook names the target the history of the records goes to, or is null for the default target.
// calendars are the working calendars the processes refer to by name, empty when none is declared.
public record Model(
    int format,
    String name,
    String webhook,
    List<Role> roles,
    List<Unit> units,
    Map<String, Calendar> calendars,
    Map<String, Entity> entities,
    // The name people read on the screens, null when the model gives none.
    String label) {

  // What people read for a role: its description, or its name when it has none.
  public String roleLabel(String roleName) {
    return roles.stream()
        .filter(role -> role.name().equals(roleName))
        .map(Role::description)
        .filter(description -> description != null && !description.isBlank())
        .findFirst()
        .orElse(roleName);
  }

  // What agents may do with an entity: the lines of a record follow the record they belong to.
  public AgentAccess agentAccess(Entity entity) {
    Entity top = entity;
    while (top.ownerVia() != null) {
      top = entities.get(top.fields().get(top.ownerVia()).to());
    }
    return top.agents();
  }

  // The days of the week a calendar works, the working hours of each of those days and the dates
  // that are off. An end of 24:00 is stored as midnight.
  public record Calendar(Set<DayOfWeek> days, List<TimeRange> hours, Set<LocalDate> holidays) {}

  // A span of one day, from start to end; end is midnight for a span that runs to 24:00.
  public record TimeRange(LocalTime start, LocalTime end) {}

  public record Role(String name, String description, boolean staff) {}

  // An organisational unit; its members are the Keycloak group of the same name.
  public record Unit(String name, String label) {}

  // ui is how the entity looks on screen, or null when the model file has no ui block. documents
  // are the print templates of the entity, empty when the model file declares none. uniques are the
  // keys made of several fields, each a list of field names whose values together occur once.
  // agents is what the file declares on the entity itself; Model.agentAccess says what holds.
  public record Entity(
      String name,
      String label,
      Map<String, Field> fields,
      Map<String, Scope> access,
      Process process,
      String ownerVia,
      Ui ui,
      List<Document> documents,
      Map<String, AiTask> aiTasks,
      AgentAccess agents,
      boolean addsAfterClose,
      List<List<String>> uniques) {

    public Entity {
      uniques = uniques == null ? List.of() : uniques.stream().map(List::copyOf).toList();
      documents = documents == null ? List.of() : List.copyOf(documents);
      aiTasks =
          aiTasks == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(aiTasks));
    }

    public Entity(
        String name,
        String label,
        Map<String, Field> fields,
        Map<String, Scope> access,
        Process process,
        String ownerVia,
        Ui ui,
        List<Document> documents) {
      this(
          name,
          label,
          fields,
          access,
          process,
          ownerVia,
          ui,
          documents,
          Map.of(),
          AgentAccess.NONE,
          false,
          List.of());
    }

    // The entity with another process, as a record created under earlier rules runs it.
    public Entity withProcess(Process other) {
      return new Entity(
          name,
          label,
          fields,
          access,
          other,
          ownerVia,
          ui,
          documents,
          aiTasks,
          agents,
          addsAfterClose,
          uniques);
    }

    // An entity without a ui block and without documents.
    public Entity(
        String name,
        String label,
        Map<String, Field> fields,
        Map<String, Scope> access,
        Process process,
        String ownerVia) {
      this(name, label, fields, access, process, ownerVia, null, List.of());
    }

    public Optional<Field> field(String fieldName) {
      return Optional.ofNullable(fields.get(fieldName));
    }

    // The field that names the unit a record belongs to.
    public Optional<Field> unitField() {
      return fields.values().stream().filter(f -> f.type() == FieldType.UNIT).findFirst();
    }
  }

  public record AiTask(
      String label, List<String> inputFields, String outputField, String classifier) {
    public AiTask {
      inputFields = List.copyOf(inputFields);
    }
  }

  // A print template: the PDF a record becomes. when lists the states in which the record can be
  // printed, any state when empty. file is the name of the download without .pdf, and file, title
  // and the texts hold placeholders written {{field}}, filled from the record.
  public record Document(
      String name, String label, String file, List<String> when, String title, List<Block> body) {

    public static final int MAX_PER_ENTITY = 10;
    public static final int MAX_BLOCKS = 60;
    public static final int MAX_TEXT = 2000;
    public static final int MAX_FILE = 80;
    public static final int MAX_COLUMNS = 8;
    public static final int MAX_SIGNATURES = 4;
    public static final Pattern PLACEHOLDER =
        Pattern.compile("\\{\\{([a-z][a-z0-9_]*(?:\\|words)?)}}");

    public Document {
      when = List.copyOf(when);
      body = List.copyOf(body);
    }

    // One part of the page, written as a mapping with one key: heading, text, fields or signatures.
    public sealed interface Block permits Heading, Text, Fields, Lines, Signatures {}

    public record Heading(String text) implements Block {}

    // Paragraphs separated by a blank line.
    public record Text(String text) implements Block {}

    // A table of label and value for each named field.
    public record Fields(List<String> fields) implements Block {
      public Fields {
        fields = List.copyOf(fields);
      }
    }

    // A table of the records of a child entity that belong to the printed one, a column per field.
    // total names the number columns a last row adds up.
    public record Lines(String entity, List<String> fields, List<String> total) implements Block {
      public Lines {
        fields = List.copyOf(fields);
        total = List.copyOf(total);
      }
    }

    // Captions of the people who sign, side by side, each over a blank space.
    public record Signatures(List<String> captions) implements Block {
      public Signatures {
        captions = List.copyOf(captions);
      }
    }
  }

  // renamedFrom names the column this field had in the version before; defaultValue fills existing
  // and new rows. multiple lets a choice field hold several options. min and max bound a number or
  // date, as canonical text; pattern bounds a text and matches the whole value. requiredWhen makes
  // the field required only for the records that meet the condition. format is the shape of the
  // code of a code field, such as HS-{year}-{seq:5}. validWhen is the condition a record must meet
  // for the field to hold a value, usually a comparison with another field. formula works the value
  // out from other fields, so that nobody gives it.
  public record Field(
      String name,
      FieldType type,
      String label,
      boolean required,
      boolean unique,
      List<String> options,
      String to,
      String renamedFrom,
      String defaultValue,
      boolean multiple,
      String min,
      String max,
      String pattern,
      ProcessFamily.Condition requiredWhen,
      String format,
      ProcessFamily.Condition validWhen,
      Formula formula,
      Rollup rollup,
      Copy copy,
      List<String> filledBy,
      boolean fromMyUnits) {

    // A number the system adds up or counts from the records that belong to this one: function is
    // sum or count, entity the entity of those records, field the number they add up (null for
    // count).
    public record Rollup(String function, String entity, String field) {

      public String text() {
        return function + "(" + entity + (field == null ? "" : "." + field) + ")";
      }
    }

    // A value the system copies once, when a record is created or its reference field changes, from
    // a field of the record the reference field names.
    public record Copy(String reference, String field) {

      public String text() {
        return reference + "." + field;
      }
    }

    // The words a date, a datetime and a user field take as default: the day, the moment or the
    // person of the request that creates the record.
    public static final String TODAY = "today";
    public static final String NOW = "now";
    public static final String ME = "me";
    // The most records one field with several references lists.
    public static final int MAX_REFERENCES = 200;

    // Whether the default is worked out when a record is created, not a value kept in the column.
    public boolean dynamicDefault() {
      return defaultValue != null
          && (type == FieldType.DATE && TODAY.equals(defaultValue)
              || type == FieldType.DATETIME && NOW.equals(defaultValue)
              || type == FieldType.USER && ME.equals(defaultValue));
    }

    // Whether the field holds the ids of several records.
    public boolean references() {
      return type == FieldType.REFERENCE && multiple;
    }

    // Whether the system fills the field, so that nobody gives its value.
    public boolean calculated() {
      return formula != null || rollup != null || copy != null;
    }

    // A field with no validity condition and no formula.
    public Field(
        String name,
        FieldType type,
        String label,
        boolean required,
        boolean unique,
        List<String> options,
        String to,
        String renamedFrom,
        String defaultValue,
        boolean multiple,
        String min,
        String max,
        String pattern,
        ProcessFamily.Condition requiredWhen,
        String format) {
      this(
          name,
          type,
          label,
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
          requiredWhen,
          format,
          null,
          null,
          null,
          null,
          List.of(),
          false);
    }

    // The field with the conditions and formula that name other fields, which are read once every
    // field of the entity is known.
    public Field withRules(
        ProcessFamily.Condition requiredWhen,
        ProcessFamily.Condition validWhen,
        Formula formula,
        Rollup rollup,
        Copy copy) {
      return new Field(
          name,
          type,
          label,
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
          requiredWhen,
          format,
          validWhen,
          formula,
          rollup,
          copy,
          filledBy,
          fromMyUnits);
    }

    // The field with the roles that fill it: a person without one of them reads it but gives no
    // value for it.
    public Field withFilledBy(List<String> roles) {
      return new Field(
          name,
          type,
          label,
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
          requiredWhen,
          format,
          validWhen,
          formula,
          rollup,
          copy,
          List.copyOf(roles),
          fromMyUnits);
    }

    // The field that takes only the units of the person who writes it.
    public Field withFromMyUnits(boolean value) {
      return new Field(
          name,
          type,
          label,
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
          requiredWhen,
          format,
          validWhen,
          formula,
          rollup,
          copy,
          filledBy,
          value);
    }

    // A field without multiple, bounds, pattern, condition or format.
    public Field(
        String name,
        FieldType type,
        String label,
        boolean required,
        boolean unique,
        List<String> options,
        String to,
        String renamedFrom,
        String defaultValue) {
      this(
          name,
          type,
          label,
          required,
          unique,
          options,
          to,
          renamedFrom,
          defaultValue,
          false,
          null,
          null,
          null,
          null,
          null);
    }
  }

  // How an entity looks on screen: an icon from ICONS, the columns and sort of the list (a field or
  // one of LIST_COLUMNS, a leading minus sorts descending), the groups of the form (a field in no
  // group follows them) and a line of help per field.
  public record Ui(
      String icon, Menu menu, ListView list, FormView form, Map<String, String> hints) {

    public static final List<String> ICONS =
        List.of(
            "description",
            "folder",
            "inbox",
            "person",
            "group",
            "school",
            "assignment",
            "event",
            "room",
            "computer",
            "build",
            "inventory",
            "payments",
            "support",
            "shield",
            "settings",
            "list",
            "calendar",
            "chat",
            "local_shipping");

    // The columns every record has, beside the fields of its entity.
    public static final List<String> LIST_COLUMNS =
        List.of("status", "created_by", "assignee", "created_at", "updated_at");

    public record Menu(String group, int order) {}

    public record ListView(List<String> columns, String sort) {}

    public record FormView(List<FormGroup> groups) {}

    public record FormGroup(String label, List<String> fields) {}
  }

  // A length of time of a deadline; inDays when it was written in days, which a calendar counts in
  // working days.
  public record Span(Duration length, boolean inDays) {}

  // How handle_by differs between records: by is a choice field whose values replace the deadline,
  // and at names, for a waiting state, the datetime field that is the deadline there.
  public record Due(String by, Map<String, Span> values, Map<String, String> at) {
    public static final Due NONE = new Due(null, Map.of(), Map.of());
  }

  // The process an entity runs: the family it started from (null when it declares every state and
  // action itself), the roles that handle its records, whether the creator of a record may handle
  // it,
  // and how long a handler has before a record counts as overdue (null for no deadline).
  // A deadline in days (deadlineInDays) counts working days when the process has a calendar, and
  // calendar names the entry of calendars the deadline is counted in (null for round the clock).
  // Escalations are the notices sent to other roles as an overdue record stays unhandled (empty for
  // none). AutoClose
  // is
  // how long a record waits for its owner before the system takes autoCloseAction for them (both
  // null for never). After maps a final state to the actions taken when a record reaches it.
  // Booking
  // is set for the reservation family only. Definition is the states and actions the entity ends up
  // with after the declarations of the model are applied to the family.
  // EditableIn lists the states in which the submitter of a record may change it and its lines,
  // whoever else the lock holds; empty when every open state allows it.
  public record Process(
      String family,
      List<String> handlers,
      boolean allowSelfDecision,
      List<String> editableIn,
      Duration deadline,
      boolean deadlineInDays,
      String calendar,
      Due due,
      List<Escalation> escalations,
      Duration autoClose,
      String autoCloseAction,
      Map<String, List<Completion>> after,
      Booking booking,
      ProcessFamily definition) {

    // Whether the steps differ from those of the family, so the entity needs a BPMN file of its
    // own.
    public boolean ownFlow() {
      return family == null
          || !ProcessFamily.find(family)
              .map(template -> template.sameFlowAs(definition))
              .orElse(false);
    }

    // The process a record created under these rules runs now: the steps, the deadline, the
    // calendar, the completion and the self decision stay, and what applies at once to every
    // record (the handlers, the states a submitter may edit in, the escalations, the auto close
    // that still fits, the labels and the
    // roles of the actions) comes from the latest process.
    public Process withAtOnceFrom(Process latest) {
      boolean closes =
          latest.autoCloseAction == null || definition.action(latest.autoCloseAction).isPresent();
      return new Process(
          family,
          latest.handlers,
          allowSelfDecision,
          latest.editableIn,
          deadline,
          deadlineInDays,
          calendar,
          due,
          latest.escalations,
          closes ? latest.autoClose : autoClose,
          closes ? latest.autoCloseAction : autoCloseAction,
          after,
          booking,
          definition.withAtOnceFrom(latest.definition));
    }

    // The key of the BPMN process the records of the entity run.
    public String processKey(String modelName, String entityName) {
      return ownFlow() ? modelName + "." + entityName : family;
    }

    // Whether records of this process get a handle_by.
    public boolean timed() {
      return deadline != null || !due.at().isEmpty();
    }

    // The time a handler has for a record whose deadline field holds the choice, or null when the
    // process counts no time.
    public Span spanFor(Object choice) {
      Span span = choice == null ? null : due.values().get(choice.toString());
      if (span != null) {
        return span;
      }
      return deadline == null ? null : new Span(deadline, deadlineInDays);
    }

    // The roles that may take an action of the handler.
    public List<String> rolesFor(ProcessFamily.Action action) {
      List<String> base = action.roles().isEmpty() ? handlers : action.roles();
      if (action.approvals().isEmpty()) {
        return base;
      }
      // A party that is a role brings that role; a party that is a field is any holder of the base.
      java.util.Set<String> roles = new java.util.LinkedHashSet<>();
      for (String party : action.approvals()) {
        if (ProcessFamily.Action.isFieldParty(party)) {
          roles.addAll(base);
        } else {
          roles.add(party);
        }
      }
      return List.copyOf(roles);
    }

    // The roles that may take a handler action on a record in the state.
    public java.util.Set<String> rolesIn(String state) {
      java.util.Set<String> roles = new java.util.LinkedHashSet<>();
      definition.actions().stream()
          .filter(action -> action.by() == ProcessFamily.Actor.HANDLER && action.allowedIn(state))
          .forEach(action -> roles.addAll(rolesFor(action)));
      return roles;
    }

    // Every role that takes part in handling.
    public java.util.Set<String> allRoles() {
      java.util.Set<String> roles = new java.util.LinkedHashSet<>(handlers);
      definition.actions().forEach(action -> roles.addAll(rolesFor(action)));
      return roles;
    }
  }

  // The start of the name of a trial model; a model file cannot be named this way.
  public static final String TRIAL_PREFIX = "dxtrial_";

  // The account id of a role played in a trial run; there is no user behind it.
  public static String trialActor(String role) {
    return "trial:" + role;
  }

  public boolean isTrial() {
    return name.startsWith(TRIAL_PREFIX);
  }

  // The same model under another name, the webhook target left out.
  public Model renamed(String newName) {
    return new Model(format, newName, null, roles, units, calendars, entities, label);
  }

  // Name of the PostgreSQL schema that holds the tables of this model.
  public String schema() {
    return "m_" + name;
  }

  public Optional<Entity> entity(String entityName) {
    return Optional.ofNullable(entities.get(entityName));
  }
}
