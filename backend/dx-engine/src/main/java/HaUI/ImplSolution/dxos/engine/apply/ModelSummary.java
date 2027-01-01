// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import HaUI.ImplSolution.dxos.model.Model;
import java.util.List;

// What a model declares, short enough for a list of models: its record types in the order of the
// file, and how many roles and units it has.
public record ModelSummary(List<RecordType> entities, int roles, int units) {

  // The family is custom when the file declares the process itself, null without a process. agents
  // is what AI agents may do with the records, none, read or prepare.
  public record RecordType(String name, String label, String family, String agents) {}

  static ModelSummary of(Model model) {
    List<RecordType> entities =
        model.entities().values().stream()
            .map(
                entity ->
                    new RecordType(
                        entity.name(),
                        entity.label(),
                        entity.process() == null ? null : entity.process().definition().name(),
                        model.agentAccess(entity).key()))
            .toList();
    return new ModelSummary(entities, model.roles().size(), model.units().size());
  }
}
