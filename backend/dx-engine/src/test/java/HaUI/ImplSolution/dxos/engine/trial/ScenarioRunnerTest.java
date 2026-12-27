// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.trial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.model.Scenario;
import HaUI.ImplSolution.dxos.model.ScenarioParser;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ScenarioRunnerTest {

  // The step under test is answered by a check whose service is down.
  private static boolean passes(String criterion) {
    TrialExecutor executor = mock(TrialExecutor.class);
    when(executor.call(any(), any(), any(), any(), any()))
        .thenReturn(new TrialExecutor.Result(503, null, "down", TrialExecutor.CHECK_UNAVAILABLE));
    Scenario scenario =
        ScenarioParser.parse(
            """
            arazzo: 1.0.1
            info: {title: Check, version: 1.0.0}
            sourceDescriptions:
              - {name: api, url: ./openapi.json, type: openapi}
            workflows:
              - workflowId: check
                steps:
                  - stepId: approve
                    operationId: actionSlipApprove
                    x-dxos-role: HEAD
                    successCriteria:
                      - condition: "%s"
            """
                .formatted(criterion));
    return new ScenarioRunner(executor, new ObjectMapper()).run(null, scenario, Map.of()).ok();
  }

  @Test
  void anUnansweredCheckPassesOnlyAStepThatNamesIt() {
    assertEquals(false, passes("$statusCode >= 400"));
    assertEquals(false, passes("$statusCode != 200"));
    assertEquals(false, passes("$response.body#/data/status != 'approved'"));
    assertEquals(true, passes("$statusCode == 503"));
    assertEquals(true, passes("$statusCode == 200 || $statusCode == 503"));
    assertEquals(true, passes("$response.body#/data/reason == 'CHECK_UNAVAILABLE'"));
  }
}
