# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Checks of an agent connected over MCP: how it finds where to sign in, the sign-in with PKCE, saving a draft, and
what its tokens cannot reach, and
how its sessions are listed and ended.

    python3 e2e/api/check_agent.py
Settings: DXOS_ENV_FILE, DXOS_BASE_URL. The gateway address of the env file must be the one of DXOS_BASE_URL.
"""
import base64
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

import check_api as rt
import check_browser as browser
import kc

PORT = kc.ENV.get("AUTHORING_AGENT_CALLBACK_PORT") or "18792"
REDIRECT = f"http://localhost:{PORT}/callback"
SERVICE = kc.ENV.get("AUTHORING_CLIENT_ID") or "dxos-authoring"
RECORDS = kc.ENV.get("AGENT_RECORDS_CLIENT_ID") or "dxos-agent-records"
TOKEN = f"{kc.BASE}/realms/dxos/protocol/openid-connect/token"
MODEL = """format: 1
name: {name}
roles:
  - name: KEEPER
entities:
  item:
    label: Item
    fields:
      title: {{type: text, required: true}}
    access: {{KEEPER: all}}
"""


def claims(token):
    part = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(part + "=" * (-len(part) % 4)))


def send(url, body=None, headers=None):
    request = urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(),
                                     headers=headers or {}, method="GET" if body is None else "POST")
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            return response.status, response.headers, response.read().decode()
    except urllib.error.HTTPError as error:
        return error.code, error.headers, error.read().decode()


def mcp(token, method, params=None, **headers):
    headers = {"Content-Type": "application/json", "Accept": "application/json, text/event-stream", **headers}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    message = {"jsonrpc": "2.0", "id": 1, "method": method, "params": params or {}}
    status, answered, text = send(f"{kc.BASE}/mcp", message, headers)
    if text.startswith("event:") or text.startswith("data:"):
        text = next(line[5:] for line in text.splitlines() if line.startswith("data:"))
    return status, answered, json.loads(text) if text else None


def tool(token, name, arguments=None):
    status, _, body = mcp(token, "tools/call", {"name": name, "arguments": arguments or {}})
    result = (body or {}).get("result") or {}
    content = result.get("content") or [{}]
    try:
        value = json.loads(content[0].get("text", ""))
    except ValueError:
        value = content[0].get("text")
    return status, result.get("isError", False), value


def client_of(name):
    status, found = kc.kc("GET", f"/clients?clientId={name}")
    return found[0] if status == 200 and found else None


def renew(client, tokens):
    return kc.form(TOKEN, {"grant_type": "refresh_token", "client_id": client,
                           "refresh_token": tokens["refresh_token"]})[0]


def session_of(tokens):
    return claims(tokens["access_token"])["sid"]


def sessions_of_agents(person_id):
    """T16-14: a person ends an agent session of their own, then another ADMIN ends those of the person."""
    kc.ensure_user("admin2", ["ADMIN"])
    kc.kc("DELETE", f"/users/{person_id}/consents/dxos-agent")
    kc.kc("POST", f"/users/{person_id}/logout")
    home = browser.new_cookies()
    console = browser.login_tokens("dxos-web", f"{kc.BASE}/", "admin1", cookies=home)
    near = browser.login_tokens("dxos-agent", REDIRECT, "admin1", "openid offline_access", cookies=home)
    far = browser.login_tokens("dxos-agent", REDIRECT, "admin1", "openid offline_access")
    web = console["access_token"]

    def listed(token, query=""):
        status, body = kc.api(token, "GET", f"/agent-sessions{query}")
        return {item["id"]: item for item in body["data"]["items"]} if status == 200 else status

    own = listed(web)
    rt.check("T16-14 a person sees their own agent sessions", set(own) == {session_of(near), session_of(far)}, str(own))
    shared, alone = own[session_of(near)], own[session_of(far)]
    rt.check("T16-14 a session shared with the signed-in browser is marked",
             shared["sharesBrowser"] and shared["current"] and not alone["sharesBrowser"] and not alone["current"],
             str(own))
    user = kc.token("req1")
    refused = [kc.api(user, method, path)[0] for method, path in (
        ("GET", "/agent-sessions?all=true"), ("DELETE", f"/agent-sessions?user={person_id}"),
        ("DELETE", f"/agent-sessions/{session_of(far)}?user={person_id}"))]
    rt.check("T16-14 a user without ADMIN reaches no session of others", refused == [403] * 3, str(refused))
    status, _ = kc.api(user, "DELETE", f"/agent-sessions/{session_of(far)}")
    plain = browser.login_tokens("dxos-web", f"{kc.BASE}/", "admin1")
    other, _ = kc.api(web, "DELETE", f"/agent-sessions/{session_of(plain)}")
    rt.check("T16-14 only an agent session of its owner is ended",
             status == 404 and other == 404 and renew("dxos-web", plain) == 200, f"{status} {other}")

    status, body = kc.api(web, "DELETE", f"/agent-sessions/{session_of(far)}")
    answered, headers, _ = mcp(far["access_token"], "tools/list")
    rt.check("T16-14 an ended agent is refused at its next call and told to sign in",
             status == 200 and answered == 401 and "resource_metadata=" in headers.get("WWW-Authenticate", ""),
             f"{status} {body} {answered}")
    kept = (renew("dxos-agent", far), mcp(near["access_token"], "tools/list")[0], renew("dxos-web", console))
    rt.check("T16-14 it cannot renew its token, and the others stay", kept == (400, 200, 200), str(kept))

    second = kc.token("admin2")
    rt.check("T16-14 another ADMIN sees the sessions of a person", session_of(near) in listed(second, "?all=true"))
    status, body = kc.api(second, "DELETE", f"/agent-sessions?user={person_id}")
    rt.check("T16-14 and disconnects every agent of the person",
             status == 200 and mcp(near["access_token"], "tools/list")[0] == 401 and renew("dxos-agent", near) == 400
             and listed(web) == {}, f"{status} {body}")
    rt.check("T16-14 without signing the browser of the person out", renew("dxos-web", console) == 200)

    again = browser.login_tokens("dxos-agent", REDIRECT, "admin1", "openid offline_access", cookies=home)
    rt.check("T16-14 a new connection asks for the grant again", again["consent_asked"])
    status, _ = kc.api(web, "DELETE", f"/agent-sessions/{session_of(again)}")
    rt.check("T16-14 ending the shared session also signs that browser out, as the list warns",
             status == 200 and renew("dxos-agent", again) == 400 and renew("dxos-web", console) == 400, str(status))
    for action in ("AGENT_SESSION_REVOKED", "AGENT_DISCONNECTED"):
        status, body = kc.api(second, "GET", f"/audit-logs?action={action}&size=50")
        rt.check(f"T16-14 {action} is in the audit log",
                 status == 200 and any(e["targetId"] == person_id for e in body["data"]["items"]), f"{status}")


def main():
    kc.ensure_client()
    kc.ensure_user("admin1", ["ADMIN"])
    kc.ensure_user("req1", [])
    # The clients are registered by a job that ends after the backend answers; the ADMIN role of the agent client is
    # the last thing it sets.
    for _ in range(60):
        agent = client_of("dxos-agent")
        mapped = agent and kc.kc("GET", f"/clients/{agent['id']}/scope-mappings/realm")[1]
        if mapped and mcp(None, "tools/list")[0] == 401:
            break
        time.sleep(5)
    rt.check("T16-07 the clients of the agent and of the service are registered",
             bool(client_of(SERVICE)) and [role["name"] for role in mapped or []] == ["ADMIN"], str(mapped))
    rt.check("T16-08 the agent client is public, carries no full scope and expires when unused",
             agent["publicClient"] and not agent["fullScopeAllowed"] and not agent["directAccessGrantsEnabled"]
             and agent["consentRequired"]
             and agent["attributes"].get("client.offline.session.idle.timeout", "").isdigit(), str(agent.get("attributes")))

    status, headers, _ = send(f"{kc.BASE}/mcp", {"jsonrpc": "2.0", "id": 1, "method": "tools/list"},
                              {"Content-Type": "application/json"})
    challenge = headers.get("WWW-Authenticate", "")
    rt.check("T16-07 without a token the server names its metadata",
             status == 401 and "resource_metadata=" in challenge, f"{status} {challenge}")
    metadata = json.loads(send(challenge.split('resource_metadata="')[1].split('"')[0])[2])
    issuer = metadata["authorization_servers"][0]
    base, realm = issuer.split("/realms/")
    status, headers, text = send(f"{base}/.well-known/oauth-authorization-server/realms/{realm}")
    rt.check("T16-07 the metadata of the identity service is where RFC 8414 puts it",
             status == 200 and json.loads(text).get("issuer") == issuer
             and metadata["resource"] == f"{kc.BASE}/mcp" and "offline_access" in metadata["scopes_supported"],
             f"{status} {text[:200]}")

    # A consent given before is withdrawn, so the person is asked again.
    person_id = kc.kc("GET", "/users?username=admin1&exact=true")[1][0]["id"]
    kc.kc("DELETE", f"/users/{person_id}/consents/dxos-agent")
    query = urllib.parse.urlencode({"client_id": "dxos-agent", "redirect_uri": REDIRECT, "response_type": "code",
                                    "scope": "openid offline_access", "code_challenge": "a" * 43,
                                    "code_challenge_method": "S256"})
    back, asked = browser.sign_in(f"{kc.BASE}/realms/dxos/protocol/openid-connect/auth?{query}", REDIRECT, "admin1",
                                  accept=False)
    rt.check("T16-08 the person is asked before an agent connects, and refusing gives no code",
             asked and "error=access_denied" in back and "code=" not in back, back[:200])
    signed = browser.login_tokens("dxos-agent", REDIRECT, "admin1", "openid offline_access")
    rt.check("T16-07 the person confirms the connection", signed["consent_asked"])
    token = signed["access_token"]
    audience = claims(token)["aud"]
    rt.check("T16-08 the token of the agent is meant for the agent service and its client of records only",
             set(audience) == {SERVICE, RECORDS}, str(audience))
    status, renewed = kc.form(TOKEN, {"grant_type": "refresh_token", "client_id": "dxos-agent",
                                      "refresh_token": signed["refresh_token"]})
    rt.check("T16-07 the agent holds an offline session it can renew",
             status == 200 and claims(signed["refresh_token"]).get("typ") == "Offline", str(status))
    token = renewed["access_token"]

    status, _, body = mcp(token, "initialize", {"protocolVersion": "2025-11-25", "capabilities": {},
                                                "clientInfo": {"name": "check", "version": "1"}})
    rt.check("T16-07 the MCP server answers the handshake",
             status == 200 and body["result"]["serverInfo"]["name"] == "dxos-authoring", f"{status} {body}"[:300])
    status, _, body = mcp(token, "tools/list")
    names = [item["name"] for item in body["result"]["tools"]]
    rt.check("T16-07 it offers the tools of an administrator, none of which applies or discards",
             len(names) == 25 and "save_draft" in names
             and [n for n in names if "apply" in n or "discard" in n] == ["discard_preparation"], str(names))
    status, failed, spec = tool(token, "read_spec")
    rt.check("T16-07 the format and its guide are read", status == 200 and not failed and spec["schema"] and spec["guide"],
             str(spec)[:200])
    name = f"ag{int(time.time())}"
    status, failed, draft = tool(token, "save_draft", {"content": MODEL.format(name=name), "request": "a list of items"})
    rt.check("T16-07 a new model is saved as a draft of the agent",
             status == 200 and not failed and draft["source"] == "agent" and draft["model"] == name, str(draft)[:300])
    # Core mode has no console, so the draft names the command that reviews it instead of a page.
    core = kc.ENV.get("DXOS_MODE") == "core"
    where = ({"reviewCommand": f"dxos model draft show {draft['id']}"} if core
             else {"reviewUrl": f"{kc.BASE}/console?draft={draft['id']}"})
    rt.check("T16-07 the draft says where a person reviews it",
             {key: draft[key] for key in ("reviewUrl", "reviewCommand") if key in draft} == where, str(draft)[:300])
    admin = kc.token("admin1")
    status, body = kc.api(admin, "GET", f"/model-drafts/{draft['id']}")
    rt.check("T16-07 the draft waits in the core for a person", status == 200 and body["data"]["status"] == "open",
             f"{status} {body}"[:300])
    status, body = kc.api(admin, "GET", "/models")
    rt.check("T16-07 nothing is applied", name not in [m["model"] for m in body["data"]])

    status, _ = kc.api(token, "GET", "/models")
    rt.check("T16-08 the core refuses the token of the agent", status == 401, str(status))
    status, _, _ = send(f"{kc.BASE}/realms/dxos/account", headers={"Authorization": f"Bearer {token}",
                                                                   "Accept": "application/json"})
    rt.check("T16-08 the account API refuses the token of the agent", status == 401, str(status))
    status, found = kc.kc("GET", f"/clients/{client_of(SERVICE)['id']}/client-secret")
    status, exchanged = kc.form(TOKEN, {
        "grant_type": "urn:ietf:params:oauth:grant-type:token-exchange", "client_id": SERVICE,
        "client_secret": found["value"], "subject_token": token,
        "subject_token_type": "urn:ietf:params:oauth:token-type:access_token",
        "requested_token_type": "urn:ietf:params:oauth:token-type:access_token"})
    rt.check("T16-08 the exchanged token is meant for the core",
             status == 200 and claims(exchanged["access_token"])["aud"] in ("dxos-api", ["dxos-api"]), str(status))
    status, _, _ = send(f"{kc.BASE}/realms/dxos/account", headers={
        "Authorization": f"Bearer {exchanged['access_token']}", "Accept": "application/json"})
    rt.check("T16-08 the account API refuses the exchanged token", status == 401, str(status))
    status, _, _ = mcp(admin, "tools/list")
    rt.check("T16-08 a token of another client does not open the MCP server", status == 401, str(status))
    status, _, _ = mcp(token, "tools/list", Origin="https://other.example.test")
    rt.check("T16-08 a page of another origin is refused", status == 403, str(status))
    person = browser.login_tokens("dxos-agent", REDIRECT, "req1", "openid offline_access")["access_token"]
    status, _, body = mcp(person, "tools/list")
    offered = [item["name"] for item in body["result"]["tools"]] if status == 200 else []
    rt.check("T16-08 a person without ADMIN has no authoring tool", len(offered) == 12 and "save_draft" not in offered,
             f"{status} {offered}")
    status, _, body = mcp(person, "tools/call", {"name": "list_drafts", "arguments": {}})
    rt.check("T16-08 and cannot call one by its name", "error" in body or body["result"].get("isError"), str(body)[:200])
    status, answer = kc.form(TOKEN, {"grant_type": "password", "client_id": "dxos-agent",
                                     "username": "admin1", "password": "Test1234!"})
    rt.check("T16-08 the agent client takes no password", status in (400, 401), f"{status} {answer}"[:200])

    sessions_of_agents(person_id)

    failed = [case for case, ok in rt.results if not ok]
    print(f"\n{len(rt.results) - len(failed)}/{len(rt.results)} passed", failed)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
