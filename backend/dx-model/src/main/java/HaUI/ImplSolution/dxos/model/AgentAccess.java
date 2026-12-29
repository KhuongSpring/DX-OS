// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import java.util.Locale;

// What the AI agent of a person may do with the records that person reaches, from less to more.
public enum AgentAccess {
  NONE,
  READ;

  // The value a model file writes; null when it is not one, and none is said by leaving it out.
  public static AgentAccess of(String key) {
    return "read".equals(key) ? READ : null;
  }

  public String key() {
    return name().toLowerCase(Locale.ROOT);
  }
}
