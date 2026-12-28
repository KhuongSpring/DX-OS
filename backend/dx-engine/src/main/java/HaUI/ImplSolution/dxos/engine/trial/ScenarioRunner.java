// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.trial;

import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Scenario;
import HaUI.ImplSolution.dxos.model.Scenario.Param;
import HaUI.ImplSolution.dxos.model.Scenario.Step;
import HaUI.ImplSolution.dxos.model.Scenario.Workflow;
import HaUI.ImplSolution.dxos.model.ScenarioExpr;
import HaUI.ImplSolution.dxos.model.TrialPeople;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

// Runs the workflows of a scenario against a trial run, step by step, and says which step broke.
@Component
public class ScenarioRunner {

  // mismatch is the comparison of a criterion that did not hold, null for any other failure.
  public record StepReport(
      String id,
      String operationId,
      String role,
      int status,
      boolean ok,
      String problem,
      ScenarioExpr.Mismatch mismatch) {}

  public record WorkflowReport(String id, boolean ok, List<StepReport> steps) {}

  public record Report(boolean ok, List<WorkflowReport> workflows) {}

  private static final Logger log = LoggerFactory.getLogger(ScenarioRunner.class);

  private final TrialExecutor executor;
  private final ObjectMapper json;

  public ScenarioRunner(TrialExecutor executor, ObjectMapper json) {
    this.executor = executor;
    this.json = json;
  }

  // What cannot run against the model, found without building it: an operation or a role it does
  // not have, or a step with no role.
  public static List<String> problems(Model model, Scenario scenario) {
    Set<String> operations = new HashSet<>();
    TrialService.operations(model).values().forEach(operations::addAll);
    Set<String> roles = new HashSet<>();
    TrialPeople.of(model).forEach(person -> roles.add(person.name()));
    List<String> found = new ArrayList<>();
    for (Workflow workflow : scenario.workflows()) {
      for (Step step : workflow.steps()) {
        String where = "line " + step.line() + ": step " + step.id() + " ";
        if (step.operationId() != null && !operations.contains(step.operationId())) {
          found.add(where + "calls " + step.operationId() + ", which the model does not have");
        }
        String role = step.role() != null ? step.role() : workflow.role();
        if (role == null) {
          found.add(where + "has no role: give x-dxos-role on the step or the workflow");
        } else if (!roles.contains(role)) {
          found.add(where + "plays " + role + ", which is not a role or person of the model");
        }
      }
    }
    return found;
  }

  public Report run(Model model, Scenario scenario, Map<String, Object> inputs) {
    List<WorkflowReport> reports = new ArrayList<>();
    for (Workflow workflow : scenario.workflows()) {
      reports.add(runWorkflow(model, workflow, inputs));
    }
    return new Report(reports.stream().allMatch(WorkflowReport::ok), reports);
  }

  private WorkflowReport runWorkflow(Model model, Workflow workflow, Map<String, Object> inputs) {
    Map<String, Map<String, Object>> outputs = new LinkedHashMap<>();
    List<StepReport> steps = new ArrayList<>();
    for (Step step : workflow.steps()) {
      String role = step.role() != null ? step.role() : workflow.role();
      StepContext context = new StepContext(inputs, outputs);
      TrialExecutor.Result result;
      try {
        Map<String, String> params = new LinkedHashMap<>();
        for (Param param : step.parameters()) {
          Object value = ScenarioExpr.resolve(param.value(), context);
          if (value != null) {
            params.put(param.name(), String.valueOf(value));
          }
        }
        Object payload = ScenarioExpr.resolve(step.payload(), context);
        Map<String, Object> body = payload instanceof Map<?, ?> map ? castMap(map) : null;
        result = executor.call(model, role, step.operationId(), params, body);
      } catch (RuntimeException e) {
        String problem = e.getMessage();
        if (!(e instanceof IllegalArgumentException)) {
          log.error("Step {} of the scenario workflow {} broke", step.id(), workflow.id(), e);
          problem = "the server failed to run this step, see the backend log";
        }
        steps.add(new StepReport(step.id(), step.operationId(), role, 0, false, problem, null));
        return new WorkflowReport(workflow.id(), false, steps);
      }
      context.answer(result.status(), envelope(result));
      String problem = judge(step, result, context);
      if (problem == null
          && TrialExecutor.CHECK_UNAVAILABLE.equals(result.reason())
          && holdsForAnyFailure(step, new StepContext(inputs, outputs))) {
        problem =
            "the service of the check did not answer, so this step proves nothing;"
                + " to test that case expect $statusCode == 503";
      }
      if (problem == null) {
        Map<String, Object> out = new LinkedHashMap<>();
        step.outputs()
            .forEach((name, expression) -> out.put(name, ScenarioExpr.value(expression, context)));
        outputs.put(step.id(), out);
      }
      steps.add(
          new StepReport(
              step.id(),
              step.operationId(),
              role,
              result.status(),
              problem == null,
              problem,
              problem == null ? null : mismatch(step, context)));
      if (problem != null) {
        return new WorkflowReport(workflow.id(), false, steps);
      }
    }
    return new WorkflowReport(workflow.id(), true, steps);
  }

  // Why a step failed, or null: a step with no criteria needs a 2xx answer.
  private static String judge(
      Step step, TrialExecutor.Result result, ScenarioExpr.Context context) {
    if (step.criteria().isEmpty()) {
      return result.ok()
          ? null
          : "answered "
              + result.status()
              + (result.message() == null ? "" : ": " + result.message());
    }
    for (String criterion : step.criteria()) {
      if (!ScenarioExpr.test(criterion, context)) {
        return "criterion "
            + criterion
            + " is false, the answer was "
            + result.status()
            + (result.message() == null || result.ok() ? "" : ": " + result.message());
      }
    }
    return null;
  }

  // Whether the criteria hold for a failure of no known kind, so they do not name the one that
  // came.
  private boolean holdsForAnyFailure(Step step, StepContext context) {
    context.answer(599, envelope(new TrialExecutor.Result(599, null, null, "OTHER")));
    return step.criteria().stream().allMatch(criterion -> ScenarioExpr.test(criterion, context));
  }

  private static ScenarioExpr.Mismatch mismatch(Step step, ScenarioExpr.Context context) {
    return step.criteria().stream()
        .filter(criterion -> !ScenarioExpr.test(criterion, context))
        .findFirst()
        .map(criterion -> ScenarioExpr.mismatch(criterion, context))
        .orElse(null);
  }

  // The answer as a client of the API sees it, so $response.body#/data/status reads the same.
  private Map<String, Object> envelope(TrialExecutor.Result result) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("success", result.ok());
    out.put("message", result.message());
    Object data = result.data();
    if (data == null && result.reason() != null) {
      data = Map.of("reason", result.reason());
    }
    out.put("data", json.convertValue(data, Object.class));
    return out;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> castMap(Map<?, ?> map) {
    return (Map<String, Object>) map;
  }

  private static final class StepContext implements ScenarioExpr.Context {
    private final Map<String, Object> inputs;
    private final Map<String, Map<String, Object>> outputs;
    private int status;
    private Object body;

    StepContext(Map<String, Object> inputs, Map<String, Map<String, Object>> outputs) {
      this.inputs = inputs;
      this.outputs = outputs;
    }

    void answer(int status, Object body) {
      this.status = status;
      this.body = body;
    }

    @Override
    public Object input(String name) {
      return inputs == null ? null : inputs.get(name);
    }

    @Override
    public Object output(String step, String name) {
      Map<String, Object> out = outputs.get(step);
      return out == null ? null : out.get(name);
    }

    @Override
    public int statusCode() {
      return status;
    }

    @Override
    public Object body() {
      return body;
    }
  }
}
