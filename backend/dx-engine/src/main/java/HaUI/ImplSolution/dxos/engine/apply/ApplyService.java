// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import HaUI.ImplSolution.dxos.core.api.audit.AuditEvent;
import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient.AppClient;
import HaUI.ImplSolution.dxos.engine.apply.ModelDiff.Change;
import HaUI.ImplSolution.dxos.engine.apply.ModelDiff.Level;
import HaUI.ImplSolution.dxos.engine.data.RecordCodes;
import HaUI.ImplSolution.dxos.engine.data.RecordFormulas;
import HaUI.ImplSolution.dxos.engine.event.AdminEventPublisher;
import HaUI.ImplSolution.dxos.engine.event.WebhookTargets;
import HaUI.ImplSolution.dxos.engine.files.AttachmentCleaner;
import HaUI.ImplSolution.dxos.engine.process.OpenRecords;
import HaUI.ImplSolution.dxos.engine.process.ProcessDeployer;
import HaUI.ImplSolution.dxos.engine.process.ProcessRules;
import HaUI.ImplSolution.dxos.engine.projects.ProjectLinks;
import HaUI.ImplSolution.dxos.engine.registry.ModelClient;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry.Stored;
import HaUI.ImplSolution.dxos.engine.trial.ScenarioRunner;
import HaUI.ImplSolution.dxos.model.Completion;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Process;
import HaUI.ImplSolution.dxos.model.Model.Role;
import HaUI.ImplSolution.dxos.model.ModelParser;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import HaUI.ImplSolution.dxos.model.ScenarioParser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

// Brings the system to what a model file declares, from nothing or from the running version, step
// by step, and records each step. A step that ran can run again, so an interrupted apply is
// finished
// by applying again. The comparison of the two models decides the risk; the schema tool writes the
// SQL, and it does not run if the two disagree about what loses data.
@Service
public class ApplyService {

  public record PlannedStep(String kind, String target) {}

  // Rows that do not meet a new rule, with some of their ids.
  public record Violation(String entity, String field, String rule, long rows, List<Long> sample) {}

  // Records waiting in the states an action is taken from that lack a field the action now
  // requires: the action refuses them until the field is filled in.
  public record Impact(
      String entity, String action, List<String> states, List<String> fields, long rows) {}

  // violations stop the change; closedRows are closed records that nobody can correct, so they keep
  // their values and the rule holds for the others.
  public record Plan(
      String model,
      int fromVersion,
      int version,
      String action,
      Level level,
      List<Change> changes,
      List<String> rejections,
      List<String> questions,
      List<Violation> violations,
      List<Violation> closedRows,
      Map<String, Long> openRecords,
      List<Impact> impacts,
      List<ModelEffects.Affected> affected,
      List<ModelEffects.Unseen> unseen,
      List<String> statements,
      Map<String, String> labels) {}

  public record Applied(
      String model, int version, String status, long runId, List<PlannedStep> steps) {}

  // What removing a model would take away and what stands in the way. records counts every row,
  // openRecords the ones still moving through their process.
  public record RemovalPlan(
      String model,
      int version,
      boolean retired,
      Map<String, Long> records,
      Map<String, Long> openRecords,
      long files,
      List<String> clients,
      int holders,
      long drafts,
      List<String> rejections,
      Map<String, String> labels) {}

  private interface Action {
    void run();
  }

  private record Step(PlannedStep info, Action action) {}

  private record Running(int version, String hash, Model model) {}

  // What differs from the file that the running version was made from, and what in it cannot be
  // put right without losing data.
  private record Drift(List<Change> changes, List<String> rejections) {}

  // The last apply of a model, which stopped before it finished, with what it was asked to do.
  private record Stalled(
      String kind,
      String content,
      Map<String, Map<String, String>> renames,
      Level accept,
      String scenario) {}

  private static final Logger log = LoggerFactory.getLogger(ApplyService.class);
  private static final int ERROR_LENGTH = 500;
  private static final int SAMPLE_SIZE = 20;
  private static final String RENAME_STEP = "RENAME_FIELD";
  private static final String APPLY = "apply";
  private static final String REMOVE = "remove";
  private static final Set<String> PROCESS_RULE_CHANGES =
      Set.of(
          "ADD_PROCESS",
          "DROP_PROCESS",
          "CHANGE_SELF_DECISION",
          "CHANGE_COMPLETION",
          "CHANGE_BOOKING",
          "CHANGE_DEADLINE",
          "CHANGE_CALENDAR",
          "CHANGE_FLOW");

  // Changes that still wait for the records that are open: the booking cannot count two rules
  // together, and a record cannot lose its process.
  private static final Set<String> FROZEN_RULES = Set.of("CHANGE_BOOKING", "DROP_PROCESS");

  private final OpenRecords open;
  private final JdbcTemplate jdbc;
  private final KeycloakAdminClient keycloak;
  private final ModelRegistry registry;
  private final SchemaTool schemaTool;
  private final AttachmentCleaner attachments;
  private final ObjectMapper json;
  private final WebhookTargets webhooks;
  private final AdminEventPublisher events;
  private final AuditRecorder audit;
  private final ProcessDeployer processes;
  private final ModelTeardown teardown;
  private final RecordCodes codes;
  private final RecordFormulas formulas;
  private final TemplateResolver templates;
  private final ProjectLinks projects;
  private final String reportPassword;
  // Kind of step that fails on purpose, so that a stopped apply can be produced in tests.
  private final String faultStep;

  public ApplyService(
      JdbcTemplate jdbc,
      KeycloakAdminClient keycloak,
      ModelRegistry registry,
      SchemaTool schemaTool,
      AttachmentCleaner attachments,
      ObjectMapper json,
      WebhookTargets webhooks,
      AdminEventPublisher events,
      AuditRecorder audit,
      ProcessDeployer processes,
      RecordCodes codes,
      TemplateResolver templates,
      ProjectLinks projects,
      @Value("${engine.report-db-password:}") String reportPassword,
      @Value("${engine.fault.apply-step:}") String faultStep) {
    this.jdbc = jdbc;
    this.open = new OpenRecords(jdbc, registry);
    this.keycloak = keycloak;
    this.registry = registry;
    this.schemaTool = schemaTool;
    this.attachments = attachments;
    this.json = json;
    this.webhooks = webhooks;
    this.events = events;
    this.audit = audit;
    this.processes = processes;
    this.teardown = new ModelTeardown(jdbc, processes, attachments);
    this.codes = codes;
    this.formulas = new RecordFormulas(new NamedParameterJdbcTemplate(jdbc), open);
    this.templates = templates;
    this.projects = projects;
    this.reportPassword = reportPassword;
    this.faultStep = faultStep.strip();
  }

  // The file with extends resolved and parsed; a file without extends is parsed as it is.
  public TemplateResolver.Parsed parse(String source) {
    return templates.parse(source);
  }

  public Plan plan(String source) {
    TemplateResolver.Parsed file = parse(source);
    String content = file.content();
    Model model = file.model();
    return leavingNoSchema(model, () -> plan(model, hash(content), Map.of()));
  }

  // What a return to the version before the running one would do.
  public Plan planRollback(String modelName) {
    Previous previous = previous(modelName);
    return leavingNoSchema(
        previous.model(),
        () -> plan(previous.model(), hash(previous.content()), previous.renames()));
  }

  // Who applies a model: the token "sub" and the name shown in the version history.
  public record Actor(String id, String name) {}

  public Applied apply(String source, Actor actor, Integer base, Level accept) {
    return apply(source, actor, base, accept, null);
  }

  // scenario is the test scenario the version is stored with: null keeps the one of the running
  // version, an empty text stores none.
  public Applied apply(String source, Actor actor, Integer base, Level accept, String scenario) {
    TemplateResolver.Parsed file = parse(source);
    String content = file.content();
    Model model = file.model();
    return announced(
        "MODEL_APPLIED",
        actor,
        exclusively(
            model,
            () ->
                run(
                    model,
                    content,
                    actor,
                    base,
                    accept == null ? Level.SAFE : accept,
                    Map.of(),
                    scenario)));
  }

  public Applied rollback(String modelName, Actor actor, Integer base, Level accept) {
    Previous previous = previous(modelName);
    return announced(
        "MODEL_ROLLED_BACK",
        actor,
        exclusively(
            previous.model(),
            () ->
                run(
                    previous.model(),
                    previous.content(),
                    actor,
                    base,
                    accept == null ? Level.SAFE : accept,
                    previous.renames(),
                    previous.scenario())));
  }

  // Writes an apply that changed something to the audit log and tells the webhook target about it.
  // A failure to queue the message does not undo the apply.
  private Applied announced(String kind, Actor actor, Applied result) {
    if ("unchanged".equals(result.status()) || "scenario".equals(result.status())) {
      return result;
    }
    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("version", result.version());
    facts.put("status", result.status());
    facts.put("runId", result.runId());
    Map<String, Object> metadata = new LinkedHashMap<>(facts);
    metadata.put("actorName", actor.name());
    audit.record(AuditEvent.success(kind, "MODEL", result.model(), metadata));
    try {
      events.publish(kind, result.model(), actor.id(), actor.name(), facts);
    } catch (RuntimeException e) {
      log.warn(
          "The {} message of model {} could not be queued: {}",
          kind,
          result.model(),
          e.getMessage());
    }
    return result;
  }

  private Plan plan(Model model, String hash, Map<String, Map<String, String>> renames) {
    Running running = running(model.name());
    requireResumable(model, hash);
    int from = running == null ? 0 : running.version();
    List<Change> repairs = List.of();
    if (isUnchanged(model, hash, running)) {
      repairs = drift(model).changes();
      if (repairs.isEmpty()) {
        ModelEffects.Report effects = effects(null, model, null);
        return new Plan(
            model.name(),
            from,
            from,
            "unchanged",
            Level.SAFE,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            Map.of(),
            List.of(),
            effects.affected(),
            effects.unseen(),
            List.of(),
            labels(model));
      }
    }
    ModelDiff diff = compare(running, model, renames);
    diff.changes.addAll(repairs);
    List<String> rejections = new ArrayList<>(diff.rejections);
    if (registry.isRetired(model.name())) {
      rejections.add("Model " + model.name() + " is retired; reopen it before applying");
    }
    webhooks.missing(model).ifPresent(rejections::add);
    rejections.addAll(processes.problems(model));
    Map<String, Long> openRecords = openRecords(running, diff);
    List<Impact> impacts = impacts(running, diff);
    rejections.addAll(processRuleChangesWithOpenRecords(diff, openRecords));
    rejections.addAll(oldRuleRejections(model, running, diff));
    rejections.addAll(dropDependencyRejections(model, diff));
    rejections.addAll(unjudgedRules(model, running, diff));
    Broken broken = Broken.NOTHING;
    List<String> statements = List.of();
    if (rejections.isEmpty()) {
      prepareSchema(model);
      broken = broken(model, running, diff);
    }
    if (rejections.isEmpty()) {
      SchemaTool.Plan schemaPlan =
          schemaTool.plan(model, desiredState(model, diff.renames, pendingRenames(model, diff)));
      rejections.addAll(unexpectedDrops(diff.allowedDrops, schemaPlan));
      // A refused change runs nothing.
      if (rejections.isEmpty() && broken.open().isEmpty()) {
        statements = statements(diff, schemaPlan);
      }
    }
    String action =
        !rejections.isEmpty() || !broken.open().isEmpty()
            ? "rejected"
            : running == null ? "create" : repairs.isEmpty() ? "change" : "repair";
    ModelEffects.Report effects = effects(running == null ? null : running.model(), model, diff);
    return new Plan(
        model.name(),
        from,
        nextVersion(model.name(), hash, running),
        action,
        diff.level(),
        diff.changes,
        rejections,
        diff.questions,
        broken.open(),
        broken.closed(),
        openRecords,
        impacts,
        effects.affected(),
        effects.unseen(),
        statements,
        labels(model));
  }

  // The renames and the statements of the schema tool, in the order they run.
  private static List<String> statements(ModelDiff diff, SchemaTool.Plan schemaPlan) {
    List<String> statements = new ArrayList<>();
    diff.renames.forEach(
        (entity, fields) ->
            fields.forEach(
                (name, from) -> statements.add("RENAME " + entity + "." + from + " TO " + name)));
    schemaPlan.statements().forEach(statement -> statements.add(statement.sql()));
    return statements;
  }

  private static Map<String, String> labels(Model model) {
    Map<String, String> labels = new LinkedHashMap<>();
    model.entities().values().forEach(entity -> labels.put(entity.name(), entity.label()));
    return labels;
  }

  // Who and what the change reaches beyond the rows it stops. It is advice and stops nothing.
  // before is null when no running version is compared; every plan names what the core cannot see.
  private ModelEffects.Report effects(Model before, Model model, ModelDiff diff) {
    try {
      Set<String> shared = new HashSet<>();
      registry.all().stream()
          .filter(other -> !other.name().equals(model.name()))
          .forEach(other -> other.units().forEach(unit -> shared.add(unit.name())));
      return new ModelEffects.Report(
          ModelEffects.of(before, model, diff),
          ModelEffects.unseen(
              before == null ? model : before, model, listedApps(model.name()), shared));
    } catch (RuntimeException e) {
      log.warn("The effects of model {} could not be worked out", model.name(), e);
      return ModelEffects.Report.FAILED;
    }
  }

  // Null when Keycloak cannot list them: the rest of the effects does not depend on it.
  private List<String> listedApps(String model) {
    try {
      return appClientsOf(model).stream().map(ApplyService::appName).toList();
    } catch (RuntimeException e) {
      log.warn("The applications of model {} could not be listed", model, e);
      return null;
    }
  }

  // A role that comes back to a model gives its access back to whoever still holds it in the
  // client of the model, so that role needs the same confirmation as moving data.
  private ModelDiff compare(
      Running running, Model model, Map<String, Map<String, String>> renames) {
    Map<String, Model.Unit> sharedUnits = new LinkedHashMap<>();
    registry.all().stream()
        .filter(other -> !other.name().equals(model.name()))
        .forEach(
            other -> other.units().forEach(unit -> sharedUnits.putIfAbsent(unit.name(), unit)));
    ModelDiff diff =
        ModelDiff.between(running == null ? null : running.model(), model, renames, sharedUnits);
    String client = ModelClient.of(model.name());
    for (int i = 0; i < diff.changes.size(); i++) {
      Change change = diff.changes.get(i);
      if (!"ADD_ROLE".equals(change.kind())) {
        continue;
      }
      int holders = keycloak.usersWithClientRole(client, change.detail()).size();
      if (holders > 0) {
        diff.changes.set(
            i, new Change(Level.MIGRATION, change.kind(), null, null, change.detail()));
        diff.questions.add(
            "role "
                + change.detail()
                + " is declared again and "
                + holders
                + " users still hold it; applying gives them its access back");
      }
    }
    return diff;
  }

  private Applied run(
      Model model,
      String content,
      Actor actor,
      Integer base,
      Level accept,
      Map<String, Map<String, String>> renames,
      String scenario) {
    if (registry.isRetired(model.name())) {
      throw new InvalidStateException(
          "Model " + model.name() + " is retired; reopen it to apply", "MODEL_RETIRED");
    }
    String hash = hash(content);
    Running running = running(model.name());
    requireResumable(model, hash);
    Drift drift = null;
    if (isUnchanged(model, hash, running)) {
      drift = drift(model);
      if (drift.changes().isEmpty()) {
        if (scenario != null && storeScenario(model.name(), running.version(), scenario, actor)) {
          return new Applied(model.name(), running.version(), "scenario", 0, List.of());
        }
        return new Applied(model.name(), running.version(), "unchanged", 0, List.of());
      }
      if (!drift.rejections().isEmpty()) {
        throw new InvalidStateException(String.join("; ", drift.rejections()));
      }
    }
    webhooks
        .missing(model)
        .ifPresent(
            reason -> {
              throw new InvalidStateException(reason);
            });
    List<String> unrunnable = processes.problems(model);
    if (!unrunnable.isEmpty()) {
      throw new InvalidStateException(String.join("; ", unrunnable));
    }
    if (running != null && !Objects.equals(base, running.version())) {
      throw new InvalidStateException(
          "The plan is out of date: model "
              + model.name()
              + " runs version "
              + running.version()
              + "; make a plan and pass its fromVersion as base");
    }
    ModelDiff diff = compare(running, model, renames);
    if (drift != null) {
      diff.changes.addAll(drift.changes());
    }
    if (!diff.rejections.isEmpty()) {
      throw new InvalidStateException(String.join("; ", diff.rejections));
    }
    if (diff.level().compareTo(accept) > 0) {
      throw new InvalidStateException(
          "This change is at level "
              + diff.level()
              + "; read the plan and pass accept="
              + diff.level());
    }
    String carried =
        scenario != null || running == null
            ? scenario
            : scenarioOf(model.name(), running.version());
    String kept = carried == null || carried.isBlank() ? null : carried;
    // The checks on the rows run with the model held, so no record is written between them and the
    // first step. A rejected apply lets the model go unless it was held before.
    boolean heldBefore = registry.isHeld(model.name());
    registry.beginApply(model.name());
    long runId;
    try {
      requireRows(model, running, diff);
      runId = startRun(model.name(), hash, actor, content, renames, accept);
      jdbc.update("UPDATE engine.apply_run SET scenario = ? WHERE id = ?", kept, runId);
    } catch (RuntimeException e) {
      if (!heldBefore) {
        registry.endApply(model.name());
      }
      throw e;
    }
    int version = nextVersion(model.name(), hash, running);
    List<Step> steps = steps(model, diff, content, hash, actor, version, kept);
    return execute(model.name(), runId, version, withRestoredIds(model, running, steps));
  }

  // What the running tables and the Keycloak client no longer match of a model whose file did not
  // change: a column or index that is gone, a client, role or unit group that was removed by hand.
  // Nothing is changed here; the same steps of an apply put it right.
  private Drift drift(Model model) {
    List<Change> found = new ArrayList<>();
    prepareSchema(model);
    SchemaTool.Plan plan = schemaTool.plan(model, desiredState(model, Map.of(), Map.of()));
    for (SchemaTool.Statement statement : plan.statements()) {
      String[] path = statement.path().split("\\.");
      Level level = "create".equals(statement.operation()) ? Level.SAFE : Level.MIGRATION;
      found.add(
          new Change(
              level, "REPAIR_SCHEMA", path.length > 1 ? path[1] : null, null, statement.sql()));
    }
    String client = ModelClient.of(model.name());
    Optional<List<String>> existing = keycloak.clientRoleNames(client);
    if (existing.isEmpty()) {
      found.add(new Change(Level.SAFE, "REPAIR_CLIENT", null, null, client));
    }
    Set<String> held = new HashSet<>(existing.orElse(List.of()));
    for (Role role : model.roles()) {
      if (!held.contains(role.name())) {
        found.add(new Change(Level.SAFE, "REPAIR_ROLE", null, null, role.name()));
      }
    }
    for (Model.Unit unit : model.units()) {
      if (!keycloak.groupExists(unit.name())) {
        found.add(new Change(Level.SAFE, "REPAIR_UNIT", null, null, unit.name()));
      }
    }
    return new Drift(found, unexpectedDrops(Set.of(), plan));
  }

  private void requireRows(Model model, Running running, ModelDiff diff) {
    List<String> dropRejections = dropDependencyRejections(model, diff);
    if (!dropRejections.isEmpty()) {
      throw new InvalidStateException(String.join("; ", dropRejections));
    }
    List<String> processRejections = new ArrayList<>();
    processRejections.addAll(processRuleChangesWithOpenRecords(diff, openRecords(running, diff)));
    processRejections.addAll(oldRuleRejections(model, running, diff));
    processRejections.addAll(unjudgedRules(model, running, diff));
    if (!processRejections.isEmpty()) {
      throw new InvalidStateException(String.join("; ", processRejections));
    }
    prepareSchema(model);
    List<Violation> violations = broken(model, running, diff).open();
    if (!violations.isEmpty()) {
      Violation first = violations.get(0);
      throw new InvalidStateException(
          violations.size()
              + " rules are broken by existing rows, first "
              + first.entity()
              + "."
              + first.field()
              + " with "
              + first.rows()
              + " rows; see the plan");
    }
  }

  private long startRun(
      String model,
      String hash,
      Actor actor,
      String content,
      Map<String, Map<String, String>> renames,
      Level accept) {
    return startRun(APPLY, model, hash, actor, content, renames, accept);
  }

  private long startRun(
      String kind,
      String model,
      String hash,
      Actor actor,
      String content,
      Map<String, Map<String, String>> renames,
      Level accept) {
    return jdbc.queryForObject(
        "INSERT INTO engine.apply_run (model, hash, status, actor, content, renames, accept, kind) "
            + "VALUES (?, ?, 'running', ?, ?, ?, ?, ?) RETURNING id",
        Long.class,
        model,
        hash,
        actor.id(),
        content,
        json.writeValueAsString(renames),
        accept.name(),
        kind);
  }

  // Runs the steps of an apply one after the other. The model is held from the first step on and
  // is let go when the registry has the new version; a step that fails leaves it held, because the
  // tables may be half changed, until the apply is finished or given up.
  private Applied execute(String model, long runId, int version, List<Step> steps) {
    registry.beginApply(model);
    try {
      int seq = 0;
      for (Step step : steps) {
        seq++;
        try {
          if (step.info().kind().equals(faultStep)) {
            throw new IllegalStateException("Fault injected at step " + faultStep);
          }
          step.action().run();
          recordStep(runId, seq, step.info(), "done", null);
        } catch (RuntimeException e) {
          recordStep(runId, seq, step.info(), "failed", e.getMessage());
          throw e;
        }
      }
      registry.reload();
      jdbc.update(
          "UPDATE engine.apply_run SET status = 'done', finished_at = now() WHERE id = ?", runId);
      registry.endApply(model);
      return new Applied(model, version, "applied", runId, steps.stream().map(Step::info).toList());
    } catch (RuntimeException e) {
      jdbc.update(
          "UPDATE engine.apply_run SET status = 'failed', finished_at = now() " + "WHERE id = ?",
          runId);
      throw e;
    }
  }

  // Finishes the apply that stopped, with the file, the renames and the level it was started with.
  public Applied resume(String modelName, Actor actor) {
    Stalled stalled = stalled(modelName);
    Model model = ModelParser.parseStored(stalled.content()).model();
    if (REMOVE.equals(stalled.kind())) {
      return announced(
          "MODEL_REMOVED",
          actor,
          exclusively(model, () -> removing(model, stalled.content(), actor)));
    }
    return announced(
        "MODEL_RESUMED",
        actor,
        exclusively(
            model,
            () -> {
              Running running = running(modelName);
              return run(
                  model,
                  stalled.content(),
                  actor,
                  running == null ? null : running.version(),
                  stalled.accept(),
                  stalled.renames(),
                  stalled.scenario());
            }));
  }

  // Gives up the apply that stopped: the tables go back to the running version. What the stopped
  // apply added goes with its rows; what it dropped does not come back.
  public Applied abandon(String modelName, Actor actor) {
    Running running = running(modelName);
    Stalled stalled = stalled(modelName);
    if (REMOVE.equals(stalled.kind())) {
      throw new InvalidStateException(
          "The removal of model " + modelName + " cannot be given up; finish it with resume");
    }
    Model stopped = ModelParser.parseStored(stalled.content()).model();
    if (running == null) {
      return announced(
          "MODEL_ABANDONED",
          actor,
          exclusively(stopped, () -> removeUnfinished(stopped, stalled, actor)));
    }
    return announced(
        "MODEL_ABANDONED",
        actor,
        exclusively(running.model(), () -> restore(running, stopped, actor)));
  }

  // The first apply of a model stopped, so there is no version to go back to: what it created goes,
  // the client with its roles too, so that nobody keeps a role of the model. Unit groups are shared
  // by every model and stay.
  private Applied removeUnfinished(Model stopped, Stalled stalled, Actor actor) {
    long runId =
        startRun(
            stopped.name(),
            hash(stalled.content()),
            actor,
            stalled.content(),
            Map.of(),
            Level.LOSS);
    String client = ModelClient.of(stopped.name());
    return execute(
        stopped.name(),
        runId,
        0,
        List.of(
            new Step(
                new PlannedStep("UNDEPLOY_PROCESS", stopped.name()),
                () -> processes.undeploy(stopped.name())),
            new Step(
                new PlannedStep("DROP_SCHEMA", stopped.schema()),
                () ->
                    jdbc.execute(
                        "DROP SCHEMA IF EXISTS " + Sql.ident(stopped.schema()) + " CASCADE")),
            new Step(new PlannedStep("DROP_CLIENT", client), () -> keycloak.deleteClient(client))));
  }

  private Applied restore(Running running, Model stopped, Actor actor) {
    Model model = running.model();
    Map<String, Map<String, String>> back = new LinkedHashMap<>();
    ModelDiff.between(model, stopped, Map.of())
        .renames
        .forEach(
            (entity, fields) -> {
              Map<String, String> turned = new LinkedHashMap<>();
              fields.forEach((now, before) -> turned.put(before, now));
              back.put(entity, turned);
            });
    ModelDiff diff = ModelDiff.between(stopped, model, back);
    String content =
        jdbc.queryForObject(
            "SELECT content FROM engine.model_version WHERE model = ? AND version = ?",
            String.class,
            model.name(),
            running.version());
    prepareSchema(model);
    long runId = startRun(model.name(), running.hash(), actor, content, back, Level.LOSS);
    return execute(
        model.name(),
        runId,
        running.version(),
        steps(model, diff, content, running.hash(), actor, running.version(), null));
  }

  private Stalled stalled(String modelName) {
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT status, kind, content, renames, accept, scenario FROM engine.apply_run "
                + "WHERE model = ? "
                + "ORDER BY id DESC LIMIT 1",
            modelName);
    if (rows.isEmpty() || "done".equals(rows.get(0).get("status"))) {
      throw new InvalidStateException("Model " + modelName + " has no apply that stopped");
    }
    Map<String, Object> row = rows.get(0);
    if (row.get("content") == null) {
      throw new InvalidStateException(
          "The apply of model " + modelName + " that stopped kept no file; apply the file again");
    }
    Map<String, Map<String, String>> renames =
        json.readValue(
            (String) row.get("renames"), new TypeReference<Map<String, Map<String, String>>>() {});
    return new Stalled(
        (String) row.get("kind"),
        (String) row.get("content"),
        renames,
        Level.valueOf((String) row.get("accept")),
        // The run holds what the version is to be stored with, so none stays none.
        Objects.toString(row.get("scenario"), ""));
  }

  private static List<String> processRuleChangesWithOpenRecords(
      ModelDiff diff, Map<String, Long> openRecords) {
    return diff.changes.stream()
        .filter(change -> FROZEN_RULES.contains(change.kind()))
        .filter(change -> openRecords.containsKey(change.entity()))
        .map(
            change ->
                "Cannot change "
                    + change.kind()
                    + " for "
                    + change.entity()
                    + " while "
                    + openRecords.get(change.entity())
                    + " records are still open")
        .distinct()
        .toList();
  }

  // The tables the model needs, with room for what their closed records hold from before its rules.
  // renames are those of the change, names the columns that a rename has not reached yet.
  private String desiredState(
      Model model,
      Map<String, Map<String, String>> renames,
      Map<String, Map<String, String>> names) {
    Running running = running(model.name());
    Map<String, DdlGenerator.Kept> kept = new LinkedHashMap<>();
    for (Entity entity : model.entities().values()) {
      Set<String> columns = columns(model, entity.name());
      if (!columns.isEmpty()) {
        kept.put(
            entity.name(),
            new DdlGenerator.Kept(
                columns.contains("status") ? open.statusesInUse(model, entity) : List.of(),
                running == null
                    ? Map.of()
                    : passedRows(
                        model,
                        entity,
                        openRows(running.model(), model, entity.name(), renames),
                        names.getOrDefault(entity.name(), Map.of()),
                        columns)));
      }
    }
    return DdlGenerator.desiredState(model, names, kept);
  }

  // The highest id of a closed record that breaks each check of the entity; open is the condition
  // of the rows that can still change, which no constraint lets through.
  private Map<String, Long> passedRows(
      Model model, Entity entity, String open, Map<String, String> names, Set<String> columns) {
    Map<String, String> broken = new LinkedHashMap<>();
    for (Model.Field field : entity.fields().values()) {
      String column = names.getOrDefault(field.name(), field.name());
      boolean filled = field.defaultValue() != null && !field.dynamicDefault();
      for (DdlGenerator.Check check : DdlGenerator.checks(field, column)) {
        if (columns.contains(column)) {
          broken.put(field.name() + check.suffix(), "NOT (" + check.holds() + ")");
        } else if (check.suffix().equals(DdlGenerator.REQUIRED) && !filled) {
          broken.put(field.name() + check.suffix(), "TRUE");
        }
      }
    }
    Map<String, Long> passed = new LinkedHashMap<>();
    if (broken.isEmpty() || "TRUE".equals(open)) {
      return passed;
    }
    List<String> keys = List.copyOf(broken.keySet());
    String select =
        broken.values().stream()
            .map(condition -> "max(id) FILTER (WHERE " + condition + ")")
            .collect(Collectors.joining(", "));
    jdbc.query(
        "SELECT " + select + " FROM " + Sql.table(model, entity) + " WHERE NOT " + open,
        row -> {
          for (int i = 0; i < keys.size(); i++) {
            long id = row.getLong(i + 1);
            if (!row.wasNull()) {
              passed.put(keys.get(i), id);
            }
          }
        });
    return passed;
  }

  // The rules of records that are open and keep running after this apply must still find the
  // fields and roles they use.
  private List<String> oldRuleRejections(Model model, Running running, ModelDiff diff) {
    List<String> rejections = new ArrayList<>();
    if (running == null) {
      return rejections;
    }
    Set<String> roleNames = new LinkedHashSet<>();
    model.roles().forEach(role -> roleNames.add(role.name()));
    Set<String> changed = new LinkedHashSet<>();
    diff.changes.stream()
        .filter(change -> PROCESS_RULE_CHANGES.contains(change.kind()))
        .forEach(change -> changed.add(change.entity()));
    for (Entity before : running.model().entities().values()) {
      Entity after = model.entities().get(before.name());
      if (before.process() == null || after == null || after.process() == null) {
        continue;
      }
      int current = registry.processVersion(running.model(), before);
      for (Map.Entry<Integer, Long> group : open.byVersion(running.model(), before).entrySet()) {
        if (group.getKey() == current && !changed.contains(before.name())) {
          continue;
        }
        Process kept =
            registry
                .rulesOf(running.model(), before, group.getKey())
                .process()
                .withAtOnceFrom(after.process());
        Set<String> missing = new LinkedHashSet<>();
        kept.definition()
            .actions()
            .forEach(
                action -> {
                  action.require().stream()
                      .filter(field -> !after.fields().containsKey(field))
                      .forEach(missing::add);
                  if (action.when() != null) {
                    action.when().fields().stream()
                        .filter(field -> !after.fields().containsKey(field))
                        .forEach(missing::add);
                  }
                  kept.rolesFor(action).stream()
                      .filter(role -> !roleNames.contains(role))
                      .forEach(missing::add);
                  if (action.byField() != null && !after.fields().containsKey(action.byField())) {
                    missing.add(action.byField());
                  }
                  action.approvals().stream()
                      .filter(ProcessFamily.Action::isFieldParty)
                      .map(ProcessFamily.Action::fieldOf)
                      .filter(field -> !after.fields().containsKey(field))
                      .forEach(missing::add);
                });
        kept.after().values().stream()
            .flatMap(List::stream)
            .flatMap(completion -> Stream.of(completion.user(), completion.groupField()))
            .filter(field -> field != null && !Completion.CREATOR.equals(field))
            .filter(field -> !after.fields().containsKey(field))
            .forEach(missing::add);
        Stream.concat(Stream.ofNullable(kept.due().by()), kept.due().at().values().stream())
            .filter(field -> !after.fields().containsKey(field))
            .forEach(missing::add);
        if (!missing.isEmpty()) {
          rejections.add(
              "Cannot drop "
                  + String.join(", ", missing)
                  + " while "
                  + group.getValue()
                  + " open "
                  + before.name()
                  + " records still run rules that use it");
        }
      }
    }
    return rejections;
  }

  private List<String> dropDependencyRejections(Model model, ModelDiff diff) {
    List<String> rejections = new ArrayList<>();
    // Records still moving through their process are work someone waits for, so they are finished
    // or withdrawn first. The files of the entity go with it when the change is applied.
    diff.changes.stream()
        .filter(change -> "DROP_ENTITY".equals(change.kind()))
        .forEach(
            change -> {
              Long processes =
                  jdbc.queryForObject(
                      "SELECT count(DISTINCT proc_inst_id_) FROM engine.act_ru_execution "
                          + "WHERE business_key_ LIKE ? ESCAPE '\\'",
                      Long.class,
                      likeLiteral(model.name() + "." + change.entity() + ".") + "%");
              if (processes != null && processes > 0) {
                rejections.add(
                    "Cannot drop "
                        + change.entity()
                        + " while it has "
                        + processes
                        + " process instances running");
              }
            });
    return rejections;
  }

  // Stops the writes to a model; its data, process and client stay as they are.
  public Applied retire(String modelName, Actor actor) {
    Running running = requireRunning(modelName);
    return announced(
        "MODEL_RETIRED",
        actor,
        exclusively(
            running.model(),
            () -> {
              requireNotHeld(modelName);
              if (registry.isRetired(modelName)) {
                return new Applied(modelName, running.version(), "unchanged", 0, List.of());
              }
              jdbc.update(
                  "INSERT INTO engine.model_retired (model, retired_by, retired_by_name) "
                      + "VALUES (?, ?, ?) ON CONFLICT (model) DO NOTHING",
                  modelName,
                  actor.id(),
                  actor.name());
              registry.reload();
              return new Applied(modelName, running.version(), "retired", 0, List.of());
            }));
  }

  public Applied reopen(String modelName, Actor actor) {
    Running running = requireRunning(modelName);
    return announced(
        "MODEL_REOPENED",
        actor,
        exclusively(
            running.model(),
            () -> {
              requireNotHeld(modelName);
              if (!registry.isRetired(modelName)) {
                return new Applied(modelName, running.version(), "unchanged", 0, List.of());
              }
              together().executeWithoutResult(status -> resume(running.model()));
              registry.reload();
              return new Applied(modelName, running.version(), "reopened", 0, List.of());
            }));
  }

  // The pause does not count against the deadlines: the open records of the model move their
  // deadline on by the time it was retired, and the clock of auto_close starts again from now.
  private void resume(Model model) {
    for (Entity entity : model.entities().values()) {
      if (entity.process() == null) {
        continue;
      }
      // A handle_by that the rules of the record read from a field is a fixed moment.
      StringBuilder kept = new StringBuilder();
      List<Object> args = new ArrayList<>(List.of(model.name()));
      for (int version : registry.openVersionsOf(model, entity)) {
        registry
            .rulesOf(model, entity, version)
            .process()
            .due()
            .at()
            .forEach(
                (state, field) -> {
                  kept.append(" AND NOT (t.process_version = ? AND t.status = ?")
                      .append(" AND t.handle_by IS NOT DISTINCT FROM t.")
                      .append(Sql.ident(field))
                      .append(")");
                  args.add(version);
                  args.add(state);
                });
      }
      jdbc.update(
          "UPDATE "
              + Sql.table(model, entity)
              + " t SET handle_by = t.handle_by + (now() - r.retired_at), updated_at = now(), "
              + "version = t.version + 1 FROM engine.model_retired r "
              + "WHERE r.model = ? AND t.handle_by IS NOT NULL AND "
              + open.condition(model, entity, "t")
              + kept,
          args.toArray());
    }
    jdbc.update(
        "INSERT INTO engine.model_reopened (model, reopened_at) VALUES (?, now()) "
            + "ON CONFLICT (model) DO UPDATE SET reopened_at = now()",
        model.name());
    jdbc.update("DELETE FROM engine.model_retired WHERE model = ?", model.name());
  }

  private Running requireRunning(String modelName) {
    Running running = running(modelName);
    if (running == null) {
      throw new ResourceNotFoundException("Model " + modelName + " is not applied");
    }
    return running;
  }

  private void requireNotHeld(String modelName) {
    if (registry.isHeld(modelName)) {
      throw new InvalidStateException(
          "Model " + modelName + " is being applied or needs reconciliation");
    }
  }

  // What removing the model would take away; nothing is changed.
  public RemovalPlan planRemove(String modelName) {
    Running running = requireRunning(modelName);
    Model model = running.model();
    Map<String, Long> records = new LinkedHashMap<>();
    for (Entity entity : model.entities().values()) {
      Long rows =
          jdbc.queryForObject("SELECT count(*) FROM " + Sql.table(model, entity), Long.class);
      records.put(entity.name(), Objects.requireNonNullElse(rows, 0L));
    }
    Map<String, Long> open = openRecordsOf(model);
    Long files =
        jdbc.queryForObject(
            "SELECT count(*) FROM engine.attachment WHERE model = ?", Long.class, modelName);
    Long drafts =
        jdbc.queryForObject(
            "SELECT count(*) FROM engine.model_draft WHERE model = ? AND status = 'open'",
            Long.class,
            modelName);
    String client = ModelClient.of(modelName);
    Set<String> holders = new HashSet<>();
    for (Role role : model.roles()) {
      keycloak.usersWithClientRole(client, role.name()).forEach(person -> holders.add(person.id()));
    }
    return new RemovalPlan(
        modelName,
        running.version(),
        registry.isRetired(modelName),
        records,
        open,
        files == null ? 0 : files,
        appClientsOf(modelName).stream().map(ApplyService::appName).toList(),
        holders.size(),
        drafts == null ? 0 : drafts,
        removalRejections(modelName, open),
        labels(model));
  }

  // What stops a removal: an apply that holds the model, and records still moving through a
  // process.
  private List<String> removalRejections(String modelName, Map<String, Long> open) {
    List<String> rejections = new ArrayList<>();
    if (registry.isHeld(modelName)) {
      rejections.add("Model " + modelName + " is being applied or needs reconciliation");
    }
    // A retired model takes no writes, so its open records cannot be closed; removing it with them
    // is the way out, and the plan counts them for the confirmation.
    if (!registry.isRetired(modelName)) {
      open.forEach(
          (entity, rows) ->
              rejections.add(
                  "Cannot remove "
                      + modelName
                      + " while "
                      + rows
                      + " records of "
                      + entity
                      + " are still open"));
    }
    return rejections;
  }

  private Map<String, Long> openRecordsOf(Model model) {
    Map<String, Long> open = new LinkedHashMap<>();
    for (Entity entity : model.entities().values()) {
      long moving = openIn(model, entity);
      if (moving > 0) {
        open.put(entity.name(), moving);
      }
    }
    return open;
  }

  // Removes the data of a model: its tables, process, files, client and the applications that use
  // it. The history lines, the stored versions and the audit log stay; a model of the same name
  // goes on counting from the last record id and version.
  public Applied remove(String modelName, String confirm, Actor actor) {
    Running running = requireRunning(modelName);
    if (!modelName.equals(confirm)) {
      throw new IllegalArgumentException("confirm must be the name of the model: " + modelName);
    }
    return announced(
        "MODEL_REMOVED",
        actor,
        exclusively(
            running.model(),
            () -> {
              List<String> rejections =
                  removalRejections(modelName, openRecordsOf(running.model()));
              if (!rejections.isEmpty()) {
                throw new InvalidStateException(String.join("; ", rejections));
              }
              return removing(running.model(), contentOf(modelName, running.version()), actor);
            }));
  }

  private String contentOf(String modelName, int version) {
    return jdbc.queryForObject(
        "SELECT content FROM engine.model_version WHERE model = ? AND version = ?",
        String.class,
        modelName,
        version);
  }

  private Applied removing(Model model, String content, Actor actor) {
    long runId =
        startRun(REMOVE, model.name(), hash(content), actor, content, Map.of(), Level.LOSS);
    Applied done = execute(model.name(), runId, 0, removalSteps(model, actor));
    return new Applied(done.model(), done.version(), "removed", done.runId(), done.steps());
  }

  // Every step can run again, so a removal that stopped is finished by running them once more.
  private List<Step> removalSteps(Model model, Actor actor) {
    String name = model.name();
    String client = ModelClient.of(name);
    List<Step> steps = new ArrayList<>();
    steps.add(new Step(new PlannedStep("RECORD_FLOORS", name), () -> saveFloors(model, actor)));
    for (ModelTeardown.Action action : teardown.actions(model)) {
      steps.add(new Step(new PlannedStep(action.kind(), action.target()), action.run()::run));
    }
    steps.add(new Step(new PlannedStep("DELETE_APP_CLIENTS", name), () -> deleteAppClients(name)));
    ModelTeardown.Action schema = teardown.dropSchema(model);
    steps.add(new Step(new PlannedStep(schema.kind(), schema.target()), schema.run()::run));
    steps.add(
        new Step(new PlannedStep("DROP_CLIENT", client), () -> keycloak.deleteClient(client)));
    steps.add(new Step(new PlannedStep("ARCHIVE_VERSIONS", name), () -> archiveVersions(name)));
    steps.add(
        new Step(new PlannedStep("CLOSE_BOOKKEEPING", name), () -> closeBookkeeping(name, actor)));
    return steps;
  }

  private List<AppClient> appClientsOf(String modelName) {
    return keycloak.appClients().stream().filter(app -> modelName.equals(app.model())).toList();
  }

  private static String appName(AppClient app) {
    return app.clientId().substring(KeycloakAdminClient.APP_CLIENT_PREFIX.length());
  }

  private void deleteAppClients(String modelName) {
    for (AppClient app : appClientsOf(modelName)) {
      keycloak.deleteAppClient(app.clientId());
      projects.dropClient(app.clientId());
      audit.record(
          AuditEvent.success(
              "CLIENT_DELETED",
              "CLIENT",
              app.clientId(),
              Map.of("client", app.clientId(), "model", modelName, "role", app.role())));
    }
  }

  // Keeps the last record id of each table and the last version, so that a model of the same name
  // never gives a new record the number of a record whose history stays.
  private void saveFloors(Model model, Actor actor) {
    Map<String, Long> ids = new LinkedHashMap<>(removedIds(model.name()));
    if (schemaExists(model)) {
      for (Entity entity : model.entities().values()) {
        ids.merge(entity.name(), lastId(model, entity), Math::max);
      }
    }
    jdbc.update(
        "INSERT INTO engine.model_removal (model, last_version, last_ids, removed_at, removed_by, "
            + "removed_by_name) VALUES (?, (SELECT coalesce(max(version), 0) FROM "
            + "engine.model_version WHERE model = ?), ?::jsonb, now(), ?, ?) "
            + "ON CONFLICT (model) DO UPDATE SET last_version = GREATEST(model_removal.last_version, "
            + "EXCLUDED.last_version), last_ids = EXCLUDED.last_ids, removed_at = now(), "
            + "removed_by = EXCLUDED.removed_by, removed_by_name = EXCLUDED.removed_by_name",
        model.name(),
        model.name(),
        json.writeValueAsString(ids),
        actor.id(),
        actor.name());
  }

  private Map<String, Long> removedIds(String modelName) {
    List<String> rows =
        jdbc.queryForList(
            "SELECT last_ids::text FROM engine.model_removal WHERE model = ?",
            String.class,
            modelName);
    if (rows.isEmpty()) {
      return Map.of();
    }
    return json.readValue(rows.get(0), new TypeReference<Map<String, Long>>() {});
  }

  private String sequenceOf(Model model, Entity entity) {
    return jdbc.queryForObject(
        "SELECT pg_get_serial_sequence(?, 'id')", String.class, Sql.table(model, entity));
  }

  // The highest id a record of the table has had: the sequence value, or the highest row.
  private long lastId(Model model, Entity entity) {
    Long highest =
        jdbc.queryForObject(
            "SELECT coalesce(max(id), 0) FROM " + Sql.table(model, entity), Long.class);
    String sequence = sequenceOf(model, entity);
    Long issued =
        sequence == null
            ? Long.valueOf(0)
            : jdbc.queryForObject(
                "SELECT CASE WHEN is_called THEN last_value ELSE 0 END FROM " + sequence,
                Long.class);
    return Math.max(highest == null ? 0 : highest, issued == null ? 0 : issued);
  }

  // The steps of a model that comes back after a removal: its tables go on from the last id.
  private List<Step> withRestoredIds(Model model, Running running, List<Step> steps) {
    Map<String, Long> floors = running == null ? removedIds(model.name()) : Map.of();
    if (floors.isEmpty()) {
      return steps;
    }
    List<Step> all = new ArrayList<>(steps);
    int at = 0;
    for (int i = 0; i < all.size(); i++) {
      if ("CHANGE_SCHEMA".equals(all.get(i).info().kind())) {
        at = i + 1;
      }
    }
    all.add(
        at,
        new Step(new PlannedStep("RESTORE_IDS", model.name()), () -> restoreIds(model, floors)));
    return all;
  }

  private void restoreIds(Model model, Map<String, Long> floors) {
    floors.forEach(
        (name, floor) -> {
          Entity entity = model.entities().get(name);
          String sequence = entity == null ? null : sequenceOf(model, entity);
          if (sequence != null && floor > lastIssued(sequence)) {
            jdbc.queryForObject("SELECT setval(?::regclass, ?)", Long.class, sequence, floor);
          }
        });
  }

  private long lastIssued(String sequence) {
    Long issued =
        jdbc.queryForObject(
            "SELECT CASE WHEN is_called THEN last_value ELSE 0 END FROM " + sequence, Long.class);
    return issued == null ? 0 : issued;
  }

  private void archiveVersions(String modelName) {
    jdbc.update("DELETE FROM engine.process_version WHERE model = ?", modelName);
    jdbc.update(
        "WITH moved AS (DELETE FROM engine.model_version WHERE model = ? RETURNING model, "
            + "version, hash, content, applied_by, applied_by_name, applied_at, scenario) "
            + "INSERT INTO engine.model_version_removed (model, version, hash, content, applied_by, "
            + "applied_by_name, applied_at, scenario) SELECT model, version, hash, content, "
            + "applied_by, applied_by_name, applied_at, scenario FROM moved",
        modelName);
  }

  private void closeBookkeeping(String modelName, Actor actor) {
    jdbc.update(
        "UPDATE engine.model_draft SET status = 'discarded', closed_by_name = ?, closed_at = now(), "
            + "updated_at = now() WHERE model = ? AND status = 'open'",
        actor.name(),
        modelName);
    projects.setModel(modelName, null);
    jdbc.update("DELETE FROM engine.model_retired WHERE model = ?", modelName);
    jdbc.update("DELETE FROM engine.model_reopened WHERE model = ?", modelName);
    jdbc.update("DELETE FROM engine.record_approval WHERE model = ?", modelName);
    jdbc.update("DELETE FROM engine.record_preparation WHERE model = ?", modelName);
  }

  // The latest version of each model with what that version declares; the summary when asked for.
  public List<Map<String, Object>> models(boolean withSummary) {
    // A model whose first apply stopped has no version yet, but its tables may exist.
    List<Map<String, Object>> models =
        jdbc.queryForList(
            "(SELECT DISTINCT ON (model) model, version, hash, applied_by, applied_by_name, applied_at "
                + "FROM engine.model_version ORDER BY model, version DESC) UNION ALL "
                + "SELECT r.model, 0, NULL, r.actor, NULL, r.started_at "
                + "FROM engine.apply_run r WHERE r.id = (SELECT max(id) FROM engine.apply_run "
                + "WHERE model = r.model) AND r.status IN ('running', 'failed') AND NOT EXISTS "
                + "(SELECT 1 FROM engine.model_version v WHERE v.model = r.model)");
    models.forEach(
        model -> {
          String name = (String) model.get("model");
          Optional<Stored> stored = stored(name, ((Number) model.get("version")).intValue());
          Optional<Model> declared = stored.map(Stored::model);
          List<String> problems = stored.map(Stored::problems).orElse(List.of());
          boolean leftOut = stored.filter(Stored::leftOut).isPresent();
          model.put("label", declared.map(Model::label).orElse(null));
          if (withSummary) {
            model.put("summary", declared.map(ModelSummary::of).orElse(null));
          }
          model.put("held", registry.isHeld(name));
          model.put("retired", registry.isRetired(name));
          model.put("leftOut", leftOut);
          if (leftOut) {
            model.put("problems", problems);
          }
          model.put("warnings", leftOut ? List.of() : problems);
        });
    models.sort(Comparator.comparing(model -> (String) model.get("model")));
    return models;
  }

  // The registry holds the version, except while an apply ends: it is then a version behind or
  // ahead of the list, and the file is read.
  private Optional<Stored> stored(String name, int version) {
    return registry
        .stored(name, version)
        .or(
            () ->
                jdbc
                    .queryForList(
                        "SELECT content FROM engine.model_version WHERE model = ? AND version = ?",
                        String.class,
                        name,
                        version)
                    .stream()
                    .findFirst()
                    .map(content -> Stored.read(version, content)));
  }

  public List<Map<String, Object>> runs(String model) {
    return jdbc.queryForList(
        "SELECT r.id, r.status, r.actor, r.started_at, r.finished_at, "
            + "(SELECT coalesce(jsonb_agg(jsonb_build_object('seq', s.seq, 'kind', s.kind, 'target', "
            + "s.target, 'status', s.status, 'error', s.error) ORDER BY s.seq), '[]'::jsonb)::text "
            + "FROM engine.apply_step s WHERE s.run_id = r.id) AS steps FROM engine.apply_run r "
            + "WHERE r.model = ? ORDER BY r.id DESC LIMIT 20",
        model);
  }

  // One apply of a model at a time. The lock lives on its own connection, so it ends with the
  // connection if the service dies, while every step commits on its own.
  private <T> T exclusively(Model model, Supplier<T> work) {
    String key = "dxos.apply." + model.name();
    return jdbc.execute(
        (ConnectionCallback<T>)
            connection -> {
              if (!advisoryLock(connection, "pg_try_advisory_lock", key)) {
                throw new InvalidStateException(
                    "Model " + model.name() + " is being applied right now");
              }
              try {
                return work.get();
              } finally {
                advisoryLock(connection, "pg_advisory_unlock", key);
              }
            });
  }

  private static boolean advisoryLock(Connection connection, String function, String key)
      throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement("SELECT " + function + "(hashtext(?))")) {
      statement.setString(1, key);
      try (ResultSet result = statement.executeQuery()) {
        result.next();
        return result.getBoolean(1);
      }
    }
  }

  private record Previous(
      Model model, String content, Map<String, Map<String, String>> renames, String scenario) {}

  // The version before the running one, with the renames that led away from it turned around.
  private Previous previous(String modelName) {
    Running running = running(modelName);
    List<String> contents =
        running == null
            ? List.of()
            : jdbc.queryForList(
                "SELECT content FROM engine.model_version WHERE model = ? AND version = ?",
                String.class,
                modelName,
                running.version() - 1);
    if (contents.isEmpty()) {
      throw new InvalidStateException("Model " + modelName + " has no earlier version");
    }
    String content = contents.get(0);
    Model target = ModelParser.parseStored(content).model();
    Map<String, Map<String, String>> reversed = new LinkedHashMap<>();
    ModelDiff.between(target, running.model(), Map.of())
        .renames
        .forEach(
            (entity, fields) -> {
              Map<String, String> back = new LinkedHashMap<>();
              fields.forEach((now, before) -> back.put(before, now));
              reversed.put(entity, back);
            });
    return new Previous(
        target,
        content,
        reversed,
        Objects.toString(scenarioOf(modelName, running.version() - 1), ""));
  }

  // A plan only reads, but the schema tool needs the schema of the model to compare with. When the
  // schema was not there before the plan, the plan removes it again. The removal is skipped while
  // an
  // apply of the model holds its lock, and PostgreSQL refuses it once a table exists.
  private <T> T leavingNoSchema(Model model, Supplier<T> work) {
    if (schemaExists(model)) {
      return work.get();
    }
    try {
      return work.get();
    } finally {
      dropSchemaMadeByPlan(model);
    }
  }

  private boolean schemaExists(Model model) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM information_schema.schemata WHERE schema_name = ?)",
            Boolean.class,
            model.schema()));
  }

  private void dropSchemaMadeByPlan(Model model) {
    String key = "dxos.apply." + model.name();
    try {
      jdbc.execute(
          (ConnectionCallback<Void>)
              connection -> {
                if (!advisoryLock(connection, "pg_try_advisory_lock", key)) {
                  return null;
                }
                try (java.sql.Statement statement = connection.createStatement()) {
                  statement.execute(DdlGenerator.dropEmptySchema(model));
                } finally {
                  advisoryLock(connection, "pg_advisory_unlock", key);
                }
                return null;
              });
    } catch (RuntimeException e) {
      log.debug("The schema of model {} stays: {}", model.name(), e.getMessage());
    }
  }

  // What the schema tool needs to exist before it can compare anything; harmless to repeat.
  private void prepareSchema(Model model) {
    jdbc.execute(DdlGenerator.createSchema(model));
    jdbc.execute(DdlGenerator.reportRole(reportPassword));
    jdbc.execute(DdlGenerator.grantSchemaUsage(model));
  }

  private Running running(String modelName) {
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT version, hash, content FROM engine.model_version WHERE model = ? "
                + "ORDER BY version DESC LIMIT 1",
            modelName);
    if (rows.isEmpty()) {
      return null;
    }
    Map<String, Object> row = rows.get(0);
    return new Running(
        ((Number) row.get("version")).intValue(),
        (String) row.get("hash"),
        ModelParser.parseStored((String) row.get("content")).model());
  }

  private Optional<Map<String, Object>> lastRun(String modelName) {
    return jdbc
        .queryForList(
            "SELECT id, hash, status FROM engine.apply_run WHERE model = ? ORDER BY id DESC LIMIT 1",
            modelName)
        .stream()
        .findFirst();
  }

  private boolean isUnchanged(Model model, String hash, Running running) {
    boolean settled =
        lastRun(model.name()).map(run -> "done".equals(run.get("status"))).orElse(true);
    return running != null && settled && hash.equals(running.hash());
  }

  // A model that was removed goes on from the last version it had.
  private int nextVersion(String modelName, String hash, Running running) {
    if (running == null) {
      Integer last =
          jdbc.queryForObject(
              "SELECT coalesce(max(last_version), 0) FROM engine.model_removal WHERE model = ?",
              Integer.class,
              modelName);
      return (last == null ? 0 : last) + 1;
    }
    return hash.equals(running.hash()) ? running.version() : running.version() + 1;
  }

  // The schema tool brings the tables to any target, except that a rename it did not see would
  // look like a dropped column. So once a stopped apply has renamed something, only its own file
  // may finish it.
  private void requireResumable(Model model, String hash) {
    Optional<Map<String, Object>> last = lastRun(model.name());
    if (last.isEmpty()
        || "done".equals(last.get().get("status"))
        || hash.equals(last.get().get("hash"))) {
      return;
    }
    Integer renamed =
        jdbc.queryForObject(
            "SELECT count(*) FROM engine.apply_step WHERE run_id = ? AND kind = ? AND status = 'done'",
            Integer.class,
            last.get().get("id"),
            RENAME_STEP);
    if (renamed != null && renamed > 0) {
      throw new InvalidStateException(
          "An earlier apply of model "
              + model.name()
              + " stopped after renaming fields; apply that file again to finish it");
    }
  }

  // The renames that have not run yet, by entity: new field name to the column it still is.
  private Map<String, Map<String, String>> pendingRenames(Model model, ModelDiff diff) {
    Map<String, Map<String, String>> pending = new LinkedHashMap<>();
    diff.renames.forEach(
        (entity, fields) -> {
          Set<String> columns = columns(model, entity);
          Map<String, String> left = new LinkedHashMap<>();
          fields.forEach(
              (name, from) -> {
                if (columns.contains(from)) {
                  left.put(name, from);
                }
              });
          pending.put(entity, left);
        });
    return pending;
  }

  private Set<String> columns(Model model, String entity) {
    return new HashSet<>(
        jdbc.queryForList(
            "SELECT column_name FROM information_schema.columns WHERE table_schema = ? AND table_name = ?",
            String.class,
            model.schema(),
            entity));
  }

  // The plan of the tool and the comparison of the model must agree on what loses data.
  private static List<String> unexpectedDrops(Set<String> allowed, SchemaTool.Plan plan) {
    return plan.statements().stream()
        .filter(statement -> statement.dropsData() && !allowed.contains(statement.path()))
        .map(
            statement ->
                "The schema tool would remove "
                    + statement.path()
                    + ", which the model does not ask for")
        .toList();
  }

  // The rows that do not meet the new rules: the open ones, which stop the change, and the closed
  // ones, which do not.
  private record Broken(List<Violation> open, List<Violation> closed) {
    static final Broken NOTHING = new Broken(List.of(), List.of());
  }

  private Broken broken(Model model, Running running, ModelDiff diff) {
    if (running == null) {
      return Broken.NOTHING;
    }
    Broken broken = new Broken(new ArrayList<>(), new ArrayList<>());
    List<ModelDiff.RowCheck> checks = new ArrayList<>(diff.checks);
    checks.addAll(constraintsPutAgain(model, running.model(), diff));
    for (ModelDiff.RowCheck check : checks) {
      Entity entity = running.model().entities().get(check.entity());
      Set<String> columns = columns(model, check.entity());
      if (columns.isEmpty()) {
        continue;
      }
      String table = Sql.ident(model.schema()) + "." + Sql.ident(check.entity());
      String column =
          check.column() == null
              ? null
              : columns.contains(check.column()) ? check.column() : check.field();
      String condition =
          switch (check.rule()) {
            case REQUIRED_WHEN -> requiredWhen(model, diff, columns, check, column);
            case VALID_WHEN -> validWhen(model, diff, columns, check, column);
            case NEW_REQUIRED -> "TRUE";
            case REQUIRED -> column == null ? "TRUE" : Sql.ident(column) + " IS NULL";
            case UNIQUE ->
                Sql.ident(column)
                    + " IN (SELECT "
                    + Sql.ident(column)
                    + " FROM "
                    + table
                    + " GROUP BY 1 HAVING count(*) > 1)";
            case UNIQUE_KEY -> uniqueKey(model, diff, check, columns, table);
            case OPTIONS, ELEMENTS -> breaks(model, check, column, "");
            case MIN -> breaks(model, check, column, "$min");
            case MAX -> breaks(model, check, column, "$max");
            case PATTERN -> breaks(model, check, column, "$re");
          };
      if (condition == null) {
        continue;
      }
      String open =
          judgedOnAllRows(check)
              ? "TRUE"
              : openRows(running.model(), model, check.entity(), diff.renames);
      count(entity, check, table, "(" + condition + ") AND " + open).ifPresent(broken.open()::add);
      if (!"TRUE".equals(open)) {
        count(entity, check, table, "(" + condition + ") AND NOT " + open)
            .ifPresent(broken.closed()::add);
      }
    }
    return broken;
  }

  private Optional<Violation> count(
      Entity entity, ModelDiff.RowCheck check, String table, String condition) {
    Long rows =
        jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE " + condition, Long.class);
    if (rows == null || rows == 0) {
      return Optional.empty();
    }
    List<Long> sample =
        jdbc.queryForList(
            "SELECT id FROM " + table + " WHERE " + condition + " ORDER BY id LIMIT " + SAMPLE_SIZE,
            Long.class);
    return Optional.of(
        new Violation(entity.name(), check.field(), check.rule().name(), rows, sample));
  }

  // The rows a new rule is judged on. A closed record keeps the values it was closed with, as
  // nobody can correct it. A unique value is compared with every record, and a process is added to
  // or taken from an entity as a whole, so those are judged on all rows.
  private static boolean judgedOnAllRows(ModelDiff.RowCheck check) {
    return check.field() == null
        || check.rule() == ModelDiff.Rule.UNIQUE
        || check.rule() == ModelDiff.Rule.UNIQUE_KEY;
  }

  // The rules the change does not touch but whose constraints meet rows they did not hold: those of
  // a table that is repaired, and of an entity whose closed rows another owner_via opens.
  private List<ModelDiff.RowCheck> constraintsPutAgain(Model model, Model running, ModelDiff diff) {
    List<ModelDiff.RowCheck> checks = new ArrayList<>();
    for (Entity entity : model.entities().values()) {
      Entity before = running.entities().get(entity.name());
      boolean repaired =
          diff.changes.stream()
              .anyMatch(
                  change ->
                      "REPAIR_SCHEMA".equals(change.kind())
                          && entity.name().equals(change.entity()));
      if (before == null
          || !repaired
              && openRows(running, before, diff.renames)
                  .equals(openRows(running, model, entity.name(), diff.renames))) {
        continue;
      }
      Map<String, String> renames = diff.renames.getOrDefault(entity.name(), Map.of());
      Set<String> columns = columns(model, entity.name());
      for (Model.Field field : entity.fields().values()) {
        String column = renames.getOrDefault(field.name(), field.name());
        if (!before.fields().containsKey(column)
            || !columns.contains(column) && !columns.contains(field.name())) {
          continue;
        }
        for (DdlGenerator.Check kept : DdlGenerator.checks(field, column)) {
          ModelDiff.Rule rule = ruleOf(field, kept);
          if (diff.checks.stream()
              .noneMatch(
                  check ->
                      check.entity().equals(entity.name())
                          && field.name().equals(check.field())
                          && check.rule() == rule)) {
            checks.add(
                new ModelDiff.RowCheck(entity.name(), field.name(), column, rule, List.of()));
          }
        }
      }
    }
    return checks;
  }

  private static ModelDiff.Rule ruleOf(Model.Field field, DdlGenerator.Check check) {
    return switch (check.suffix()) {
      case DdlGenerator.REQUIRED -> ModelDiff.Rule.REQUIRED;
      case "$min" -> ModelDiff.Rule.MIN;
      case "$max" -> ModelDiff.Rule.MAX;
      case "$re" -> ModelDiff.Rule.PATTERN;
      default -> field.multiple() ? ModelDiff.Rule.ELEMENTS : ModelDiff.Rule.OPTIONS;
    };
  }

  // The condition of the rows that can change now or once the model is applied: all of them when
  // the model gives the entity another owner, as that may open rows that are closed now.
  private String openRows(
      Model running, Model model, String name, Map<String, Map<String, String>> renames) {
    Entity entity = running.entities().get(name);
    return entity != null && sameOwner(running, model, entity, renames)
        ? openRows(running, entity, renames)
        : "TRUE";
  }

  // Whether both models close the rows of the entity with the same record.
  private static boolean sameOwner(
      Model running, Model model, Entity entity, Map<String, Map<String, String>> renames) {
    Entity owned = entity;
    while (owned.process() == null && owned.ownerVia() != null) {
      Entity after = model.entities().get(owned.name());
      String via = after == null ? null : after.ownerVia();
      if (via == null
          || !owned
              .ownerVia()
              .equals(renames.getOrDefault(owned.name(), Map.of()).getOrDefault(via, via))) {
        return false;
      }
      owned = running.entities().get(owned.fields().get(owned.ownerVia()).to());
    }
    return true;
  }

  // The condition of the rows that can still change under the running model. An apply that stopped
  // may have renamed or dropped a column of it already. Without the columns of its process nothing
  // tells that a row is closed.
  private String openRows(Model running, Entity entity, Map<String, Map<String, String>> renames) {
    if (entity.process() != null
        && !columns(running, entity.name()).containsAll(List.of("status", "process_version"))) {
      return "TRUE";
    }
    return open.openRows(
        running,
        entity,
        "",
        (owned, field) -> {
          Set<String> columns = columns(running, owned.name());
          if (columns.contains(field)) {
            return field;
          }
          return renames.getOrDefault(owned.name(), Map.of()).entrySet().stream()
              .filter(rename -> rename.getValue().equals(field))
              .map(Map.Entry::getKey)
              .filter(columns::contains)
              .findFirst()
              .orElse(null);
        });
  }

  // The rows that break a condition the database keeps on the field.
  private static String breaks(
      Model model, ModelDiff.RowCheck check, String column, String suffix) {
    Model.Field field = model.entities().get(check.entity()).fields().get(check.field());
    return DdlGenerator.checks(field, column).stream()
        .filter(kept -> kept.suffix().equals(suffix))
        .map(kept -> "NOT (" + kept.holds() + ")")
        .findFirst()
        .orElse(null);
  }

  // The rows that share the values of a new key of several fields with another row, none of the
  // values empty. A field that has no column yet takes its default in every row, so it only counts
  // when that default is a fixed value; with no default the key is empty and holds in every row.
  private static String uniqueKey(
      Model model, ModelDiff diff, ModelDiff.RowCheck check, Set<String> columns, String table) {
    Map<String, String> renames = diff.renames.getOrDefault(check.entity(), Map.of());
    Map<String, Model.Field> fields = model.entities().get(check.entity()).fields();
    List<String> names = new ArrayList<>();
    for (String field : check.options()) {
      String column = renames.getOrDefault(field, field);
      if (columns.contains(column)) {
        names.add(column);
      } else if (fields.get(field).defaultValue() == null || fields.get(field).dynamicDefault()) {
        return null;
      }
    }
    if (names.isEmpty()) {
      return "(SELECT count(*) FROM " + table + ") > 1";
    }
    String list = names.stream().map(Sql::ident).collect(Collectors.joining(", "));
    String filled =
        names.stream()
            .map(name -> Sql.ident(name) + " IS NOT NULL")
            .collect(Collectors.joining(" AND "));
    return filled
        + " AND ("
        + list
        + ") IN (SELECT "
        + list
        + " FROM "
        + table
        + " GROUP BY "
        + list
        + " HAVING count(*) > 1)";
  }

  // The rows where the condition of a new required_when holds and the field is still empty; null
  // when the condition reads a field that has no column yet, since it cannot hold.
  private static String requiredWhen(
      Model model, ModelDiff diff, Set<String> columns, ModelDiff.RowCheck check, String column) {
    Model.Field field = model.entities().get(check.entity()).fields().get(check.field());
    var when = field.requiredWhen();
    if (when == null) {
      return null;
    }
    Map<String, String> renames = diff.renames.getOrDefault(check.entity(), Map.of());
    if (when.fields().stream()
        .noneMatch(name -> columns.contains(renames.getOrDefault(name, name)))) {
      return null;
    }
    boolean text = isText(field.type());
    String empty =
        column == null
            ? "TRUE"
            : text
                ? "(" + Sql.ident(column) + " IS NULL OR btrim(" + Sql.ident(column) + ") = '')"
                : Sql.ident(column) + " IS NULL";
    return "(" + empty + ") AND " + Sql.condition(when, renames, columns);
  }

  // The entities to work out again: those changed and the owners that add up their lines, each
  // after the lines it adds up.
  private static List<String> recalculationOrder(Model model, Set<String> changed) {
    Set<String> chosen = new java.util.LinkedHashSet<>(changed);
    boolean grew = true;
    while (grew) {
      grew = false;
      for (Entity entity : model.entities().values()) {
        boolean addsUp =
            entity.fields().values().stream()
                .anyMatch(
                    field -> field.rollup() != null && chosen.contains(field.rollup().entity()));
        if (addsUp && chosen.add(entity.name())) {
          grew = true;
        }
      }
    }
    List<String> ordered = new ArrayList<>();
    Set<String> reached = new java.util.HashSet<>();
    for (String name : chosen) {
      place(model, name, chosen, ordered, reached);
    }
    return ordered;
  }

  private static void place(
      Model model, String name, Set<String> chosen, List<String> ordered, Set<String> reached) {
    if (!reached.add(name)) {
      return;
    }
    for (Model.Field field : model.entities().get(name).fields().values()) {
      if (field.rollup() != null && chosen.contains(field.rollup().entity())) {
        place(model, field.rollup().entity(), chosen, ordered, reached);
      }
    }
    ordered.add(name);
  }

  // The change works the field out for the records that exist.
  private static boolean worksOut(Model model, ModelDiff.Change change) {
    return "CHANGE_FORMULA".equals(change.kind())
        || "CHANGE_ROLLUP".equals(change.kind())
        || "ADD_FIELD".equals(change.kind()) && addsCalculated(model, change);
  }

  // Rows are judged before the change runs, so a rule that reads a value the change only works out
  // afterwards cannot be judged: it is applied after the calculation.
  private List<String> unjudgedRules(Model model, Running running, ModelDiff diff) {
    List<String> rejections = new ArrayList<>();
    if (running == null) {
      return rejections;
    }
    Set<String> anew = workedOutAnew(model, diff);
    for (ModelDiff.RowCheck check : diff.checks) {
      Model.Field field = model.entities().get(check.entity()).fields().get(check.field());
      List<String> read = new ArrayList<>();
      if (check.rule() == ModelDiff.Rule.REQUIRED_WHEN) {
        read.addAll(field.requiredWhen().fields());
      } else if (check.rule() == ModelDiff.Rule.VALID_WHEN) {
        read.addAll(field.validWhen().fields());
        read.add(check.field());
      }
      List<String> late =
          read.stream()
              .distinct()
              .filter(name -> anew.contains(check.entity() + "." + name))
              .toList();
      if (!late.isEmpty() && holdsOpenRows(running.model(), model, check.entity(), diff)) {
        rejections.add(
            "The rule on "
                + check.entity()
                + "."
                + check.field()
                + " reads "
                + String.join(", ", late)
                + ", which this change works out for the records that exist: apply the calculation"
                + " first and the rule after it");
      }
    }
    return rejections;
  }

  // The fields, as entity.field, whose value the change works out: those added or changed, and the
  // formulas and totals that read one of them.
  private static Set<String> workedOutAnew(Model model, ModelDiff diff) {
    Set<String> anew = new java.util.LinkedHashSet<>();
    diff.changes.stream()
        .filter(change -> worksOut(model, change))
        .forEach(change -> anew.add(change.entity() + "." + change.field()));
    boolean grew = !anew.isEmpty();
    while (grew) {
      grew = false;
      for (Entity entity : model.entities().values()) {
        for (Model.Field field : entity.fields().values()) {
          boolean reads =
              field.formula() != null
                      && field.formula().fields().stream()
                          .anyMatch(name -> anew.contains(entity.name() + "." + name))
                  || field.rollup() != null
                      && anew.contains(field.rollup().entity() + "." + field.rollup().field());
          if (reads && anew.add(entity.name() + "." + field.name())) {
            grew = true;
          }
        }
      }
    }
    return anew;
  }

  private boolean holdsOpenRows(Model running, Model model, String entity, ModelDiff diff) {
    return running.entities().containsKey(entity)
        && Boolean.TRUE.equals(
            jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM "
                    + Sql.table(running, running.entities().get(entity))
                    + " WHERE "
                    + openRows(running, model, entity, diff.renames)
                    + ")",
                Boolean.class));
  }

  private static boolean addsCalculated(Model model, ModelDiff.Change change) {
    Entity entity = model.entities().get(change.entity());
    Model.Field field = entity == null ? null : entity.fields().get(change.field());
    return field != null && (field.formula() != null || field.rollup() != null);
  }

  // The rows that hold a value in a field with a new valid_when and break the condition, judged
  // only where every field the condition reads holds a value; null when a field it reads has no
  // column yet, since such a row cannot be judged.
  private static String validWhen(
      Model model, ModelDiff diff, Set<String> columns, ModelDiff.RowCheck check, String column) {
    Model.Field field = model.entities().get(check.entity()).fields().get(check.field());
    var valid = field.validWhen();
    if (valid == null || column == null) {
      return null;
    }
    Map<String, String> renames = diff.renames.getOrDefault(check.entity(), Map.of());
    Entity entity = model.entities().get(check.entity());
    List<String> read = new ArrayList<>();
    read.add(holds(column, field.type()));
    for (String name : valid.fields()) {
      String source = renames.getOrDefault(name, name);
      if (!columns.contains(source)) {
        return null;
      }
      read.add(holds(source, entity.fields().get(name).type()));
    }
    return String.join(" AND ", read) + " AND NOT " + Sql.condition(valid, renames, columns);
  }

  // The column holds a value: for a text it is not empty or only spaces, as when a record is saved.
  private static String holds(String column, FieldType type) {
    return isText(type)
        ? "(" + Sql.ident(column) + " IS NOT NULL AND btrim(" + Sql.ident(column) + ") <> '')"
        : Sql.ident(column) + " IS NOT NULL";
  }

  private static boolean isText(FieldType type) {
    return switch (type) {
      case TEXT, CHOICE, USER, UNIT -> true;
      default -> false;
    };
  }

  // For each action that now requires fields: the records in its source states that lack one of
  // them. A field the running table does not have yet is empty for every record.
  private List<Impact> impacts(Running running, ModelDiff diff) {
    List<Impact> impacts = new ArrayList<>();
    if (running == null) {
      return impacts;
    }
    for (ModelDiff.RequireGain gain : diff.requireGains) {
      Entity entity = running.model().entities().get(gain.entity());
      if (entity == null || entity.process() == null) {
        continue;
      }
      Map<String, String> renames = diff.renames.getOrDefault(gain.entity(), Map.of());
      List<String> columns = new ArrayList<>();
      boolean fresh = false;
      for (String field : gain.fields()) {
        String column = renames.getOrDefault(field, field);
        if (entity.fields().containsKey(column)) {
          columns.add(column);
        } else {
          fresh = true;
        }
      }
      String states = gain.from().stream().map(Sql::literal).collect(Collectors.joining(", "));
      Long rows =
          jdbc.queryForObject(
              "SELECT count(*) FROM "
                  + Sql.table(running.model(), entity)
                  + " t WHERE t.status IN ("
                  + states
                  + ") AND "
                  + (fresh ? "TRUE" : ProcessRules.missingCondition(columns, "t")),
              Long.class);
      if (rows != null && rows > 0) {
        impacts.add(new Impact(gain.entity(), gain.action(), gain.from(), gain.fields(), rows));
      }
    }
    return impacts;
  }

  // Records of the touched entities still moving through their process.
  private Map<String, Long> openRecords(Running running, ModelDiff diff) {
    Map<String, Long> open = new LinkedHashMap<>();
    if (running == null) {
      return open;
    }
    for (String name : diff.touchedProcesses) {
      Entity entity = running.model().entities().get(name);
      long rows = entity == null ? 0 : openIn(running.model(), entity);
      if (rows > 0) {
        open.put(name, rows);
      }
    }
    return open;
  }

  // Records of an entity that are still moving through its process.
  private long openIn(Model model, Entity entity) {
    return open.count(model, entity);
  }

  private List<Step> steps(
      Model model,
      ModelDiff diff,
      String content,
      String hash,
      Actor actor,
      int version,
      String scenario) {
    List<Step> steps = new ArrayList<>();
    diff.renames.forEach(
        (entityName, fields) -> {
          Entity entity = model.entities().get(entityName);
          fields.forEach(
              (name, from) ->
                  steps.add(
                      sql(
                          RENAME_STEP,
                          entityName + "." + name,
                          DdlGenerator.renameField(model, entity, from, name))));
        });
    steps.add(
        new Step(
            new PlannedStep("CHANGE_SCHEMA", model.schema()),
            () -> {
              SchemaTool.Plan plan =
                  schemaTool.plan(model, desiredState(model, diff.renames, Map.of()));
              List<String> unexpected = unexpectedDrops(diff.allowedDrops, plan);
              if (!unexpected.isEmpty()) {
                throw new InvalidStateException(String.join("; ", unexpected));
              }
              schemaTool.apply(model, plan);
            }));
    // A code field added to an entity that has records gives each of them a code.
    diff.changes.stream()
        .filter(change -> "ADD_FIELD".equals(change.kind()))
        .forEach(
            change -> {
              Entity entity = model.entities().get(change.entity());
              Model.Field field = entity == null ? null : entity.fields().get(change.field());
              if (field != null && field.type() == FieldType.CODE) {
                steps.add(
                    new Step(
                        new PlannedStep("FILL_CODES", change.entity() + "." + change.field()),
                        () -> codes.fill(model, entity, field)));
              }
            });
    // A calculated field added or changed gives the records that are not closed their value.
    diff.changes.stream()
        .filter(change -> worksOut(model, change))
        .map(ModelDiff.Change::entity)
        .collect(
            java.util.stream.Collectors.collectingAndThen(
                java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new),
                changed -> recalculationOrder(model, changed)))
        .forEach(
            name -> {
              Entity entity = model.entities().get(name);
              steps.add(
                  new Step(
                      new PlannedStep("RECALCULATE", name),
                      () -> formulas.recalculate(model, entity)));
            });
    diff.changes.stream()
        .filter(change -> "DROP_ENTITY".equals(change.kind()))
        .forEach(
            change ->
                steps.add(
                    new Step(
                        new PlannedStep("DROP_FILES", change.entity()),
                        () -> attachments.purgeEntity(model.name(), change.entity()))));
    String client = ModelClient.of(model.name());
    steps.add(
        new Step(new PlannedStep("ENSURE_CLIENT", client), () -> keycloak.ensureClient(client)));
    for (Role role : model.roles()) {
      steps.add(
          new Step(
              new PlannedStep("ENSURE_ROLE", role.name()),
              () -> keycloak.ensureClientRole(client, role.name(), role.description())));
    }
    for (Model.Unit unit : model.units()) {
      steps.add(
          new Step(
              new PlannedStep("ENSURE_UNIT", unit.name()),
              () -> keycloak.ensureGroup(unit.name())));
    }
    if (model.entities().values().stream()
        .anyMatch(entity -> entity.process() != null && entity.process().ownFlow())) {
      steps.add(
          new Step(new PlannedStep("DEPLOY_PROCESS", model.name()), () -> processes.deploy(model)));
    }
    steps.add(
        new Step(
            new PlannedStep("SAVE_VERSION", model.name()),
            () ->
                together()
                    .executeWithoutResult(
                        status -> {
                          jdbc.update(
                              "INSERT INTO engine.model_version (model, version, hash, content, "
                                  + "applied_by, applied_by_name, scenario) VALUES (?, ?, ?, ?, ?, ?, ?) "
                                  + "ON CONFLICT (model, version) DO NOTHING",
                              model.name(),
                              version,
                              hash,
                              content,
                              actor.id(),
                              actor.name(),
                              scenario);
                          saveProcessVersions(model, diff, version);
                        })));
    return steps;
  }

  // Saves the scenario of the version that runs, without a new version: it tests the model and
  // changes nothing of it. An empty text removes it.
  public void saveScenario(String modelName, String scenario, Actor actor) {
    Running running = running(modelName);
    if (running == null) {
      throw new ResourceNotFoundException("Model " + modelName + " not found");
    }
    if (!scenario.isBlank()) {
      List<String> problems =
          ScenarioRunner.problems(running.model(), ScenarioParser.parse(scenario));
      if (!problems.isEmpty()) {
        throw new IllegalArgumentException("The scenario does not fit the model: " + problems);
      }
    }
    storeScenario(modelName, running.version(), scenario, actor);
  }

  private String scenarioOf(String modelName, int version) {
    return jdbc
        .queryForList(
            "SELECT scenario FROM engine.model_version WHERE model = ? AND version = ?",
            String.class,
            modelName,
            version)
        .stream()
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  // Whether the stored scenario differed and was replaced.
  private boolean storeScenario(String modelName, int version, String scenario, Actor actor) {
    String text = scenario.isBlank() ? null : scenario;
    if (text != null) {
      ScenarioParser.parse(text);
    }
    if (Objects.equals(text, scenarioOf(modelName, version))) {
      return false;
    }
    jdbc.update(
        "UPDATE engine.model_version SET scenario = ? WHERE model = ? AND version = ?",
        text,
        modelName,
        version);
    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("version", version);
    facts.put("actorName", actor.name());
    audit.record(AuditEvent.success("MODEL_SCENARIO_SAVED", "MODEL", modelName, facts));
    return true;
  }

  // Records the version in which the process rules of each entity last changed: every entity whose
  // rules changed in this apply, and every entity that has no version yet. An entity that lost
  // its process loses its version.
  private void saveProcessVersions(Model model, ModelDiff diff, int version) {
    Set<String> changed =
        diff.changes.stream()
            .filter(change -> PROCESS_RULE_CHANGES.contains(change.kind()))
            .map(ModelDiff.Change::entity)
            .collect(Collectors.toSet());
    List<String> names =
        model.entities().values().stream()
            .filter(entity -> entity.process() != null)
            .map(Entity::name)
            .toList();
    jdbc.update(
        "DELETE FROM engine.process_version WHERE model = ? AND NOT (entity = ANY (?))",
        model.name(),
        (Object) names.toArray(new String[0]));
    for (String name : names) {
      jdbc.update(
          "INSERT INTO engine.process_version (model, entity, version) VALUES (?, ?, ?) "
              + "ON CONFLICT (model, entity) DO "
              + (changed.contains(name) ? "UPDATE SET version = excluded.version" : "NOTHING"),
          model.name(),
          name,
          version);
    }
  }

  private Step sql(String kind, String target, String statement) {
    return new Step(new PlannedStep(kind, target), () -> jdbc.execute(statement));
  }

  private void recordStep(long runId, int seq, PlannedStep step, String status, String error) {
    String message =
        error == null ? null : error.substring(0, Math.min(error.length(), ERROR_LENGTH));
    jdbc.update(
        "INSERT INTO engine.apply_step (run_id, seq, kind, target, status, error) "
            + "VALUES (?, ?, ?, ?, ?, ?)",
        runId,
        seq,
        step.kind(),
        step.target(),
        status,
        message);
  }

  // The text as a LIKE pattern that matches only itself: names may hold "_", which LIKE reads as
  // any one character.
  static String likeLiteral(String text) {
    return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  static String hash(String content) {
    try {
      String normalized = content.replace("\r\n", "\n").strip();
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private TransactionTemplate together() {
    return new TransactionTemplate(
        new DataSourceTransactionManager(Objects.requireNonNull(jdbc.getDataSource())));
  }
}
