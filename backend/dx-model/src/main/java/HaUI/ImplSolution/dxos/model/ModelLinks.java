// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import java.util.ArrayList;
import java.util.List;

// Every place of a model that names another part of it: the one answer to what leans on a field,
// role, state, record type, calendar or action. It is read from the model alone each time.
public final class ModelLinks {

  public enum Kind {
    FIELD,
    ROLE,
    STATE,
    ENTITY,
    CALENDAR,
    ACTION
  }

  // In the record type fromEntity, the element from names the part called name through the key of
  // the model file. from is null when the record type itself names it. entity is the record type
  // that the named field, state or action belongs to, and null for the other kinds. detail is the
  // condition, formula or source that reads it, where there is one.
  public record Link(
      String key,
      String fromEntity,
      String from,
      Kind kind,
      String entity,
      String name,
      String detail) {}

  private ModelLinks() {}

  public static List<Link> of(Model model) {
    List<Link> links = new ArrayList<>();
    model.entities().values().forEach(entity -> new Reader(model, entity, links).read());
    return List.copyOf(links);
  }

  private record Reader(Model model, Model.Entity entity, List<Link> links) {

    void read() {
      entity.fields().values().forEach(this::field);
      if (entity.ownerVia() != null) {
        named("owner_via", null, entity.ownerVia(), null);
      }
      entity.access().keySet().forEach(role -> role("access", null, role));
      for (List<String> unique : entity.uniques()) {
        String key = String.join(", ", unique);
        unique.forEach(name -> named("unique", key, name, null));
      }
      entity
          .aiTasks()
          .forEach(
              (task, spec) -> {
                spec.inputFields()
                    .forEach(name -> named("ai.tasks.input_fields", task, name, null));
                named("ai.tasks.output_field", task, spec.outputField(), null);
              });
      if (entity.process() != null) {
        process(entity.process());
      }
      if (entity.ui() != null) {
        ui(entity.ui());
      }
      entity.documents().forEach(this::document);
    }

    private void field(Model.Field field) {
      String from = field.name();
      condition("fields.required_when", from, field.requiredWhen());
      condition("fields.valid_when", from, field.validWhen());
      if (field.formula() != null) {
        String text = field.formula().text();
        field.formula().fields().forEach(name -> named("fields.formula", from, name, text));
      }
      if (field.to() != null) {
        add("fields.to", from, Kind.ENTITY, null, field.to(), null);
      }
      if (field.rollup() != null) {
        var rollup = field.rollup();
        add("fields.rollup", from, Kind.ENTITY, null, rollup.entity(), rollup.text());
        if (rollup.field() != null) {
          add("fields.rollup", from, Kind.FIELD, rollup.entity(), rollup.field(), rollup.text());
        }
      }
      if (field.copy() != null) {
        var copy = field.copy();
        String source = entity.fields().get(copy.reference()).to();
        named("fields.copy", from, copy.reference(), copy.text());
        add("fields.copy", from, Kind.FIELD, source, copy.field(), copy.text());
      }
      field.filledBy().forEach(role -> role("fields.filled_by", from, role));
    }

    private void process(Model.Process process) {
      process.handlers().forEach(role -> role("process.handler", null, role));
      process.editableIn().forEach(state -> state("process.editable_in", null, state));
      if (process.due().by() != null) {
        named("process.deadline.by", null, process.due().by(), null);
      }
      process
          .due()
          .at()
          .forEach(
              (state, field) -> {
                state("process.due_at", state, state);
                named("process.due_at", state, field, null);
              });
      if (process.calendar() != null) {
        add("process.calendar", null, Kind.CALENDAR, null, process.calendar(), null);
      }
      process
          .escalations()
          .forEach(level -> level.to().forEach(role -> role("process.escalate.to", null, role)));
      if (process.autoCloseAction() != null) {
        add(
            "process.auto_close.action",
            null,
            Kind.ACTION,
            entity.name(),
            process.autoCloseAction(),
            null);
      }
      process.after().forEach(this::completions);
      if (process.booking() != null) {
        named("process.booking.resource", "resource", process.booking().resource(), null);
        named("process.booking.starts", "starts", process.booking().starts(), null);
        named("process.booking.ends", "ends", process.booking().ends(), null);
      }
      state("process.initial", null, process.definition().initial());
      process.definition().actions().forEach(this::action);
    }

    private void completions(String state, List<Completion> completions) {
      state("process.after", state, state);
      for (Completion completion : completions) {
        named("process.after.user", state, completion.user(), null);
        named("process.after.group_from", state, completion.groupField(), null);
      }
    }

    private void action(ProcessFamily.Action action) {
      String from = action.name();
      action.from().forEach(state -> state("process.actions.from", from, state));
      state("process.actions.to", from, action.to());
      action.roles().forEach(role -> role("process.actions.role", from, role));
      action.require().forEach(name -> named("process.actions.require", from, name, null));
      condition("process.actions.when", from, action.when());
      named("process.actions.by_field", from, action.byField(), null);
      for (String party : action.approvals()) {
        if (ProcessFamily.Action.isFieldParty(party)) {
          String field = ProcessFamily.Action.fieldOf(party);
          named("process.actions.approvals", from, field, null);
        } else {
          role("process.actions.approvals", from, party);
        }
      }
    }

    private void ui(Model.Ui ui) {
      if (ui.list() != null) {
        ui.list().columns().forEach(name -> named("ui.list.columns", null, name, null));
        String sort = ui.list().sort();
        if (sort != null) {
          named("ui.list.sort", null, sort.startsWith("-") ? sort.substring(1) : sort, null);
        }
      }
      if (ui.form() != null) {
        for (var group : ui.form().groups()) {
          group.fields().forEach(name -> named("ui.form.groups.fields", group.label(), name, null));
        }
      }
      ui.hints().keySet().forEach(name -> named("ui.hints", null, name, null));
    }

    private void document(Model.Document document) {
      String from = document.name();
      document.when().forEach(state -> state("documents.when", from, state));
      written("documents.file", from, document.file());
      written("documents.title", from, document.title());
      for (Model.Document.Block block : document.body()) {
        switch (block) {
          case Model.Document.Heading heading ->
              written("documents.body.heading", from, heading.text());
          case Model.Document.Text text -> written("documents.body.text", from, text.text());
          case Model.Document.Signatures signatures ->
              signatures
                  .captions()
                  .forEach(caption -> written("documents.body.signatures", from, caption));
          case Model.Document.Fields fields ->
              fields.fields().forEach(name -> named("documents.body.fields", from, name, null));
          case Model.Document.Lines lines -> lines(from, lines);
        }
      }
    }

    private void lines(String from, Model.Document.Lines lines) {
      add("documents.body.lines.entity", from, Kind.ENTITY, null, lines.entity(), null);
      var fields = model.entities().get(lines.entity()).fields();
      lines.fields().stream()
          .filter(fields::containsKey)
          .forEach(
              name ->
                  add("documents.body.lines.fields", from, Kind.FIELD, lines.entity(), name, null));
      lines
          .total()
          .forEach(
              name ->
                  add("documents.body.lines.total", from, Kind.FIELD, lines.entity(), name, null));
    }

    // The fields written as {{name}} or {{name|words}} in the text of a document.
    private void written(String key, String from, String text) {
      if (text == null) {
        return;
      }
      var placeholder = Model.Document.PLACEHOLDER.matcher(text);
      while (placeholder.find()) {
        named(key, from, placeholder.group(1).replace("|words", ""), null);
      }
    }

    private void condition(String key, String from, ProcessFamily.Condition condition) {
      if (condition == null) {
        return;
      }
      String detail = describe(condition);
      condition.fields().forEach(name -> named(key, from, name, detail));
    }

    // A field of this record type. A name that is no field, such as created_by or a column the
    // system keeps, leans on nothing the model declares.
    private void named(String key, String from, String name, String detail) {
      if (name != null && entity.fields().containsKey(name)) {
        add(key, from, Kind.FIELD, entity.name(), name, detail);
      }
    }

    private void role(String key, String from, String role) {
      add(key, from, Kind.ROLE, null, role, null);
    }

    private void state(String key, String from, String state) {
      add(key, from, Kind.STATE, entity.name(), state, null);
    }

    private void add(String key, String from, Kind kind, String owner, String name, String detail) {
      links.add(new Link("entities." + key, entity.name(), from, kind, owner, name, detail));
    }

    private static String describe(ProcessFamily.Condition condition) {
      return condition instanceof ProcessFamily.Comparison comparison
          ? comparison.op()
              + " "
              + (comparison.value() instanceof ProcessFamily.FieldRef ref
                  ? ref.field()
                  : comparison.value())
          : condition.text();
    }
  }
}
