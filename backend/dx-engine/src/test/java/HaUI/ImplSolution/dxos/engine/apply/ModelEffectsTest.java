// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import HaUI.ImplSolution.dxos.engine.apply.ModelDiff.Change;
import HaUI.ImplSolution.dxos.engine.apply.ModelDiff.Level;
import HaUI.ImplSolution.dxos.engine.apply.ModelEffects.Affected;
import HaUI.ImplSolution.dxos.engine.apply.ModelEffects.Weight;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.ModelParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.yaml.snakeyaml.Yaml;

// The cases of effects/cases.yaml, each an edit of a bundled template or of effects/refund.yaml.
class ModelEffectsTest {

  @Test
  void changeWithoutRuleShowsAsNotRanked() throws IOException {
    Model model = ModelParser.parse(read("effects/refund.yaml"));
    ModelDiff diff = ModelDiff.between(model, model, Map.of());
    diff.changes.add(new Change(Level.SAFE, "A_NEW_KIND", "request", "note", null));

    assertEquals(Weight.UNRATED, ModelEffects.of(model, model, diff).getFirst().level());
  }

  @TestFactory
  Stream<DynamicTest> editsReachWhatTheTableSays() throws IOException {
    List<Map<String, Object>> cases = new Yaml().load(read("effects/cases.yaml"));
    assertFalse(cases.isEmpty(), "no case to check");
    return cases.stream().map(c -> DynamicTest.dynamicTest((String) c.get("case"), () -> check(c)));
  }

  @SuppressWarnings("unchecked")
  private static void check(Map<String, Object> expected) throws IOException {
    String name = (String) expected.get("model");
    String file = name.equals("refund") ? "effects/refund.yaml" : "templates/" + name + ".yaml";
    // base sets up the model that both versions share.
    String old = edit(read(file), (List<List<String>>) expected.getOrDefault("base", List.of()));
    String edited = edit(old, (List<List<String>>) expected.get("edit"));
    Model before = ModelParser.parse(old);
    Model after = ModelParser.parse(edited);
    List<Affected> affected =
        ModelEffects.of(before, after, ModelDiff.between(before, after, Map.of()));

    assertEquals(
        new TreeSet<>((List<String>) expected.get("review")),
        targets(affected, Weight.REVIEW),
        affected.toString());
    List<String> notice = (List<String>) expected.get("notice");
    Set<String> noticed = targets(affected, Weight.NOTICE);
    // An empty list means that nothing is noticed.
    assertTrue(
        notice.isEmpty() ? noticed.isEmpty() : noticed.containsAll(notice), affected.toString());
    assertTrue(targets(affected, Weight.UNRATED).isEmpty(), affected.toString());
    for (String target : (List<String>) expected.getOrDefault("absent", List.of())) {
      assertTrue(!targets(affected, Weight.NOTICE).contains(target), affected.toString());
    }
  }

  private static String edit(String text, List<List<String>> edits) {
    for (List<String> edit : edits) {
      assertEquals(2, text.split(Pattern.quote(edit.get(0)), -1).length, "" + edit);
      text = text.replace(edit.get(0), edit.get(1));
    }
    return text;
  }

  // "action request.approve", "role LEAD", "screen request".
  private static Set<String> targets(List<Affected> affected, Weight level) {
    return affected.stream()
        .filter(a -> a.level() == level)
        .map(
            a ->
                a.target()
                    + " "
                    + Stream.of(a.entity(), a.name())
                        .filter(java.util.Objects::nonNull)
                        .collect(Collectors.joining(".")))
        .collect(Collectors.toCollection(TreeSet::new));
  }

  private static String read(String resource) throws IOException {
    try (InputStream in = ModelEffectsTest.class.getClassLoader().getResourceAsStream(resource)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
