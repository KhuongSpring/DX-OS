// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import HaUI.ImplSolution.dxos.model.Model.Process;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProcessAtOnceTest {

  private static final String MODEL =
      """
      format: 1
      name: stock
      roles:
        - name: CLERK
          staff: true
        - name: BOSS
          staff: true
      entities:
        order:
          fields:
            title: {type: text, required: true}
          access: {CLERK: all, BOSS: all}
          process: PROCESS
      """;

  private static Process process(String declaration) {
    return ModelParser.parse(MODEL.replace("PROCESS", declaration))
        .entities()
        .get("order")
        .process();
  }

  @Test
  void aRecordKeepsTheStepsAndTheDeadlineButTakesWhatAppliesAtOnce() {
    Process then = process("{family: approval, handler: CLERK, deadline: 48h}");
    Process latest =
        process(
            "{family: approval, handler: [CLERK, BOSS], editable_in: [returned], deadline: 8h,"
                + " actions: {approve: {label: Duyệt nhanh, role: BOSS}}}");

    Process merged = then.withAtOnceFrom(latest);

    assertEquals(Duration.ofHours(48), merged.deadline());
    assertEquals(List.of("CLERK", "BOSS"), merged.handlers());
    assertEquals(List.of("returned"), merged.editableIn());
    assertEquals("Duyệt nhanh", merged.definition().action("approve").orElseThrow().label());
    assertEquals(List.of("BOSS"), merged.definition().action("approve").orElseThrow().roles());
    assertEquals(then.definition().initial(), merged.definition().initial());
    assertEquals(
        then.definition().action("approve").orElseThrow().to(),
        merged.definition().action("approve").orElseThrow().to());
  }

  @Test
  void anActionThatTheLatestProcessLostKeepsWhatItHad() {
    Process then =
        process(
            "{family: approval, handler: CLERK, states: {extra: {label: Extra}}, actions: {go:"
                + " {label: Go, from: [submitted], to: extra}, back: {label: Back, from: [extra],"
                + " to: submitted}}}");
    Process latest = process("{family: approval, handler: CLERK}");

    Process merged = then.withAtOnceFrom(latest);

    assertEquals("Go", merged.definition().action("go").orElseThrow().label());
    assertEquals("extra", merged.definition().action("go").orElseThrow().to());
  }
}
