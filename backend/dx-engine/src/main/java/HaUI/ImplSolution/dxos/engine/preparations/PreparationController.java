// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.preparations;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Preparation;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Proposal;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Target;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/preparations")
@Tag(
    name = "Preparations",
    description =
        "What the AI agent of a person proposes for them to submit; it changes no record, and only"
            + " that person and their agent see it")
public class PreparationController {

  private final PreparationService service;

  public PreparationController(PreparationService service) {
    this.service = service;
  }

  // What an agent sends to save one.
  public record NewPreparation(
      String kind,
      String model,
      String entity,
      Long recordId,
      String action,
      Map<String, Object> fields,
      String note,
      String grounds,
      String unsure,
      Long version) {}

  @GetMapping
  @Operation(
      summary = "The preparations waiting for the caller, the newest first",
      description =
          "model, entity and recordId narrow the list; all are optional. missing names the fields"
              + " that still need a value, that of a line as _lines.<entity>.create.<index>.<field>."
              + " outdated is true once the record or the model changed after it was prepared. One"
              + " for a record the caller no longer reaches, or of a record type that agents no"
              + " longer prepare, is left out. webUrl is the page where the person looks at it and"
              + " submits it, absent without the web app. One nobody changes is deleted after the number of"
              + " days the system keeps it, 30 by default.")
  public ApiResponse<List<Preparation>> list(
      @RequestParam(required = false) String model,
      @RequestParam(required = false) String entity,
      @RequestParam(required = false) Long recordId) {
    return ApiResponse.success(service.list(model, entity, recordId));
  }

  @GetMapping("/{id}")
  @Operation(
      summary = "One preparation of the caller",
      description =
          "status is open or used. 404 when there is none, it belongs to someone else, or the"
              + " caller no longer reaches what it is for.")
  public ApiResponse<Preparation> get(@PathVariable long id) {
    return ApiResponse.success(service.get(id));
  }

  @PostMapping
  @Operation(
      summary = "Save what the caller could submit; agents only",
      description =
          "kind is create (fields, and _lines as in the body of a create), change (recordId and"
              + " fields) or action (recordId, action and note). grounds is required and says which"
              + " fields or records the proposal rests on; unsure is what the agent could not"
              + " settle; each is at most 2000 characters. Nothing of a record changes. The"
              + " proposal is judged by the rules of the write it stands for, with the roles of the"
              + " person: 400 lists the problem of each field, 403 and 409 carry the data.reason of"
              + " the write. A required field with no value is not refused but listed in missing."
              + " What depends on the total of the lines or on a field copied from a record type agents"
              + " do not read, a unique value and the service an action asks are judged when the"
              + " person submits it. version, when given, must be the"
              + " version of the record (409 ERR_CONCURRENT_MODIFICATION). 403 with data.reason"
              + " NOT_PREPARED_BY_AGENTS when the model opens the record type for reading only, 409"
              + " with TOO_MANY_PREPARATIONS when 50 wait already.")
  public ApiResponse<Preparation> save(@RequestBody NewPreparation body) {
    return ApiResponse.success(
        service.save(
            new Target(body.kind(), body.model(), body.entity(), body.recordId(), body.action()),
            new Proposal(
                body.fields(), body.note(), body.grounds(), body.unsure(), body.version())));
  }

  @PutMapping("/{id}")
  @Operation(
      summary = "Replace what an open preparation proposes; agents only",
      description =
          "The body carries fields or note, grounds, unsure and version, judged as when it is saved;"
              + " what it is for cannot change. 409 with data.reason PREPARATION_USED once it was"
              + " submitted.")
  public ApiResponse<Preparation> change(@PathVariable long id, @RequestBody Proposal body) {
    return ApiResponse.success(service.change(id, body));
  }

  @DeleteMapping("/{id}")
  @Operation(
      summary = "Discard an open preparation",
      description =
          "Its owner and their agent may. 409 with data.reason PREPARATION_USED once it was"
              + " submitted.")
  public ApiResponse<Void> discard(@PathVariable long id) {
    service.discard(id);
    return ApiResponse.success(null);
  }
}
