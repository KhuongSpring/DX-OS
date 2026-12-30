// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.agents;

import HaUI.ImplSolution.dxos.core.api.audit.AuditEvent;
import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.model.AgentAccess;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

// Whether the request comes from the AI agent of a person, what the model leaves open to it, and
// the audit record of what it read.
@Component
public class AgentCaller {

  private final AgentRecordsPolicy policy;
  private final UserContext user;
  private final AuditRecorder audit;

  public AgentCaller(AgentRecordsPolicy policy, UserContext user, AuditRecorder audit) {
    this.policy = policy;
    this.user = user;
    this.audit = audit;
  }

  public boolean isAgent() {
    return policy.clientId().equals(user.clientId());
  }

  // Whether the caller may come near the entity at all; its roles are judged apart.
  public boolean reaches(Model model, Entity entity) {
    return !isAgent() || model.agentAccess(entity) != AgentAccess.NONE;
  }

  // Whether agents may prepare records of the entity, whoever asks.
  public boolean prepares(Model model, Entity entity) {
    return model.agentAccess(entity) == AgentAccess.PREPARE;
  }

  // Whether the model leaves any entity open to the caller, as reaches says.
  public boolean reachesAny(Model model) {
    return model.entities().values().stream().anyMatch(entity -> reaches(model, entity));
  }

  // Keeps that an agent read one record; what names the part, such as record or history.
  public void read(Model model, Entity entity, long id, String what) {
    record(model.name() + "/" + entity.name() + "/" + id, Map.of("what", what));
  }

  // Keeps that an agent read rows of an entity, without what they hold or were searched by.
  public void readRows(Model model, Entity entity, String what, long rows) {
    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("what", what);
    facts.put("rows", rows);
    record(model.name() + "/" + entity.name(), facts);
  }

  public void readInbox(String what, long rows) {
    record(null, Map.of("what", what, "rows", rows));
  }

  // Keeps that an agent saved, changed or discarded what it prepares for its owner, without what it
  // holds.
  public void prepared(String what, long preparation, String target) {
    if (isAgent()) {
      audit.record(
          AuditEvent.success(
              "AGENT_PREPARE",
              "PREPARATION",
              String.valueOf(preparation),
              Map.of("what", what, "for", target)));
    }
  }

  private void record(String target, Map<String, Object> facts) {
    if (isAgent()) {
      audit.record(AuditEvent.success("AGENT_READ", "RECORD", target, facts));
    }
  }
}
