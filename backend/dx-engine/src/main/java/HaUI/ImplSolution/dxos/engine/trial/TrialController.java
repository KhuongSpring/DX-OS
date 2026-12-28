// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.trial;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.engine.apply.TemplateResolver;
import HaUI.ImplSolution.dxos.engine.drafts.ModelDraftService;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.ModelException;
import HaUI.ImplSolution.dxos.model.Scenario;
import HaUI.ImplSolution.dxos.model.ScenarioParser;
import HaUI.ImplSolution.dxos.model.TrialPeople;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "Trial runs",
    description = "Try a draft before it is applied, by hand or with a scenario; ADMIN only")
public class TrialController {

  public record CallRequest(
      String role, String operationId, Map<String, String> parameters, Map<String, Object> body) {}

  public record Call(int status, boolean success, String message, String reason, Object data) {}

  public record ScenarioRequest(String model, String scenario, Map<String, Object> inputs) {}

  public record Checked(boolean ok, List<String> problems) {}

  private final ModelDraftService drafts;
  private final TemplateResolver templates;
  private final TrialService trials;
  private final TrialExecutor executor;
  private final ScenarioRunner runner;
  private final UserContext user;

  public TrialController(
      ModelDraftService drafts,
      TemplateResolver templates,
      TrialService trials,
      TrialExecutor executor,
      ScenarioRunner runner,
      UserContext user) {
    this.drafts = drafts;
    this.templates = templates;
    this.trials = trials;
    this.executor = executor;
    this.runner = runner;
    this.user = user;
  }

  @PostMapping("/api/v1/model-drafts/{id}/trials")
  @Operation(
      summary = "Start a trial run of a draft",
      description =
          "Builds the draft under a temporary name, with no account, role or webhook of its own."
              + " It is thrown away when it is closed, when its time ends (30 minutes) or when the"
              + " backend restarts. At most three are open: a new one closes the caller's oldest,"
              + " and 409 with reason TRIAL_LIMIT when all three belong to others."
              + " revision is the revision that was read: 409 with reason DRAFT_CHANGED when the"
              + " draft has moved on. Left out, the draft runs as it is."
              + " The answer lists the roles and the operationId of each entity.")
  public ApiResponse<TrialService.Trial> start(
      @PathVariable long id, @RequestParam(required = false) Integer revision) {
    return ApiResponse.success(
        trials.open(
            drafts.get(id, revision).content(), id, user.currentUserId(), user.currentFullName()));
  }

  @GetMapping("/api/v1/model-trials/{trialId}")
  @Operation(summary = "A trial run that is open")
  public ApiResponse<TrialService.Trial> get(@PathVariable String trialId) {
    return ApiResponse.success(trials.get(trialId));
  }

  @DeleteMapping("/api/v1/model-trials/{trialId}")
  @Operation(
      summary = "Close a trial run",
      description =
          "Removes the temporary model, its records and its history. Closing again does nothing.")
  public ApiResponse<Void> close(@PathVariable String trialId) {
    trials.close(trialId);
    return ApiResponse.success(null);
  }

  @PostMapping("/api/v1/model-trials/{trialId}/calls")
  @Operation(
      summary = "Call an operation of the draft as one of its roles",
      description =
          "operationId is one of the operations of the API the model generates. parameters hold"
              + " the id of the record and the query of a list; body is the JSON of the call. The"
              + " status of the call is in the answer: the request itself is 200 when the call ran,"
              + " also when it was refused."
              + " Nothing is written to the history, the outbox or any webhook.")
  public ApiResponse<Call> call(@PathVariable String trialId, @RequestBody CallRequest request) {
    Model model = trials.modelOf(trialId);
    if (request.role() == null || TrialPeople.find(model, request.role()).isEmpty()) {
      throw new IllegalArgumentException("role is one of the roles or people of the draft");
    }
    if (request.operationId() == null) {
      throw new IllegalArgumentException("operationId is required");
    }
    TrialExecutor.Result result =
        executor.call(
            model,
            request.role(),
            request.operationId(),
            request.parameters() == null ? Map.of() : request.parameters(),
            request.body());
    return ApiResponse.success(
        new Call(result.status(), result.ok(), result.message(), result.reason(), result.data()));
  }

  @PostMapping("/api/v1/models/scenario/check")
  @Operation(
      summary = "Check a scenario against a model file without running it",
      description =
          "model and scenario are the texts of the two files; a model file with extends is merged"
              + " with its template first. The problems name the line of the"
              + " scenario: a key the runner does not support, an operation or a role the model"
              + " does not have.")
  public ApiResponse<Checked> check(@RequestBody ScenarioRequest request) {
    try {
      Model model = templates.parse(request.model()).model();
      Scenario scenario = ScenarioParser.parse(request.scenario());
      List<String> problems = ScenarioRunner.problems(model, scenario);
      return ApiResponse.success(new Checked(problems.isEmpty(), problems));
    } catch (ModelException e) {
      return ApiResponse.success(
          new Checked(false, e.problems().stream().map(ModelException.Problem::toString).toList()));
    }
  }

  @PostMapping("/api/v1/models/scenario/run")
  @Operation(
      summary = "Run a scenario against a model file in a trial run",
      description =
          "Builds the model in a trial run, runs every workflow in order, and removes the trial"
              + " run. The report says, for each step, the status and why it failed. Nothing is"
              + " applied.")
  public ApiResponse<ScenarioRunner.Report> run(@RequestBody ScenarioRequest request) {
    return ApiResponse.success(runScenario(request.model(), request.scenario(), request.inputs()));
  }

  @PostMapping("/api/v1/model-drafts/{id}/scenario/run")
  @Operation(
      summary = "Run the scenario saved with a draft",
      description =
          "As running a scenario against a model file, with the file and the scenario of the draft."
              + " 400 when the draft has no scenario. revision is the revision that was read: 409"
              + " with reason DRAFT_CHANGED when the draft has moved on. Left out, the draft runs as"
              + " it is.")
  public ApiResponse<ScenarioRunner.Report> runDraft(
      @PathVariable long id, @RequestParam(required = false) Integer revision) {
    ModelDraftService.Draft draft = drafts.get(id, revision);
    if (draft.scenario() == null || draft.scenario().isBlank()) {
      throw new IllegalArgumentException("The draft has no scenario");
    }
    return ApiResponse.success(runScenario(draft.content(), draft.scenario(), null));
  }

  private ScenarioRunner.Report runScenario(
      String modelText, String scenarioText, Map<String, Object> inputs) {
    Model model;
    Scenario scenario;
    try {
      scenario = ScenarioParser.parse(scenarioText);
      model = templates.parse(modelText).model();
      List<String> problems = ScenarioRunner.problems(model, scenario);
      if (!problems.isEmpty()) {
        throw new IllegalArgumentException(String.join("; ", problems));
      }
    } catch (ModelException e) {
      throw new IllegalArgumentException(e.getMessage());
    }
    TrialService.Trial trial =
        trials.open(model, null, user.currentUserId(), user.currentFullName());
    try {
      return runner.run(trials.modelOf(trial.id()), scenario, inputs);
    } finally {
      trials.close(trial.id());
    }
  }
}
