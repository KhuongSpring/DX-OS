// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.preparations;

import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.user.UserContext;
import HaUI.ImplSolution.dxos.engine.agents.AgentCaller;
import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.engine.data.DataService.Judged;
import HaUI.ImplSolution.dxos.engine.data.DataService.MissingField;
import HaUI.ImplSolution.dxos.engine.data.EventLog;
import HaUI.ImplSolution.dxos.engine.data.WebLinks;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.write.RecordWriter;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

// What the AI agent of a person prepares for them to submit. Saving one is judged by the rules of
// the write it stands for and touches no record; only the owner sees it, and only while their roles
// still reach what it is for.
@Service
public class PreparationService {

  // Names the preparation a write is submitted from.
  public static final String HEADER = "Dxos-Preparation";
  private static final int MAX_OPEN = 50;
  private static final int MAX_CONTENT = 100_000;
  private static final int MAX_TEXT = 2000;
  private static final String OPEN = "open";
  private static final String NOTE = "note";
  private static final TypeReference<Map<String, Object>> CONTENT = new TypeReference<>() {};
  private static final TypeReference<List<MissingField>> MISSING = new TypeReference<>() {};

  // What a preparation is for. action is set for an action, recordId for all but a new record.
  public record Target(String kind, String model, String entity, Long recordId, String action) {

    String text() {
      return model
          + "/"
          + entity
          + (recordId == null ? "" : "/" + recordId)
          + (action == null ? "" : "/" + action);
    }
  }

  // What the agent proposes. version, when given, is the version of the record it was read at.
  public record Proposal(
      Map<String, Object> fields, String note, String grounds, String unsure, Long version) {}

  public record Preparation(
      long id,
      String kind,
      String model,
      String entity,
      Long recordId,
      String action,
      Map<String, Object> fields,
      String note,
      String grounds,
      String unsure,
      List<MissingField> missing,
      String status,
      boolean outdated,
      Long recordVersion,
      long modelVersion,
      Instant createdAt,
      Instant updatedAt,
      String webUrl) {}

  private final JdbcTemplate jdbc;
  private final ModelRegistry registry;
  private final DataService data;
  private final RecordWriter writer;
  private final AgentCaller agents;
  private final EventLog events;
  private final WebLinks links;
  private final UserContext user;
  private final ObjectMapper json;

  public PreparationService(
      JdbcTemplate jdbc,
      ModelRegistry registry,
      DataService data,
      RecordWriter writer,
      AgentCaller agents,
      EventLog events,
      WebLinks links,
      UserContext user,
      ObjectMapper json) {
    this.jdbc = jdbc;
    this.registry = registry;
    this.data = data;
    this.writer = writer;
    this.agents = agents;
    this.events = events;
    this.links = links;
    this.user = user;
    this.json = json;
  }

  @Transactional
  public Preparation save(Target target, Proposal proposal) {
    requireAgent();
    requireTarget(target);
    Judging judging = judge(target, proposal);
    // One at a time for a person, so that two saves do not both take the last place.
    jdbc.queryForList(
        "SELECT CAST(pg_advisory_xact_lock(hashtext('preparation'), hashtext(?)) AS text)",
        user.currentUserId());
    if (list(null, null, null).size() >= MAX_OPEN) {
      throw new InvalidStateException(
          "At most " + MAX_OPEN + " preparations wait for a person; discard some first",
          "TOO_MANY_PREPARATIONS");
    }
    long id =
        Objects.requireNonNull(
            jdbc.queryForObject(
                "INSERT INTO engine.record_preparation (owner, model, entity, record_id, kind, action, "
                    + "content, grounds, unsure, missing, record_version, model_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?::jsonb, ?, ?) RETURNING id",
                Long.class,
                user.currentUserId(),
                target.model(),
                target.entity(),
                target.recordId(),
                target.kind(),
                target.action(),
                judging.content(),
                proposal.grounds().strip(),
                blankToNull(proposal.unsure()),
                judging.missing(),
                judging.recordVersion(),
                judging.modelVersion()));
    agents.prepared("saved", id, target.text());
    return get(id);
  }

  // Replaces what an open preparation proposes; what it is for stays.
  @Transactional
  public Preparation change(long id, Proposal proposal) {
    requireAgent();
    Preparation held = requireOpen(id);
    Target target = targetOf(held);
    Judging judging = judge(target, proposal);
    jdbc.update(
        "UPDATE engine.record_preparation SET content = ?::jsonb, grounds = ?, unsure = ?, "
            + "missing = ?::jsonb, record_version = ?, model_version = ?, updated_at = now() "
            + "WHERE id = ?",
        judging.content(),
        proposal.grounds().strip(),
        blankToNull(proposal.unsure()),
        judging.missing(),
        judging.recordVersion(),
        judging.modelVersion(),
        id);
    agents.prepared("changed", id, target.text());
    return get(id);
  }

  // The open ones of the caller, the newest first, narrowed to a model, an entity and a record.
  @Transactional(readOnly = true)
  public List<Preparation> list(String model, String entity, Long recordId) {
    return jdbc
        .query(
            "SELECT * FROM engine.record_preparation WHERE owner = ? AND status = 'open' "
                + "AND (?::text IS NULL OR model = ?) AND (?::text IS NULL OR entity = ?) "
                + "AND (?::bigint IS NULL OR record_id = ?) ORDER BY id DESC",
            this::read,
            user.currentUserId(),
            model,
            model,
            entity,
            entity,
            recordId,
            recordId)
        .stream()
        .flatMap(found -> reachable(found).stream())
        .toList();
  }

  // One that is not the caller's, or for what they no longer reach, is not found.
  @Transactional(readOnly = true)
  public Preparation get(long id) {
    return jdbc
        .query(
            "SELECT * FROM engine.record_preparation WHERE id = ? AND owner = ?",
            this::read,
            id,
            user.currentUserId())
        .stream()
        .findFirst()
        .flatMap(this::reachable)
        .orElseThrow(() -> notFound(id));
  }

  @Transactional
  public void discard(long id) {
    Preparation held = requireOpen(id);
    jdbc.update("DELETE FROM engine.record_preparation WHERE id = ?", id);
    agents.prepared("discarded", id, targetOf(held).text());
  }

  // Does the write its owner submits from a preparation, once, and marks the history lines it
  // makes. Without an id the write simply runs. The write judges the person as always; when it
  // refuses, the preparation stays open.
  @Transactional
  public Map<String, Object> submit(
      Long id,
      Target target,
      Map<String, Object> body,
      boolean files,
      Supplier<Map<String, Object>> write) {
    if (id == null) {
      return write.get();
    }
    Preparation held =
        jdbc
            .query(
                "SELECT * FROM engine.record_preparation WHERE id = ? AND owner = ? FOR UPDATE",
                this::read,
                id,
                user.currentUserId())
            .stream()
            .findFirst()
            .orElseThrow(() -> notFound(id));
    if (!OPEN.equals(held.status())) {
      throw used();
    }
    if (!targetOf(held).equals(target)) {
      throw new InvalidStateException(
          "The preparation is for something else", "PREPARATION_FOR_ANOTHER");
    }
    boolean edited = files || differs(held, target, body == null ? Map.of() : body);
    Map<String, Object> answer =
        events.prepared(edited ? EventLog.EDITED : EventLog.AS_PREPARED, write);
    jdbc.update(
        "UPDATE engine.record_preparation SET status = 'used', updated_at = now() WHERE id = ?",
        id);
    return answer;
  }

  private boolean differs(Preparation held, Target target, Map<String, Object> body) {
    if ("action".equals(target.kind())) {
      Object note = body.get(NOTE);
      return !Objects.equals(note == null ? null : blankToNull(note.toString()), held.note());
    }
    Model model = registry.requireWritable(target.model());
    return model
        .entity(target.entity())
        .map(entity -> writer.differs(model, entity, target.recordId(), body, held.fields()))
        .orElse(true);
  }

  private static ResourceNotFoundException notFound(long id) {
    return new ResourceNotFoundException("Preparation " + id + " not found");
  }

  // Locks it before the record is judged, in the order submit does.
  private Preparation requireOpen(long id) {
    jdbc.queryForList(
        "SELECT id FROM engine.record_preparation WHERE id = ? AND owner = ? FOR UPDATE",
        id,
        user.currentUserId());
    Preparation held = get(id);
    if (!OPEN.equals(held.status())) {
      throw used();
    }
    return held;
  }

  private static InvalidStateException used() {
    return new InvalidStateException("The preparation was already used", "PREPARATION_USED");
  }

  private void requireAgent() {
    if (!agents.isAgent()) {
      throw new AccessDeniedException("Only the agent of a person prepares records for them");
    }
  }

  private static Target targetOf(Preparation held) {
    return new Target(held.kind(), held.model(), held.entity(), held.recordId(), held.action());
  }

  private static void requireTarget(Target target) {
    Map<String, String> errors = new LinkedHashMap<>();
    if (target.kind() == null || !List.of("create", "change", "action").contains(target.kind())) {
      throw new ModelValidationException("kind", "must be one of [create, change, action]");
    }
    if (target.model() == null) {
      errors.put("model", "is required");
    }
    if (target.entity() == null) {
      errors.put("entity", "is required");
    }
    boolean create = "create".equals(target.kind());
    if (create != (target.recordId() == null)) {
      errors.put("recordId", create ? "is not given for a new record" : "is required");
    }
    boolean action = "action".equals(target.kind());
    if (action != (target.action() != null)) {
      errors.put("action", action ? "is required" : "is given for an action only");
    }
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
  }

  private record Judging(String content, String missing, Long recordVersion, long modelVersion) {}

  private Judging judge(Target target, Proposal proposal) {
    boolean action = "action".equals(target.kind());
    requireTexts(proposal, action);
    Model model = registry.requireWritable(target.model());
    Entity entity =
        model
            .entity(target.entity())
            .orElseThrow(
                () -> new ResourceNotFoundException("Entity " + target.entity() + " not found"));
    long modelVersion = registry.version(target.model());
    Map<String, Object> fields = proposal.fields() == null ? Map.of() : proposal.fields();
    Judged judged =
        switch (target.kind()) {
          case "create" -> new Judged(writer.judgeNew(model, entity, fields), null);
          case "change" ->
              data.judgeChange(model, entity, target.recordId(), fields, proposal.version());
          default ->
              data.judgeAction(
                  model,
                  entity,
                  target.recordId(),
                  target.action(),
                  proposal.note(),
                  proposal.version());
        };
    Map<String, Object> content = new LinkedHashMap<>();
    if (action) {
      content.put(NOTE, blankToNull(proposal.note()));
    } else {
      content.putAll(fields);
    }
    String written = json.writeValueAsString(content);
    if (written.length() > MAX_CONTENT) {
      throw new ModelValidationException(
          action ? NOTE : "fields", "is longer than " + MAX_CONTENT + " characters");
    }
    return new Judging(
        written, json.writeValueAsString(judged.missing()), judged.version(), modelVersion);
  }

  private static void requireTexts(Proposal proposal, boolean action) {
    Map<String, String> errors = new LinkedHashMap<>();
    if (proposal.grounds() == null || proposal.grounds().isBlank()) {
      errors.put("grounds", "is required: say which fields or records the proposal rests on");
    } else if (proposal.grounds().length() > MAX_TEXT) {
      errors.put("grounds", "must be at most " + MAX_TEXT + " characters");
    }
    if (proposal.unsure() != null && proposal.unsure().length() > MAX_TEXT) {
      errors.put("unsure", "must be at most " + MAX_TEXT + " characters");
    }
    if (action && proposal.fields() != null) {
      errors.put("fields", "are not given for an action");
    }
    if (!action && proposal.note() != null) {
      errors.put(NOTE, "is given for an action only");
    }
    if (!errors.isEmpty()) {
      throw new ModelValidationException(errors);
    }
  }

  private static String blankToNull(String text) {
    return text == null || text.isBlank() ? null : text.strip();
  }

  // The preparation as its owner may see it now, or empty when they no longer reach what it is for,
  // the model no longer lets agents prepare it, or the model is not running.
  private Optional<Preparation> reachable(Preparation held) {
    if (registry.isHeld(held.model())) {
      return Optional.empty();
    }
    Model model = registry.find(held.model()).orElse(null);
    Entity entity = model == null ? null : model.entity(held.entity()).orElse(null);
    if (entity == null) {
      return Optional.empty();
    }
    boolean moved;
    if (held.recordId() == null) {
      if (!data.mayCreatePrepared(model, entity, held.fields())) {
        return Optional.empty();
      }
      moved = false;
    } else {
      Optional<Long> version =
          data.versionPrepared(model, entity, held.recordId(), "change".equals(held.kind()));
      if (version.isEmpty()) {
        return Optional.empty();
      }
      moved = !version.get().equals(held.recordVersion());
    }
    boolean outdated =
        OPEN.equals(held.status())
            && (moved || registry.version(held.model()) != held.modelVersion());
    return Optional.of(
        new Preparation(
            held.id(),
            held.kind(),
            held.model(),
            held.entity(),
            held.recordId(),
            held.action(),
            held.fields(),
            held.note(),
            held.grounds(),
            held.unsure(),
            held.missing(),
            held.status(),
            outdated,
            held.recordVersion(),
            held.modelVersion(),
            held.createdAt(),
            held.updatedAt(),
            held.webUrl()));
  }

  private Preparation read(ResultSet row, int number) throws SQLException {
    Map<String, Object> content = json.readValue(row.getString("content"), CONTENT);
    boolean action = "action".equals(row.getString("kind"));
    return new Preparation(
        row.getLong("id"),
        row.getString("kind"),
        row.getString("model"),
        row.getString("entity"),
        row.getObject("record_id", Long.class),
        row.getString("action"),
        action ? null : content,
        action ? (String) content.get(NOTE) : null,
        row.getString("grounds"),
        row.getString("unsure"),
        json.readValue(row.getString("missing"), MISSING),
        row.getString("status"),
        false,
        row.getObject("record_version", Long.class),
        row.getLong("model_version"),
        row.getTimestamp("created_at").toInstant(),
        row.getTimestamp("updated_at").toInstant(),
        links.preparation(
            row.getLong("id"),
            row.getString("model"),
            row.getString("entity"),
            row.getObject("record_id", Long.class)));
  }
}
