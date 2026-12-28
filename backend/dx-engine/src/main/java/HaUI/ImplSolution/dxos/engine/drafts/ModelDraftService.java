// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.drafts;

import HaUI.ImplSolution.dxos.core.api.audit.AuditEvent;
import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.dto.PageResponse;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.api.scheduling.JobLock;
import HaUI.ImplSolution.dxos.engine.apply.ApplyService;
import HaUI.ImplSolution.dxos.engine.apply.ModelDiff;
import HaUI.ImplSolution.dxos.engine.trial.ScenarioRunner;
import HaUI.ImplSolution.dxos.model.ModelException;
import HaUI.ImplSolution.dxos.model.ScenarioParser;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

// Model files saved to be looked at before they are applied. A draft is applied through the same
// path as a model file, on the version it was written on.
@Service
public class ModelDraftService {

  // content is left out of lists. currentVersion is the version the model runs, 0 when it does not;
  // stale is true for an open draft written on another version.
  public record Draft(
      long id,
      String model,
      String status,
      int baseVersion,
      int currentVersion,
      boolean stale,
      int revision,
      String source,
      String request,
      String createdBy,
      String createdByName,
      Instant createdAt,
      String updatedByName,
      Instant updatedAt,
      String closedByName,
      Instant closedAt,
      Integer appliedVersion,
      String content,
      String scenario) {}

  // base is the version the file was written on; left out, the version that runs now.
  // scenario is the Arazzo file that tests the model; left out, the draft has none.
  public record NewDraft(
      String content, String source, String request, Integer base, String scenario) {
    public NewDraft(String content, String source, String request, Integer base) {
      this(content, source, request, base, null);
    }
  }

  // revision is the revision that was read. base and request left out keep what the draft has.
  // scenario left out keeps the one the draft has; an empty text removes it.
  public record ChangedDraft(
      String content, String request, Integer base, Integer revision, String scenario) {
    public ChangedDraft(String content, String request, Integer base, Integer revision) {
      this(content, request, base, revision, null);
    }
  }

  private static final String OPEN = "open";
  private static final Set<String> STATUSES = Set.of(OPEN, "applied", "discarded");
  private static final Set<String> SOURCES = Set.of("console", "agent");
  private static final int REQUEST_LENGTH = 4000;
  private static final int PAGE_SIZE = 100;

  private static final String CURRENT_VERSION =
      "COALESCE((SELECT max(v.version) FROM engine.model_version v WHERE v.model = d.model), 0)";
  private static final String SELECT =
      "SELECT d.*, " + CURRENT_VERSION + " AS current_version FROM engine.model_draft d";

  // A filter that is left out matches every draft.
  private static final String FILTER =
      " WHERE (CAST(? AS text) IS NULL OR d.status = ?)"
          + " AND (CAST(? AS text) IS NULL OR d.model = ?)"
          + " AND (CAST(? AS text) IS NULL OR CAST(d.id AS text) = ltrim(?, '#')"
          + " OR strpos(d.model, lower(?)) > 0)";

  private final JdbcTemplate jdbc;
  private final ApplyService models;
  private final JobLock lock;
  private final AuditRecorder audit;

  public ModelDraftService(
      JdbcTemplate jdbc, ApplyService models, JobLock lock, AuditRecorder audit) {
    this.jdbc = jdbc;
    this.models = models;
    this.lock = lock;
    this.audit = audit;
  }

  public PageResponse<Draft> list(String status, String model, String search, int page, int size) {
    if (status != null && !STATUSES.contains(status)) {
      throw new IllegalArgumentException("status is one of open, applied, discarded");
    }
    if (page < 0 || size < 1 || size > PAGE_SIZE) {
      throw new IllegalArgumentException("page starts at 0 and size is 1 to " + PAGE_SIZE);
    }
    String words = search == null || search.isBlank() ? null : search.strip();
    long total =
        Objects.requireNonNull(
            jdbc.queryForObject(
                "SELECT count(*) FROM engine.model_draft d" + FILTER,
                Long.class,
                status,
                status,
                model,
                model,
                words,
                words,
                words));
    List<Draft> items =
        jdbc.query(
            SELECT + FILTER + " ORDER BY d.id DESC LIMIT ? OFFSET ?",
            (row, index) -> draft(row, false),
            status,
            status,
            model,
            model,
            words,
            words,
            words,
            size,
            (long) page * size);
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  public Draft get(long id) {
    return jdbc.query(SELECT + " WHERE d.id = ?", (row, index) -> draft(row, true), id).stream()
        .findFirst()
        .orElseThrow(() -> new ResourceNotFoundException("Draft " + id + " not found"));
  }

  // The draft while it is still at the revision the caller read; null takes it as it is.
  public Draft get(long id, Integer revision) {
    return at(get(id), revision);
  }

  private static Draft at(Draft draft, Integer revision) {
    if (revision != null && draft.revision() != revision) {
      throw new InvalidStateException(
          "Draft " + draft.id() + " is at revision " + draft.revision() + "; read it again",
          "DRAFT_CHANGED");
    }
    return draft;
  }

  public Draft create(NewDraft draft, ApplyService.Actor actor) {
    String source = draft.source() == null ? "console" : draft.source();
    if (!SOURCES.contains(source)) {
      throw new IllegalArgumentException("source is console or agent");
    }
    String model = modelOf(draft.content());
    int current = currentVersion(model);
    long id =
        Objects.requireNonNull(
            jdbc.queryForObject(
                "INSERT INTO engine.model_draft (model, content, base_version, source, request, "
                    + "created_by, created_by_name, updated_by_name, scenario) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                model,
                draft.content(),
                base(draft.base(), current),
                source,
                request(draft.request()),
                actor.id(),
                actor.name(),
                actor.name(),
                draft.scenario() == null
                    ? inherited(model, current)
                    : scenario(draft.content(), draft.scenario())));
    return audited("MODEL_DRAFT_CREATED", get(id));
  }

  public Draft update(long id, ChangedDraft change, ApplyService.Actor actor) {
    if (change.revision() == null) {
      throw new IllegalArgumentException("revision is required: the revision of the draft read");
    }
    return holding(
        id,
        () -> {
          Draft draft = open(id, change.revision());
          String model = modelOf(change.content());
          if (!model.equals(draft.model())) {
            throw new IllegalArgumentException(
                "This draft is of model "
                    + draft.model()
                    + "; save a new draft for model "
                    + model);
          }
          jdbc.update(
              "UPDATE engine.model_draft SET content = ?, base_version = ?, request = ?, "
                  + "scenario = ?, revision = revision + 1, updated_by_name = ?, "
                  + "updated_at = now() WHERE id = ?",
              change.content(),
              change.base() == null
                  ? draft.baseVersion()
                  : base(change.base(), draft.currentVersion()),
              change.request() == null ? draft.request() : request(change.request()),
              change.scenario() == null
                  ? draft.scenario()
                  : scenario(change.content(), change.scenario()),
              actor.name(),
              id);
          return audited("MODEL_DRAFT_UPDATED", get(id));
        });
  }

  public Draft discard(long id, ApplyService.Actor actor) {
    return holding(
        id,
        () -> {
          requireOpen(get(id));
          close(id, "discarded", null, actor);
          return audited("MODEL_DRAFT_DISCARDED", get(id));
        });
  }

  // Applies the revision the caller read. A draft whose apply fails or stops halfway stays open.
  public ApplyService.Applied apply(
      long id, int revision, ModelDiff.Level accept, ApplyService.Actor actor) {
    return holding(
        id,
        () -> {
          Draft draft = open(id, revision);
          if (draft.stale()) {
            throw new InvalidStateException(
                "The draft is out of date: model "
                    + draft.model()
                    + " runs version "
                    + draft.currentVersion()
                    + " and the draft was written on version "
                    + draft.baseVersion(),
                "DRAFT_STALE");
          }
          ApplyService.Applied applied =
              models.apply(draft.content(), actor, draft.baseVersion(), accept, draft.scenario());
          close(id, "applied", applied.version(), actor);
          audited("MODEL_DRAFT_APPLIED", get(id));
          return applied;
        });
  }

  // One change of a draft at a time, so a draft is not edited or discarded while it is applied.
  <T> T holding(long id, Supplier<T> work) {
    AtomicReference<T> result = new AtomicReference<>();
    if (!lock.runIfFree("model-draft." + id, () -> result.set(work.get()))) {
      throw new InvalidStateException(
          "Draft " + id + " is being changed or applied right now", "DRAFT_BUSY");
    }
    return result.get();
  }

  Draft open(long id, int revision) {
    Draft draft = get(id);
    requireOpen(draft);
    return at(draft, revision);
  }

  private static void requireOpen(Draft draft) {
    if (!OPEN.equals(draft.status())) {
      throw new InvalidStateException(
          "Draft " + draft.id() + " is " + draft.status(), "DRAFT_CLOSED");
    }
  }

  private void close(long id, String status, Integer version, ApplyService.Actor actor) {
    jdbc.update(
        "UPDATE engine.model_draft SET status = ?, applied_version = ?, closed_by_name = ?, "
            + "closed_at = now() WHERE id = ?",
        status,
        version,
        actor.name(),
        id);
  }

  // A file the reader refuses is answered with its problems and is not saved.
  private String modelOf(String content) {
    if (content == null || content.isBlank()) {
      throw new IllegalArgumentException("content is required: the model file");
    }
    return models.parse(content).model().name();
  }

  private int currentVersion(String model) {
    return Objects.requireNonNull(
        jdbc.queryForObject(
            "SELECT COALESCE(max(version), 0) FROM engine.model_version WHERE model = ?",
            Integer.class,
            model));
  }

  // The scenario of the running version, taken over by a new draft that brings none. It is taken as
  // it is: one that no longer fits the draft shows when it is run.
  private String inherited(String model, int version) {
    return jdbc
        .queryForList(
            "SELECT scenario FROM engine.model_version WHERE model = ? AND version = ?",
            String.class,
            model,
            version)
        .stream()
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  private static int base(Integer asked, int current) {
    if (asked == null) {
      return current;
    }
    if (asked < 0 || asked > current) {
      throw new IllegalArgumentException(
          "base is a version of the model, 0 to " + current + " here");
    }
    return asked;
  }

  private static String request(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    if (text.length() > REQUEST_LENGTH) {
      throw new IllegalArgumentException("request is at most " + REQUEST_LENGTH + " characters");
    }
    return text;
  }

  private Draft audited(String action, Draft draft) {
    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("model", draft.model());
    facts.put("revision", draft.revision());
    facts.put("source", draft.source());
    if (draft.appliedVersion() != null) {
      facts.put("version", draft.appliedVersion());
    }
    audit.record(AuditEvent.success(action, "MODEL_DRAFT", String.valueOf(draft.id()), facts));
    return draft;
  }

  private static Draft draft(ResultSet row, boolean withContent) throws SQLException {
    String status = row.getString("status");
    int base = row.getInt("base_version");
    int current = row.getInt("current_version");
    return new Draft(
        row.getLong("id"),
        row.getString("model"),
        status,
        base,
        current,
        OPEN.equals(status) && base != current,
        row.getInt("revision"),
        row.getString("source"),
        row.getString("request"),
        row.getString("created_by"),
        row.getString("created_by_name"),
        instant(row.getTimestamp("created_at")),
        row.getString("updated_by_name"),
        instant(row.getTimestamp("updated_at")),
        row.getString("closed_by_name"),
        instant(row.getTimestamp("closed_at")),
        row.getObject("applied_version", Integer.class),
        withContent ? row.getString("content") : null,
        withContent ? row.getString("scenario") : null);
  }

  // The scenario to keep: null when there is none, and refused when it cannot be read or does
  // not fit the model.
  private String scenario(String content, String scenario) {
    // Empty is kept apart from none: applying such a draft removes the scenario of the model.
    if (scenario == null || scenario.isBlank()) {
      return scenario == null ? null : "";
    }
    try {
      List<String> problems =
          ScenarioRunner.problems(models.parse(content).model(), ScenarioParser.parse(scenario));
      if (!problems.isEmpty()) {
        throw new IllegalArgumentException("The scenario does not fit the model: " + problems);
      }
    } catch (ModelException e) {
      throw new IllegalArgumentException("The scenario cannot be used: " + e.getMessage());
    }
    return scenario;
  }

  private static Instant instant(Timestamp time) {
    return time == null ? null : time.toInstant();
  }
}
