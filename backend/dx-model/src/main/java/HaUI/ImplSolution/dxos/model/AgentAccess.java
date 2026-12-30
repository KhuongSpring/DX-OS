// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import java.util.Locale;

// What the AI agent of a person may do with the records that person reaches, from less to more.
public enum AgentAccess {
  NONE,
  READ,
  // Reads, and saves what it proposes for the person to submit.
  PREPARE;

  // The value a model file writes; null when it is not one, and none is said by leaving it out.
  public static AgentAccess of(String key) {
    return switch (key == null ? "" : key) {
      case "read" -> READ;
      case "prepare" -> PREPARE;
      default -> null;
    };
  }

  public String key() {
    return name().toLowerCase(Locale.ROOT);
  }
}
