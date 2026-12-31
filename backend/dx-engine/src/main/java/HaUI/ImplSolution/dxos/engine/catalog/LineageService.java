// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.catalog;

import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.ModelLinks;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.Scope;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

// Where the value of each field of an applied model comes from, what in the model reads it, and
// where it goes out. It is read from the model file alone: the core keeps the value a person or an
// outside application wrote and does not transform it, so there are no transformation steps.
@Service
public class LineageService {

  // kind is one of the values listed in the description of the endpoint; name and detail say which.
  public record Edge(String kind, String name, String detail) {}

  public record FieldLineage(
      String entity,
      String field,
      String label,
      String type,
      List<Edge> origins,
      List<Edge> uses,
      List<Edge> destinations) {}

  public record Lineage(String model, int version, List<FieldLineage> fields) {}

  private final CatalogService catalog;

  public LineageService(CatalogService catalog) {
    this.catalog = catalog;
  }

  public Lineage of(Model model) {
    Object version = catalog.versions(model.name()).get(0).get("version");
    return lineage(model, ((Number) version).intValue());
  }

  static Lineage lineage(Model model, int version) {
    List<FieldLineage> fields = new ArrayList<>();
    List<ModelLinks.Link> links = ModelLinks.of(model);
    for (Entity entity : model.entities().values()) {
      for (Field field : entity.fields().values()) {
        fields.add(
            new FieldLineage(
                entity.name(),
                field.name(),
                field.label(),
                field.type().key(),
                origins(model, entity, field),
                uses(model, links, entity, field),
                destinations(model, entity, field)));
      }
    }
    return new Lineage(model.name(), version, fields);
  }

  // The roles that may write the entity, the default, and what the value is taken from.
  private static List<Edge> origins(Model model, Entity entity, Field field) {
    List<Edge> out = new ArrayList<>();
    if (field.type() == FieldType.CODE) {
      out.add(new Edge("generated", field.format(), null));
      return out;
    }
    // A calculated, added-up or copied value is filled by the system, from where it names.
    if (field.formula() != null) {
      out.add(new Edge("calculated", field.formula().text(), null));
    } else if (field.rollup() != null) {
      out.add(new Edge("rolled_up", field.rollup().text(), null));
    } else if (field.copy() != null) {
      out.add(new Edge("copied", field.copy().reference() + "." + field.copy().field(), null));
    } else {
      entity
          .access()
          .forEach(
              (role, scope) -> {
                if (scope.canWrite()) {
                  out.add(new Edge("input", role, scope.key()));
                }
              });
    }
    if (field.defaultValue() != null) {
      out.add(new Edge("default", field.defaultValue(), null));
    }
    switch (field.type()) {
      case REFERENCE -> out.add(new Edge("reference", field.to(), null));
      case UNIT ->
          out.add(
              new Edge(
                  "unit",
                  "units",
                  String.join(", ", model.units().stream().map(Model.Unit::name).toList())));
      case FILE -> out.add(new Edge("file", "object store", null));
      default -> {}
    }
    if (field.renamedFrom() != null) {
      out.add(new Edge("renamed_from", field.renamedFrom(), null));
    }
    return out;
  }

  // Every place of the model that names the field, and the unit scope it decides.
  private static List<Edge> uses(
      Model model, List<ModelLinks.Link> links, Entity entity, Field field) {
    List<Edge> out = new ArrayList<>();
    for (ModelLinks.Link link : links) {
      if (link.kind() == ModelLinks.Kind.FIELD
          && entity.name().equals(link.entity())
          && field.name().equals(link.name())) {
        out.add(use(model, entity, field, link));
      }
    }
    if (field.type() == FieldType.UNIT) {
      List<String> roles = rolesWith(entity, Scope.UNIT);
      if (!roles.isEmpty()) {
        out.add(new Edge("unit_scope", String.join(", ", roles), null));
      }
    }
    return out.stream().distinct().toList();
  }

  // The name is the element that names the field, with its record type when that is another one.
  private static Edge use(Model model, Entity entity, Field field, ModelLinks.Link link) {
    String kind = useKind(link.key().substring("entities.".length()));
    Entity from = model.entities().get(link.fromEntity());
    String element = link.from() == null ? from.name() : link.from();
    String name = from.name().equals(entity.name()) ? element : from.name() + "." + element;
    return switch (kind) {
      case "owner" -> new Edge(kind, field.to(), null);
      case "due_at", "after" -> new Edge(kind, name, stateLabel(from, element));
      case "ai_task" -> new Edge(kind, name, from.aiTasks().get(element).label());
      case "document" -> new Edge(kind, name, documentLabel(from, element));
      default -> new Edge(kind, name, link.detail());
    };
  }

  private static String useKind(String key) {
    if (key.startsWith("documents.")) {
      return "document";
    }
    return switch (key) {
      case "fields.required_when" -> "required_when";
      case "fields.valid_when" -> "valid_when";
      case "fields.formula" -> "formula";
      case "fields.rollup" -> "rollup";
      case "fields.copy" -> "copy";
      case "owner_via" -> "owner";
      case "unique" -> "unique";
      case "ai.tasks.input_fields", "ai.tasks.output_field" -> "ai_task";
      case "process.booking.resource", "process.booking.starts", "process.booking.ends" ->
          "booking";
      case "process.deadline.by" -> "deadline";
      case "process.due_at" -> "due_at";
      case "process.after.user", "process.after.group_from" -> "after";
      case "process.actions.require" -> "require";
      case "process.actions.when" -> "when";
      case "process.actions.by_field" -> "by_field";
      case "process.actions.approvals" -> "approvals";
      case "ui.list.columns" -> "list_column";
      case "ui.list.sort" -> "list_sort";
      case "ui.form.groups.fields" -> "form_group";
      case "ui.hints" -> "hint";
      default -> key;
    };
  }

  private static String stateLabel(Entity entity, String state) {
    return entity.process().definition().states().stream()
        .filter(each -> each.name().equals(state))
        .map(ProcessFamily.State::label)
        .findFirst()
        .orElse(state);
  }

  private static String documentLabel(Entity entity, String name) {
    return entity.documents().stream()
        .filter(each -> each.name().equals(name))
        .map(Model.Document::label)
        .findFirst()
        .orElse(name);
  }

  // The history line of a change, which the event feed and the webhook carry, and the archive.
  private static List<Edge> destinations(Model model, Entity entity, Field field) {
    List<Edge> out = new ArrayList<>();
    // A file has no history line, and a code never changes after it is made.
    if (field.type() != FieldType.FILE && field.type() != FieldType.CODE) {
      out.add(new Edge("history", "updated", null));
    }
    out.add(new Edge("feed", "events", null));
    if (model.webhook() != null) {
      out.add(new Edge("webhook", model.webhook(), null));
    }
    if (entity.process() != null) {
      out.add(new Edge("archive", "dxos archive", null));
    }
    return out;
  }

  private static List<String> rolesWith(Entity entity, Scope scope) {
    return entity.access().entrySet().stream()
        .filter(entry -> entry.getValue() == scope)
        .map(Map.Entry::getKey)
        .toList();
  }
}
