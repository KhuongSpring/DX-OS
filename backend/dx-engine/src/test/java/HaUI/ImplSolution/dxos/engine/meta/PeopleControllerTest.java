// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.meta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Account;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Accounts;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Person;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.projects.ProjectLinks;
import HaUI.ImplSolution.dxos.engine.projects.ProjectMembers;
import HaUI.ImplSolution.dxos.engine.projects.UserScope;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class PeopleControllerTest {

  private static final String CLIENT = "dxos-m-leave";

  private KeycloakAdminClient keycloak;
  private UserContext user;
  private PeopleController controller;

  @BeforeEach
  void setUp() {
    keycloak = mock(KeycloakAdminClient.class);
    user = mock(UserContext.class);
    ProjectMembers members = mock(ProjectMembers.class);
    when(user.currentUserId()).thenReturn("me");
    when(members.administered("me")).thenReturn(Set.of());
    controller =
        new PeopleController(
            keycloak,
            user,
            new UserScope(user, members, mock(ProjectLinks.class)),
            mock(ModelRegistry.class),
            mock(AgentCaller.class));
  }

  private static Account account(String id, String name) {
    return new Account(id, id, name, id + "@x.vn", true);
  }

  @Test
  void searchWithModelKeepsOnlyHoldersOfItsRoles() {
    when(user.clientRoles(CLIENT)).thenReturn(Set.of("STAFF"));
    when(keycloak.clientRoleNames(CLIENT)).thenReturn(Optional.of(List.of("STAFF", "BOSS")));
    when(keycloak.enabledUsersWithClientRole(CLIENT, "STAFF"))
        .thenReturn(List.of(new Person("a", "An")));
    when(keycloak.enabledUsersWithClientRole(CLIENT, "BOSS"))
        .thenReturn(List.of(new Person("c", "Cam")));
    when(keycloak.searchAccounts(anyString(), anyInt(), anyInt()))
        .thenReturn(
            new Accounts(
                List.of(account("a", "An"), account("b", "Binh"), account("c", "Cam")), 3));

    List<Person> found = controller.people("an", null, "leave").data();

    assertThat(found).extracting(Person::id).containsExactly("a", "c");
  }

  @Test
  void aSlowLookupOfIdsFailsInsteadOfLeavingAccountsOut() {
    when(keycloak.findAccount("gone")).thenReturn(Optional.empty());
    when(keycloak.findAccount("a"))
        .thenAnswer(
            call -> {
              Thread.sleep(150);
              return Optional.of(account("a", "An"));
            });
    List<String> ids = List.of("gone", "a", "gone");

    assertThat(controller.accounts(ids, Duration.ofMinutes(1)))
        .extracting(Person::id)
        .containsExactly("a");
    assertThatThrownBy(() -> controller.accounts(ids, Duration.ofMillis(100)))
        .isInstanceOf(KeycloakAdminException.class);
    // A last answer that comes late is complete, so it is kept.
    assertThat(controller.accounts(List.of("a"), Duration.ofMillis(100))).hasSize(1);
  }

  @Test
  void searchReadsLaterPagesUntilTheHolderIsFound() {
    when(user.clientRoles(CLIENT)).thenReturn(Set.of("STAFF"));
    when(keycloak.clientRoleNames(CLIENT)).thenReturn(Optional.of(List.of("STAFF")));
    when(keycloak.enabledUsersWithClientRole(CLIENT, "STAFF"))
        .thenReturn(List.of(new Person("late", "Late")));
    for (int first = 0; first < 700; first += PeopleController.SCAN_PAGE) {
      List<Account> page =
          first == 600 ? List.of(account("late", "Late")) : List.of(account("x" + first, "X"));
      when(keycloak.searchAccounts("la", first, PeopleController.SCAN_PAGE))
          .thenReturn(new Accounts(page, 650));
    }

    assertThat(controller.people("la", null, "leave").data())
        .extracting(Person::id)
        .containsExactly("late");
  }

  @Test
  void callerWithoutRoleInTheModelIsRefused() {
    when(user.clientRoles(CLIENT)).thenReturn(Set.of());

    assertThatThrownBy(() -> controller.people("an", null, "leave"))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void searchWithoutModelIsRefusedForAPlainUser() {
    when(user.hasRole("ADMIN")).thenReturn(false);

    assertThatThrownBy(() -> controller.people("an", null, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void searchWithoutModelWorksForAdmin() {
    when(user.hasRole("ADMIN")).thenReturn(true);
    when(keycloak.searchAccounts("an", 0, PeopleController.MAX_FOUND))
        .thenReturn(new Accounts(List.of(account("b", "Binh")), 1));

    assertThat(controller.people("an", null, null).data())
        .extracting(Person::id)
        .containsExactly("b");
  }
}
