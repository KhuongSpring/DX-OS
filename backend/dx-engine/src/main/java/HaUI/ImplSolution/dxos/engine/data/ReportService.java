// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.data;

import static HaUI.ImplSolution.dxos.engine.apply.Sql.ident;

import HaUI.ImplSolution.dxos.core.api.time.BusinessTime;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.core.identity.KeycloakAdminClient;
import HaUI.ImplSolution.dxos.engine.data.ReportQuery.Group;
import HaUI.ImplSolution.dxos.engine.data.ReportQuery.Metric;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Groups the records the caller can read by one field and computes counts, sums, means and bounds
// over them. It runs on the same rows and filters as the stats, so a caller never reaches a figure
// of a row the list would not show; the field names come from the model and are checked, and no
// part of the request becomes SQL as written.
@Service
public class ReportService {

  private static final Logger log = LoggerFactory.getLogger(ReportService.class);
  private static final int TIMEOUT_MS = 10_000;
  private static final Duration NAMES_BUDGET = Duration.ofSeconds(5);

  private final DataService data;
  private final NamedParameterJdbcTemplate jdbc;
  private final KeycloakAdminClient keycloak;
  private final TransactionTemplate transaction;

  public ReportService(
      DataService data,
      NamedParameterJdbcTemplate jdbc,
      KeycloakAdminClient keycloak,
      PlatformTransactionManager transactions) {
    this.data = data;
    this.jdbc = jdbc;
    this.keycloak = keycloak;
    this.transaction = new TransactionTemplate(transactions);
    this.transaction.setReadOnly(true);
  }

  public Map<String, Object> report(Model model, Entity entity, Map<String, String> params) {
    ReportQuery query = ReportQuery.parse(entity, params);
    Map<String, Object> body =
        transaction.execute(
            status -> {
              DataService.Rows rows = data.readableRows(model, entity, params);
              // Applies to this transaction only: the query stops after the limit.
              jdbc.getJdbcOperations().execute("SET LOCAL statement_timeout = " + TIMEOUT_MS);
              Map<String, Object> report = run(query, rows);
              if (query.group() != null && query.group().records()) {
                addRecordNames(model, entity, query.group(), report);
              }
              return report;
            });
    // The names come from Keycloak, so no database connection is held while they are read.
    if (query.group() != null && query.group().people()) {
      addNames(body);
    }
    return body;
  }

  // Puts the name of the record next to each key; null for one the caller may not see or one that
  // has no name.
  @SuppressWarnings("unchecked")
  private void addRecordNames(Model model, Entity entity, Group group, Map<String, Object> report) {
    List<Map<String, Object>> groups = (List<Map<String, Object>>) report.get("groups");
    Entity target = model.entities().get(entity.fields().get(group.field()).to());
    List<Object> ids = groups.stream().map(row -> row.get("key")).filter(Objects::nonNull).toList();
    Map<Object, String> names = data.shownNames(model, target, ids);
    groups.forEach(row -> row.put("name", names.get(row.get("key"))));
  }

  // Puts the display name next to each key; null for an id no account holds. The figures do not
  // depend on the names, so the rest stay null when Keycloak does not answer, or when the lookups
  // together pass the budget: one call has its own timeout, but a report may need two hundred.
  void addNames(Map<String, Object> body) {
    addNames(body, NAMES_BUDGET);
  }

  @SuppressWarnings("unchecked")
  void addNames(Map<String, Object> body, Duration budget) {
    long deadline = System.nanoTime() + budget.toNanos();
    boolean answers = true;
    for (Map<String, Object> group : (List<Map<String, Object>>) body.get("groups")) {
      String name = null;
      if (answers && group.get("key") != null) {
        if (System.nanoTime() - deadline >= 0) {
          log.warn("The report goes without the rest of its names: they took over {}", budget);
          answers = false;
        } else {
          try {
            name =
                keycloak
                    .findAccount(String.valueOf(group.get("key")))
                    .map(KeycloakAdminClient.Account::name)
                    .orElse(null);
          } catch (KeycloakAdminException e) {
            log.warn("The report goes without names: {}", e.getMessage());
            answers = false;
          }
        }
      }
      group.put("name", name);
    }
  }

  Map<String, Object> run(ReportQuery query, DataService.Rows rows) {
    Map<String, Object> body = new LinkedHashMap<>();
    Group group = query.group();
    body.put("groupBy", group == null ? null : group.label());
    body.put("metrics", query.metrics().stream().map(Metric::label).toList());
    List<Map<String, Object>> groups = new ArrayList<>();
    boolean truncated = false;
    if (group != null) {
      MapSqlParameterSource values = new MapSqlParameterSource(rows.values().getValues());
      values.addValue("report_limit", query.limit() + 1);
      List<Map<String, Object>> found =
          jdbc.queryForList(
              "SELECT "
                  + key(group)
                  + " AS k, "
                  + figures(query)
                  + rows.from()
                  + " GROUP BY 1 ORDER BY "
                  + order(group)
                  + " LIMIT :report_limit",
              values);
      truncated = found.size() > query.limit();
      for (Map<String, Object> row : found.subList(0, Math.min(found.size(), query.limit()))) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("key", row.get("k"));
        entry.putAll(read(query, row));
        groups.add(entry);
      }
    }
    body.put("groups", groups);
    body.put("truncated", truncated);
    body.put(
        "totals",
        read(query, jdbc.queryForMap("SELECT " + figures(query) + rows.from(), rows.values())));
    body.put("computedAt", OffsetDateTime.now().toString());
    return body;
  }

  // The order of a key a person reads; an id says nothing, so the people or records with the most
  // rows come first and the limit cuts the fewest.
  private static String order(Group group) {
    String key = key(group);
    return group.people() || group.records() ? "count(*) DESC, " + key : "1 NULLS LAST";
  }

  // The value a group is named by: the stored value, or the month as YYYY-MM (in the business time
  // zone for a moment).
  private static String key(Group group) {
    String column = ident(group.field());
    if (!group.month()) {
      return column;
    }
    String instant =
        group.type() == FieldType.DATE
            ? column
            : column + " AT TIME ZONE '" + BusinessTime.ZONE_ID + "'";
    return "to_char(date_trunc('month', " + instant + "), 'YYYY-MM')";
  }

  // The figures as columns m0, m1, ...; a sum, mean or bound ignores the empty values and is null
  // when a group holds none, and a mean is rounded to four decimals.
  private static String figures(ReportQuery query) {
    List<String> columns = new ArrayList<>();
    for (int i = 0; i < query.metrics().size(); i++) {
      Metric metric = query.metrics().get(i);
      String expression =
          switch (metric.function()) {
            case "count" -> "count(*)";
            case "avg" -> "round(avg(" + ident(metric.field()) + "), 4)";
            default -> metric.function() + "(" + ident(metric.field()) + ")";
          };
      columns.add(expression + " AS m" + i);
    }
    return String.join(", ", columns);
  }

  private static Map<String, Object> read(ReportQuery query, Map<String, Object> row) {
    Map<String, Object> out = new LinkedHashMap<>();
    for (int i = 0; i < query.metrics().size(); i++) {
      out.put(query.metrics().get(i).label(), row.get("m" + i));
    }
    return out;
  }
}
