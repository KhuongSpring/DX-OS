// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.process;

import HaUI.ImplSolution.dxos.model.Booking;
import HaUI.ImplSolution.dxos.model.Escalation;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Due;
import HaUI.ImplSolution.dxos.model.ProcessFamily.Action;
import HaUI.ImplSolution.dxos.model.ProcessFamily.State;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The workflow an entity runs, as shown to clients; the deadline is in seconds, or null.
public record ProcessInfo(
    String family,
    List<String> handlers,
    boolean allowSelfDecision,
    List<String> editableIn,
    Long deadlineSeconds,
    DeadlineRules deadlineRules,
    List<EscalationInfo> escalations,
    Booking booking,
    List<State> states,
    List<Action> actions,
    Map<String, List<Effect>> effects,
    // The names of the actions taken only once the time the record books has started.
    List<String> afterStart) {

  // How the time differs between records: by is the choice field whose value picks the seconds of
  // values, days lists the values written in days, and at names the datetime field that is the
  // deadline in a waiting state.
  public record DeadlineRules(
      String by, Map<String, Long> values, List<String> days, Map<String, String> at) {

    // Null when every record of the process has the same time.
    public static DeadlineRules of(Due due) {
      if (due.by() == null && due.at().isEmpty()) {
        return null;
      }
      Map<String, Long> values = new LinkedHashMap<>();
      due.values().forEach((option, span) -> values.put(option, span.length().toSeconds()));
      List<String> days =
          due.values().entrySet().stream()
              .filter(entry -> entry.getValue().inDays())
              .map(Map.Entry::getKey)
              .toList();
      return new DeadlineRules(due.by(), values, days, due.at());
    }
  }

  // These effects are queued after the decision, not completed by the action response.
  public record Effect(
      String operation, String user, String group, String groupField, boolean asynchronous) {}

  // A level of escalation in seconds past the deadline; everySeconds is null for a single notice.
  // toLabels is what people read for each role of to: its description, or its name without one.
  public record EscalationInfo(
      long afterSeconds, List<String> to, List<String> toLabels, Long everySeconds, int times) {

    public static List<EscalationInfo> of(Model model, List<Escalation> levels) {
      return levels.stream()
          .map(
              level ->
                  new EscalationInfo(
                      level.after().toSeconds(),
                      level.to(),
                      level.to().stream().map(model::roleLabel).toList(),
                      level.every() == null ? null : level.every().toSeconds(),
                      level.times()))
          .toList();
    }
  }
}
