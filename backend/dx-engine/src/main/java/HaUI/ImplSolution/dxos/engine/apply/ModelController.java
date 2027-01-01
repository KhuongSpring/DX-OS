// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.engine.projects.ProjectLinks;
import HaUI.ImplSolution.dxos.model.ModelParser;
import HaUI.ImplSolution.dxos.model.ModelUpgrader;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/models")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Models", description = "Apply model files and read the apply history; ADMIN only")
public class ModelController {

  private static final String YAML = "application/yaml";

  private final ApplyService service;
  private final TemplateResolver templates;
  private final UserContext user;
  private final ProjectLinks projects;

  public ModelController(
      ApplyService service, TemplateResolver templates, UserContext user, ProjectLinks projects) {
    this.service = service;
    this.templates = templates;
    this.user = user;
    this.projects = projects;
  }

  @GetMapping
  @Operation(
      summary = "List the applied models with their current version",
      description =
          "applied_by is the user id of who applied the version, applied_by_name the name"
              + " the token gave then; it is empty for versions saved without one. held is true while"
              + " an apply of the model runs or stopped before it finished; the model is then closed to"
              + " its users. A model whose first apply stopped is listed with version 0. project is"
              + " the project the model belongs to, null while it is unclassified. leftOut is true"
              + " when the stored version fails the checks of this release, so the model is not"
              + " running; problems lists why, and its data and stored versions are kept. warnings lists what a running model was read without, for a check made"
              + " stricter after the version was stored; applying a corrected file clears it."
              + " summary=true adds the summary of each model, what its version declares: its record"
              + " types in the order of the file, each with its name, label and the family of its"
              + " process (custom when the file declares the process itself, null without a process),"
              + " and how many roles and units it has. The summary is null for a model that is left"
              + " out or has no version yet.")
  public ApiResponse<List<Map<String, Object>>> list(
      @RequestParam(defaultValue = "false") boolean summary) {
    List<Map<String, Object>> models = service.models(summary);
    Map<String, String> projectOf = projects.ofModels();
    models.forEach(model -> model.put("project", projectOf.get((String) model.get("model"))));
    return ApiResponse.success(models);
  }

  @PostMapping(
      value = "/plan",
      consumes = {YAML, "text/plain"})
  @Operation(
      summary = "Check a model file and show what applying it would do",
      description =
          "The body is the model file. 400 lists every problem with its line and"
              + " column. The answer compares it with the running version: the changes by level (SAFE,"
              + " MIGRATION, LOSS), what is refused, existing rows that break a new rule, closed records"
              + " that do not meet it and keep their values (closedRows, which stops nothing), open records"
              + " of the touched processes and the statements to run. Changes that collide with"
              + " another model, affect open process records, or have attachments or executions are"
              + " refused. impacts names each action that now requires fields and counts the records in"
              + " its source states that lack one of them; the action refuses those records until the"
              + " field is filled in, and the plan stays SAFE. affected names what else the changes"
              + " reach: REVIEW when a decision or a right is different, NOTICE when somebody only"
              + " sees it differently. unseen names what the model file cannot describe, such as"
              + " outside applications. Both are advice and stop nothing. A file that did not change"
              + " but whose tables, client, roles or unit groups no longer match it has action repair,"
              + " with the changes REPAIR_SCHEMA, REPAIR_CLIENT, REPAIR_ROLE and REPAIR_UNIT. No"
              + " record or table changes.")
  public ApiResponse<ApplyService.Plan> plan(@RequestBody String content) {
    return ApiResponse.success(service.plan(content));
  }

  @PostMapping(
      value = "/upgrade",
      consumes = {YAML, "text/plain"})
  @Operation(
      summary = "Preview a model file upgraded to the current format",
      description =
          "Runs every format migration in order and returns the upgraded content without storing"
              + " it. The result is unchanged when the body already uses the current format. 400"
              + " lists invalid content, unsupported future formats, or a missing migration step.")
  public ApiResponse<ModelUpgrader.Result> upgrade(@RequestBody String content) {
    ModelUpgrader.Result result = ModelUpgrader.upgrade(content);
    ModelParser.parse(result.content());
    return ApiResponse.success(result);
  }

  @PostMapping(
      value = "/merge",
      consumes = {YAML, "text/plain"})
  @Operation(
      summary = "Show a model file that extends a template as the complete file",
      description =
          "A file with extends: <template id> is merged with that template of the library and the"
              + " result is returned without storing it; the plan, apply, diagram, drafts, trial runs"
              + " and scenarios work on this result, while the upgrade refuses such a file."
              + " template is null and the content unchanged when the file has no extends. 400 lists"
              + " an unknown template or a problem of the file; problems found later by the plan"
              + " carry the line numbers of the merged file.")
  public ApiResponse<TemplateResolver.Resolved> merge(@RequestBody String content) {
    return ApiResponse.success(templates.resolve(content));
  }

  @PostMapping(
      value = "/apply",
      consumes = {YAML, "text/plain"})
  @Operation(
      summary = "Apply a model file",
      description =
          "Brings tables, constraints, roles and units to the file and stores a new"
              + " version. To change a running model pass base, the fromVersion of the plan, and accept"
              + " with the level of the plan (SAFE by default). The same file again changes nothing, puts"
              + " right what no longer matches it (action repair, same version) or finishes an apply"
              + " that stopped midway. 409 when the plan is out of date, the level is"
              + " above accept, rows break a new rule, the change is refused, dependencies prevent a"
              + " drop, or the model needs reconciliation.")
  public ApiResponse<ApplyService.Applied> apply(
      @RequestBody String content,
      @RequestParam(required = false) Integer base,
      @RequestParam(required = false) ModelDiff.Level accept) {
    return ApiResponse.success(service.apply(content, actor(), base, accept));
  }

  @PutMapping(
      value = "/{model}/scenario",
      consumes = {YAML, "text/plain"})
  @Operation(
      summary = "Save the test scenario of the running version",
      description =
          "The body is the Arazzo file; an empty one removes the scenario. No version is added."
              + " 400 when the file holds what the runner does not support or does not fit the model.")
  public ApiResponse<Void> saveScenario(
      @PathVariable String model, @RequestBody(required = false) String scenario) {
    service.saveScenario(model, scenario == null ? "" : scenario, actor());
    return ApiResponse.success(null);
  }

  @PostMapping("/{model}/rollback/plan")
  @Operation(summary = "Show what returning to the version before the running one would do")
  public ApiResponse<ApplyService.Plan> planRollback(@PathVariable String model) {
    return ApiResponse.success(service.planRollback(model));
  }

  @PostMapping("/{model}/rollback")
  @Operation(
      summary = "Return to the version before the running one, as a new version",
      description =
          "Goes the same way as apply, with base and accept. A field added since then is"
              + " dropped with its values, so that needs accept=LOSS; a value removed earlier does not"
              + " come back without a backup.")
  public ApiResponse<ApplyService.Applied> rollback(
      @PathVariable String model,
      @RequestParam Integer base,
      @RequestParam(required = false) ModelDiff.Level accept) {
    return ApiResponse.success(service.rollback(model, actor(), base, accept));
  }

  @PostMapping("/{model}/resume")
  @Operation(
      summary = "Finish the apply of a model that stopped before it finished",
      description =
          "Runs the last apply again, with the file, the renames and the level it was"
              + " started with, so the file is not needed. 409 when the model has no apply that"
              + " stopped, the run kept no file, or another apply runs.")
  public ApiResponse<ApplyService.Applied> resume(@PathVariable String model) {
    return ApiResponse.success(service.resume(model, actor()));
  }

  @PostMapping("/{model}/abandon")
  @Operation(
      summary = "Give up the apply of a model that stopped before it finished",
      description =
          "Brings the tables back to the running version. What the stopped apply added"
              + " is dropped with its rows, and what it dropped does not come back. A model whose"
              + " first apply stopped has no version, so its schema and tables are dropped. 409 when"
              + " the model has no apply that stopped or another apply runs.")
  public ApiResponse<ApplyService.Applied> abandon(@PathVariable String model) {
    return ApiResponse.success(service.abandon(model, actor()));
  }

  @PostMapping("/{model}/retire")
  @Operation(
      summary = "Retire a model: its records can be read but not written",
      description =
          "Every write to the model (create, change or delete a record, take an action, assign,"
              + " attach or delete a file, apply a new version) is then 409 with data.reason"
              + " MODEL_RETIRED, and the checks of due dates, escalation and automatic closing skip"
              + " it. Data, process and client stay as they are. retired in the list of models"
              + " tells it. 409 when the model is held by an apply. The answer has status"
              + " unchanged when the model was retired already.")
  public ApiResponse<ApplyService.Applied> retire(@PathVariable String model) {
    return ApiResponse.success(service.retire(model, actor()));
  }

  @PostMapping("/{model}/reopen")
  @Operation(
      summary = "Let a retired model be written again",
      description =
          "The deadlines of the records still open move on by the time the model was retired, and"
              + " automatic closing counts from the reopening, so the pause is not held against"
              + " their owners. The answer has status unchanged when the model was not retired.")
  public ApiResponse<ApplyService.Applied> reopen(@PathVariable String model) {
    return ApiResponse.success(service.reopen(model, actor()));
  }

  @PostMapping("/{model}/remove/plan")
  @Operation(
      summary = "Show what removing a model would take away",
      description =
          "records counts the rows of each entity and openRecords those still moving through"
              + " their process; files, clients (applications of the model), holders (people with a"
              + " role of the model) and drafts (open drafts) are counted too. rejections lists what"
              + " stops the removal, such as open records. Nothing changes.")
  public ApiResponse<ApplyService.RemovalPlan> planRemove(@PathVariable String model) {
    return ApiResponse.success(service.planRemove(model));
  }

  @PostMapping("/{model}/remove")
  @Operation(
      summary = "Remove a model with its data",
      description =
          "confirm must be the name of the model, else 400. Takes away the process, the tables,"
              + " the files (the objects go after the delay of file deletion), the client with its"
              + " roles, the applications of the model and its open drafts. The history lines, the"
              + " stored versions and the audit log stay, and a model of the same name that is"
              + " applied later goes on from the last record id, code and version. Cannot be undone;"
              + " export what is needed first. 409 when a model that is not retired has records still"
              + " open, or an apply runs; a retired model is removed with its open records."
              + " A removal that stopped is finished by resume; abandon refuses it.")
  public ApiResponse<ApplyService.Applied> remove(
      @PathVariable String model, @RequestParam String confirm) {
    return ApiResponse.success(service.remove(model, confirm, actor()));
  }

  @GetMapping("/{model}/runs")
  @Operation(summary = "History of the applies of a model, newest first, with every step")
  public ApiResponse<List<Map<String, Object>>> runs(@PathVariable String model) {
    return ApiResponse.success(service.runs(model));
  }

  private ApplyService.Actor actor() {
    return new ApplyService.Actor(user.currentUserId(), user.currentFullName());
  }
}
