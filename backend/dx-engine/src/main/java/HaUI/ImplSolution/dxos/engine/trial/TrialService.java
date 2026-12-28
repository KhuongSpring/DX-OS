// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.trial;

import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.engine.apply.DdlGenerator;
import HaUI.ImplSolution.dxos.engine.apply.ModelTeardown;
import HaUI.ImplSolution.dxos.engine.apply.SchemaTool;
import HaUI.ImplSolution.dxos.engine.apply.TemplateResolver;
import HaUI.ImplSolution.dxos.engine.files.AttachmentCleaner;
import HaUI.ImplSolution.dxos.engine.process.ProcessDeployer;
import HaUI.ImplSolution.dxos.engine.registry.ModelRegistry;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.ModelException;
import HaUI.ImplSolution.dxos.model.TrialPeople;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

// A trial run of a draft: the draft is built under a temporary name with no account, role or
// webhook, used through calls that play a role, and thrown away when it ends.
@Service
public class TrialService {

  private static final Logger log = LoggerFactory.getLogger(TrialService.class);

  // operations lists, for each entity, the operationIds a call may name.
  public record Trial(
      String id,
      String model,
      Long draftId,
      Instant createdAt,
      Instant expiresAt,
      List<String> roles,
      List<String> people,
      Map<String, List<String>> operations) {}

  private final JdbcTemplate jdbc;
  private final TemplateResolver templates;
  private final ModelRegistry registry;
  private final SchemaTool schemaTool;
  private final ProcessDeployer processes;
  private final ModelTeardown teardown;
  private final int limit;
  private final Duration lifetime;

  public TrialService(
      JdbcTemplate jdbc,
      TemplateResolver templates,
      ModelRegistry registry,
      SchemaTool schemaTool,
      ProcessDeployer processes,
      AttachmentCleaner attachments,
      @Value("${engine.trial.max:3}") int limit,
      @Value("${engine.trial.minutes:30}") long minutes) {
    this.jdbc = jdbc;
    this.templates = templates;
    this.registry = registry;
    this.schemaTool = schemaTool;
    this.processes = processes;
    this.teardown = new ModelTeardown(jdbc, processes, attachments);
    this.limit = limit;
    this.lifetime = Duration.ofMinutes(minutes);
  }

  // Builds the model of a file for a trial; the file is not stored.
  public Trial open(String content, Long draftId, String actorId, String actorName) {
    Model parsed;
    try {
      parsed = templates.parse(content).model();
    } catch (ModelException e) {
      throw new IllegalArgumentException("The draft is not a valid model: " + e.getMessage());
    }
    return open(parsed, draftId, actorId, actorName);
  }

  public Trial open(Model parsed, Long draftId, String actorId, String actorName) {
    List<String> flow = processes.problems(parsed);
    if (!flow.isEmpty()) {
      throw new IllegalArgumentException("The process cannot be deployed: " + flow);
    }
    String id = UUID.randomUUID().toString();
    Model model = parsed.renamed(Model.TRIAL_PREFIX + id.substring(0, 8));
    Instant now = Instant.now();
    Instant expires = now.plus(lifetime);
    while (!reserve(id, model.name(), draftId, actorId, actorName, expires)) {
      // At the limit the person's own oldest trial gives way; those of others stay.
      List<String> own =
          jdbc.queryForList(
              "SELECT id FROM engine.trial_run WHERE created_by = ? ORDER BY created_at LIMIT 1",
              String.class,
              actorId);
      if (own.isEmpty()) {
        throw new InvalidStateException(
            "At most " + limit + " trial runs can be open; close one first", "TRIAL_LIMIT");
      }
      close(own.get(0));
    }
    try {
      jdbc.execute(DdlGenerator.createSchema(model));
      SchemaTool.Plan plan = schemaTool.plan(model, DdlGenerator.desiredState(model, Map.of()));
      schemaTool.apply(model, plan);
      processes.deploy(model);
      registry.addTrial(model);
    } catch (RuntimeException e) {
      end(id, model.name());
      throw e;
    }
    return new Trial(
        id, model.name(), draftId, now, expires, roles(model), people(model), operations(model));
  }

  // The count and the insert run in one statement so that two requests cannot both pass.
  private boolean reserve(
      String id, String model, Long draftId, String actorId, String actorName, Instant expires) {
    return jdbc.update(
            "INSERT INTO engine.trial_run (id, model, draft_id, created_by, created_by_name, "
                + "expires_at) SELECT ?, ?, ?, ?, ?, ? "
                + "WHERE (SELECT count(*) FROM engine.trial_run) < ?",
            id,
            model,
            draftId,
            actorId,
            actorName,
            Timestamp.from(expires),
            limit)
        > 0;
  }

  public Trial get(String id) {
    Map<String, Object> row = row(id);
    Model model = modelOf(row);
    return new Trial(
        id,
        model.name(),
        row.get("draft_id") == null ? null : ((Number) row.get("draft_id")).longValue(),
        ((Timestamp) row.get("created_at")).toInstant(),
        ((Timestamp) row.get("expires_at")).toInstant(),
        roles(model),
        people(model),
        operations(model));
  }

  // The model of a trial that is still open.
  public Model modelOf(String id) {
    Model model = modelOf(row(id));
    jdbc.update(
        "UPDATE engine.trial_run SET expires_at = ? WHERE id = ?",
        Timestamp.from(Instant.now().plus(lifetime)),
        id);
    return model;
  }

  public void close(String id) {
    List<Map<String, Object>> rows =
        jdbc.queryForList("SELECT model FROM engine.trial_run WHERE id = ?", id);
    if (!rows.isEmpty()) {
      end(id, (String) rows.get(0).get("model"));
    }
  }

  // Ends the trials past their time, and any that the process lost track of.
  public void closeExpired() {
    for (String id :
        jdbc.queryForList(
            "SELECT id FROM engine.trial_run WHERE expires_at < now()", String.class)) {
      closeQuietly(id);
    }
  }

  // At start the registry holds no trial, so every row left over is one that ended with a restart.
  public void closeAll() {
    for (String id : jdbc.queryForList("SELECT id FROM engine.trial_run", String.class)) {
      closeQuietly(id);
    }
  }

  private void closeQuietly(String id) {
    try {
      close(id);
    } catch (RuntimeException e) {
      log.warn("Trial run {} was not closed: {}", id, e.getMessage());
    }
  }

  // Takes the model out of the registry, the workflow engine and the database. The model is not
  // in memory after a restart, so what is left is found by its name.
  private void end(String id, String name) {
    Model model = registry.find(name).orElse(null);
    registry.removeTrial(name);
    if (model != null) {
      for (ModelTeardown.Action action : teardown.actions(model)) {
        action.run().run();
      }
    } else {
      processes.undeploy(name);
    }
    teardown.dropSchema(model != null ? model.schema() : "m_" + name).run().run();
    jdbc.update("DELETE FROM engine.record_counter WHERE model = ?", name);
    jdbc.update("DELETE FROM engine.trial_event WHERE model = ?", name);
    jdbc.update("DELETE FROM engine.record_approval WHERE model = ?", name);
    jdbc.update("DELETE FROM engine.trial_run WHERE id = ?", id);
  }

  private Map<String, Object> row(String id) {
    List<Map<String, Object>> rows =
        jdbc.queryForList("SELECT * FROM engine.trial_run WHERE id = ?", id);
    if (rows.isEmpty()) {
      throw new ResourceNotFoundException("Trial run " + id + " not found");
    }
    return rows.get(0);
  }

  private Model modelOf(Map<String, Object> row) {
    String name = (String) row.get("model");
    return registry
        .find(name)
        .orElseThrow(() -> new ResourceNotFoundException("Trial run " + row.get("id") + " ended"));
  }

  // The people a call may play: each role, and the further people of the roles whose rows differ by
  // person or unit.
  private static List<String> people(Model model) {
    return TrialPeople.of(model).stream().map(TrialPeople.Person::name).toList();
  }

  private static List<String> roles(Model model) {
    return model.roles().stream().map(Model.Role::name).toList();
  }

  // The operationIds of the API of the model that a trial run answers.
  public static Map<String, List<String>> operations(Model model) {
    Map<String, List<String>> out = new LinkedHashMap<>();
    for (Entity entity : model.entities().values()) {
      String type = TrialExecutor.pascal(entity.name());
      List<String> ids = new ArrayList<>();
      for (String verb : List.of("list", "stats", "create", "get", "update", "delete")) {
        ids.add(verb + type);
      }
      if (entity.process() != null) {
        ids.add("assign" + type);
        ids.add("handlers" + type);
        ids.add("events" + type);
        entity
            .process()
            .definition()
            .actions()
            .forEach(a -> ids.add("action" + type + TrialExecutor.pascal(a.name())));
      }
      out.put(entity.name(), ids);
    }
    return out;
  }
}
