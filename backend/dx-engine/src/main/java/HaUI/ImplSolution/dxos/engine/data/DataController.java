// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.dto.PageResponse;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.Person;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService;
import HaUI.ImplSolution.dxos.engine.preparations.PreparationService.Target;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.write.RecordWriter;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/data/{model}/{entity}")
@Tag(
    name = "Data",
    description =
        "Records of any entity of an applied model; the model decides"
            + " the fields, the roles and the rows each role reaches")
public class DataController {

  private static final String REPLAYED = "Idempotent-Replayed";

  private final ModelRegistry registry;
  private final DataService service;
  private final AgentCaller agents;
  private final IdempotencyService idempotency;
  private final DataQualityService quality;
  private final ReportService report;
  private final RecordWriter writer;
  private final PreparationService preparations;
  private final ObjectMapper json;

  public DataController(
      ModelRegistry registry,
      DataService service,
      AgentCaller agents,
      IdempotencyService idempotency,
      DataQualityService quality,
      ReportService report,
      RecordWriter writer,
      PreparationService preparations,
      ObjectMapper json) {
    this.registry = registry;
    this.service = service;
    this.agents = agents;
    this.idempotency = idempotency;
    this.quality = quality;
    this.report = report;
    this.writer = writer;
    this.preparations = preparations;
    this.json = json;
  }

  @GetMapping
  @Operation(
      summary = "List records",
      description =
          "filter.<field>=<value> (also filter.<field>.<op> with op eq, ne, lt, lte,"
              + " gt, gte, like or in; in takes at least one comma-separated value; like finds a part of"
              + " a text, code, choice, unit or user field; a field with several values takes only the op"
              + " contains, with one value),"
              + " q=<words> (every word, ignoring case and diacritics, in a text, code or"
              + " single-choice field; at most 8 words and 200 characters; stats, report and"
              + " quality take it too), sort=<field>,"
              + " order=asc|desc, page (from 0) and size (at most 200). A role sees only the rows its"
              + " access reaches; 403 when no role of the caller reaches the entity.")
  public ApiResponse<PageResponse<Map<String, Object>>> list(
      @PathVariable String model,
      @PathVariable String entity,
      @RequestParam Map<String, String> params) {
    Model m = registry.require(model);
    PageResponse<Map<String, Object>> found = service.list(m, entity(m, entity), params);
    agents.readRows(m, entity(m, entity), "list", found.items().size());
    return ApiResponse.success(found);
  }

  @GetMapping("/stats")
  @Operation(
      summary = "Count the records the caller can see",
      description =
          "Takes the filter.<field> parameters of the list. total counts the rows;"
              + " for an entity with a process, byStatus counts them per status and overdue counts"
              + " those whose handle_by is before computedAt; avgDecisionSeconds is the mean time from"
              + " creation to the final state over the records that reached one (a withdrawn record"
              + " counts), avgOpenAgeSeconds and oldestOpenAgeSeconds are the mean and largest age at"
              + " computedAt of the records that did not, each null when there is no such record;"
              + " timeInStatus reports the entry count and mean and maximum whole seconds per state,"
              + " counting open visits up to computedAt, excluding the last visit of closed records,"
              + " and sorting by mean descending, then by status ascending;"
              + " an entity with a deadline also has closedOnTime and closedLate, the decided records"
              + " (a withdrawn one excluded) without and with an overdue line in their history; a"
              + " record that was overdue and later decided in time still counts as late;"
              + " byUnit counts them per unit when the"
              + " entity has a unit field. The same rows as the list with the same filters, so"
              + " filter.handle_by.lt=<computedAt> lists the overdue ones. A query that runs longer"
              + " than 10 seconds is cut.")
  public ApiResponse<Map<String, Object>> stats(
      @PathVariable String model,
      @PathVariable String entity,
      @RequestParam Map<String, String> params) {
    Model m = registry.require(model);
    Map<String, Object> stats = service.stats(m, entity(m, entity), params);
    agents.readRows(m, entity(m, entity), "stats", ((Number) stats.get("total")).longValue());
    return ApiResponse.success(stats);
  }

  @GetMapping("/report")
  @Operation(
      summary = "Group the records the caller can see and compute figures over them",
      description =
          "Takes the filter.<field> parameters of the list, and groupBy, metrics and limit. groupBy"
              + " is one field: a choice, unit, boolean, user or reference field (not one with several"
              + " values),"
              + " created_by, status, assignee or decided_by for an entity with a process (assignee is"
              + " empty unless the record was assigned; decided_by is who closed it, system for an"
              + " automatic close), or a date or datetime field and created_at by month as field:month"
              + " (months are in Vietnam time). metrics is a comma separated list of count,"
              + " sum(field), avg(field), min(field) and max(field) over number fields, count by"
              + " default and at most 6. limit is the number of groups, 50 by default and at most 200;"
              + " truncated is true when there are more. Each group has its key (null for the rows with"
              + " no value) and a value per metric, ordered by key; a group of people also has name, the"
              + " display name or null when no account has that id or Keycloak does not answer in"
              + " time (the names of one report get 5 seconds); a group by a reference has the id as"
              + " key and name, the text field that names the record or null when it has none or the"
              + " caller may not read it; in both the groups with the most rows come first. totals has"
              + " the same values over all the rows. A sum, avg, min or max ignores empty values and is null when a group has"
              + " none; count counts rows. With no groupBy only totals is given. The same rows as the"
              + " list with the same filters: a role sees figures of the rows its access reaches"
              + " only, and 403 when no role of the caller reaches the entity. Nothing of the request"
              + " becomes SQL as written; a field or figure the model does not allow is 400. A query"
              + " that runs longer than 10 seconds is cut.")
  public ApiResponse<Map<String, Object>> report(
      @PathVariable String model,
      @PathVariable String entity,
      @RequestParam Map<String, String> params) {
    Model m = registry.require(model);
    Map<String, Object> figures = report.report(m, entity(m, entity), params);
    agents.readRows(
        m,
        entity(m, entity),
        "report",
        figures.get("groups") instanceof List<?> groups ? groups.size() : 0);
    return ApiResponse.success(figures);
  }

  @GetMapping("/quality")
  @Operation(
      summary = "Measure the quality of the records the caller can see",
      description =
          "Takes the filter.<field> parameters of the list and staleDays (1 to 3650,"
              + " default 90). sampleSize is the number of records measured and measuredAt the moment;"
              + " the rows are those the list returns for the same filters, and for an administrator"
              + " every row of the entity; only counts and rates are returned, never a record."
              + " metrics.completeness gives"
              + " per field how many records hold a value (an empty text or list counts as missing)"
              + " and the rate, null when sampleSize is 0; metrics.requiredWhen gives per field that"
              + " is required when a condition holds how many records meet it and how many of those"
              + " hold no value; metrics.constraints gives per field with choices, bounds or a pattern"
              + " how many stored values break them; metrics.freshness gives the oldest and newest"
              + " change and how many records, those of a finished process excluded, have not changed"
              + " within staleDays days. A query that runs longer than 10 seconds is cut.")
  public ApiResponse<Map<String, Object>> quality(
      @PathVariable String model,
      @PathVariable String entity,
      @RequestParam Map<String, String> params) {
    Model m = registry.require(model);
    return ApiResponse.success(quality.quality(m, entity(m, entity), params));
  }

  @GetMapping("/{id}")
  @Operation(summary = "Get one record")
  public ApiResponse<Map<String, Object>> get(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.require(model);
    Map<String, Object> record = service.get(m, entity(m, entity), id);
    agents.read(m, entity(m, entity), id, "record");
    return ApiResponse.success(record);
  }

  @PostMapping
  @Operation(
      summary = "Create a record",
      description =
          "400 lists the problem of each field. The status of an entity with a process"
              + " cannot be sent (403); the process sets it. A field that names the roles that fill"
              + " it is refused to other roles (403, data.reason FIELD_ROLE_ONLY). With an Idempotency-Key header a repeat of"
              + " the request gets the first answer, marked by the header Idempotent-Replayed: true,"
              + " and creates nothing; the same key with another body is 409 with data.reason"
              + " IDEMPOTENCY_KEY_REUSED. A request that fails keeps no key, so it may be sent again."
              + " A key is kept for a day. With a Dxos-Preparation header, the id of a preparation"
              + " of kind create of the caller, the write is the one their agent prepared: it is judged as any"
              + " other, uses the preparation once and marks its history lines. 409 with"
              + " data.reason PREPARATION_USED or PREPARATION_FOR_ANOTHER, 404 when it is not the"
              + " caller's.")
  public ApiResponse<Map<String, Object>> create(
      @PathVariable String model,
      @PathVariable String entity,
      @RequestBody Map<String, Object> body,
      @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
      @RequestHeader(value = PreparationService.HEADER, required = false) Long preparation,
      HttpServletResponse response) {
    Model m = registry.requireWritable(model);
    return answer(
        idempotency.once(
            key,
            "create",
            target(model + "/" + entity, preparation),
            body,
            () ->
                preparations.submit(
                    preparation,
                    new Target("create", model, entity, null, null),
                    body,
                    false,
                    () -> writer.create(m, entity(m, entity), body, Map.of()))),
        response);
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Create a record with its files",
      description =
          "The form carries `record`, the JSON body of a create, and the files: a part named"
              + " after a file field of the entity, or entity.index.field for a line of"
              + " `_lines`. Everything is written or nothing is. Takes a Dxos-Preparation header as a create does,"
              + " for a preparation of kind create.")
  public ApiResponse<Map<String, Object>> createWithFiles(
      @PathVariable String model,
      @PathVariable String entity,
      @RequestParam String record,
      MultipartHttpServletRequest request,
      @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
      @RequestHeader(value = PreparationService.HEADER, required = false) Long preparation,
      HttpServletResponse response) {
    Model m = registry.requireWritable(model);
    Map<String, Object> body = parse(record);
    Map<String, List<MultipartFile>> files = request.getMultiFileMap();
    return answer(
        idempotency.once(
            key,
            "create",
            target(model + "/" + entity, preparation),
            Map.of("record", body, "files", digests(files)),
            () ->
                preparations.submit(
                    preparation,
                    new Target("create", model, entity, null, null),
                    body,
                    !files.isEmpty(),
                    () -> writer.create(m, entity(m, entity), body, files))),
        response);
  }

  @RequestMapping(
      value = "/{id}",
      method = {RequestMethod.PUT, RequestMethod.PATCH})
  @Operation(
      summary = "Change the given fields of a record",
      description =
          "The body may carry version, as read with the record: the change then applies"
              + " only to that version, and 409 ERR_CONCURRENT_MODIFICATION answers when the record"
              + " or one of its lines changed in between, including an unchanged value."
              + " Optional modelVersion rejects a changed model with 409 and data.reason"
              + " MODEL_VERSION_CHANGED. Without conditions the change applies to the current record."
              + " Takes a Dxos-Preparation header as a create does,"
              + " for a preparation of kind change.")
  public ApiResponse<Map<String, Object>> update(
      @PathVariable String model,
      @PathVariable String entity,
      @PathVariable long id,
      @RequestBody Map<String, Object> body,
      @RequestHeader(value = PreparationService.HEADER, required = false) Long preparation) {
    return change(model, entity, id, body, Map.of(), preparation);
  }

  @RequestMapping(
      value = "/{id}",
      method = {RequestMethod.PUT, RequestMethod.PATCH},
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Change a record and attach files",
      description =
          "The form carries `record`, the JSON body of a change, and the files, named as for a"
              + " create with files. Takes a Dxos-Preparation header as a create does,"
              + " for a preparation of kind change.")
  public ApiResponse<Map<String, Object>> updateWithFiles(
      @PathVariable String model,
      @PathVariable String entity,
      @PathVariable long id,
      @RequestParam String record,
      MultipartHttpServletRequest request,
      @RequestHeader(value = PreparationService.HEADER, required = false) Long preparation) {
    return change(model, entity, id, parse(record), request.getMultiFileMap(), preparation);
  }

  private ApiResponse<Map<String, Object>> change(
      String model,
      String entity,
      long id,
      Map<String, Object> body,
      Map<String, List<MultipartFile>> files,
      Long preparation) {
    Model m = registry.requireWritable(model);
    RecordPreconditions conditions = RecordPreconditions.from(body);
    registry.checkVersion(model, conditions.modelVersion());
    Map<String, Object> fields = new LinkedHashMap<>(body);
    fields.remove("modelVersion");
    return ApiResponse.success(
        preparations.submit(
            preparation,
            new Target("change", model, entity, id, null),
            fields,
            !files.isEmpty(),
            () -> writer.update(m, entity(m, entity), id, fields, files)));
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> parse(String record) {
    try {
      return json.readValue(record, Map.class);
    } catch (JacksonException e) {
      throw new ModelValidationException("record", "is not a JSON object");
    }
  }

  // The files of a request as they enter the hash of its Idempotency-Key.
  private static List<String> digests(Map<String, List<MultipartFile>> files) {
    List<String> digests = new ArrayList<>();
    new TreeMap<>(files)
        .forEach(
            (part, uploads) ->
                uploads.forEach(
                    upload -> {
                      try {
                        digests.add(
                            part
                                + " "
                                + upload.getOriginalFilename()
                                + " "
                                + HexFormat.of()
                                    .formatHex(
                                        MessageDigest.getInstance("SHA-256")
                                            .digest(upload.getBytes())));
                      } catch (IOException | NoSuchAlgorithmException e) {
                        throw new ModelValidationException(part, "cannot be read");
                      }
                    }));
    return digests;
  }

  @DeleteMapping("/{id}")
  @Operation(
      summary = "Delete a record",
      description =
          "Refused with 409 for an entity with a process: the owner withdraws the record"
              + " with the withdraw action instead, and it stays in a final state.")
  public ApiResponse<Void> delete(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.requireWritable(model);
    service.delete(m, entity(m, entity), id);
    return ApiResponse.success(null);
  }

  @PostMapping("/{id}/actions/{action}")
  @Operation(
      summary = "Take an action of the process of a record",
      description =
          "The metadata lists the actions of an entity, the state each one starts from"
              + " and who may take it. The body may carry {\"note\": \"...\"}, required by the"
              + " actions that say so. 403 when the caller may not take it, or when the record is"
              + " assigned to someone else, with data.reason naming why (for example SELF_DECISION,"
              + " OWNER_ONLY, HANDLER_ONLY, ASSIGNED_TO_OTHER); 409 when the record is in another"
              + " state, with data.reason WRONG_STATE, RECORD_CLOSED or RECORD_LOCKED, or when a booking has"
              + " not reached the start its action waits for (NOT_STARTED). An action that names a"
              + " check target is first sent to that service: 403 with data.reason CHECK_DENIED and"
              + " the data.code and message of the service when it refuses, 503 ERR_CHECK_UNAVAILABLE"
              + " when it cannot be asked and the target does not allow the action then, the record"
              + " left as it was. A terminal state"
              + " stores decided_by and decided_at. The owner can take the action withdraw from any"
              + " state that is not final. Optional version and modelVersion reject a changed record,"
              + " its lines included, or a changed model with 409; a changed model has data.reason"
              + " MODEL_VERSION_CHANGED."
              + " An Idempotency-Key repeat returns the first answer without executing the action"
              + " again. Takes a Dxos-Preparation header as a create does,"
              + " for a preparation of kind action.")
  public ApiResponse<Map<String, Object>> act(
      @PathVariable String model,
      @PathVariable String entity,
      @PathVariable long id,
      @PathVariable String action,
      @RequestBody(required = false) Map<String, String> body,
      @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
      @RequestHeader(value = PreparationService.HEADER, required = false) Long preparation,
      HttpServletResponse response) {
    Model m = registry.requireWritable(model);
    String note = body == null ? null : body.get("note");
    RecordPreconditions conditions = RecordPreconditions.from(body);
    return answer(
        idempotency.once(
            key,
            "act",
            target(model + "/" + entity + "/" + id + "/" + action, preparation),
            body,
            () -> {
              registry.checkVersion(model, conditions.modelVersion());
              return preparations.submit(
                  preparation,
                  new Target("action", model, entity, id, action),
                  body == null ? null : new LinkedHashMap<>(body),
                  false,
                  () -> service.act(m, entity(m, entity), id, action, note, conditions.version()));
            }),
        response);
  }

  // What the Idempotency-Key of a request stands for: the same content from another preparation is
  // another request.
  private static String target(String path, Long preparation) {
    return preparation == null ? path : path + " from " + preparation;
  }

  // The answer of a request, marked when it is the one kept for its Idempotency-Key.
  private static ApiResponse<Map<String, Object>> answer(
      IdempotencyService.Outcome outcome, HttpServletResponse response) {
    if (outcome.replayed()) {
      response.setHeader(REPLAYED, "true");
    }
    return ApiResponse.success(outcome.answer());
  }

  @PostMapping("/{id}/assign")
  @Operation(
      summary = "Assign a record to a user who can handle it",
      description =
          "The body is {\"assignee\": \"<user id>\"}, with null to release it. The"
              + " handler role and roles writing to all rows or to their units may assign. 400 when"
              + " that user, the caller included, cannot handle the record. Optional version and"
              + " modelVersion reject changed snapshots with 409; a changed model has data.reason"
              + " MODEL_VERSION_CHANGED.")
  public ApiResponse<Map<String, Object>> assign(
      @PathVariable String model,
      @PathVariable String entity,
      @PathVariable long id,
      @RequestBody Map<String, String> body) {
    Model m = registry.requireWritable(model);
    RecordPreconditions conditions = RecordPreconditions.from(body);
    registry.checkVersion(model, conditions.modelVersion());
    return ApiResponse.success(
        service.assign(m, entity(m, entity), id, body.get("assignee"), conditions.version()));
  }

  @GetMapping("/{id}/handlers")
  @Operation(summary = "The users a record can be assigned to")
  public ApiResponse<List<Person>> handlers(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.require(model);
    return ApiResponse.success(service.handlers(m, entity(m, entity), id));
  }

  @GetMapping("/{id}/approvals")
  @Operation(
      summary = "Who an action of the record in its state still waits for",
      description =
          "For each action of the state that needs several parties, the parties with whether each"
              + " has agreed, who agreed and when, and for a user field of the record who is"
              + " expected. awaitsCaller is false when the action would refuse an agreement of the"
              + " caller, or of the person an AI agent asks for; true says nothing about the condition and the required fields of the"
              + " action, and is also the answer when the accounts have to be asked and cannot be."
              + " An agreement given before someone else changed the record no longer counts."
              + " Empty when no action of the state needs several parties.")
  public ApiResponse<List<DataService.AwaitedAction>> approvals(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.require(model);
    List<DataService.AwaitedAction> waiting = service.waiting(m, entity(m, entity), id);
    agents.read(m, entity(m, entity), id, "approvals");
    return ApiResponse.success(waiting);
  }

  @GetMapping("/{id}/actions")
  @Operation(
      summary =
          "The actions of the state of a record, whether the person could take each and why not",
      description =
          "allowed is what the person would meet on taking the action now, also when their AI agent"
              + " asks, which takes none itself: reason and message"
              + " are those of the refusal (such as HANDLER_ONLY, SELF_DECISION, ASSIGNED_TO_OTHER,"
              + " CONDITION_NOT_MET, NOT_DESIGNATED, NOT_A_PARTY, ALREADY_APPROVED, NOT_STARTED or"
              + " MODEL_RETIRED), or ACCOUNTS_UNAVAILABLE when the accounts have to be asked and"
              + " cannot be; missing names the fields the action needs that hold no value."
              + " needsNote says the action takes a note. checkedOutside says a service is asked when"
              + " the action is taken; it is not asked here and may still refuse. An action of"
              + " several parties is allowed to a party it still waits for. Empty for an entity with"
              + " no process and for a record in a final state.")
  public ApiResponse<List<DataService.ActionState>> actions(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.require(model);
    List<DataService.ActionState> actions = service.actions(m, entity(m, entity), id);
    agents.read(m, entity(m, entity), id, "actions");
    return ApiResponse.success(actions);
  }

  @GetMapping("/{id}/designation")
  @Operation(
      summary = "Whether the caller may take the actions that name a user field",
      description =
          "For each action of the state that names a user field of the record, whether the caller"
              + " fits that condition: false when another person who still holds a role of the"
              + " action is named in the field. The role and other conditions of the action still"
              + " apply. Empty when no action of the state names a field.")
  public ApiResponse<List<DataService.Designation>> designation(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.require(model);
    return ApiResponse.success(service.designation(m, entity(m, entity), id));
  }

  @GetMapping("/{id}/events")
  @Operation(
      summary = "The history of a record, oldest first",
      description =
          "Who did what and when, with the states and the note of each action. The"
              + " detail of an update is a JSON object with, for each changed field, the value it held"
              + " and the value it holds now, as text cut at 200 characters, or null; an update"
              + " written earlier has the names of the changed fields separated by commas. The detail of"
              + " lines_changed is a JSON object with, for each line entity the caller reads, the lines"
              + " added, changed and removed. prepared is agent when the AI agent of the person"
              + " prepared what the line says and they submitted it as it was, edited when they"
              + " changed it first, and null otherwise.")
  public ApiResponse<List<Map<String, Object>>> events(
      @PathVariable String model, @PathVariable String entity, @PathVariable long id) {
    Model m = registry.require(model);
    List<Map<String, Object>> events = service.events(m, entity(m, entity), id);
    agents.read(m, entity(m, entity), id, "history");
    return ApiResponse.success(events);
  }

  private static Entity entity(Model model, String name) {
    return model
        .entity(name)
        .orElseThrow(() -> new ResourceNotFoundException("Entity " + name + " not found"));
  }
}
