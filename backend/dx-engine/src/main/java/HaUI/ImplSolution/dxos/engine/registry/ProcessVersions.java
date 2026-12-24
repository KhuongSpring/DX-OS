// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.registry;

import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.ModelParser;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

// The process rules a record runs. A record keeps the model version in which the rules of its
// entity last changed, so a record that was open when the rules changed finishes under the rules
// it started with. The rules of an older version are read from the stored file when first needed
// and a few stay in memory.
final class ProcessVersions {

  private static final Logger log = LoggerFactory.getLogger(ProcessVersions.class);
  private static final int KEPT = 32;
  static final String COLUMN = "process_version";

  private final JdbcTemplate jdbc;
  private volatile Map<String, Map<String, Integer>> current = Map.of();
  private volatile Map<String, Map<String, Map<Integer, Set<String>>>> held = Map.of();
  private final Map<String, Model> older =
      new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Model> eldest) {
          return size() > KEPT;
        }
      };

  ProcessVersions(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  void load() {
    Map<String, Map<String, Integer>> loaded = new LinkedHashMap<>();
    jdbc.query(
        "SELECT model, entity, version FROM engine.process_version",
        row -> {
          loaded
              .computeIfAbsent(row.getString("model"), key -> new LinkedHashMap<>())
              .put(row.getString("entity"), row.getInt("version"));
        });
    current = loaded;
  }

  // The versions of the rules that rows of each process entity carry, with the statuses held under
  // each. Rows from before the column existed are not read until the upgrade has given it to the
  // tables.
  void scan(Map<String, Model> models) {
    Map<String, Map<String, Map<Integer, Set<String>>>> found = new LinkedHashMap<>();
    for (Model model : models.values()) {
      for (Entity entity : model.entities().values()) {
        Long columns =
            entity.process() == null
                ? Long.valueOf(0)
                : jdbc.queryForObject(
                    "SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                        + "AND table_name = ? AND column_name IN (?, 'status')",
                    Long.class,
                    model.schema(),
                    entity.name(),
                    COLUMN);
        if (columns != null && columns == 2) {
          Map<Integer, Set<String>> statuses = new TreeMap<>();
          jdbc.query(
              "SELECT DISTINCT process_version, status FROM " + quoted(model, entity),
              row -> {
                statuses
                    .computeIfAbsent(row.getInt("process_version"), key -> new LinkedHashSet<>())
                    .add(row.getString("status"));
              });
          found
              .computeIfAbsent(model.name(), key -> new LinkedHashMap<>())
              .put(entity.name(), statuses);
        }
      }
    }
    held = found;
  }

  // The versions of the rules that records of the entity run: the current one and the earlier ones
  // that rows still carry.
  Set<Integer> versionsOf(Model model, Entity entity, int running) {
    Set<Integer> versions = new LinkedHashSet<>(heldOf(model, entity).keySet());
    versions.add(of(model, entity, running));
    return versions;
  }

  // Those of them that open records run, the current one included. A closed record stays closed, so
  // between two scans this can only name a version too many, whose fields the table still has.
  Set<Integer> openVersionsOf(Model model, Entity entity, int running) {
    Set<Integer> versions = new LinkedHashSet<>();
    heldOf(model, entity)
        .forEach(
            (version, statuses) -> {
              ProcessFamily rules = rulesOf(model, entity, version, running).process().definition();
              if (!statuses.stream().allMatch(rules::isTerminal)) {
                versions.add(version);
              }
            });
    versions.add(of(model, entity, running));
    return versions;
  }

  private Map<Integer, Set<String>> heldOf(Model model, Entity entity) {
    return held.getOrDefault(model.name(), Map.of()).getOrDefault(entity.name(), Map.of());
  }

  private static String quoted(Model model, Entity entity) {
    return "\"" + model.schema() + "\".\"" + entity.name() + "\"";
  }

  // The version in which the rules of the entity last changed; a trial run has one version only.
  int of(Model model, Entity entity, int running) {
    if (model.isTrial()) {
      return 0;
    }
    Integer version = current.getOrDefault(model.name(), Map.of()).get(entity.name());
    return version == null ? running : version;
  }

  RecordRules rulesOf(Model model, Entity entity, int stamp, int running) {
    RecordRules latest = new RecordRules(model, entity.process());
    if (model.isTrial() || stamp == of(model, entity, running)) {
      return latest;
    }
    Model stored = stored(model.name(), stamp);
    Entity then = stored == null ? null : stored.entities().get(entity.name());
    if (then == null || then.process() == null) {
      return latest;
    }
    return new RecordRules(stored, then.process().withAtOnceFrom(entity.process()));
  }

  // The model as it was in the version; null when that version is gone or cannot be read.
  synchronized Model stored(String name, int version) {
    String key = name + "#" + version;
    Model model = older.get(key);
    if (model == null) {
      List<String> content =
          jdbc.queryForList(
              "SELECT content FROM engine.model_version WHERE model = ? AND version = ?",
              String.class,
              name,
              version);
      if (content.isEmpty()) {
        return null;
      }
      try {
        model = ModelParser.parseStored(content.get(0)).model();
      } catch (RuntimeException e) {
        log.warn(
            "The stored version {} of model {} cannot be read: {}", version, name, e.getMessage());
        return null;
      }
      older.put(key, model);
    }
    return model;
  }

  // Gives the table of each process entity of the model the column that holds the version, and the
  // entity its row, so records from before the column take the version that runs. It can run again.
  void upgrade(Model model, int running) {
    for (Entity entity : model.entities().values()) {
      if (entity.process() == null) {
        continue;
      }
      String table = quoted(model, entity);
      Long exists =
          jdbc.queryForObject(
              "SELECT count(*) FROM information_schema.tables WHERE table_schema = ? "
                  + "AND table_name = ?",
              Long.class,
              model.schema(),
              entity.name());
      if (exists == null || exists == 0) {
        continue;
      }
      Long has =
          jdbc.queryForObject(
              "SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                  + "AND table_name = ? AND column_name = ?",
              Long.class,
              model.schema(),
              entity.name(),
              COLUMN);
      if (has != null && has == 0) {
        jdbc.execute(
            "ALTER TABLE "
                + table
                + " ADD COLUMN "
                + COLUMN
                + " INTEGER NOT NULL DEFAULT "
                + running);
        jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN " + COLUMN + " DROP DEFAULT");
      }
      jdbc.update(
          "INSERT INTO engine.process_version (model, entity, version) VALUES (?, ?, ?) "
              + "ON CONFLICT (model, entity) DO NOTHING",
          model.name(),
          entity.name(),
          running);
    }
  }
}
