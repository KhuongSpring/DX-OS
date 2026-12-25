// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.registry;

import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.ModelException;
import HaUI.ImplSolution.dxos.model.ModelException.Problem;
import HaUI.ImplSolution.dxos.model.ModelParser;
import HaUI.ImplSolution.dxos.model.ModelParser.ParsedStored;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.DependsOn;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// The models in force: the latest applied version of each, kept in memory and refreshed after
// every apply. A stored model that no longer passes the checks is left out, logged and listed with
// its problems, so the others keep running. A check that a later release made stricter can be
// tolerated when reading a stored model: it keeps running, with the part at fault dropped or read
// as before, and the warning stays listed until a corrected file is applied.
//
// A request that uses a model holds its read lock until the request ends, and an apply takes the
// write lock to hold the model, so an apply starts only after the requests already using the model
// are done and every later request sees the model held.
@Component
@DependsOn("engineFlyway")
public class ModelRegistry {

  private static final Logger log = LoggerFactory.getLogger(ModelRegistry.class);
  private static final long HOLD_WAIT_SECONDS = 30;

  // Models whose read lock the current request holds; null outside a request.
  private static final ThreadLocal<Set<String>> REQUEST_LOCKS = new ThreadLocal<>();

  private final JdbcTemplate jdbc;
  private final Map<String, ReentrantReadWriteLock> locks = new ConcurrentHashMap<>();
  // The latest stored version of each model, replaced as one.
  private volatile Map<String, Stored> loaded = Map.of();
  private final ProcessVersions processVersions;
  private final FormerOptions formerOptions;
  // Models built for a trial run: found by name, never listed.
  private final Map<String, Model> trials = new ConcurrentHashMap<>();
  private volatile Set<String> maintenance = Set.of();
  private volatile Set<String> retired = Set.of();

  // A stored version as it was read: the model with the problems it runs with, or no model and the
  // problems that leave it out.
  public record Stored(int version, Model model, List<String> problems) {

    public static Stored read(int version, String content) {
      try {
        ParsedStored parsed = ModelParser.parseStored(content);
        return new Stored(version, parsed.model(), texts(parsed.tolerated()));
      } catch (ModelException e) {
        return new Stored(version, null, texts(e.problems()));
      }
    }

    public boolean leftOut() {
      return model == null;
    }

    private static List<String> texts(List<Problem> problems) {
      return problems.stream().map(Problem::toString).toList();
    }
  }

  public ModelRegistry(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
    this.processVersions = new ProcessVersions(jdbc);
    this.formerOptions = new FormerOptions(jdbc, processVersions);
  }

  // Loads the models, then gives the tables of their processes the column of the rule version,
  // before the first request can reach them.
  @PostConstruct
  public void start() {
    reload();
    models()
        .forEach(
            (name, model) -> {
              if (!maintenance.contains(name)) {
                processVersions.upgrade(model, loadedVersion(model));
              }
            });
    processVersions.load();
    processVersions.scan(models());
  }

  public synchronized void reload() {
    maintenance =
        Set.copyOf(
            jdbc.queryForList(
                "SELECT model FROM (SELECT DISTINCT ON (model) model, status "
                    + "FROM engine.apply_run ORDER BY model, id DESC) latest "
                    + "WHERE status IN ('running', 'failed')",
                String.class));
    retired = Set.copyOf(jdbc.queryForList("SELECT model FROM engine.model_retired", String.class));
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT DISTINCT ON (model) model, version, content FROM engine.model_version "
                + "ORDER BY model, version DESC");
    Map<String, Stored> latest = new LinkedHashMap<>();
    for (Map<String, Object> row : rows) {
      String name = (String) row.get("model");
      Stored stored =
          Stored.read(((Number) row.get("version")).intValue(), (String) row.get("content"));
      latest.put(name, stored);
      if (stored.leftOut()) {
        log.error(
            "The stored model {} is left out because it fails the checks: {}. Its data and stored"
                + " versions are kept; it runs again once the stored version passes the checks.",
            name,
            stored.problems());
      } else if (!stored.problems().isEmpty()) {
        log.warn(
            "Model {} runs, but its stored file fails the checks of this release: {}."
                + " Apply a corrected file to fix it.",
            name,
            stored.problems());
      }
    }
    loaded = Map.copyOf(latest);
    processVersions.load();
    processVersions.scan(models());
    formerOptions.clear();
  }

  // The models that run, by name.
  private Map<String, Model> models() {
    Map<String, Model> models = new TreeMap<>();
    loaded.forEach(
        (name, stored) -> {
          if (!stored.leftOut()) {
            models.put(name, stored.model());
          }
        });
    return models;
  }

  // The version the model in memory was read from; 0 when none runs under that name.
  private int loadedVersion(Model model) {
    Stored stored = loaded.get(model.name());
    return stored == null || stored.leftOut() ? 0 : stored.version();
  }

  // The stored models that fail the checks, by name, each with its problems.
  public Map<String, List<String>> leftOut() {
    Map<String, List<String>> rejected = new TreeMap<>();
    loaded.forEach(
        (name, stored) -> {
          if (stored.leftOut()) {
            rejected.put(name, stored.problems());
          }
        });
    return rejected;
  }

  // That version of the model as it is in memory; empty when another one is loaded.
  public Optional<Stored> stored(String name, int version) {
    return Optional.ofNullable(loaded.get(name)).filter(stored -> stored.version() == version);
  }

  // Waits for the requests that use the model to end, then holds it.
  public void beginApply(String model) {
    Set<String> held = REQUEST_LOCKS.get();
    if (held != null && held.remove(model)) {
      lock(model).readLock().unlock();
    }
    ReentrantReadWriteLock.WriteLock write = lock(model).writeLock();
    boolean locked;
    try {
      locked = write.tryLock(HOLD_WAIT_SECONDS, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      locked = false;
    }
    if (!locked) {
      throw new InvalidStateException("Model " + model + " is busy; try again");
    }
    try {
      hold(model);
    } finally {
      write.unlock();
    }
  }

  private synchronized void hold(String model) {
    LinkedHashSet<String> next = new LinkedHashSet<>(maintenance);
    next.add(model);
    maintenance = Set.copyOf(next);
  }

  public synchronized void endApply(String model) {
    LinkedHashSet<String> next = new LinkedHashSet<>(maintenance);
    next.remove(model);
    maintenance = Set.copyOf(next);
  }

  // A model is held while an apply of it runs and after one stopped before it finished.
  public boolean isHeld(String name) {
    return maintenance.contains(name);
  }

  // A retired model can be read but not written, until it is reopened.
  public boolean isRetired(String name) {
    return retired.contains(name);
  }

  // The model for a request that writes: a retired model refuses it.
  public Model requireWritable(String name) {
    Model model = require(name);
    if (isRetired(name)) {
      throw new InvalidStateException(
          "Model " + name + " is retired; reopen it to write", "MODEL_RETIRED");
    }
    return model;
  }

  // The model version in which the process rules of the entity last changed; records created now
  // carry it.
  public int processVersion(Model model, Entity entity) {
    return processVersions.of(model, entity, loadedVersion(model));
  }

  // The versions of the process rules that records of the entity run, the current one included.
  public java.util.Set<Integer> versionsOf(Model model, Entity entity) {
    return processVersions.versionsOf(model, entity, loadedVersion(model));
  }

  // Those of them that open records run. SQL that looks for open records reads the rules of these
  // only: an apply keeps every field they use, while the rules of closed records may name a field
  // that is gone.
  public java.util.Set<Integer> openVersionsOf(Model model, Entity entity) {
    return processVersions.openVersionsOf(model, entity, loadedVersion(model));
  }

  // The process rules of a record that carries the version: the process of its entity as it was
  // when that version began, with what applies at once to every record taken from the latest. The
  // model is the one the rules come from, which holds the calendars they use.
  public RecordRules rulesOf(Model model, Entity entity, int version) {
    return processVersions.rulesOf(model, entity, version, loadedVersion(model));
  }

  // The options of a choice or unit field that closed records still hold though the model no longer
  // offers them. They are read from every record: a caller is given those of DataService.
  public List<Model.Unit> formerOptions(Model model, Entity entity, Model.Field field) {
    return formerOptions
        .of(model, loadedVersion(model))
        .getOrDefault(entity.name() + "." + field.name(), List.of());
  }

  // The label of a unit of the model, or of a former one that closed records still hold.
  public String unitLabel(Model model, String unit) {
    return formerOptions.unitLabel(model, unit, loadedVersion(model));
  }

  public Optional<Model> find(String name) {
    Stored stored = loaded.get(name);
    return Optional.ofNullable(
        stored == null || stored.leftOut() ? trials.get(name) : stored.model());
  }

  public void addTrial(Model model) {
    trials.put(model.name(), model);
  }

  public void removeTrial(String name) {
    trials.remove(name);
  }

  public boolean isTrial(String name) {
    return trials.containsKey(name);
  }

  public Model require(String name) {
    Stored stored = loaded.get(name);
    if (stored != null && stored.leftOut()) {
      throw new InvalidStateException(
          "Model "
              + name
              + " is left out because its stored version fails the checks: "
              + stored.problems());
    }
    if (!use(name)) {
      throw new InvalidStateException(
          "Model " + name + " is being applied or needs reconciliation");
    }
    return find(name)
        .orElseThrow(() -> new ResourceNotFoundException("Model " + name + " is not applied"));
  }

  // The request holds the model read lock until its transaction has ended.
  public long version(String name) {
    require(name);
    Long version =
        jdbc.queryForObject(
            "SELECT max(version) FROM engine.model_version WHERE model = ?", Long.class, name);
    if (version == null) {
      throw new ResourceNotFoundException("Model " + name + " is not applied");
    }
    return version;
  }

  public void checkVersion(String name, Long expected) {
    if (expected != null && version(name) != expected.longValue()) {
      throw new InvalidStateException("The model changed; read it again", "MODEL_VERSION_CHANGED");
    }
  }

  // The models that are held, so that a screen can say why a model is not there.
  public List<Model> held() {
    return models().values().stream().filter(model -> isHeld(model.name())).toList();
  }

  public Collection<Model> all() {
    List<Model> usable = new ArrayList<>();
    for (Model model : models().values()) {
      if (use(model.name())) {
        usable.add(model);
      }
    }
    return usable;
  }

  // Inside a request the read lock is taken before the hold is checked, so no apply can hold the
  // model between the check and the end of the request.
  private boolean use(String name) {
    Set<String> held = REQUEST_LOCKS.get();
    boolean locked = false;
    if (held != null && !held.contains(name)) {
      lock(name).readLock().lock();
      held.add(name);
      locked = true;
    }
    if (maintenance.contains(name)) {
      if (locked) {
        held.remove(name);
        lock(name).readLock().unlock();
      }
      return false;
    }
    return true;
  }

  private ReentrantReadWriteLock lock(String model) {
    return locks.computeIfAbsent(model, key -> new ReentrantReadWriteLock());
  }

  void startRequest() {
    REQUEST_LOCKS.set(new HashSet<>());
  }

  void endRequest() {
    Set<String> held = REQUEST_LOCKS.get();
    REQUEST_LOCKS.remove();
    if (held != null) {
      held.forEach(model -> lock(model).readLock().unlock());
    }
  }
}
