#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
# The model commands of dxos: plan, apply, lint, conformance and model.
# Sourced by dxos, which provides DEPLOY_DIR, die, env_value, compose, from_caller, api, pretty, json_field and set_project.

# Prints the plan in an API answer as text. The apply hint names the file, or runs the command given as the third
# argument. Fails, printing nothing, when jq is missing or the answer is no plan.
plan_text() {
  command -v jq >/dev/null 2>&1 || return 1
  jq -er --arg apply "${3:-dxos apply $2}" '
    def kinds: {
      ADD_ROLE: "Add role", ADD_UNIT: "Add unit", ADD_ENTITY: "Add entity", DROP_ENTITY: "Drop entity",
      ADD_FIELD: "Add field", DROP_FIELD: "Drop field", RENAME_FIELD: "Rename field",
      ADD_REQUIRED: "Make input required", DROP_REQUIRED: "Make input optional",
      ADD_UNIQUE: "Require unique values", DROP_UNIQUE: "Allow repeated values",
      CHANGE_OPTIONS: "Change the choices", CHANGE_LABEL: "Change the label", CHANGE_DEFAULT: "Change the default value",
      ADD_UNIQUE_KEY: "Require unique values across fields", DROP_UNIQUE_KEY: "Remove the unique key across fields",
      CHANGE_MIN: "Change the minimum value", DROP_MIN: "Remove the minimum value",
      CHANGE_MAX: "Change the maximum value", DROP_MAX: "Remove the maximum value",
      CHANGE_FILLED_BY: "Change the roles that fill the field", DROP_FILLED_BY: "Let every writing role fill the field",
      CHANGE_FROM_MY_UNITS: "Take only units of the writer", DROP_FROM_MY_UNITS: "Take any unit again",
      CHANGE_FORMAT: "Change the code format", CHANGE_PATTERN: "Change the text pattern", DROP_PATTERN: "Remove the text pattern",
      CHANGE_REQUIRED_WHEN: "Change the condition for required input", DROP_REQUIRED_WHEN: "Remove the condition for required input",
      CHANGE_VALID_WHEN: "Change the valid-when condition", DROP_VALID_WHEN: "Remove the valid-when condition",
      CHANGE_FORMULA: "Change the formula", DROP_FORMULA: "Remove the formula",
      CHANGE_ROLLUP: "Change the roll-up from the lines", DROP_ROLLUP: "Remove the roll-up from the lines",
      CHANGE_COPY: "Change where the value is copied from", DROP_COPY: "Remove the copied value",
      CHANGE_UI: "Change how the entity is displayed", CHANGE_DOCUMENTS: "Change the printable documents",
      CHANGE_AI_TASKS: "Change the assistant tasks",
      OPEN_AGENTS: "Let people'"'"'s agents read", CLOSE_AGENTS: "Stop people'"'"'s agents from reading",
      GRANT_ACCESS: "Grant access to a role", REVOKE_ACCESS: "Revoke the access of a role",
      WIDEN_ACCESS: "Widen access", NARROW_ACCESS: "Narrow access", CHANGE_ACCESS: "Change access",
      CHANGE_OWNER_VIA: "Change the owner taken from the parent record",
      CHANGE_AFTER_CLOSE: "Change whether records are added after the parent is closed",
      DROP_ROLE: "Drop role", DROP_UNIT: "Drop unit",
      SHARE_UNIT: "Use a unit shared with another model", UNIT_LABEL_KEPT: "Keep the label the unit already has",
      ADD_PROCESS: "Add process", DROP_PROCESS: "Drop process", CHANGE_HANDLER: "Change the handler role",
      CHANGE_EDITABLE_IN: "Change the states in which the submitter edits a record",
      CHANGE_FLOW: "Change states or actions", CHANGE_ACTIONS: "Change the label, role or required fields of an action",
      CHANGE_SELF_DECISION: "Change who may decide on own records", CHANGE_COMPLETION: "Change the completion action",
      CHANGE_BOOKING: "Change the booking block", CHANGE_DEADLINE: "Change the deadline", CHANGE_CALENDAR: "Change the working calendar",
      CHANGE_ESCALATION: "Change the escalation levels", CHANGE_AUTO_CLOSE: "Change the time before a record closes itself",
      REPAIR_SCHEMA: "Repair the table structure", REPAIR_CLIENT: "Recreate the client in Keycloak",
      REPAIR_ROLE: "Recreate the role in Keycloak", REPAIR_UNIT: "Recreate the unit group in Keycloak"
    };
    def rules: {
      REQUIRED: "required", NEW_REQUIRED: "new field that is required", REQUIRED_WHEN: "required under a condition", VALID_WHEN: "breaks the valid-when condition",
      UNIQUE: "must be unique", UNIQUE_KEY: "must be unique together", OPTIONS: "accepts only the new choices", ELEMENTS: "accepts only the new choices",
      MIN: "minimum value", MAX: "maximum value", PATTERN: "text pattern"
    };
    def levels: {
      SAFE: "can be applied now, no data moves",
      MIGRATION: "existing data is moved to the new structure",
      LOSS: "some data will be deleted, back it up with deploy/backup.sh first"
    };
    def target: [.entity, .field] | map(select(. != null)) | join(".");
    def change:
      "  " + ((.level + "         ")[0:9]) + " " + (kinds[.kind] // .kind)
      + (if target != "" then ": " + target + (if (.detail // "") != "" then " (" + .detail + ")" else "" end)
         elif (.detail // "") != "" then ": " + .detail else "" end);
    def places: {
      field: "field", action: "action", role: "role", unit: "unit", screen: "screens of", document: "printed document",
      assistant: "assistant task", deadline: "deadline of", booking: "booking of", completion: "group change at",
      process: "process of", submitter: "submitter of", lines: "lines of", unique: "unique rule of",
      owner: "access taken from the parent of", change: "change of"
    };
    def effect: "  " + (places[.target] // .target) + " " + ([.entity, .name] | map(select(. != null)) | join("."))
      + " <- " + (kinds[.change] // .change) + (if (.source // "") != "" then ": " + .source else "" end)
      + (if (.via // "") != "" then " via " + (.via | ltrimstr("entities.")) else "" end);
    def reached($level; $title): [(.affected // [])[] | select(.level == $level)]
      | if length > 0 then "", $title, (.[] | effect) else empty end;
    def outside: {
      webhook: "the webhook target ", check: "the check target ", app: "the application ",
      apps: "the applications, which could not be listed",
      unit: "another model that shares the unit ", outside: "work done outside DX-OS",
      failed: "anything, because the effects could not be worked out"
    };
    def broken: "  " + target + ": " + (rules[.rule] // .rule) + ", \(.rows) rows"
      + (if (.sample | length) > 0 then ", ids " + (.sample | map(tostring) | join(", ")) else "" end);
    if (.data | type) == "array" then (.message // "The model file has problems:"), (.data[] | "  " + tostring)
    else .data | select(.changes != null) | . as $p
    | ($p.version | tostring) as $v
    | (if $p.action == "create" then "Model \($p.model): new, created as version \($v)"
       elif $p.action == "change" then "Model \($p.model): version \($p.fromVersion) -> \($v)"
       elif $p.action == "repair" then "Model \($p.model): the file is unchanged, but tables or Keycloak entries drifted from it; applying repairs them and keeps version \($p.fromVersion)"
       elif $p.action == "rejected" then "Model \($p.model): the plan is refused, nothing can be applied"
       else "Model \($p.model): the running model already equals this file, nothing to apply" end),
      (if $p.action == "unchanged" then empty else "Level: \($p.level), \(levels[$p.level] // "")" end),
      (if ($p.changes | length) > 0 then "", "Changes (\($p.changes | length)):", ($p.changes[] | change) else empty end),
      (if ($p.openRecords | length) > 0 then "", "Records in progress: " + ($p.openRecords | to_entries | map("\(.key) \(.value)") | join(", ")) else empty end),
      (if ($p.impacts | length) > 0 then "", "Actions that will refuse waiting records until they are filled in:",
         ($p.impacts[] | "  \(.entity).\(.action) needs \(.fields | join(", ")): \(.rows) records in \(.states | join(", ")) lack it") else empty end),
      ($p | reached("REVIEW"; "To read again, a decision or a right is different:")),
      ($p | reached("NOTICE"; "Good to know:")),
      ($p | reached("UNRATED"; "Not ranked yet:")),
      (if (($p.unseen // []) | length) > 0 then "", "Not seen: " + ([$p.unseen[] | (outside[.kind] // .kind) + (.name // "")] | join("; ")) else empty end),
      (if ($p.violations | length) > 0 then "", "Existing data that breaks a rule of the model:", ($p.violations[] | broken) else empty end),
      (if ($p.closedRows | length) > 0 then "", "Closed records that do not meet a rule of the model and keep their values:", ($p.closedRows[] | broken) else empty end),
      (if ($p.rejections | length) > 0 then "", "Refused:", ($p.rejections[] | "  " + .) else empty end),
      (if ($p.questions | length) > 0 then "", "To confirm:", ($p.questions[] | "  " + .) else empty end),
      (if ($p.statements | length) > 0 then "", "SQL statements: \($p.statements | length) (dxos plan --json lists them)" else empty end),
      (if $p.action != "rejected" and $p.action != "unchanged" and $p.level != "SAFE"
         then "", "To apply: \($apply) --accept \($p.level)" else empty end)
    end
  ' <<<"$1" 2>/dev/null
}

# Prints an apply answer as text: the model, its new version and the steps that ran. Fails, printing nothing,
# when jq is missing or the answer holds no applied version.
applied_text() {
  command -v jq >/dev/null 2>&1 || return 1
  jq -er '
    def kinds: {
      RENAME_FIELD: "Rename field", CHANGE_SCHEMA: "Change the tables", FILL_CODES: "Fill in record codes", RECALCULATE: "Recalculate calculated fields",
      DROP_FILES: "Delete the attached files", ENSURE_CLIENT: "Make sure the client exists",
      ENSURE_ROLE: "Make sure the role exists", ENSURE_UNIT: "Make sure the unit exists",
      DEPLOY_PROCESS: "Deploy the process", SAVE_VERSION: "Save the model version",
      UNDEPLOY_PROCESS: "Remove the process", DROP_SCHEMA: "Drop the schema", DROP_CLIENT: "Delete the client"
    };
    .data | select(.version != null) | (.steps // []) as $steps
    | "Applied model \(.model): version \(.version)",
      "Steps (\($steps | length)):",
      ($steps[] | "  " + (kinds[.kind] // .kind)
        + (if (.target // "") == "" then "" else ": " + .target end))
  ' <<<"$1" 2>/dev/null
}

# Prints the message of a refused apply, and its lines when the answer lists them. Fails when jq is missing.
apply_error_text() {
  command -v jq >/dev/null 2>&1 || return 1
  jq -er '
    select((.message | type) == "string" and .message != "")
    | "dxos: " + (.message | gsub("[\r\n]+"; " ")),
      (if (.data | type) == "array" then .data[] | "  " + tostring else empty end)
  ' <<<"$1" 2>/dev/null
}

# Prints a plan answer as text, or as JSON when asked, when jq is missing or when the answer is no plan.
print_plan() {
  local text
  if [[ "${3:-}" != json ]] && text="$(plan_text "$1" "$2")"; then
    printf '%s\n' "$text"
  else
    pretty "$1"
  fi
}

model_file_arg() {
  [[ -n "${1:-}" ]] || die "usage: dxos $2 <model-file>"
  [[ -f "$1" && -r "$1" ]] || die "model file not found or not readable: $1"
}

# Prints the plan; exit code 1 when the plan is refused or the API says no. With --check the exit code is
# 0 when the running model equals the file and 2 when the plan has changes.
cmd_plan() {
  local check=false form=text file=""
  while (( $# )); do
    case "$1" in
      --check) check=true; shift ;;
      --json) form=json; shift ;;
      -*) die "unknown option: $1" ;;
      *) [[ -z "$file" ]] || die "usage: dxos plan [--check] [--json] <model-file>"; file="$1"; shift ;;
    esac
  done
  [[ -n "$file" ]] || die "usage: dxos plan [--check] [--json] <model-file>"
  file="$(from_caller "$file")"
  model_file_arg "$file" plan
  api POST /models/plan "$file"
  print_plan "$API_BODY" "$file" "$form"
  [[ "$API_STATUS" == 200 && "$(json_field action "$API_BODY")" != rejected ]] || return 1
  if $check && [[ "$(json_field action "$API_BODY")" != unchanged ]]; then return 2; fi
  return 0
}

# Plans, then applies with the version of that plan as base. The level is never raised on its own:
# Keeps a scenario with the running version of a model: save_scenario <model> <scenario-file>.
save_scenario() {
  api PUT "/models/$1/scenario" "$(from_caller "$2")"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY" >&2; return 1; fi
  echo "$1: the scenario is kept with the running version"
}

# a plan above SAFE is refused unless --accept names its level.
cmd_apply() {
  local file="" accept="" form=text query text scenario=""
  while (( $# )); do
    case "$1" in
      --accept) accept="${2:?--accept needs SAFE, MIGRATION or LOSS}"; shift 2 ;;
      --accept=*) accept="${1#--accept=}"; shift ;;
      --scenario) scenario="${2:?--scenario needs a scenario file}"; shift 2 ;;
      --scenario=*) scenario="${1#--scenario=}"; shift ;;
      --json) form=json; shift ;;
      -*) die "unknown option: $1" ;;
      *) [[ -z "$file" ]] || die "usage: dxos apply <model-file> [--accept SAFE|MIGRATION|LOSS] [--scenario FILE] [--json]"; file="$1"; shift ;;
    esac
  done
  [[ -z "$file" ]] || file="$(from_caller "$file")"
  model_file_arg "$file" apply
  if [[ -n "$scenario" ]]; then
    cmd_model_test "$file" "$scenario" || die "the scenario failed; nothing was applied"
  fi
  [[ -z "$accept" || "$accept" =~ ^(SAFE|MIGRATION|LOSS)$ ]] || die "--accept takes SAFE, MIGRATION or LOSS"
  api POST /models/plan "$file"
  if [[ "$API_STATUS" != 200 ]]; then print_plan "$API_BODY" "$file" "$form"; return 1; fi
  case "$(json_field action "$API_BODY")" in
    unchanged)
      echo "Nothing to apply: the model runs this file already."
      [[ -z "$scenario" ]] || save_scenario "$(json_field model "$API_BODY")" "$scenario"
      return ;;
    rejected) print_plan "$API_BODY" "$file" "$form"; echo "dxos: the plan is refused; nothing was applied" >&2; return 1 ;;
  esac
  query="base=$(json_field fromVersion "$API_BODY")"
  [[ -n "$accept" ]] && query="$query&accept=$accept"
  api POST "/models/apply?$query" "$file"
  if [[ "$API_STATUS" != 200 ]]; then
    if [[ "$form" != json ]] && text="$(apply_error_text "$API_BODY")"; then
      printf '%s\n' "$text" >&2
    else
      pretty "$API_BODY"
    fi
    return 1
  fi
  local model; model="$(json_field model "$API_BODY")"
  if [[ "$form" != json ]] && text="$(applied_text "$API_BODY")"; then
    printf '%s\n' "$text"
  else
    pretty "$API_BODY"
  fi
  [[ -z "$scenario" ]] || save_scenario "$model" "$scenario"
}

# Checks model files with the reader of the backend; nothing runs on the stack and no file is changed. With
# DXOS_LINT_JAR (the dxos-lint.jar of a release) it runs on the local Java, otherwise in the backend image.
cmd_lint() {
  local jar="${DXOS_LINT_JAR:-}" image="" arg file code=0 status
  (( $# )) || die "usage: dxos lint <model-file>..."
  if [[ -n "$jar" ]]; then
    [[ -f "$jar" ]] || die "DXOS_LINT_JAR is not a file: $jar"
    command -v java > /dev/null || die "Java 21 or newer is needed to run $jar"
    java -jar "$jar" "$@"
    return
  fi
  [[ -f "$DEPLOY_DIR/.env" ]] || die "no deploy/.env to name the backend image: set DXOS_LINT_JAR to the dxos-lint.jar of a release"
  command -v docker > /dev/null || die "Docker or DXOS_LINT_JAR (the dxos-lint.jar of a release, with Java 21) is needed"
  image="$(env_value DXOS_IMAGE_PREFIX)"
  image="${image:-dxos}-backend:$(env_value DXOS_IMAGE_TAG)"
  [[ "$image" == *: ]] && image="${image}local"
  for arg in "$@"; do
    file="$(from_caller "$arg")"
    [[ -f "$file" && -r "$file" ]] || { echo "dxos: model file not found or not readable: $arg" >&2; code=2; continue; }
    status=0
    docker run --rm -i --network none --read-only --tmpfs /tmp --cap-drop ALL --entrypoint java "$image" \
      -jar /opt/dxos/dxos-lint.jar --name "$arg" - < "$file" || status=$?
    (( status <= code )) || code=$status
  done
  return "$code"
}

# Runs the barrier checks of the core (e2e/api/check_conformance.py) for a model that is applied on this stack.
# They sign in as test users of the model, so the command creates the client dxos-check and those users in Keycloak.
cmd_conformance() {
  local model="" allow=false host port
  while (( $# )); do
    case "$1" in
      --allow-test-users) allow=true; shift ;;
      -*) die "unknown option: $1" ;;
      *) [[ -z "$model" ]] || die "usage: dxos conformance <model> [--allow-test-users]"; model="$1"; shift ;;
    esac
  done
  [[ -n "$model" ]] || die "usage: dxos conformance <model> [--allow-test-users]"
  command -v python3 > /dev/null || die "python3 is required"
  host="$(env_value PUBLIC_HOST)"
  case "${host:-localhost}" in
    localhost|127.0.0.1|::1) ;;
    *) $allow || die "this stack is reached at $host: conformance creates the client dxos-check and test users in its Keycloak; run it with --allow-test-users to do so" ;;
  esac
  [[ "$(env_value KEYCLOAK_ADMIN_CONSOLE)" == true ]] \
    || die "conformance reaches the Keycloak Admin API through the gateway: set KEYCLOAK_ADMIN_CONSOLE=true in deploy/.env, then run docker compose up -d apisix-config and docker compose restart apisix"
  port="$(env_value APISIX_HOST_PORT)"
  DXOS_ENV_FILE="$DEPLOY_DIR/.env" DXOS_BASE_URL="http://localhost:${port##*:}" \
    python3 "$DEPLOY_DIR/../e2e/api/check_conformance.py" "$model"
}

# Shows the complete format upgrade before an optional atomic replacement of the model file.
cmd_model_upgrade() (
  local write=false file="" target dir work upgraded diff_status=0
  while (( $# )); do
    case "$1" in
      --write) write=true; shift ;;
      -*) die "unknown option: $1" ;;
      *) [[ -z "$file" ]] || die "usage: dxos model upgrade [--write] <model-file>"; file="$1"; shift ;;
    esac
  done
  [[ -n "$file" ]] || die "usage: dxos model upgrade [--write] <model-file>"
  file="$(from_caller "$file")"
  model_file_arg "$file" "model upgrade"
  api POST /models/upgrade "$file"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi

  # A symlinked model file is upgraded where it points; the link stays.
  target="$(readlink -f -- "$file")"
  dir="$(dirname "$target")"
  work="$(mktemp -d "$dir/.dxos-model-upgrade.XXXXXX")"
  trap 'rm -rf "$work"' EXIT
  upgraded="$work/upgraded.yaml"
  if command -v jq >/dev/null 2>&1; then
    jq -ej '.data.content' <<<"$API_BODY" >"$upgraded"
  elif command -v python3 >/dev/null 2>&1; then
    python3 -c 'import json, sys; sys.stdout.write(json.load(sys.stdin)["data"]["content"])' \
      <<<"$API_BODY" >"$upgraded"
  else
    die "jq or python3 is required to read the upgraded model"
  fi

  if cmp -s -- "$file" "$upgraded"; then
    echo "The model already uses format $(json_field toFormat "$API_BODY")."
    return 0
  fi
  diff -u --label "$file" --label "$file (upgraded)" -- "$file" "$upgraded" || diff_status=$?
  (( diff_status == 1 )) || die "could not compare the upgraded model"
  if [[ "$write" != true ]]; then
    echo "Preview only; run with --write to replace the file."
    return 0
  fi
  chmod --reference="$target" "$upgraded"
  chown --reference="$target" "$upgraded" 2>/dev/null \
    || echo "Warning: the owner and group of $file could not be kept." >&2
  sync -- "$upgraded" 2>/dev/null || true
  mv -f -- "$upgraded" "$target"
  sync -- "$dir" 2>/dev/null || true
  echo "Upgraded $file atomically."
)

# Prints the file that results from the extends key; a file without extends is printed as it is.
cmd_model_merge() {
  local file
  (( $# == 1 )) || die "usage: dxos model merge <model-file>"
  file="$(from_caller "$1")"
  model_file_arg "$file" "model merge"
  api POST /models/merge "$file"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  [[ "$(json_field template "$API_BODY")" != null ]] || echo "The file does not extend a template." >&2
  if command -v jq >/dev/null 2>&1; then
    jq -ej '.data.content' <<<"$API_BODY"
  elif command -v python3 >/dev/null 2>&1; then
    python3 -c 'import json, sys; sys.stdout.write(json.load(sys.stdin)["data"]["content"])' <<<"$API_BODY"
  else
    die "jq or python3 is required to read the merged model"
  fi
}

# The drafts of the answer of the list, one line each; control characters of free text are blanked.
drafts_text() {
  command -v jq >/dev/null 2>&1 || return 1
  jq -er '
    def plain: tostring | gsub("[[:cntrl:]]"; " ");
    .data | select(.items != null)
    | if (.items | length) == 0 then "No draft."
      else (.items[] | "\(.id)  \(.model)  \(.status)\(if .stale then ", out of date" else "" end)  revision \(.revision)  from \(.source), \(.updatedByName // "-" | plain)"),
        (if .totalElements > (.items | length) then "\(.totalElements - (.items | length)) older drafts are not listed" else empty end)
      end
  ' <<<"$1" 2>/dev/null
}

# What a draft is, from the answer that reads it.
draft_text() {
  jq -er '
    def plain: tostring | gsub("[[:cntrl:]]"; " ");
    .data | select(.content != null)
    | "Draft \(.id) of model \(.model): \(.status), revision \(.revision), from \(.source), saved by \(.updatedByName // "-" | plain)",
      (if .request != null then "Asked for: \(.request | plain)" else empty end),
      "Written on version \(.baseVersion); the model runs version \(.currentVersion)\(if .stale then ": the draft is out of date and cannot be applied" else "" end)",
      "", .content
  ' <<<"$1" 2>/dev/null
}

cmd_model_draft_list() {
  local query="status=open&size=100" form=text text
  while (( $# )); do
    case "$1" in
      --all) query="size=100"; shift ;;
      --json) form=json; shift ;;
      *) die "usage: dxos model draft list [--all] [--json]" ;;
    esac
  done
  api GET "/model-drafts?$query"
  if [[ "$API_STATUS" == 200 && "$form" != json ]] && text="$(drafts_text "$API_BODY")"; then
    printf '%s\n' "$text"
  else
    pretty "$API_BODY"
  fi
  [[ "$API_STATUS" == 200 ]]
}

# Prints a draft and, while it is open, the plan of its content against the running model.
cmd_model_draft_show() (
  local id="" form=text draft text work revision command
  while (( $# )); do
    case "$1" in
      --json) form=json; shift ;;
      -*) die "unknown option: $1" ;;
      *) [[ -z "$id" ]] || die "usage: dxos model draft show <id> [--json]"; id="$1"; shift ;;
    esac
  done
  [[ "$id" =~ ^[0-9]+$ ]] || die "usage: dxos model draft show <id> [--json]"
  api GET "/model-drafts/$id"
  draft="$API_BODY"
  if [[ "$API_STATUS" != 200 || "$form" == json ]] || ! text="$(draft_text "$draft")"; then
    pretty "$draft"
    [[ "$API_STATUS" == 200 ]]
    return
  fi
  printf '%s\n' "$text"
  [[ "$(jq -r '.data.status' <<<"$draft")" == open ]] || return 0
  work="$(mktemp -d)"
  trap 'rm -rf "$work"' EXIT
  jq -ej '.data.content' <<<"$draft" >"$work/draft.yaml"
  api POST /models/plan "$work/draft.yaml"
  revision="$(jq -r '.data.revision' <<<"$draft")"
  command="dxos model draft apply $id --revision $revision"
  echo
  if ! text="$(plan_text "$API_BODY" draft "$command")"; then
    pretty "$API_BODY"
    return 1
  fi
  printf '%s\n' "$text"
  if [[ "$API_STATUS" == 200 && "$(jq -r '.data.stale' <<<"$draft")" == false \
      && "$(json_field action "$API_BODY")" != rejected \
      && ("$(json_field level "$API_BODY")" == SAFE || "$(json_field action "$API_BODY")" == unchanged) ]]; then
    printf '\nTo apply: %s\n' "$command"
  fi
)

# Applies the revision of a draft that was read; the level is never raised on its own.
cmd_model_draft_apply() {
  local id="" revision="" accept="" form=text query text usage
  usage="usage: dxos model draft apply <id> --revision N [--accept SAFE|MIGRATION|LOSS] [--json]"
  while (( $# )); do
    case "$1" in
      --revision) revision="${2:?--revision needs the revision that show printed}"; shift 2 ;;
      --revision=*) revision="${1#--revision=}"; shift ;;
      --accept) accept="${2:?--accept needs SAFE, MIGRATION or LOSS}"; shift 2 ;;
      --accept=*) accept="${1#--accept=}"; shift ;;
      --json) form=json; shift ;;
      -*) die "unknown option: $1" ;;
      *) [[ -z "$id" ]] || die "$usage"; id="$1"; shift ;;
    esac
  done
  [[ "$id" =~ ^[0-9]+$ && "$revision" =~ ^[0-9]+$ ]] || die "$usage"
  [[ -z "$accept" || "$accept" =~ ^(SAFE|MIGRATION|LOSS)$ ]] || die "--accept takes SAFE, MIGRATION or LOSS"
  query="revision=$revision"
  [[ -n "$accept" ]] && query="$query&accept=$accept"
  api POST "/model-drafts/$id/apply?$query"
  if [[ "$API_STATUS" != 200 ]]; then
    if [[ "$form" != json ]] && text="$(apply_error_text "$API_BODY")"; then
      printf '%s\n' "$text" >&2
    else
      pretty "$API_BODY"
    fi
    return 1
  fi
  if [[ "$form" != json ]] && text="$(applied_text "$API_BODY")"; then
    printf '%s\n' "$text"
  else
    pretty "$API_BODY"
  fi
}

cmd_model_draft() {
  case "${1:-}" in
    list) shift; cmd_model_draft_list "$@" ;;
    show) shift; cmd_model_draft_show "$@" ;;
    apply) shift; cmd_model_draft_apply "$@" ;;
    *) die "usage: dxos model draft list | show <id> | apply <id> --revision N" ;;
  esac
}

# dxos model retire|reopen <model>
cmd_model_state() {
  local action="$1" model="${2:-}"
  (( $# == 2 )) && [[ "$model" =~ ^[a-z][a-z0-9_]*$ ]] || die "usage: dxos model $action <model>"
  api POST "/models/$model/$action"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  echo "$model: $(json_field status "$API_BODY")"
}

# dxos model remove <model> [--yes]
cmd_model_remove() {
  local model="" yes=false arg answer usage="usage: dxos model remove <model> [--yes]"
  for arg in "$@"; do
    case "$arg" in
      --yes) yes=true ;;
      -*) die "$usage" ;;
      *) [[ -z "$model" ]] || die "$usage"; model="$arg" ;;
    esac
  done
  [[ "$model" =~ ^[a-z][a-z0-9_]*$ ]] || die "$usage"
  api POST "/models/$model/remove/plan"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  pretty "$API_BODY"
  if [[ "$yes" != true ]]; then
    echo "This deletes the records, files, roles and applications of $model; its history stays." >&2
    echo "It cannot be undone; export what you need first with dxos archive." >&2
    read -r -p "Type the name of the model to continue: " answer
    [[ "$answer" == "$model" ]] || die "aborted"
  fi
  api POST "/models/$model/remove?confirm=$model"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  echo "$model: $(json_field status "$API_BODY")"
}

# Prints the report of a scenario run as text.
scenario_text() {
  jq -er '
    .data.workflows[] | "Workflow \(.id): \(if .ok then "passed" else "failed" end)",
      (.steps[] | "  \(if .ok then "ok  " else "FAIL" end) \(.id) (\(.operationId) as \(.role), \(.status))"
        + (if .problem then ": \(.problem)" else "" end))' <<<"$1"
}

# dxos model test <model-file> <scenario-file> [--json]
# Builds the model in a trial run, runs the scenario and removes it; nothing is applied.
cmd_model_test() {
  local model="" scenario="" form=text arg usage="usage: dxos model test <model-file> <scenario-file> [--json]" work text
  for arg in "$@"; do
    case "$arg" in
      --json) form=json ;;
      -*) die "$usage" ;;
      *) if [[ -z "$model" ]]; then model="$arg"; elif [[ -z "$scenario" ]]; then scenario="$arg"; else die "$usage"; fi ;;
    esac
  done
  [[ -n "$model" && -n "$scenario" ]] || die "$usage"
  model="$(from_caller "$model")"
  scenario="$(from_caller "$scenario")"
  model_file_arg "$model" "model test"
  [[ -f "$scenario" && -r "$scenario" ]] || die "scenario file not found or not readable: $scenario"
  command -v jq >/dev/null 2>&1 || die "jq is required to read the files"
  work="$(mktemp)"
  # shellcheck disable=SC2064 # expand now: the file is local
  trap "rm -f '$work'" RETURN
  jq -n --rawfile model "$model" --rawfile scenario "$scenario" '{model: $model, scenario: $scenario}' >"$work"
  api POST /models/scenario/run "$work" application/json
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  if [[ "$form" != json ]] && text="$(scenario_text "$API_BODY")"; then
    printf '%s\n' "$text"
  else
    pretty "$API_BODY"
  fi
  [[ "$(json_field ok "$(jq -c .data <<<"$API_BODY")")" == true ]]
}

# dxos model export <model> [--out DIR]
# Writes the running version as <model>.yaml and, when it has one, its scenario as <model>.arazzo.yaml.
cmd_model_export() {
  local model="" out="." usage="usage: dxos model export <model> [--out DIR]" version
  while (( $# )); do
    case "$1" in
      --out) out="${2:?--out needs a directory}"; shift 2 ;;
      -*) die "$usage" ;;
      *) [[ -z "$model" ]] || die "$usage"; model="$1"; shift ;;
    esac
  done
  [[ "$model" =~ ^[a-z][a-z0-9_]*$ ]] || die "$usage"
  command -v jq >/dev/null 2>&1 || die "jq is required to read the files"
  out="$(from_caller "$out")"
  mkdir -p "$out"
  api GET "/models/$model/versions"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  version="$(jq -r '.data[0].version' <<<"$API_BODY")"
  api GET "/models/$model/versions/$version"
  if [[ "$API_STATUS" != 200 ]]; then pretty "$API_BODY"; return 1; fi
  jq -j '.data.content' <<<"$API_BODY" >"$out/$model.yaml"
  echo "$out/$model.yaml (version $version)"
  if jq -e '.data.scenario != null' <<<"$API_BODY" >/dev/null; then
    jq -j '.data.scenario' <<<"$API_BODY" >"$out/$model.arazzo.yaml"
    echo "$out/$model.arazzo.yaml"
  fi
}

cmd_model() {
  case "${1:-}" in
    export) shift; cmd_model_export "$@" ;;
    test) shift; cmd_model_test "$@" ;;
    draft) shift; cmd_model_draft "$@" ;;
    upgrade) shift; cmd_model_upgrade "$@" ;;
    merge) shift; cmd_model_merge "$@" ;;
    retire|reopen) cmd_model_state "$@" ;;
    remove) shift; cmd_model_remove "$@" ;;
    project)
      (( $# == 3 )) || die "usage: dxos model project <model> <project|->"
      [[ "$2" =~ ^[a-z][a-z0-9_]*$ ]] || die "not a model name: $2"
      set_project "/models/$2/project" "$3"
      project_text "$3" "the model $2" ;;
    *) die "usage: dxos model upgrade [--write] <model-file> | dxos model merge <model-file> | dxos model draft list|show|apply | dxos model project <model> <project|-> | dxos model retire|reopen|remove <model> | dxos model test <model-file> <scenario-file> | dxos model export <model>" ;;
  esac
}
