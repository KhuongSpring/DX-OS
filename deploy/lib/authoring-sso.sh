#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
# Synchronizes the clients of model authoring during stack startup: the confidential client of the service, the one that
# reads records for agents with the scopes a person agrees to for it, and the public client agents sign in with, and adds
# the audience of the service to the web client. Other clients, users and roles are not changed.
set -euo pipefail
config="$(mktemp /tmp/kcadm-authoring.XXXXXX)"
trap 'rm -f "$config"' EXIT
kc() { /opt/keycloak/bin/kcadm.sh "$@" --config "$config"; }
fail() { echo "$1" >&2; exit 1; }
kc config credentials --server http://keycloak:8080 --realm master \
  --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" >/dev/null 2>&1 \
  || fail "Keycloak did not accept the operator sign-in; the clients of model authoring were not changed."

role="$(kc get roles/ADMIN -r dxos --fields id,name)" || fail "The realm has no ADMIN role."

# The id of the first object of a list whose name is the second argument.
id_of() { kc get "$1" -r dxos --fields id,name --format csv --noquotes | awk -F, -v name="$2" '$2 == name { print $1; exit }'; }
mapper_name() { sed -n 's/^{"name":"\([^"]*\)".*/\1/p' <<< "$1"; }
# Sets one mapper of a client or a client scope, given as its path and the mapper in JSON. A mapper that exists is changed in place,
# so a token signed during the synchronization keeps its audience.
set_mapper() {
  local models="$1/protocol-mappers/models" id
  id="$(id_of "$models" "$(mapper_name "$2")")"
  if [[ -n "$id" ]]; then
    printf '{"id":"%s",%s' "$id" "${2#\{}" | kc update "$models/$id" -r dxos -f - >/dev/null
  else
    printf '%s' "$2" | kc create "$models" -r dxos -f - >/dev/null
  fi
}

client_id() { kc get clients -r dxos -q "clientId=$1" --fields id --format csv --noquotes; }
managed() {
  grep -Eq '"dxos.authoring.managed"[[:space:]]*:[[:space:]]*"true"' <<< "$(kc get "$1" -r dxos)" \
    || fail "$2 already exists and is not managed by DX-OS; review it before proceeding."
}
# Creates or updates the client a file describes and leaves its identifier in $client.
set_client() {
  local name
  name="$(sed -n 's/.*"clientId":"\([^"]*\)".*/\1/p' "$1")"
  [[ -n "$name" ]] || fail "$1 names no client."
  client="$(client_id "$name")"
  if [[ -n "$client" ]]; then
    managed "clients/$client" "The client $name"
    kc update "clients/$client" -r dxos -f "$1" >/dev/null
  else
    kc create clients -r dxos -f "$1" >/dev/null
    client="$(client_id "$name")"
  fi
}
# An update of a client leaves its scopes as they are, so the ones of the file are attached one by one.
attach_scopes() {
  local scope scope_id
  for scope in $(sed -n 's/.*"defaultClientScopes":\[\([^]]*\)\].*/\1/p' "$1" | tr -d '"' | tr ',' ' '); do
    scope_id="$(id_of client-scopes "$scope")"
    [[ -n "$scope_id" ]] || fail "The realm has no client scope $scope."
    kc update "clients/$client/default-client-scopes/$scope_id" -r dxos >/dev/null
  done
}

# Creates or updates the client scope a file describes and leaves its identifier in $scope.
set_scope() {
  local name
  name="$(mapper_name "$(< "$1")")"
  scope="$(id_of client-scopes "$name")"
  if [[ -n "$scope" ]]; then
    managed "client-scopes/$scope" "The client scope $name"
    kc update "client-scopes/$scope" -r dxos -f "$1" >/dev/null
  else
    kc create client-scopes -r dxos -f "$1" >/dev/null
    scope="$(id_of client-scopes "$name")"
  fi
}

# The client that reads records for agents. The scope "roles" would give its token the ADMIN role of the person, so it
# is taken off if someone attached it.
set_client /bootstrap/records.json
for mapper in /bootstrap/records-mapper-*.json; do set_mapper "clients/$client" "$(< "$mapper")"; done
attach_scopes /bootstrap/records.json
extra="$(id_of "clients/$client/default-client-scopes" roles)"
[[ -z "$extra" ]] || kc delete "clients/$client/default-client-scopes/$extra" -r dxos >/dev/null

# What a person agrees to before their agent prepares work, and before it reads records; the latter puts that client in
# the token of the agent.
set_scope /bootstrap/prepare-scope.json
set_scope /bootstrap/records-scope.json
set_mapper "client-scopes/$scope" "$(< /bootstrap/records-audience.json)"

for file in /bootstrap/service.json /bootstrap/agent.json; do
  set_client "$file"
  # An update of a client leaves its mappers as they are, so the one of the file is set apart.
  wanted="$(sed -n 's/.*"protocolMappers":\[\(.*\)\]}$/\1/p' "$file")"
  set_mapper "clients/$client" "$wanted"
  while read -r mapper; do
    kc delete "clients/$client/protocol-mappers/models/$mapper" -r dxos >/dev/null
  done < <(kc get "clients/$client/protocol-mappers/models" -r dxos --fields id,name --format csv --noquotes \
    | awk -F, -v keep="$(mapper_name "$wanted")" '$2 ~ /-audience$/ && $2 != keep { print $1 }')
  attach_scopes "$file"
  printf '[%s]' "$role" | kc create "clients/$client/scope-mappings/realm" -r dxos -f - >/dev/null
done

# The web app calls model authoring too: only this mapper of its client is set.
web="$(kc get clients -r dxos -q clientId=dxos-web --fields id --format csv --noquotes)"
[[ -n "$web" ]] || fail "The realm has no dxos-web client; the console cannot call model authoring."
set_mapper "clients/$web" "$(< /bootstrap/web-audience.json)"
echo "The clients of model authoring are ready; other clients, users and roles were not changed."
