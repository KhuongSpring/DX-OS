// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.agents;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.engine.agents.AgentSessionService.AgentSessions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agent-sessions")
@Tag(
    name = "Agent sessions",
    description =
        "The sessions the AI agents of people keep; a user sees and ends their own, an ADMIN"
            + " also those of others")
public class AgentSessionController {

  private final AgentSessionService service;

  public AgentSessionController(AgentSessionService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "The agent sessions",
      description =
          "Those of the caller, newest use first, or with all=true those of every user"
              + " (ADMIN), with more=true when there are over 500 and some users may be missing. sharesBrowser is true"
              + " when the browser that connected the agent is still signed in on the same"
              + " session; current marks the browser of the caller.")
  public ApiResponse<AgentSessions> list(
      @RequestParam(defaultValue = "false") boolean all, @AuthenticationPrincipal Jwt token) {
    return ApiResponse.success(service.list(all, token.getClaimAsString("sid")));
  }

  @DeleteMapping("/{id}")
  @Operation(
      summary = "End one agent session",
      description =
          "The agent is refused at its next call and cannot renew its token. When the session"
              + " sharesBrowser, that browser is signed out too. user names its owner, the caller"
              + " when left out; another user needs ADMIN. 404 when the user has no such agent"
              + " session.")
  public ApiResponse<Void> end(
      @PathVariable String id, @RequestParam(required = false) String user) {
    service.end(user, id);
    return ApiResponse.success(null);
  }

  @DeleteMapping
  @Operation(
      summary = "Disconnect every agent of a user",
      description =
          "Takes back what the user granted agents and ends every agent session at once; no"
              + " browser is signed out, and a new connection asks for the grant again. user is the"
              + " caller when left out; another user needs ADMIN.")
  public ApiResponse<Void> disconnect(@RequestParam(required = false) String user) {
    service.disconnect(user);
    return ApiResponse.success(null);
  }
}
