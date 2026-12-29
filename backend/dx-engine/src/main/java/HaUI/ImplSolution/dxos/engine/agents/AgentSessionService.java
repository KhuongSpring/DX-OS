// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.agents;

import HaUI.ImplSolution.dxos.core.api.audit.AuditEvent;
import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Session;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

// The sessions AI agents keep for a person, held by the identity service. A person
// sees and ends their own; an ADMIN also those of others.
@Service
public class AgentSessionService {

  // sharesBrowser: the browser that connected the agent is still signed in to something else on the
  // same session, so ending it signs that browser out too. current: that browser is the caller's.
  public record AgentSession(
      String id,
      String userId,
      String username,
      Instant connectedAt,
      Instant lastUsedAt,
      boolean sharesBrowser,
      boolean current) {}

  // more is true when there are too many sessions to look at, so some users may be missing.
  public record AgentSessions(List<AgentSession> items, boolean more) {}

  // The client agents sign in with, as the agent service registers it.
  static final String AGENT_CLIENT = "dxos-agent";

  private static final int LISTED = 500;

  private final KeycloakAdminClient keycloak;
  private final UserContext user;
  private final AuditRecorder audit;

  public AgentSessionService(KeycloakAdminClient keycloak, UserContext user, AuditRecorder audit) {
    this.keycloak = keycloak;
    this.user = user;
    this.audit = audit;
  }

  // The sessions of the caller, or with all those of every user; browser is the session of the
  // caller's own sign-in.
  public AgentSessions list(boolean all, String browser) {
    boolean more = false;
    List<Session> found;
    if (all) {
      requireAdmin();
      // The list of a whole client keeps sessions that expired unused, which the list of a user
      // leaves out, so only the users are taken from it.
      List<Session> known = keycloak.offlineSessions(AGENT_CLIENT, LISTED);
      more = known.size() >= LISTED;
      found =
          known.stream()
              .map(Session::userId)
              .distinct()
              .flatMap(owner -> keycloak.offlineSessionsOf(owner, AGENT_CLIENT).stream())
              .toList();
    } else {
      found = keycloak.offlineSessionsOf(user.currentUserId(), AGENT_CLIENT);
    }
    Map<String, List<Session>> online = new HashMap<>();
    List<AgentSession> items =
        found.stream()
            .sorted(Comparator.comparing(Session::lastAccess).reversed())
            .map(
                session ->
                    new AgentSession(
                        session.id(),
                        session.userId(),
                        session.username(),
                        session.start(),
                        session.lastAccess(),
                        sharesBrowser(
                            session.id(),
                            online.computeIfAbsent(session.userId(), keycloak::onlineSessionsOf)),
                        session.id().equals(browser)))
            .toList();
    return new AgentSessions(items, more);
  }

  // Ends one agent session of a user, the caller when owner is null.
  public void end(String owner, String sessionId) {
    String userId = owner(owner);
    boolean known =
        keycloak.offlineSessionsOf(userId, AGENT_CLIENT).stream()
            .anyMatch(session -> session.id().equals(sessionId));
    if (!known) {
      throw new ResourceNotFoundException("Agent session " + sessionId + " not found");
    }
    boolean browser = sharesBrowser(sessionId, keycloak.onlineSessionsOf(userId));
    keycloak.endOfflineSession(sessionId);
    audit.record(
        AuditEvent.success(
            "AGENT_SESSION_REVOKED",
            "USER",
            userId,
            Map.of("session", sessionId, "signedOutBrowser", browser)));
  }

  // Ends every agent session of a user, the caller when owner is null; no browser is signed out.
  public void disconnect(String owner) {
    String userId = owner(owner);
    int sessions = keycloak.offlineSessionsOf(userId, AGENT_CLIENT).size();
    keycloak.withdrawConsent(userId, AGENT_CLIENT);
    audit.record(
        AuditEvent.success("AGENT_DISCONNECTED", "USER", userId, Map.of("sessions", sessions)));
  }

  private String owner(String requested) {
    if (requested == null || requested.equals(user.currentUserId())) {
      return user.currentUserId();
    }
    requireAdmin();
    if (!keycloak.userExists(requested)) {
      throw new ResourceNotFoundException("User " + requested + " not found");
    }
    return requested;
  }

  private void requireAdmin() {
    if (!user.hasRole("ADMIN")) {
      throw new AccessDeniedException("Only an ADMIN reaches the agent sessions of other users");
    }
  }

  private static boolean sharesBrowser(String sessionId, List<Session> online) {
    return online.stream()
        .anyMatch(
            session ->
                session.id().equals(sessionId)
                    && session.clients().stream().anyMatch(client -> !AGENT_CLIENT.equals(client)));
  }
}
