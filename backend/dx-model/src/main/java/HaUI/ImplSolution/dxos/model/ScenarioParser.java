// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import HaUI.ImplSolution.dxos.model.ModelException.Problem;
import HaUI.ImplSolution.dxos.model.Scenario.Param;
import HaUI.ImplSolution.dxos.model.Scenario.Step;
import HaUI.ImplSolution.dxos.model.Scenario.Workflow;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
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

// Reads the Arazzo 1.0 subset that DX-OS runs. What the subset leaves out is refused with the
// line and column of the key, never skipped.
public final class ScenarioParser {

  public static final String ROLE_KEY = "x-dxos-role";

  private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]+");
  // Keys of Arazzo that a scenario may use, and those that are part of the standard but not run.
  private static final Set<String> TOP =
      Set.of("arazzo", "info", "sourceDescriptions", "workflows");
  private static final Set<String> WORKFLOW =
      Set.of("workflowId", "summary", "description", "inputs", "steps", "outputs");
  private static final Set<String> STEP =
      Set.of(
          "stepId",
          "description",
          "operationId",
          "parameters",
          "requestBody",
          "successCriteria",
          "outputs");
  private static final Set<String> STANDARD_ONLY =
      Set.of(
          "components",
          "dependsOn",
          "successActions",
          "failureActions",
          "onSuccess",
          "onFailure",
          "operationPath",
          "workflowId",
          "context",
          "replacements");

  private final List<Problem> problems = new ArrayList<>();

  private ScenarioParser() {}

  public static Scenario parse(String yaml) {
    ScenarioParser parser = new ScenarioParser();
    Scenario scenario = parser.read(yaml);
    if (!parser.problems.isEmpty()) {
      throw new ModelException(parser.problems);
    }
    return scenario;
  }

  private Scenario read(String yaml) {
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
      problem(
          root,
          "the scenario must be a mapping with arazzo, info, sourceDescriptions and workflows");
      return null;
    }
    Map<String, Node> keys = mapping(top, TOP);
    String version = text(keys.get("arazzo"));
    if (version == null || !version.matches("1\\.0\\.[0-9]+")) {
      problem(
          keys.containsKey("arazzo") ? keys.get("arazzo") : top,
          "arazzo must be a 1.0 version such as 1.0.1");
    }
    String title = readInfo(top, keys.get("info"));
    readSources(top, keys.get("sourceDescriptions"));
    List<Workflow> workflows = new ArrayList<>();
    Node list = keys.get("workflows");
    if (!(list instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(list == null ? top : list, "workflows is a list with at least one workflow");
    } else {
      Set<String> ids = new LinkedHashSet<>();
      for (Node node : sequence.getValue()) {
        Workflow workflow = readWorkflow(node);
        if (workflow != null) {
          if (!ids.add(workflow.id())) {
            problem(node, "workflow " + workflow.id() + " is declared twice");
          }
          workflows.add(workflow);
        }
      }
    }
    return new Scenario(title, workflows);
  }

  private String readInfo(MappingNode top, Node node) {
    if (!(node instanceof MappingNode info)) {
      problem(node == null ? top : node, "info is a mapping with title and version");
      return null;
    }
    Map<String, Node> keys = mapping(info, Set.of("title", "summary", "description", "version"));
    String title = text(keys.get("title"));
    if (title == null || title.isBlank()) {
      problem(keys.containsKey("title") ? keys.get("title") : info, "info needs a title");
    }
    return title;
  }

  private void readSources(MappingNode top, Node node) {
    if (!(node instanceof SequenceNode sequence) || sequence.getValue().size() != 1) {
      problem(
          node == null ? top : node,
          "sourceDescriptions has one openapi source: the model itself, its url is not read");
      return;
    }
    if (!(sequence.getValue().get(0) instanceof MappingNode source)) {
      problem(sequence.getValue().get(0), "a source is a mapping with name, url and type");
      return;
    }
    Map<String, Node> keys = mapping(source, Set.of("name", "url", "type"));
    String type = text(keys.get("type"));
    if (type != null && !type.equals("openapi")) {
      problem(keys.get("type"), "source type " + type + " is not supported, only openapi");
    }
  }

  private Workflow readWorkflow(Node node) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "a workflow is a mapping with workflowId and steps");
      return null;
    }
    Map<String, Node> keys = mapping(map, WORKFLOW);
    String id = text(keys.get("workflowId"));
    if (id == null || !ID.matcher(id).matches()) {
      problem(
          keys.containsKey("workflowId") ? keys.get("workflowId") : map,
          "workflowId is required and uses letters, digits, - and _");
      id = "workflow";
    }
    String role = roleOf(map);
    List<Step> steps = new ArrayList<>();
    Node list = keys.get("steps");
    if (!(list instanceof SequenceNode sequence) || sequence.getValue().isEmpty()) {
      problem(list == null ? map : list, "steps is a list with at least one step");
    } else {
      Set<String> before = new LinkedHashSet<>();
      for (Node item : sequence.getValue()) {
        Step step = readStep(item, before);
        if (step != null) {
          if (!before.add(step.id())) {
            problem(item, "step " + step.id() + " is declared twice");
          }
          steps.add(step);
        }
      }
    }
    Set<String> all = new LinkedHashSet<>();
    steps.forEach(step -> all.add(step.id()));
    Map<String, String> outputs = readOutputs(keys.get("outputs"), all);
    return new Workflow(id, role, steps, outputs, line(map));
  }

  private Step readStep(Node node, Set<String> before) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "a step is a mapping with stepId and operationId");
      return null;
    }
    Map<String, Node> keys = mapping(map, STEP);
    String id = text(keys.get("stepId"));
    if (id == null || !ID.matcher(id).matches()) {
      problem(
          keys.containsKey("stepId") ? keys.get("stepId") : map,
          "stepId is required and uses letters, digits, - and _");
      id = "step";
    }
    String operation = text(keys.get("operationId"));
    if (operation == null || operation.isBlank()) {
      problem(
          keys.containsKey("operationId") ? keys.get("operationId") : map,
          "operationId is required: a step calls an operation of the model");
    }
    List<Param> parameters = readParameters(keys.get("parameters"), before);
    Object payload = null;
    if (keys.get("requestBody") != null) {
      payload = readBody(keys.get("requestBody"), before);
    }
    List<String> criteria = readCriteria(keys.get("successCriteria"), before);
    Map<String, String> outputs = readOutputs(keys.get("outputs"), before);
    return new Step(id, operation, roleOf(map), parameters, payload, criteria, outputs, line(map));
  }

  private List<Param> readParameters(Node node, Set<String> before) {
    List<Param> out = new ArrayList<>();
    if (node == null) {
      return out;
    }
    if (!(node instanceof SequenceNode sequence)) {
      problem(node, "parameters is a list of name, in and value");
      return out;
    }
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode map)) {
        problem(item, "a parameter is a mapping with name, in and value");
        continue;
      }
      Map<String, Node> keys = mapping(map, Set.of("name", "in", "value"));
      String name = text(keys.get("name"));
      String in = text(keys.get("in"));
      if (name == null || name.isBlank()) {
        problem(map, "a parameter needs a name");
      }
      if (in == null || !(in.equals("path") || in.equals("query"))) {
        problem(keys.containsKey("in") ? keys.get("in") : map, "in is path or query");
      }
      Object value = generic(keys.get("value"));
      checkExpressions(keys.get("value"), value, before);
      out.add(new Param(name, in, value));
    }
    return out;
  }

  private Object readBody(Node node, Set<String> before) {
    if (!(node instanceof MappingNode map)) {
      problem(node, "requestBody is a mapping with payload");
      return null;
    }
    Map<String, Node> keys = mapping(map, Set.of("contentType", "payload"));
    String type = text(keys.get("contentType"));
    if (type != null && !type.equals("application/json")) {
      problem(
          keys.get("contentType"),
          "contentType " + type + " is not supported, only application/json");
    }
    Object payload = generic(keys.get("payload"));
    checkExpressions(keys.get("payload"), payload, before);
    return payload;
  }

  private List<String> readCriteria(Node node, Set<String> before) {
    List<String> out = new ArrayList<>();
    if (node == null) {
      return out;
    }
    if (!(node instanceof SequenceNode sequence)) {
      problem(node, "successCriteria is a list of conditions");
      return out;
    }
    for (Node item : sequence.getValue()) {
      if (!(item instanceof MappingNode map)) {
        problem(item, "a criterion is a mapping with condition");
        continue;
      }
      Map<String, Node> keys = mapping(map, Set.of("condition", "type"));
      Node type = keys.get("type");
      if (type != null && !"simple".equals(text(type))) {
        problem(type, "criterion type is not supported, only simple");
      }
      String condition = text(keys.get("condition"));
      if (condition == null || condition.isBlank()) {
        problem(
            keys.containsKey("condition") ? keys.get("condition") : map,
            "a criterion needs a condition");
        continue;
      }
      String why = ScenarioExpr.checkCondition(condition, before);
      if (why != null) {
        problem(keys.get("condition"), why);
      }
      out.add(condition);
    }
    return out;
  }

  private Map<String, String> readOutputs(Node node, Set<String> known) {
    Map<String, String> out = new LinkedHashMap<>();
    if (node == null) {
      return out;
    }
    if (!(node instanceof MappingNode map)) {
      problem(node, "outputs is a mapping of a name to an expression");
      return out;
    }
    for (NodeTuple tuple : map.getValue()) {
      String name = text(tuple.getKeyNode());
      String expression = text(tuple.getValueNode());
      String why =
          expression == null ? "an output is an expression" : ScenarioExpr.check(expression, known);
      if (why != null) {
        problem(tuple.getValueNode(), why);
      }
      out.put(name, expression);
    }
    return out;
  }

  private void checkExpressions(Node node, Object value, Set<String> before) {
    if (value instanceof String text) {
      String why = ScenarioExpr.check(text, before);
      if (why != null) {
        problem(node, why);
      }
    } else if (value instanceof Map<?, ?> map && node instanceof MappingNode mapping) {
      for (NodeTuple tuple : mapping.getValue()) {
        checkExpressions(tuple.getValueNode(), map.get(text(tuple.getKeyNode())), before);
      }
    } else if (value instanceof List<?> list && node instanceof SequenceNode sequence) {
      for (int i = 0; i < list.size(); i++) {
        checkExpressions(sequence.getValue().get(i), list.get(i), before);
      }
    }
  }

  // The tree of a node as plain Java values.
  private static Object generic(Node node) {
    if (node instanceof ScalarNode scalar) {
      Tag tag = scalar.getTag();
      String value = scalar.getValue();
      if (tag.equals(Tag.NULL)) {
        return null;
      }
      if (tag.equals(Tag.BOOL)) {
        return Boolean.valueOf(value);
      }
      if (tag.equals(Tag.INT)) {
        return Long.valueOf(value.replace("_", ""));
      }
      if (tag.equals(Tag.FLOAT)) {
        return Double.valueOf(value);
      }
      return value;
    }
    if (node instanceof MappingNode map) {
      Map<String, Object> out = new LinkedHashMap<>();
      for (NodeTuple tuple : map.getValue()) {
        out.put(text(tuple.getKeyNode()), generic(tuple.getValueNode()));
      }
      return out;
    }
    if (node instanceof SequenceNode sequence) {
      return sequence.getValue().stream().map(ScenarioParser::generic).toList();
    }
    return null;
  }

  private String roleOf(MappingNode map) {
    for (NodeTuple tuple : map.getValue()) {
      if (ROLE_KEY.equals(text(tuple.getKeyNode()))) {
        String role = text(tuple.getValueNode());
        if (role == null || !TrialPeople.NAME.matcher(role).matches()) {
          problem(
              tuple.getValueNode(),
              ROLE_KEY
                  + " is the name of a role or of a person of it, such as REQUESTER, REQUESTER#2"
                  + " or OFFICER@SCIENCE");
          return null;
        }
        return role;
      }
    }
    return null;
  }

  // The keys a mapping may hold; x- keys are extensions and are kept out; a key of the standard
  // that is not run is refused by name.
  private Map<String, Node> mapping(MappingNode node, Set<String> allowed) {
    Map<String, Node> keys = new LinkedHashMap<>();
    for (NodeTuple tuple : node.getValue()) {
      String key = text(tuple.getKeyNode());
      if (key != null && key.startsWith("x-")) {
        continue;
      }
      if (allowed.contains(key)) {
        keys.put(key, tuple.getValueNode());
      } else if (STANDARD_ONLY.contains(key)) {
        problem(tuple.getKeyNode(), key + " of Arazzo is not supported by the scenario runner");
      } else {
        problem(tuple.getKeyNode(), ModelParser.unknownKey(node, tuple, key, allowed));
      }
    }
    return keys;
  }

  private static String text(Node node) {
    return node instanceof ScalarNode scalar ? scalar.getValue() : null;
  }

  private static int line(Node node) {
    return node.getStartMark() == null ? 0 : node.getStartMark().getLine() + 1;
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
