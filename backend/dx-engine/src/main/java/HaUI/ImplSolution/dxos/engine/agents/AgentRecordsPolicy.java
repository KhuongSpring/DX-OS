// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.agents;

import HaUI.ImplSolution.dxos.core.api.security.AllowedRequest;
import HaUI.ImplSolution.dxos.core.api.security.ClientAllowListPolicy;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// What the AI agent of a person may call for them: reading the records they reach and what those
// records are, and keeping what it prepares for the person to submit. Nothing on the list writes a
// record, and a new endpoint stays closed until it is added here.
@Component
public final class AgentRecordsPolicy implements ClientAllowListPolicy {

  private static final String RECORDS = "/api/v1/data/{model}/{entity}";

  private static final String PREPARATIONS = "/api/v1/preparations";

  private static final List<AllowedRequest> ALLOWED =
      List.of(
          AllowedRequest.get("/api/v1/inbox"),
          AllowedRequest.get("/api/v1/inbox/mine"),
          AllowedRequest.get("/api/v1/meta/models"),
          AllowedRequest.get("/api/v1/meta/models/{model}/entities/{entity}"),
          AllowedRequest.get("/api/v1/people"),
          AllowedRequest.get(RECORDS),
          AllowedRequest.get(RECORDS + "/stats"),
          AllowedRequest.get(RECORDS + "/report"),
          AllowedRequest.get(RECORDS + "/{id:[0-9]+}"),
          AllowedRequest.get(RECORDS + "/{id}/actions"),
          AllowedRequest.get(RECORDS + "/{id}/approvals"),
          AllowedRequest.get(RECORDS + "/{id}/events"),
          AllowedRequest.get(RECORDS + "/{id}/files"),
          AllowedRequest.get(PREPARATIONS),
          AllowedRequest.get(PREPARATIONS + "/{id}"),
          AllowedRequest.post(PREPARATIONS),
          AllowedRequest.put(PREPARATIONS + "/{id}"),
          new AllowedRequest("DELETE", PREPARATIONS + "/{id}"));

  private final String clientId;

  public AgentRecordsPolicy(@Value("${security.agent-records.client-id}") String clientId) {
    if (clientId.isBlank()) {
      throw new IllegalStateException("security.agent-records.client-id must name a client");
    }
    this.clientId = clientId;
  }

  @Override
  public String clientId() {
    return clientId;
  }

  @Override
  public List<AllowedRequest> allowedRequests() {
    return ALLOWED;
  }
}
