// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.meta;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Account;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Person;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.projects.UserScope;
import HaUI.ImplSolution.dxos.engine.registry.ModelClient;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/people")
@Tag(name = "People", description = "Find a person to put in a user field, by name")
public class PeopleController {

  static final int MIN_SEARCH = 2;
  static final int MAX_FOUND = 20;
  static final int MAX_IDS = 50;
  static final int SCAN_PAGE = 100;
  private static final Duration IDS_BUDGET = Duration.ofSeconds(5);

  private final KeycloakAdminClient keycloak;
  private final UserContext user;
  private final UserScope scope;
  private final ModelRegistry registry;
  private final AgentCaller agents;

  public PeopleController(
      KeycloakAdminClient keycloak,
      UserContext user,
      UserScope scope,
      ModelRegistry registry,
      AgentCaller agents) {
    this.keycloak = keycloak;
    this.user = user;
    this.scope = scope;
    this.registry = registry;
    this.agents = agents;
  }

  @GetMapping
  @Operation(
      summary = "People by search text or by id, as id and display name only",
      description =
          "q finds up to 20 accounts whose name, username or email contains the text;"
              + " it is empty for text shorter than 2 characters. With model, q finds only the"
              + " enabled accounts that hold a role of that model, and the caller must hold a role"
              + " of it (or be ADMIN); without model, q is for ADMIN and project administrators."
              + " ids is a comma-separated list of at most 50 account ids and returns the accounts"
              + " that exist, for any signed-in user; no lookup starts after 5 seconds, and the"
              + " request answers 502 when ids are still left. Nothing but id and display name"
              + " is returned. The AI agent of a person uses ids like its owner, and q only with a"
              + " model that opens a record type to agents.")
  public ApiResponse<List<Person>> people(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String ids,
      @RequestParam(required = false) String model) {
    if (ids != null && !ids.isBlank()) {
      List<String> wanted =
          List.of(ids.split(",")).stream()
              .map(String::trim)
              .filter(id -> !id.isEmpty())
              .distinct()
              .toList();
      if (wanted.size() > MAX_IDS) {
        throw new ModelValidationException("ids", "at most " + MAX_IDS + " ids");
      }
      return ApiResponse.success(accounts(wanted, IDS_BUDGET));
    }
    boolean named = model != null && !model.isBlank();
    if (agents.isAgent() && !(named && agents.reachesAny(registry.require(model)))) {
      throw new AccessDeniedException("Agents find people only in a model open to them");
    }
    if (!named) {
      scope.current().requireAny();
    } else if (!scope.current().global() && user.clientRoles(ModelClient.of(model)).isEmpty()) {
      throw new AccessDeniedException("No role in model " + model);
    }
    String text = q == null ? "" : q.trim();
    if (text.length() < MIN_SEARCH) {
      return ApiResponse.success(List.of());
    }
    if (!named) {
      return ApiResponse.success(
          keycloak.searchAccounts(text, 0, MAX_FOUND).items().stream()
              .map(PeopleController::person)
              .toList());
    }
    return ApiResponse.success(holdersMatching(ModelClient.of(model), text));
  }

  // The accounts that exist among the ids. No lookup starts past the budget; with ids still left it
  // fails, since an account left out would read as gone.
  List<Person> accounts(List<String> ids, Duration budget) {
    long deadline = System.nanoTime() + budget.toNanos();
    List<Person> found = new ArrayList<>();
    for (String id : ids) {
      if (System.nanoTime() - deadline >= 0) {
        throw new KeycloakAdminException("The account lookups took over " + budget);
      }
      keycloak.findAccount(id).map(PeopleController::person).ifPresent(found::add);
    }
    return found;
  }

  // The accounts that match the text and hold a role of the model. The matches are read page by
  // page until MAX_FOUND are kept, every holder is found or the matches run out.
  private List<Person> holdersMatching(String client, String text) {
    Set<String> holders = new HashSet<>();
    keycloak
        .clientRoleNames(client)
        .orElse(List.of())
        .forEach(
            role ->
                keycloak
                    .enabledUsersWithClientRole(client, role)
                    .forEach(person -> holders.add(person.id())));
    List<Person> found = new ArrayList<>();
    for (long first = 0;
        !holders.isEmpty() && found.size() < Math.min(MAX_FOUND, holders.size());
        first += SCAN_PAGE) {
      KeycloakAdminClient.Accounts matches = keycloak.searchAccounts(text, (int) first, SCAN_PAGE);
      for (Account account : matches.items()) {
        if (holders.contains(account.id()) && found.size() < MAX_FOUND) {
          found.add(person(account));
        }
      }
      if (first + SCAN_PAGE >= matches.total()) {
        break;
      }
    }
    return found;
  }

  private static Person person(Account account) {
    return new Person(account.id(), account.name());
  }
}
