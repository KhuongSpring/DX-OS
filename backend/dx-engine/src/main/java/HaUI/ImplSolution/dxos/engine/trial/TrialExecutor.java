// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.trial;

import HaUI.ImplSolution.dxos.core.api.exception.ActionNotAllowedException;
import HaUI.ImplSolution.dxos.core.api.exception.CheckUnavailableException;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.PokaYokeViolationException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.engine.data.RecordPreconditions;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.write.RecordWriter;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.TrialPeople;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

// Runs one call of a trial run: the operationId of the model's API is taken straight to the data
// service, as the role of the call, with no HTTP and no token.
@Component
public class TrialExecutor {

  // data is what the data of the API answer holds. A refusal sets message and reason, and data only
  // when it says more than the reason: the problem of each field, or the code of a check.
  public record Result(int status, Object data, String message, String reason) {
    public boolean ok() {
      return status >= 200 && status < 300;
    }
  }

  static final String CHECK_UNAVAILABLE = "CHECK_UNAVAILABLE";

  private final DataService data;

  private final RecordWriter writer;

  public TrialExecutor(DataService data, RecordWriter writer) {
    this.data = data;
    this.writer = writer;
  }

  // who is a role, or a person of the trial such as REQUESTER#2 or OFFICER@SCIENCE.
  public Result call(
      Model model,
      String who,
      String operationId,
      Map<String, String> params,
      Map<String, Object> body) {
    TrialPeople.Person person =
        TrialPeople.find(model, who)
            .orElseThrow(
                () -> new IllegalArgumentException(who + " is not a role or person of the trial"));
    TrialScope.Scope scope =
        new TrialScope.Scope(model.name(), person.role(), person.name(), person.units());
    return TrialScope.as(scope, () -> run(model, operationId, params, body));
  }

  private Result run(
      Model model, String operationId, Map<String, String> params, Map<String, Object> body) {
    try {
      return dispatch(model, operationId, params, body == null ? Map.of() : body);
    } catch (ResourceNotFoundException e) {
      return refused(404, e.getMessage(), null);
    } catch (ActionNotAllowedException e) {
      Object data =
          e.getCode() == null ? null : Map.of("reason", e.getReason(), "code", e.getCode());
      return new Result(403, data, e.getMessage(), e.getReason());
    } catch (AccessDeniedException e) {
      return refused(403, e.getMessage(), null);
    } catch (InvalidStateException e) {
      return refused(409, e.getMessage(), e.getReason());
    } catch (PokaYokeViolationException e) {
      return refused(422, e.getMessage(), e.getErrorCode());
    } catch (ModelValidationException e) {
      return new Result(400, e.fieldErrors(), e.getMessage(), null);
    } catch (IllegalArgumentException e) {
      return refused(400, e.getMessage(), null);
    } catch (ConcurrencyFailureException e) {
      return refused(409, "The record was modified by someone else, reload and try again", null);
    } catch (CheckUnavailableException e) {
      return refused(503, e.getMessage(), CHECK_UNAVAILABLE);
    }
  }

  private Result dispatch(
      Model model, String operationId, Map<String, String> params, Map<String, Object> body) {
    for (Entity entity : model.entities().values()) {
      String type = pascal(entity.name());
      Supplier<Object> call = operation(model, entity, type, operationId, params, body);
      if (call != null) {
        Object result = call.get();
        return new Result(operationId.startsWith("create") ? 201 : 200, result, "OK", null);
      }
    }
    throw new IllegalArgumentException("Operation " + operationId + " is not run in a trial");
  }

  private Supplier<Object> operation(
      Model model,
      Entity entity,
      String type,
      String id,
      Map<String, String> params,
      Map<String, Object> body) {
    if (id.equals("list" + type)) {
      return () -> data.list(model, entity, params);
    }
    if (id.equals("stats" + type)) {
      return () -> data.stats(model, entity, params);
    }
    if (id.equals("create" + type)) {
      return () -> writer.create(model, entity, new LinkedHashMap<>(body), Map.of());
    }
    if (id.equals("get" + type)) {
      return () -> data.get(model, entity, recordId(params));
    }
    if (id.equals("update" + type)) {
      return () -> {
        RecordPreconditions.from(body);
        // The model of a trial never changes, so there is no other version to compare with.
        Map<String, Object> fields = new LinkedHashMap<>(body);
        fields.remove("modelVersion");
        return writer.update(model, entity, recordId(params), fields, Map.of());
      };
    }
    if (id.equals("delete" + type)) {
      return () -> {
        data.delete(model, entity, recordId(params));
        return null;
      };
    }
    if (id.equals("handlers" + type)) {
      return () -> data.handlers(model, entity, recordId(params));
    }
    if (id.equals("events" + type)) {
      return () -> data.events(model, entity, recordId(params));
    }
    if (id.equals("assign" + type)) {
      return () ->
          data.assign(
              model,
              entity,
              recordId(params),
              body.get("assignee") == null ? null : String.valueOf(body.get("assignee")),
              RecordPreconditions.from(body).version());
    }
    if (entity.process() != null) {
      for (var action : entity.process().definition().actions()) {
        if (id.equals("action" + type + pascal(action.name()))) {
          return () ->
              data.act(
                  model,
                  entity,
                  recordId(params),
                  action.name(),
                  body.get("note") == null ? null : String.valueOf(body.get("note")),
                  RecordPreconditions.from(body).version());
        }
      }
    }
    return null;
  }

  private static long recordId(Map<String, String> params) {
    String id = params.get("id");
    if (id == null || !id.matches("[0-9]{1,18}")) {
      throw new IllegalArgumentException("The parameter id is a record id");
    }
    return Long.parseLong(id);
  }

  private static Result refused(int status, String message, String reason) {
    return new Result(status, null, message, reason);
  }

  // The same words as the operation ids of the generated API.
  public static String pascal(String name) {
    StringBuilder out = new StringBuilder();
    for (String part : name.split("[^A-Za-z0-9]+")) {
      if (!part.isEmpty()) {
        out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
      }
    }
    return out.toString();
  }
}
