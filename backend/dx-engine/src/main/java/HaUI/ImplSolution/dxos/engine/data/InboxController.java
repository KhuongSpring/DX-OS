// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.dto.PageResponse;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.ToLongBiFunction;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inbox")
@Tag(name = "Inbox", description = "The records waiting for the caller, on every applied model")
public class InboxController {

  private static final int MAX_SIZE = 100;

  public record Item(
      String model,
      String entity,
      String entityLabel,
      long id,
      String title,
      String status,
      String createdBy,
      String assignee,
      boolean overdue,
      Instant createdAt,
      Instant updatedAt) {}

  public record Waiting(
      List<Item> items, int page, int size, long totalElements, int totalPages, long overdue) {}

  private final ModelRegistry registry;
  private final DataService data;
  private final AgentCaller agents;

  public InboxController(ModelRegistry registry, DataService data, AgentCaller agents) {
    this.registry = registry;
    this.data = data;
    this.agents = agents;
  }

  @GetMapping
  @Operation(
      summary =
          "The records waiting for the caller, overdue first and then the most recently changed",
      description =
          "Records in a state the handler role of the caller can act on, the when condition of"
              + " the action met or reading a field that role fills, within the rows it reaches"
              + " and held by nobody else, and the"
              + " caller's own records waiting for"
              + " them, and the records escalated to a role of the caller until their deadline is"
              + " renewed or they are decided, on every applied model that is not retired. A"
              + " record that was just created, resubmitted or reopened"
              + " comes before one that has waited unchanged. page starts at 0 and size is at most "
              + MAX_SIZE
              + ". overdue counts every waiting record past its deadline, whatever the page."
              + " createdBy and assignee are account ids; GET /api/v1/people?ids= names them."
              + " An AI agent gets the records of its person in the entities open to agents.")
  public ApiResponse<Waiting> inbox(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    PageResponse<Item> found =
        merged(
            page,
            size,
            this::actionable,
            data::countWaiting,
            data::waiting,
            Comparator.comparing((Item item) -> !item.overdue()).thenComparing(newestFirst()));
    long overdue = 0;
    for (Model model : actionable()) {
      for (Entity entity : model.entities().values()) {
        overdue += data.countWaitingOverdue(model, entity);
      }
    }
    agents.readInbox("inbox", found.items().size());
    return ApiResponse.success(
        new Waiting(
            found.items(),
            found.page(),
            found.size(),
            found.totalElements(),
            found.totalPages(),
            overdue));
  }

  @GetMapping("/mine")
  @Operation(
      summary = "The records the caller created, the most recently changed first",
      description =
          "Records of entities with a process that the caller created and can still read, in any"
              + " state, on every applied model. page starts at 0 and size is at most "
              + MAX_SIZE
              + ". An AI agent gets those of its person in the entities open to agents.")
  public ApiResponse<PageResponse<Item>> mine(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
    PageResponse<Item> found =
        merged(page, size, registry::all, data::countCreated, data::created, newestFirst());
    agents.readInbox("mine", found.items().size());
    return ApiResponse.success(found);
  }

  // A retired model takes no action, so nothing of it waits for anyone.
  private List<Model> actionable() {
    return registry.all().stream().filter(model -> !registry.isRetired(model.name())).toList();
  }

  private static Comparator<Item> newestFirst() {
    return Comparator.comparing(Item::updatedAt, Comparator.reverseOrder())
        .thenComparing(Item::id, Comparator.reverseOrder());
  }

  private interface Rows {
    List<Map<String, Object>> of(Model model, Entity entity, int limit);
  }

  // One page of records gathered from every entity of every model, in the given order.
  private PageResponse<Item> merged(
      int page,
      int size,
      Supplier<Collection<Model>> models,
      ToLongBiFunction<Model, Entity> counted,
      Rows rows,
      Comparator<Item> order) {
    int limit = Math.max(1, Math.min(size, MAX_SIZE));
    long first = (long) Math.max(0, page) * limit;
    long total = 0;
    for (Model model : models.get()) {
      for (Entity entity : model.entities().values()) {
        total += counted.applyAsLong(model, entity);
      }
    }
    List<Item> items = new ArrayList<>();
    // A page past the end needs no rows.
    if (first < total) {
      int upto = (int) Math.min(first + limit, Integer.MAX_VALUE);
      for (Model model : models.get()) {
        for (Entity entity : model.entities().values()) {
          rows.of(model, entity, upto).forEach(row -> items.add(item(model, entity, row)));
        }
      }
      items.sort(order);
    }
    List<Item> shown =
        items.subList(
            (int) Math.min(first, items.size()), (int) Math.min(first + limit, items.size()));
    return new PageResponse<>(
        shown, Math.max(0, page), limit, total, (int) ((total + limit - 1) / limit));
  }

  private static Item item(Model model, Entity entity, Map<String, Object> row) {
    Object title =
        entity.fields().values().stream()
            .filter(field -> field.type() == FieldType.TEXT)
            .findFirst()
            .map(field -> row.get(field.name()))
            .orElse(null);
    return new Item(
        model.name(),
        entity.name(),
        entity.label(),
        ((Number) row.get("id")).longValue(),
        title == null ? null : title.toString(),
        (String) row.get("status"),
        (String) row.get("created_by"),
        (String) row.get("assignee"),
        Boolean.TRUE.equals(row.get("overdue")),
        (Instant) row.get("created_at"),
        (Instant) row.get("updated_at"));
  }
}
