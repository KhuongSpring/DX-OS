// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.apply;

import static HaUI.ImplSolution.dxos.engine.apply.Sql.constraint;
import static HaUI.ImplSolution.dxos.engine.apply.Sql.ident;
import static HaUI.ImplSolution.dxos.engine.apply.Sql.literal;
import static HaUI.ImplSolution.dxos.engine.apply.Sql.table;

import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

// The SQL a model needs.
public final class DdlGenerator {

  private static final int MAX_NAME = 60;
  private static final int DIGEST_LENGTH = 10;
  // PostgreSQL cuts a longer name.
  private static final int LONGEST_NAME = 63;

  public static final String REPORT_ROLE = "report_ro";

  // The end of the name of the constraint that keeps a field filled in, when old rows are let
  // through and the column cannot be NOT NULL.
  public static final String REQUIRED = "$req";

  private static final List<String> SUFFIXES = List.of("", REQUIRED, "$min", "$max", "$re");

  // A condition the database keeps on the value of a field, by the end of the name of its
  // constraint.
  public record Check(String suffix, String holds) {}

  public record Constrained(String field, String suffix) {}

  // What the rows of an entity still hold from before the rules of the model: the statuses, and by
  // field name and suffix of a check the highest id of a row that breaks it. The database lets the
  // rows up to that id through and holds every later one to the rule.
  public record Kept(List<String> statuses, Map<String, Long> rows) {
    static final Kept NOTHING = new Kept(List.of(), Map.of());
  }

  private DdlGenerator() {}

  public static String createSchema(Model model) {
    return "CREATE SCHEMA IF NOT EXISTS " + ident(model.schema());
  }

  // Removes the schema with everything in it.
  public static String dropSchemaCascade(String schema) {
    return "DROP SCHEMA IF EXISTS " + ident(schema) + " CASCADE";
  }

  // Refused by PostgreSQL while the schema holds a table, so it never removes data.
  public static String dropEmptySchema(Model model) {
    return "DROP SCHEMA IF EXISTS " + ident(model.schema());
  }

  // The tables, constraints, indexes and read access a model needs, for the schema tool to reach.
  // A renamed field keeps the column name given in names, which is how a preview sees it before
  // the rename has run.
  public static String desiredState(Model model, Map<String, Map<String, String>> names) {
    return desiredState(model, names, Map.of());
  }

  // kept holds, per entity, what its rows still hold that the rules no longer allow; the
  // constraints accept it.
  public static String desiredState(
      Model model, Map<String, Map<String, String>> names, Map<String, Kept> kept) {
    List<String> statements = new ArrayList<>();
    for (Entity entity : model.entities().values()) {
      statements.add(
          createTable(
              entity,
              names.getOrDefault(entity.name(), Map.of()),
              kept.getOrDefault(entity.name(), Kept.NOTHING)));
    }
    for (Entity entity : model.entities().values()) {
      statements.addAll(links(entity, names.getOrDefault(entity.name(), Map.of())));
      statements.add("GRANT SELECT ON " + ident(entity.name()) + " TO " + ident(REPORT_ROLE));
    }
    return String.join(";\n", statements) + ";\n";
  }

  private static String createTable(Entity entity, Map<String, String> names, Kept kept) {
    List<String> columns = new ArrayList<>();
    columns.add("id BIGSERIAL PRIMARY KEY");
    columns.add("created_by TEXT NOT NULL");
    columns.add("created_at TIMESTAMPTZ NOT NULL DEFAULT now()");
    columns.add("updated_at TIMESTAMPTZ NOT NULL DEFAULT now()");
    columns.add("version BIGINT NOT NULL DEFAULT 0");
    if (entity.process() != null) {
      ProcessFamily template = entity.process().definition();
      String values =
          Stream.concat(
                  template.states().stream().map(ProcessFamily.State::name),
                  kept.statuses().stream())
              .distinct()
              .map(Sql::literal)
              .collect(Collectors.joining(", "));
      columns.add(
          "status TEXT NOT NULL DEFAULT "
              + literal(template.initial())
              + " CHECK (status IN ("
              + values
              + "))");
      columns.add("assignee TEXT");
      columns.add("decided_by TEXT");
      columns.add("decided_at TIMESTAMPTZ");
      columns.add("handle_by TIMESTAMPTZ");
      columns.add("process_version INTEGER NOT NULL");
    }
    for (Field field : entity.fields().values()) {
      String name = names.getOrDefault(field.name(), field.name());
      StringBuilder column = new StringBuilder(ident(name)).append(' ').append(sqlType(field));
      if (field.defaultValue() != null && !field.dynamicDefault()) {
        column.append(" DEFAULT ").append(defaultSql(field));
      }
      if (field.unique()) {
        column
            .append(" CONSTRAINT ")
            .append(constraint(constraintName("uq_", entity, name, "")))
            .append(" UNIQUE");
      }
      for (Check check : checks(field, name)) {
        Long passed = kept.rows().get(field.name() + check.suffix());
        if (passed == null && check.suffix().equals(REQUIRED)) {
          column.append(" NOT NULL");
          continue;
        }
        column
            .append(" CONSTRAINT ")
            .append(constraint(constraintName("ck_", entity, name, check.suffix())))
            .append(" CHECK (")
            .append(passed == null ? "" : "id <= " + passed + " OR ")
            .append(check.holds())
            .append(")");
      }
      columns.add(column.toString());
    }
    for (List<String> key : entity.uniques()) {
      columns.add(
          "CONSTRAINT "
              + constraint(uniqueName(entity, key, names))
              + " UNIQUE ("
              + key.stream()
                  .map(field -> ident(names.getOrDefault(field, field)))
                  .collect(Collectors.joining(", "))
              + ")");
    }
    return "CREATE TABLE " + ident(entity.name()) + " (" + String.join(", ", columns) + ")";
  }

  // The conditions the database keeps on a field held in the column. An empty value breaks only the
  // first one. A file arrives after its row, so the upload keeps it required instead of the column.
  public static List<Check> checks(Field field, String column) {
    List<Check> checks = new ArrayList<>();
    String name = ident(column);
    if (field.required() && field.type() != FieldType.FILE) {
      checks.add(new Check(REQUIRED, name + " IS NOT NULL"));
    }
    if (field.type() == FieldType.CHOICE || field.type() == FieldType.UNIT) {
      String values = field.options().stream().map(Sql::literal).collect(Collectors.joining(", "));
      checks.add(
          new Check(
              "",
              field.multiple()
                  ? name + " <@ ARRAY[" + values + "]::text[]"
                  : name + " IN (" + values + ")"));
    }
    if (field.min() != null) {
      checks.add(new Check("$min", name + " >= " + bound(field, field.min())));
    }
    if (field.max() != null) {
      checks.add(new Check("$max", name + " <= " + bound(field, field.max())));
    }
    if (field.pattern() != null) {
      checks.add(new Check("$re", name + " ~ " + literal(anchored(field.pattern()))));
    }
    return checks;
  }

  // Foreign keys and indexes come after every table exists, so entities may refer to each other.
  private static List<String> links(Entity entity, Map<String, String> names) {
    List<String> statements = new ArrayList<>();
    statements.add(index(entity, "created_by"));
    if (entity.process() != null) {
      statements.add(index(entity, "status"));
      statements.add(index(entity, "assignee"));
      statements.add(index(entity, "handle_by"));
    }
    entity
        .unitField()
        .ifPresent(
            field -> statements.add(index(entity, names.getOrDefault(field.name(), field.name()))));
    for (Field field : entity.fields().values()) {
      if (field.type() != FieldType.REFERENCE) {
        continue;
      }
      String name = names.getOrDefault(field.name(), field.name());
      if (field.multiple()) {
        statements.add(
            "CREATE INDEX "
                + ident(indexName(entity.name(), name))
                + " ON "
                + ident(entity.name())
                + " USING GIN ("
                + ident(name)
                + ")");
        continue;
      }
      statements.add(
          "ALTER TABLE "
              + ident(entity.name())
              + " ADD CONSTRAINT "
              + constraint(constraintName("fk_", entity, name, ""))
              + " FOREIGN KEY ("
              + ident(name)
              + ") REFERENCES "
              + ident(field.to())
              + " (id)");
      statements.add(index(entity, name));
    }
    return statements;
  }

  // The name of a constraint on one field. One too long for PostgreSQL ends in a digest.
  private static String constraintName(String kind, Entity entity, String column, String suffix) {
    String name = kind + entity.name() + "_" + column + suffix;
    return name.length() <= LONGEST_NAME ? name : bounded(name);
  }

  // The field a constraint is on and the suffix of its check; empty for a constraint that is not on
  // one field.
  public static Optional<Constrained> constrained(Entity entity, String constraint) {
    for (String field : entity.fields().keySet()) {
      for (String kind : List.of("uq_", "ck_", "fk_")) {
        for (String suffix : SUFFIXES) {
          if (constraint.equals(constraintName(kind, entity, field, suffix))) {
            return Optional.of(new Constrained(field, suffix));
          }
        }
      }
    }
    return Optional.empty();
  }

  // The name of the constraint of a key of several fields. A `$` separates the parts, as no field
  // name has one, so two keys never get one name.
  public static String uniqueName(Entity entity, List<String> key, Map<String, String> names) {
    return bounded(
        "uq_"
            + entity.name()
            + "$"
            + key.stream()
                .map(field -> names.getOrDefault(field, field))
                .collect(Collectors.joining("$")));
  }

  public static String indexName(String entity, String column) {
    return bounded("ix_" + entity + "_" + column);
  }

  // A name too long for PostgreSQL keeps its start and ends in a digest of the whole name, so one
  // name always gives one result.
  private static String bounded(String name) {
    if (name.length() <= MAX_NAME) {
      return name;
    }
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
      return name.substring(0, MAX_NAME - DIGEST_LENGTH - 1)
          + "_"
          + HexFormat.of().formatHex(digest).substring(0, DIGEST_LENGTH);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

  private static String index(Entity entity, String column) {
    return "CREATE INDEX "
        + ident(indexName(entity.name(), column))
        + " ON "
        + ident(entity.name())
        + " ("
        + ident(column)
        + ")";
  }

  // Renames a column with the constraints and the index named after it, in one statement. It does
  // nothing when the rename has already run, so an interrupted apply can run it again.
  public static String renameField(Model model, Entity entity, String from, String to) {
    String schema = literal(model.schema());
    String table = literal(entity.name());
    StringBuilder body = new StringBuilder();
    body.append(
            "DO $$ BEGIN IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = ")
        .append(schema)
        .append(" AND table_name = ")
        .append(table)
        .append(" AND column_name = ")
        .append(literal(from))
        .append(") THEN ALTER TABLE ")
        .append(table(model, entity))
        .append(" RENAME COLUMN ")
        .append(ident(from))
        .append(" TO ")
        .append(ident(to))
        .append("; END IF; ");
    for (String kind : List.of("uq_", "ck_", "fk_")) {
      for (String suffix : kind.equals("ck_") ? SUFFIXES : List.of("")) {
        String oldName = constraintName(kind, entity, from, suffix);
        body.append("IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = ")
            .append(literal(oldName))
            .append(" AND conrelid = ")
            .append(literal(table(model, entity)))
            .append("::regclass) THEN ALTER TABLE ")
            .append(table(model, entity))
            .append(" RENAME CONSTRAINT ")
            .append(constraint(oldName))
            .append(" TO ")
            .append(constraint(constraintName(kind, entity, to, suffix)))
            .append("; END IF; ");
      }
    }
    body.append("ALTER INDEX IF EXISTS ")
        .append(ident(model.schema()))
        .append('.')
        .append(ident(indexName(entity.name(), from)))
        .append(" RENAME TO ")
        .append(ident(indexName(entity.name(), to)))
        .append("; END $$");
    return body.toString();
  }

  // The schema tool works inside a schema, so access to the schema itself is granted apart.
  public static String grantSchemaUsage(Model model) {
    return "GRANT USAGE ON SCHEMA " + ident(model.schema()) + " TO " + ident(REPORT_ROLE);
  }

  // A role that can read and write nothing by itself; the desired state grants it read access.
  public static String reportRole(String password) {
    String create =
        password == null || password.isBlank() ? "NOLOGIN" : "LOGIN PASSWORD " + literal(password);
    return "DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = "
        + literal(REPORT_ROLE)
        + ") THEN CREATE ROLE "
        + ident(REPORT_ROLE)
        + " "
        + create
        + "; END IF; END $$";
  }

  // The default of a column: a number as written, a field with several values as an array of text
  // from the JSON list the model keeps, anything else as a literal.
  private static String defaultSql(Field field) {
    if (field.multiple()) {
      return "ARRAY["
          + defaultOptions(field).stream().map(Sql::literal).collect(Collectors.joining(", "))
          + "]::text[]";
    }
    return field.type() == FieldType.NUMBER ? field.defaultValue() : literal(field.defaultValue());
  }

  // The options a field with several values starts with.
  public static List<String> defaultOptions(Field field) {
    try {
      return new ObjectMapper()
          .readValue(field.defaultValue(), new TypeReference<List<String>>() {});
    } catch (JacksonException e) {
      throw new IllegalStateException("The default of " + field.name() + " is not a list", e);
    }
  }

  // The column type of a field; a field with several values is an array of text.
  public static String sqlType(Field field) {
    if (field.references()) {
      return "BIGINT[]";
    }
    return field.multiple() ? "TEXT[]" : sqlType(field.type());
  }

  // A bound as SQL: a number as written, a date as a typed literal. The model reader has already
  // checked the form of both.
  public static String bound(Field field, String value) {
    return field.type() == FieldType.DATE
        ? "DATE " + literal(value)
        : new java.math.BigDecimal(value).toPlainString();
  }

  // A pattern matches the whole value, which the SQL operator does not do by itself.
  public static String anchored(String pattern) {
    return "^(?:" + pattern + ")$";
  }

  public static String sqlType(FieldType type) {
    return switch (type) {
      case TEXT, CHOICE, USER, UNIT, FILE, CODE -> "TEXT";
      case NUMBER -> "NUMERIC";
      case DATETIME -> "TIMESTAMPTZ";
      case REFERENCE -> "BIGINT";
      case BOOLEAN -> "BOOLEAN";
      case DATE -> "DATE";
    };
  }
}
