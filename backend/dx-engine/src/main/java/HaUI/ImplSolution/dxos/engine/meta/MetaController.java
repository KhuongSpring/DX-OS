// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.meta;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.exception.ActionNotAllowedException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.apply.DdlGenerator;
import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.engine.data.DataService.Access;
import HaUI.ImplSolution.dxos.engine.process.ProcessInfo;
import HaUI.ImplSolution.dxos.engine.registry.ModelClient;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Actor;
import HaUI.ImplSolution.dxos.model.Scope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/meta/models")
@Tag(name = "Metadata", description = "What the applied models contain, as seen by the caller")
public class MetaController {

  // validWhen is the condition the record must meet for the field to hold a value; formula is the
  // text that works out a calculated field, rollup what it adds up or counts from the records that
  // belong to this one and copy where it takes its value from; a client shows these and never sends
  // them.
  // multiple, min, max, pattern and requiredWhen are null (multiple false) when the field does not
  // declare them; min and max are text, a number as written or a date as YYYY-MM-DD. format is the
  // shape of the code of a code field. writableUnits is the units the caller may give for a unit
  // field that takes only the units of its writer, and null when any unit may be given.
  // formerOptions are the choices or units that closed records still hold though the model no
  // longer offers them, with the label people read.
  // defaultValue is what a new record holds when nobody gives the field: a value of the field, a
  // number as text like min and max so that no digit is lost, or today, now or me for the day, the
  // moment or the person of the request, null without one.
  // required says a new record must be given the field; mandatory says a write may not empty it,
  // even where a default lets a new record leave the field out.
  public record FieldMeta(
      String name,
      String label,
      String type,
      boolean required,
      boolean unique,
      List<String> options,
      String reference,
      boolean multiple,
      String min,
      String max,
      String pattern,
      ProcessFamily.Condition requiredWhen,
      String format,
      ProcessFamily.Condition validWhen,
      String formula,
      String rollup,
      String copy,
      List<String> filledBy,
      boolean writable,
      List<String> writableUnits,
      List<Model.Unit> formerOptions,
      Object defaultValue,
      boolean mandatory) {}

  public record EntityMeta(
      String name,
      String label,
      List<FieldMeta> fields,
      boolean hasProcess,
      ProcessInfo process,
      String unitField,
      boolean canRead,
      boolean canWrite,
      // Whether the caller writes only the records they own, as a person held to editableIn is.
      boolean writesOwnOnly,
      boolean canHandle,
      boolean canAssign,
      Long modelVersion,
      List<String> handlerActions,
      Model.Ui ui,
      List<DocumentMeta> documents,
      // The version of the process rules that new records carry, and the earlier versions that
      // records still carry, each with the rules as those records run them.
      Integer processVersion,
      Map<Integer, ProcessInfo> processVersions,
      // The parsed tasks expose their resolved engine and classifier name to assistant clients.
      Map<String, Model.AiTask> aiTasks,
      // The field that points to the record this one belongs to, and whether new records are still
      // taken once that one is closed.
      String ownerVia,
      boolean addsAfterClose,
      // The keys of several fields whose values together occur once.
      List<List<String>> uniques,
      // What the AI agents of the people who read the entity may do with it, none, read or prepare.
      String agents) {}

  // A print template as the screens need it: when is empty for a template of any state.
  public record DocumentMeta(String name, String label, List<String> when) {}

  // held is true for a model that is being applied or needs reconciliation; it has no entities
  // then. retired is true for a model that can be read but not written.
  // label is the name people read, null when the model gives none.
  public record ModelMeta(
      String name,
      String label,
      List<Model.Unit> units,
      List<EntityMeta> entities,
      boolean held,
      boolean retired,
      Long modelVersion) {}

  private final ModelRegistry registry;
  private final DataService data;
  private final UserContext user;
  private final AgentCaller agents;

  public MetaController(
      ModelRegistry registry, DataService data, UserContext user, AgentCaller agents) {
    this.registry = registry;
    this.data = data;
    this.user = user;
    this.agents = agents;
  }

  @GetMapping
  @Operation(
      summary = "Applied models with the entities the caller can reach",
      description =
          "An entity no role of the caller reaches is left out, for an AI agent also one that is"
              + " not open to agents, and so is a model with no"
              + " entity left. A model that is held is listed with held = true and no entities, only"
              + " when the caller reaches one of its entities. retired is true for a model that"
              + " can be read but not written; every write to it is 409 MODEL_RETIRED. modelVersion is the applied version"
              + " for conditional actions and assignment; null while the model is held. Completion"
              + " effects have asynchronous=true because they are queued in the outbox; this is not"
              + " a delivery receipt.")
  public ApiResponse<List<ModelMeta>> models() {
    List<ModelMeta> models =
        new ArrayList<>(
            registry.all().stream()
                .map(
                    model -> {
                      long version = registry.version(model.name());
                      return new ModelMeta(
                          model.name(),
                          model.label(),
                          model.units(),
                          model.entities().values().stream()
                              .filter(entity -> data.access(model, entity).read())
                              .map(entity -> describe(model, entity, version))
                              .toList(),
                          false,
                          registry.isRetired(model.name()),
                          version);
                    })
                .filter(model -> !model.entities().isEmpty())
                .toList());
    registry.held().stream()
        .filter(
            model ->
                model.entities().values().stream()
                    .anyMatch(entity -> data.access(model, entity).read()))
        .forEach(
            model ->
                models.add(
                    new ModelMeta(
                        model.name(), model.label(), model.units(), List.of(), true, false, null)));
    return ApiResponse.success(models);
  }

  @GetMapping("/{model}/entities/{entity}")
  @Operation(
      summary = "Fields, process and permissions of one entity for the caller",
      description =
          "modelVersion identifies the applied model. In a retired model canWrite, canHandle and"
              + " canAssign are false and handlerActions is empty. process.effects maps destination states to"
              + " queued effects; asynchronous effects may still be pending after an action."
              + " handlerActions lists the process actions the roles of the caller may take,"
              + " so a client shows only the buttons that can work. fields[].formerOptions are the choices or units the model no longer offers that closed records the caller reads still hold; no write takes one. process.actions[].when, when not"
              + " null, is {field, op, value}: the action is taken only on a record whose field meets"
              + " the comparison (op is one of ==, !=, <, <=, >, >=; a field without a value never"
              + " does), otherwise it is refused with 409 and data.reason CONDITION_NOT_MET."
              + " process.afterStart lists the actions of a booking taken only once its time has"
              + " started, refused with 409 and data.reason NOT_STARTED before."
              + " process.escalations[].toLabels is what people read for the roles in to."
              + " fields[].defaultValue is what a new record holds when the field is not sent: a"
              + " value of the field, a number as text like min and max, or today, now or me for the"
              + " day, the moment or the person of the request. fields[].mandatory is true when a"
              + " write may not leave the field empty; required is false for such a field with a"
              + " default, which a new record may leave out. A record closed before the field became"
              + " mandatory may still hold no value. agents says what the AI agents of the people"
              + " who read the entity may do with it: none, read, or prepare, which reads and saves"
              + " what it proposes for the person to submit. 403 with data.reason NO_ROLE_FOR_ENTITY when no"
              + " role of the caller reaches the entity; an ADMIN, though not their AI agent, reads"
              + " the description of every entity.")
  public ApiResponse<EntityMeta> entity(@PathVariable String model, @PathVariable String entity) {
    Model m = registry.require(model);
    Entity e =
        m.entity(entity)
            .orElseThrow(() -> new ResourceNotFoundException("Entity " + entity + " not found"));
    boolean anyEntity = user.hasRole("ADMIN") && !agents.isAgent();
    if (!anyEntity && !data.access(m, e).read()) {
      throw new ActionNotAllowedException(
          "Your roles cannot reach this entity", "NO_ROLE_FOR_ENTITY");
    }
    return ApiResponse.success(describe(m, e, registry.version(model)));
  }

  private EntityMeta describe(Model model, Entity entity, long modelVersion) {
    Access access = data.access(model, entity);
    boolean retired = registry.isRetired(model.name());
    List<FieldMeta> fields =
        entity.fields().values().stream()
            .map(
                f ->
                    new FieldMeta(
                        f.name(),
                        f.label(),
                        f.type().key(),
                        f.required() && f.defaultValue() == null,
                        f.unique(),
                        f.options(),
                        f.to(),
                        f.multiple(),
                        f.min(),
                        f.max(),
                        f.pattern(),
                        f.requiredWhen(),
                        f.format(),
                        f.validWhen(),
                        f.formula() == null ? null : f.formula().text(),
                        f.rollup() == null ? null : f.rollup().text(),
                        f.copy() == null ? null : f.copy().text(),
                        f.filledBy(),
                        data.canFill(model, f),
                        data.writableUnits(model, entity, f),
                        data.formerOptions(model, entity, f),
                        startingValue(f),
                        f.required()))
            .toList();
    ProcessInfo process = entity.process() == null ? null : processInfo(model, entity);
    Integer current = entity.process() == null ? null : registry.processVersion(model, entity);
    Map<Integer, ProcessInfo> older = new LinkedHashMap<>();
    if (entity.process() != null) {
      for (int version : registry.versionsOf(model, entity)) {
        if (version != current) {
          older.put(
              version,
              processInfo(
                  model, entity.withProcess(registry.rulesOf(model, entity, version).process())));
        }
      }
    }
    String unitField = entity.unitField().map(Model.Field::name).orElse(null);
    return new EntityMeta(
        entity.name(),
        entity.label(),
        fields,
        process != null,
        process,
        unitField,
        access.read(),
        !retired && access.write(),
        access.write() && access.writes().stream().allMatch(scope -> scope == Scope.OWN),
        !retired && data.canHandle(model, entity),
        !retired && data.canAssign(model, entity),
        modelVersion,
        retired ? List.of() : handlerActions(model, entity),
        entity.ui(),
        entity.documents().stream()
            .map(d -> new DocumentMeta(d.name(), d.label(), d.when()))
            .toList(),
        current,
        older,
        entity.aiTasks(),
        entity.ownerVia(),
        entity.addsAfterClose(),
        entity.uniques(),
        model.agentAccess(entity).key());
  }

  // The default as the API writes a value of the field; a number is text, since a client that reads
  // it as a floating-point number would send back another one.
  private static Object startingValue(Model.Field field) {
    String value = field.defaultValue();
    if (value == null || field.dynamicDefault()) {
      return value;
    }
    if (field.multiple()) {
      return DdlGenerator.defaultOptions(field);
    }
    return switch (field.type()) {
      case NUMBER -> new BigDecimal(value).stripTrailingZeros().toPlainString();
      case BOOLEAN -> Boolean.valueOf(value);
      default -> value;
    };
  }

  private ProcessInfo processInfo(Model model, Entity entity) {
    return new ProcessInfo(
        entity.process().family(),
        entity.process().handlers(),
        entity.process().allowSelfDecision(),
        entity.process().editableIn(),
        entity.process().deadline() == null ? null : entity.process().deadline().toSeconds(),
        ProcessInfo.DeadlineRules.of(entity.process().due()),
        ProcessInfo.EscalationInfo.of(model, entity.process().escalations()),
        entity.process().booking(),
        entity.process().definition().states(),
        entity.process().definition().actions(),
        effects(entity),
        entity.process().definition().actions().stream()
            .filter(entity.process().definition()::waitsForStart)
            .map(ProcessFamily.Action::name)
            .toList());
  }

  private Map<String, List<ProcessInfo.Effect>> effects(Entity entity) {
    if (entity.process().after() == null) {
      return Map.of();
    }
    return entity.process().after().entrySet().stream()
        .collect(
            Collectors.toMap(
                Map.Entry::getKey,
                entry ->
                    entry.getValue().stream()
                        .map(
                            effect ->
                                new ProcessInfo.Effect(
                                    effect.operation(),
                                    effect.user(),
                                    effect.group(),
                                    effect.groupField(),
                                    true))
                        .toList(),
                (first, second) -> first,
                LinkedHashMap::new));
  }

  // The actions the roles of the caller may take on a record, as the process rules decide them,
  // under every version of the rules that records carry.
  private List<String> handlerActions(Model model, Entity entity) {
    if (entity.process() == null) {
      return List.of();
    }
    var roles = user.clientRoles(ModelClient.of(model.name()));
    return registry.versionsOf(model, entity).stream()
        .map(version -> entity.withProcess(registry.rulesOf(model, entity, version).process()))
        .flatMap(
            ruled ->
                ruled.process().definition().actions().stream()
                    .filter(
                        action ->
                            action.by() == Actor.HANDLER
                                && !Collections.disjoint(roles, ruled.process().rolesFor(action)))
                    .map(action -> action.name()))
        .distinct()
        .toList();
  }
}
