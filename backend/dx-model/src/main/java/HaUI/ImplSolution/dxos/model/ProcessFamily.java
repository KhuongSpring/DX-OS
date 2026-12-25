// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// The states of a record, the actions between them and who may take them. A family is a ready made
// shape a model can start from; a model can also declare its own, and the process of an entity
// carries the one it ends up with. The steps of a family are a BPMN file named after it.
public record ProcessFamily(String name, String initial, List<State> states, List<Action> actions) {

  // Who may take an action: the role that handles the record, or the user who submitted it.
  public enum Actor {
    HANDLER,
    OWNER
  }

  // A record in a terminal state can no longer change.
  public record State(String name, String label, boolean terminal) {}

  // What decides whether an action can be taken or a field is required: one comparison of a field
  // with a value, or comparisons joined by and, or and not. The operator of a comparison is one of
  // ==, !=, <, <=, > and >=, kept as written so that a client compares by the same words. The value
  // is a number for a number field and text otherwise, a date as 2026-01-31. Equality works on any
  // field the parser allows, ordering only on numbers and dates; a field without a value never
  // meets a comparison, so not turns that into true.
  public sealed interface Condition permits Comparison, Group {

    List<String> OPERATORS = List.of("==", "!=", "<=", ">=", "<", ">");

    static boolean ordering(String op) {
      return !"==".equals(op) && !"!=".equals(op);
    }

    // Whether the record, a map from field name to value, meets the condition.
    boolean test(Map<String, Object> record);

    // The names of the fields the condition reads.
    Set<String> fields();

    // The condition as it is written in a model file, with the value of a comparison in quotes
    // when it is part of a larger condition and would not read back otherwise.
    String text(boolean quoted);

    default String text() {
      return text(false);
    }
  }

  // The value of a comparison that is another field of the same record, as in ends >= starts.
  public record FieldRef(String field) {}

  public record Comparison(String field, String op, Object value) implements Condition {

    // Whether the value a record holds in the field meets the comparison.
    public boolean test(Object actual) {
      if (actual == null || value instanceof FieldRef) {
        return false;
      }
      if (value instanceof BigDecimal expected) {
        try {
          return compare(new BigDecimal(actual.toString()).compareTo(expected));
        } catch (NumberFormatException notNumber) {
          return false;
        }
      }
      if (Condition.ordering(op) && value instanceof String expected) {
        try {
          return compare(LocalDate.parse(actual.toString()).compareTo(LocalDate.parse(expected)));
        } catch (DateTimeParseException notDate) {
          return false;
        }
      }
      return compare(actual.toString().equals(value) ? 0 : 1);
    }

    // Two fields of the record: a number or a date on each side; one without a value never meets
    // the comparison.
    private boolean testFields(Object actual, Object other) {
      if (actual == null || other == null) {
        return false;
      }
      try {
        return compare(
            new BigDecimal(actual.toString()).compareTo(new BigDecimal(other.toString())));
      } catch (NumberFormatException notNumber) {
        try {
          return compare(
              LocalDate.parse(actual.toString()).compareTo(LocalDate.parse(other.toString())));
        } catch (DateTimeParseException notDate) {
          return false;
        }
      }
    }

    @Override
    public boolean test(Map<String, Object> record) {
      return value instanceof FieldRef ref
          ? testFields(record.get(field), record.get(ref.field()))
          : test(record.get(field));
    }

    @Override
    public Set<String> fields() {
      return value instanceof FieldRef ref
          ? new java.util.LinkedHashSet<>(List.of(field, ref.field()))
          : Set.of(field);
    }

    private boolean compare(int order) {
      return switch (op) {
        case "==" -> order == 0;
        case "!=" -> order != 0;
        case "<" -> order < 0;
        case "<=" -> order <= 0;
        case ">" -> order > 0;
        case ">=" -> order >= 0;
        default -> false;
      };
    }

    @Override
    public String text(boolean quoted) {
      String shown =
          value instanceof BigDecimal number
              ? number.toPlainString()
              : value instanceof FieldRef ref ? ref.field() : String.valueOf(value);
      if (quoted && value instanceof String && needsQuotes(shown)) {
        shown = "\"" + shown + "\"";
      }
      return field + " " + op + " " + shown;
    }

    private static boolean needsQuotes(String shown) {
      return shown.isEmpty()
          || shown.matches(".*[\\s()\"'].*")
          || "and".equals(shown)
          || "or".equals(shown)
          || "not".equals(shown);
    }
  }

  // Conditions joined by "and" or "or", or one condition negated by "not".
  public record Group(String op, List<Condition> conditions) implements Condition {

    public static final List<String> OPERATORS = List.of("and", "or", "not");

    @Override
    public boolean test(Map<String, Object> record) {
      return switch (op) {
        case "and" -> conditions.stream().allMatch(condition -> condition.test(record));
        case "or" -> conditions.stream().anyMatch(condition -> condition.test(record));
        default -> !conditions.get(0).test(record);
      };
    }

    @Override
    public Set<String> fields() {
      Set<String> names = new java.util.LinkedHashSet<>();
      conditions.forEach(condition -> names.addAll(condition.fields()));
      return names;
    }

    @Override
    public String text(boolean quoted) {
      if ("not".equals(op)) {
        Condition inner = conditions.get(0);
        return "not "
            + (inner instanceof Group group && !"not".equals(group.op)
                ? "(" + inner.text(true) + ")"
                : inner.text(true));
      }
      return conditions.stream()
          .map(
              condition ->
                  "and".equals(op) && isOr(condition)
                      ? "(" + condition.text(true) + ")"
                      : condition.text(true))
          .collect(java.util.stream.Collectors.joining(" " + op + " "));
    }

    private static boolean isOr(Condition condition) {
      return condition instanceof Group group && "or".equals(group.op);
    }
  }

  // An action moves a record out of one of the states in "from" into the state "to". A handler
  // action needs a note when the owner must learn why. Roles, when not empty, are the roles that
  // may take a handler action instead of the handler roles of the process. Require names the
  // fields that must hold a value before the action can be taken. When, if given, is a comparison
  // of one field of the record that must hold before the action can be taken. Check, if given,
  // names
  // the webhook target that is asked before the action is taken and can refuse it. ByField, if
  // given, names a user field of the record: only the person in it takes the action, and every
  // holder of the roles when it is empty or the person does not hold them. Approvals, if not
  // empty, lists the parties that must all agree before the record moves, each a role name or
  // "field:" and the name of a user field; every party agrees through this same action.
  public record Action(
      String name,
      String label,
      List<String> from,
      String to,
      Actor by,
      boolean needsNote,
      List<String> roles,
      List<String> require,
      Condition when,
      String check,
      String byField,
      List<String> approvals) {

    public Action(
        String name, String label, List<String> from, String to, Actor by, boolean needsNote) {
      this(name, label, from, to, by, needsNote, List.of(), List.of(), null, null);
    }

    public Action(
        String name,
        String label,
        List<String> from,
        String to,
        Actor by,
        boolean needsNote,
        List<String> roles,
        List<String> require,
        Condition when,
        String check) {
      this(name, label, from, to, by, needsNote, roles, require, when, check, null, List.of());
    }

    // The start of a party of an approval that is the user of a field of the record.
    public static final String FIELD_PARTY = "field:";

    public static boolean isFieldParty(String party) {
      return party.startsWith(FIELD_PARTY);
    }

    public static String fieldOf(String party) {
      return party.substring(FIELD_PARTY.length());
    }

    public boolean allowedIn(String state) {
      return from.contains(state);
    }
  }

  public static final String WITHDRAW = "withdraw";
  public static final String WITHDRAWN_STATE = "withdrawn";

  public static final State WITHDRAWN = new State(WITHDRAWN_STATE, "Đã rút lại", true);
  public static final String WITHDRAW_LABEL = "Rút lại";

  private static final Map<String, ProcessFamily> ALL =
      Map.of(
          "approval",
          new ProcessFamily(
              "approval",
              "submitted",
              List.of(
                  new State("submitted", "Chờ xử lý", false),
                  new State("returned", "Cần bổ sung", false),
                  new State("approved", "Đã duyệt", true),
                  new State("rejected", "Từ chối", true),
                  WITHDRAWN),
              List.of(
                  new Action(
                      "approve", "Duyệt", List.of("submitted"), "approved", Actor.HANDLER, false),
                  new Action(
                      "reject", "Từ chối", List.of("submitted"), "rejected", Actor.HANDLER, true),
                  new Action(
                      "return",
                      "Yêu cầu bổ sung",
                      List.of("submitted"),
                      "returned",
                      Actor.HANDLER,
                      true),
                  new Action(
                      "resubmit", "Nộp lại", List.of("returned"), "submitted", Actor.OWNER, false),
                  new Action(
                      WITHDRAW,
                      WITHDRAW_LABEL,
                      List.of("submitted", "returned"),
                      WITHDRAWN_STATE,
                      Actor.OWNER,
                      false))),
          "work_item",
          new ProcessFamily(
              "work_item",
              "submitted",
              List.of(
                  new State("submitted", "Mới", false),
                  new State("in_progress", "Đang xử lý", false),
                  new State("resolved", "Đã xử lý xong", false),
                  new State("closed", "Đã đóng", true),
                  new State("rejected", "Từ chối", true),
                  WITHDRAWN),
              List.of(
                  new Action(
                      "start",
                      "Nhận xử lý",
                      List.of("submitted"),
                      "in_progress",
                      Actor.HANDLER,
                      false),
                  new Action(
                      "resolve",
                      "Xử lý xong",
                      List.of("in_progress"),
                      "resolved",
                      Actor.HANDLER,
                      false),
                  new Action(
                      "reject",
                      "Từ chối",
                      List.of("submitted", "in_progress"),
                      "rejected",
                      Actor.HANDLER,
                      true),
                  new Action(
                      "confirm",
                      "Xác nhận xong",
                      List.of("resolved"),
                      "closed",
                      Actor.OWNER,
                      false),
                  new Action(
                      "reopen", "Mở lại", List.of("resolved"), "in_progress", Actor.OWNER, true),
                  new Action(
                      WITHDRAW,
                      WITHDRAW_LABEL,
                      List.of("submitted", "in_progress", "resolved"),
                      WITHDRAWN_STATE,
                      Actor.OWNER,
                      false))),
          "reservation",
          new ProcessFamily(
              "reservation",
              "requested",
              List.of(
                  new State("requested", "Chờ xác nhận", false),
                  new State("confirmed", "Đã xác nhận", false),
                  new State("in_use", "Đang sử dụng", false),
                  new State("completed", "Đã hoàn tất", true),
                  new State("rejected", "Từ chối", true),
                  new State("no_show", "Vắng mặt", true),
                  WITHDRAWN),
              List.of(
                  new Action(
                      "confirm",
                      "Xác nhận",
                      List.of("requested"),
                      "confirmed",
                      Actor.HANDLER,
                      false),
                  new Action(
                      "reject", "Từ chối", List.of("requested"), "rejected", Actor.HANDLER, true),
                  new Action(
                      "start",
                      "Bắt đầu sử dụng",
                      List.of("confirmed"),
                      "in_use",
                      Actor.HANDLER,
                      false),
                  new Action(
                      "no_show", "Vắng mặt", List.of("confirmed"), "no_show", Actor.HANDLER, false),
                  new Action(
                      "complete", "Hoàn tất", List.of("in_use"), "completed", Actor.HANDLER, false),
                  new Action(
                      WITHDRAW,
                      WITHDRAW_LABEL,
                      List.of("requested", "confirmed"),
                      WITHDRAWN_STATE,
                      Actor.OWNER,
                      false))));

  // The action a work_item record that waits for its owner is closed with when auto_close is given
  // as a time only. A family not listed has no such default.
  private static final Map<String, String> AUTO_CLOSE_ACTION = Map.of("work_item", "confirm");

  public static Optional<String> defaultAutoCloseAction(String familyName) {
    return Optional.ofNullable(AUTO_CLOSE_ACTION.get(familyName));
  }

  // The action of a family that makes its taker the holder of a record nobody holds.
  private static final Map<String, String> TAKING_ACTION = Map.of("work_item", "start");

  public boolean takes(Action action) {
    return action.by() == Actor.HANDLER
        && action.approvals().isEmpty()
        && action.name().equals(TAKING_ACTION.get(name));
  }

  // The state of a family that says a booked time passed without its person.
  private static final Map<String, String> MISSED_STATE = Map.of("reservation", "no_show");

  // Whether the action is taken only once the time the record books has started.
  public boolean waitsForStart(Action action) {
    return action.to().equals(MISSED_STATE.get(name));
  }

  // The handler actions a record can still meet from a state on, those its holder has to take.
  public List<Action> handlerActionsFrom(String state) {
    Set<String> reached = new java.util.HashSet<>(Set.of(state));
    boolean grew = true;
    while (grew) {
      grew = false;
      for (Action action : actions) {
        if (!Collections.disjoint(action.from(), reached)) {
          grew |= reached.add(action.to());
        }
      }
    }
    return actions.stream()
        .filter(action -> action.by() == Actor.HANDLER && action.approvals().isEmpty())
        .filter(action -> !Collections.disjoint(action.from(), reached))
        .toList();
  }

  public static Optional<ProcessFamily> find(String name) {
    return Optional.ofNullable(ALL.get(name));
  }

  public static Set<String> names() {
    return new java.util.TreeSet<>(ALL.keySet());
  }

  public Optional<Action> action(String actionName) {
    return actions.stream().filter(action -> action.name().equals(actionName)).findFirst();
  }

  // These steps with what applies at once to every record taken from the latest definition: the
  // labels, the roles of an action, the fields and the note it needs, and the webhook it asks.
  // An action or state the latest definition no longer has keeps what it had.
  public ProcessFamily withAtOnceFrom(ProcessFamily latest) {
    List<State> nextStates =
        states.stream()
            .map(
                state ->
                    latest.states.stream()
                        .filter(other -> other.name().equals(state.name()))
                        .findFirst()
                        .map(other -> new State(state.name(), other.label(), state.terminal()))
                        .orElse(state))
            .toList();
    List<Action> nextActions =
        actions.stream()
            .map(
                action ->
                    latest
                        .action(action.name())
                        .map(
                            other -> {
                              // A person named in a field, or several parties, is for the handler
                              // only; an action of the owner keeps what it had.
                              boolean handled = action.by() == Actor.HANDLER;
                              return new Action(
                                  action.name(),
                                  other.label(),
                                  action.from(),
                                  action.to(),
                                  action.by(),
                                  other.needsNote(),
                                  other.roles(),
                                  other.require(),
                                  action.when(),
                                  other.check(),
                                  handled ? other.byField() : action.byField(),
                                  handled ? other.approvals() : action.approvals());
                            })
                        .orElse(action))
            .toList();
    return new ProcessFamily(name, initial, nextStates, nextActions);
  }

  public boolean isTerminal(String stateName) {
    return states.stream().anyMatch(state -> state.name().equals(stateName) && state.terminal());
  }

  // Whether two definitions run the same steps. Labels, who may take an action and the fields it
  // requires are checked outside the steps, and withdrawing ends the process from outside, so none
  // of them change the steps. The condition of an action decides where a record may go, so it does.
  public boolean sameFlowAs(ProcessFamily other) {
    return initial.equals(other.initial)
        && flowStates().equals(other.flowStates())
        && flowActions().equals(other.flowActions());
  }

  private List<String> flowStates() {
    return states.stream()
        .filter(state -> !WITHDRAWN_STATE.equals(state.name()))
        .map(state -> state.name() + (state.terminal() ? "!" : ""))
        .toList();
  }

  private List<String> flowActions() {
    return actions.stream()
        .filter(action -> !WITHDRAW.equals(action.name()))
        .map(
            action ->
                action.name()
                    + ":"
                    + String.join(",", action.from())
                    + ">"
                    + action.to()
                    + ":"
                    + action.by()
                    + (action.when() == null ? "" : "?" + action.when().text()))
        .toList();
  }

  // Whether a handler can act on a record in this state, which is when its deadline runs.
  public boolean awaitsHandler(String stateName) {
    return actions.stream()
        .anyMatch(action -> action.by() == Actor.HANDLER && action.allowedIn(stateName));
  }
}
