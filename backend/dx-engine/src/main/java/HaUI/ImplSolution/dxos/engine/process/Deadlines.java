// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.process;

import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Process;
import HaUI.ImplSolution.dxos.model.Model.Span;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.function.Function;
import org.springframework.stereotype.Component;

// The moment a record that starts waiting for a handler is due, when its process counts the
// deadline in a working calendar.
@Component
public class Deadlines {

  private final Clock clock;

  public Deadlines(Clock clock) {
    this.clock = clock;
  }

  // The handle_by of a record: a moment, or the seconds the database adds to its own clock when the
  // process has no calendar.
  public record Handle(Timestamp at, Long seconds) {}

  // The handle_by of a record that waits for a handler in the state, or null when it has none.
  // values reads a field of the record; since is when the record entered the state, null for now.
  public Handle of(
      Model model, Process process, String state, Function<String, Object> values, Instant since) {
    String atField = process.due().at().get(state);
    Instant fixed = atField == null ? null : instant(values.apply(atField));
    if (fixed != null) {
      return new Handle(Timestamp.from(fixed), null);
    }
    String by = process.due().by();
    Span span = process.spanFor(by == null ? null : values.apply(by));
    if (span == null) {
      return null;
    }
    if (process.calendar() == null) {
      return since == null
          ? new Handle(null, span.length().toSeconds())
          : new Handle(Timestamp.from(since.plus(span.length())), null);
    }
    BusinessCalendar calendar = new BusinessCalendar(model.calendars().get(process.calendar()));
    Instant start = since == null ? clock.instant() : since;
    Instant due =
        span.inDays()
            ? calendar.dueInDays(start, span.length().toDays())
            : calendar.due(start, span.length());
    return new Handle(Timestamp.from(due), null);
  }

  private static Instant instant(Object value) {
    if (value instanceof Timestamp stamp) {
      return stamp.toInstant();
    }
    if (value instanceof OffsetDateTime time) {
      return time.toInstant();
    }
    return value instanceof Instant instant ? instant : null;
  }
}
