// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.trial;

import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.identity.CurrentUserService;
import HaUI.ImplSolution.dxos.engine.registry.ModelClient;
import HaUI.ImplSolution.dxos.model.Model;
import java.util.Set;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

// The caller of a request, or the role of a trial run while one of its calls runs.
// In a trial the caller holds that role in the client of the trial model and nothing else:
// no realm role, so an administrator running the trial gets no more than the role.
@Primary
@Component
public class TrialUserContext implements UserContext {

  private final CurrentUserService real;

  public TrialUserContext(CurrentUserService real) {
    this.real = real;
  }

  @Override
  public String currentUserId() {
    TrialScope.Scope scope = TrialScope.current();
    return scope == null ? real.currentUserId() : Model.trialActor(scope.person());
  }

  @Override
  public String currentFullName() {
    TrialScope.Scope scope = TrialScope.current();
    return scope == null ? real.currentFullName() : scope.person();
  }

  @Override
  public String clientId() {
    return TrialScope.current() == null ? real.clientId() : null;
  }

  @Override
  public Set<String> roles() {
    return TrialScope.current() == null ? real.roles() : Set.of();
  }

  @Override
  public boolean hasRole(String role) {
    return TrialScope.current() == null && real.hasRole(role);
  }

  @Override
  public Set<String> clientRoles(String clientId) {
    TrialScope.Scope scope = TrialScope.current();
    if (scope == null) {
      return real.clientRoles(clientId);
    }
    return clientId.equals(ModelClient.of(scope.model())) ? Set.of(scope.role()) : Set.of();
  }

  @Override
  public Set<String> groups() {
    TrialScope.Scope scope = TrialScope.current();
    return scope == null ? real.groups() : scope.units();
  }

  @Override
  public boolean isStaff() {
    return TrialScope.current() == null && real.isStaff();
  }
}
