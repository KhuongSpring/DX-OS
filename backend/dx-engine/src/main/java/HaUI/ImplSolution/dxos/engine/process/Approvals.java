// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.process;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

// The agreements given to an action that several parties must all agree to. They are removed when
// the status of the record changes, and those of other people when what the record holds changes.
public class Approvals {

  public record Given(String action, String party, String by, String name, Instant at) {}

  private final JdbcTemplate jdbc;

  public Approvals(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Given> of(String model, String entity, long id) {
    return jdbc.query(
        "SELECT action, party, approved_by, approved_name, approved_at FROM engine.record_approval "
            + "WHERE model = ? AND entity = ? AND record_id = ? ORDER BY approved_at, party",
        (row, index) ->
            new Given(
                row.getString("action"),
                row.getString("party"),
                row.getString("approved_by"),
                row.getString("approved_name"),
                row.getTimestamp("approved_at").toInstant()),
        model,
        entity,
        id);
  }

  public void add(
      String model, String entity, long id, String action, String party, String by, String name) {
    jdbc.update(
        "INSERT INTO engine.record_approval (model, entity, record_id, action, party, "
            + "approved_by, approved_name) VALUES (?, ?, ?, ?, ?, ?, ?)",
        model,
        entity,
        id,
        action,
        party,
        by,
        name);
  }

  public void clear(String model, String entity, long id) {
    jdbc.update(
        "DELETE FROM engine.record_approval WHERE model = ? AND entity = ? AND record_id = ?",
        model,
        entity,
        id);
  }

  // Removes the agreements given by anyone but this person.
  public void clearOthers(String model, String entity, long id, String person) {
    jdbc.update(
        "DELETE FROM engine.record_approval WHERE model = ? AND entity = ? AND record_id = ? "
            + "AND approved_by <> ?",
        model,
        entity,
        id,
        person);
  }

  // Removes the agreements of the parties named by a field of the record, once the field changes.
  public void clearParties(String model, String entity, long id, List<String> parties) {
    jdbc.update(
        "DELETE FROM engine.record_approval WHERE model = ? AND entity = ? AND record_id = ? "
            + "AND party = ANY (?::text[])",
        model,
        entity,
        id,
        parties.toArray(new String[0]));
  }

  // Removes the agreements of an action given for parties it no longer has.
  public void dropOutside(
      String model, String entity, long id, String action, List<String> parties) {
    jdbc.update(
        "DELETE FROM engine.record_approval WHERE model = ? AND entity = ? AND record_id = ? "
            + "AND action = ? AND NOT (party = ANY (?::text[]))",
        model,
        entity,
        id,
        action,
        parties.toArray(new String[0]));
  }

  public void clearModel(String model) {
    jdbc.update("DELETE FROM engine.record_approval WHERE model = ?", model);
  }
}
