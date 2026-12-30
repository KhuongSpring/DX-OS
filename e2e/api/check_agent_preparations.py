# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Checks of what the agent of a person prepares: it is judged like the write it stands for, changes no record, and is
seen by its owner only, while they reach the record and the model lets agents prepare it. The person submits it once,
through the write it stands for, and the history says that an agent prepared it. The tools of the MCP server prepare on
any model.

    python3 e2e/api/check_agent_preparations.py
Settings: DXOS_ENV_FILE, DXOS_BASE_URL. The gateway address of the env file must be the one of DXOS_BASE_URL.
"""
import json
import sys
from concurrent.futures import ThreadPoolExecutor

import check_agent as agent
import check_agent_records as records
import check_api as rt
import kc

CLAIM = """format: 1
name: agent_claim
label: Agent claims
roles:
  - {name: BUYER}
  - {name: CLERK, staff: true}
  - {name: LEAD, staff: true}
units:
  - {name: STORE_A, label: Store A}
  - {name: STORE_B, label: Store B}
entities:
  claim:
    label: Claim
    fields:
      number: {type: code, format: "CL-{seq:5}", label: Number}
      reason: {type: text, label: Reason, required: true}
      store: {type: unit, label: Store, required: true}
      amount: {type: number, label: Amount, max: 100}
      verdict: {type: text, label: Verdict, filled_by: [LEAD]}
      receipt: {type: text, label: Receipt}
      scan: {type: file, label: Scan}
    access: {BUYER: own, CLERK: unit, LEAD: all}
    process:
      family: approval
      handler: CLERK
      actions:
        approve: {require: [receipt]}
    ai: {agents: prepare}
  claim_line:
    label: Claim line
    owner_via: claim
    fields:
      claim: {type: reference, to: claim, required: true, label: Claim}
      item: {type: text, label: Item, required: true}
    access: {BUYER: own, CLERK: unit, LEAD: all}
  memo:
    label: Memo
    fields: {title: {type: text, label: Title, required: true}}
    access: {CLERK: all}
    ai: {agents: read}
  secret:
    label: Secret
    fields: {title: {type: text, label: Title, required: true}}
    access: {CLERK: all}
"""
TRIP = """format: 1
name: agent_trip
label: Agent trips
roles:
  - {name: STAFF, staff: true}
entities:
  trip:
    label: Trip
    fields:
      place: {type: text, label: Place, required: true}
      from_day: {type: date, label: From, required: true}
      days: {type: number, label: Days}
    access: {STAFF: all}
    process: {family: approval, handler: STAFF}
    ai: {agents: prepare}
"""
AT = {"model": "agent_claim", "entity": "claim"}
WHY = {"grounds": "The field receipt is empty."}


def apply(admin, content):
    """Applies the file over whatever version of the model runs."""
    status, body = kc.api(admin, "POST", "/models/plan", content, rt.YAML)
    assert status == 200, (status, body)
    plan = body["data"]
    query = f"?base={plan['fromVersion']}" + ("" if plan["level"] == "SAFE" else f"&accept={plan['level']}")
    status, body = kc.api(admin, "POST", "/models/apply" + (query if plan["fromVersion"] else ""), content, rt.YAML)
    assert status == 200, (status, body)


def press(token, preparation, method, path, body=None, key=None):
    """The write of a person that names the preparation it comes from."""
    status, answer = kc.api(token, method, f"/data/agent_claim/claim{path}", body,
                            "multipart/form-data; boundary=dxos" if isinstance(body, bytes) else None,
                            {"Dxos-Preparation": str(preparation), **({"Idempotency-Key": key} if key else {})})
    return status, (answer or {}).get("data") or {}


def submitting(save, clerk, other, buyer, admin):
    """What the person submits from a preparation."""
    def record():
        return records.create(buyer, "agent_claim/claim", reason="Broken", store="STORE_A", amount=5)

    def marks(record):
        return [(e["action"], e["prepared"]) for e in kc.api(clerk, "GET", f"/data/agent_claim/claim/{record}/events")[1]["data"]]

    def state(preparation):
        return kc.api(clerk, "GET", f"/preparations/{preparation}")[1]["data"]["status"]

    fields = {"reason": "Lost", "store": "STORE_A", "_lines": {"claim_line": {"create": [{"item": "Lamp"}]}}}
    new = save("ap_clerk", kind="create", fields=fields)[1]["id"]
    status, made = press(clerk, new, "POST", "", fields, key=f"new-{new}")
    rt.check("a new record is submitted from it, marked in the history",
             status == 200 and marks(made["id"])[0] == ("created", "agent") and state(new) == "used", f"{status} {made}")
    again = press(clerk, new, "POST", "", fields, key=f"new-{new}")
    rt.check("the same request sent again gets the first answer", again == (200, made), str(again))
    twin = save("ap_clerk", kind="create", fields=fields)[1]["id"]
    rt.check("the same key with another preparation is refused",
             press(clerk, twin, "POST", "", fields, key=f"new-{new}")[1].get("reason") == "IDEMPOTENCY_KEY_REUSED")
    form = (b'--dxos\r\nContent-Disposition: form-data; name="record"\r\n\r\n' + json.dumps(fields).encode()
            + b'\r\n--dxos\r\nContent-Disposition: form-data; name="scan"; filename="scan.txt"\r\n'
              b"Content-Type: text/plain\r\n\r\nreceipt\r\n--dxos--\r\n")
    status, made = press(clerk, twin, "POST", "", form)
    rt.check("a file the person adds makes it an edited one",
             status == 200 and ("created", "edited") in marks(made["id"]), f"{status} {made}")

    held = record()
    change = save("ap_clerk", kind="change", recordId=held, fields={"receipt": "R-1"})[1]["id"]
    step = save("ap_clerk", kind="action", recordId=held, action="approve")[1]["id"]
    refused = {
        "someone else": press(other, change, "PATCH", f"/{held}", {"receipt": "R-1"})[0],
        "another record": press(clerk, change, "PATCH", f"/{record()}", {"receipt": "R-1"})[0],
        "another kind": press(clerk, change, "POST", f"/{held}/actions/approve", {})[0],
        "another step": press(clerk, step, "POST", f"/{held}/actions/reject", {"note": "no"})[0],
        "none": press(clerk, 999999999, "PATCH", f"/{held}", {"receipt": "R-1"})[0],
    }
    rt.check("a preparation of someone else or for something else is refused",
             refused == {"someone else": 404, "another record": 409, "another kind": 409, "another step": 409, "none": 404},
             str(refused))
    by_hand = kc.api(clerk, "POST", f"/data/agent_claim/claim/{held}/actions/approve", {})
    pressed = press(clerk, step, "POST", f"/{held}/actions/approve", {})
    rt.check("a step refused by hand is refused from it, which keeps waiting",
             by_hand[0] == pressed[0] >= 400 and by_hand[1]["data"] == pressed[1] and state(step) == "open",
             f"{by_hand} {pressed}")
    rt.check("nothing was written by any of them", marks(held) == [("created", None)], str(marks(held)))
    with ThreadPoolExecutor(2) as both:
        codes = sorted(s for s, _ in both.map(
            lambda _: press(clerk, change, "PATCH", f"/{held}", {"receipt": "R-1"}), range(2)))
    rt.check("submitted twice at once it is used once", codes == [200, 409], str(codes))
    late = save("ap_clerk", kind="change", recordId=held, fields={"amount": 7})[1]
    kc.api(clerk, "PATCH", f"/data/agent_claim/claim/{held}", {"amount": 6})
    rt.check("with the version the person read, a record changed since is refused", press(
        clerk, late["id"], "PATCH", f"/{held}", {"amount": 7, "version": late["recordVersion"]})[0] == 409)
    press(clerk, late["id"], "PATCH", f"/{held}", {"amount": 8})
    status, _ = press(clerk, step, "POST", f"/{held}/actions/approve", {})
    rt.check("the history tells what an agent prepared, what was edited and what was done by hand",
             status == 200 and marks(held)[:5] == [("created", None), ("updated", "agent"), ("updated", None),
                                                   ("updated", "edited"), ("approve", "agent")], f"{status} {marks(held)}")
    events = kc.api(admin, "GET", "/events?model=agent_claim&size=500")[1]["data"]["items"]
    rt.check("and so does the feed other systems read",
             [e["prepared"] for e in events if e["recordId"] == held and e["entity"] == "claim"][1:5]
             == ["agent", None, "edited", "agent"])
    # A line of an earlier run may have been changed on purpose, so only the lines of this one count.
    chain = kc.api(admin, "GET", "/history/verify")[1]["data"]
    first = min(e["eventId"] for e in events)
    rt.check("the chain of the history is whole", chain["intact"] or chain["firstBreak"]["id"] < first, str(chain))


def through_the_tools(connected, clerk, buyer):
    """The same work asked for by an agent at the MCP server, on two models."""
    def ask(name, **arguments):
        status, failed, value = agent.tool(connected, name, arguments)
        return value if status == 200 and not failed else {"failed": f"{status} {value}"}

    claim = records.create(buyer, "agent_claim/claim", reason=records.ORDER, store="STORE_A", amount=5)
    trip = records.create(buyer, "agent_trip/trip", place="Hue", from_day="2026-01-05")
    before = [kc.api(clerk, "GET", f"/data/{at}")[1]["data"] for at in (f"agent_claim/claim/{claim}", f"agent_trip/trip/{trip}")]
    types = {(m["model"], t["name"]): t.get("prepare", False) for m in ask("list_record_types")["models"] for t in m["types"]}
    rt.check("the agent is told which types it may prepare",
             types.get(("agent_claim", "claim")) and types.get(("agent_trip", "trip")) and not types.get(("agent_claim", "memo")),
             str(types))
    works = (("agent_claim", "claim", claim, {"reason": "Lost", "store": "STORE_A"}, {"receipt": "R-1"}, "reject"),
             ("agent_trip", "trip", trip, {"place": "Da Nang", "from_day": "2026-02-01"}, {"days": 3}, "approve"))
    made = []
    for model, kind, held, new, change, step in works:
        at = {"model": model, "type": kind, **WHY}
        lines = {"lines": {"claim_line": [{"item": "Lamp"}]}} if model == "agent_claim" else {}
        got = [ask("prepare_record", **at, fields=new, **lines), ask("prepare_change", **at, id=held, fields=change),
               ask("prepare_action", **at, id=held, step=step, note="Not enough proof.")]
        page = f"{kc.BASE}/{model}-{kind}"
        pages = [f"{page}/create?preparation={got[0].get('id')}"] + [f"{page}/{held}/show?preparation={p.get('id')}" for p in got[1:]]
        if kc.ENV.get("DXOS_MODE") == "core":  # no web app to open
            pages = [None] * len(got)
        rt.check(f"the tools prepare a record, a change and a step on {model}, each with the page to submit it",
                 all(p.get("id") for p in got) and [p.get("webUrl") for p in got] == pages, str(got)[:600])
        made += got
    fixed = ask("prepare_change", model="agent_claim", type="claim", id=claim, fields={"receipt": "R-2"}, **WHY,
                replaces=made[1]["id"])
    rt.check("the agent corrects one instead of adding another", fixed.get("id") == made[1]["id"]
             and fixed.get("fields") == {"receipt": "R-2"}, str(fixed))
    other = ask("prepare_change", model="agent_trip", type="trip", id=trip, fields={"days": 4}, **WHY, replaces=made[1]["id"])
    rt.check("but not one that is for something else", "failed" in other, str(other))
    ids = {p["id"] for p in made}
    waits = {p["id"] for p in ask("list_preparations").get("preparations", [])}
    rt.check("the agent lists what waits", ids <= waits, str(waits))
    after = [kc.api(clerk, "GET", f"/data/{at}")[1]["data"] for at in (f"agent_claim/claim/{claim}", f"agent_trip/trip/{trip}")]
    rt.check("no record changed, the one that asks to be approved included", after == before, str(after))
    gone = [ask("discard_preparation", preparation=i) for i in ids]
    rt.check("the agent discards what it prepared", all("failed" not in g for g in gone)
             and not ids & {p["id"] for p in ask("list_preparations").get("preparations", [])}, str(gone))


def main():
    kc.ensure_client()
    kc.ensure_user("admin1", ["ADMIN"])
    admin = kc.token("admin1")
    apply(admin, CLAIM)
    apply(admin, TRIP)
    kc.ensure_user("ap_buyer", ["agent_claim/BUYER", "agent_trip/STAFF"])
    kc.ensure_user("ap_clerk", ["agent_claim/CLERK", "agent_trip/STAFF"], ["STORE_A"])
    kc.ensure_user("ap_other", ["agent_claim/CLERK"], ["STORE_A"])
    buyer, clerk = kc.token("ap_buyer"), kc.token("ap_clerk")
    connected = {user: records.connect(user) for user in ("ap_clerk", "ap_other", "ap_buyer")}
    core = {user: records.exchanged(token) for user, token in connected.items()}

    def save(user, **body):
        status, answer = kc.api(core[user], "POST", "/preparations", {**AT, **WHY, **body})
        return status, answer.get("data") or {}

    def waiting(token, query=""):
        return [p["id"] for p in kc.api(token, "GET", f"/preparations{query}")[1]["data"]]

    for token in (clerk, core["ap_other"], buyer):
        for left in waiting(token):
            kc.api(token, "DELETE", f"/preparations/{left}")

    near = records.create(buyer, "agent_claim/claim", reason="Broken", store="STORE_A", amount=5)
    far = records.create(buyer, "agent_claim/claim", reason="Broken", store="STORE_B")
    path = f"/data/agent_claim/claim/{near}"

    def state():
        return (kc.api(clerk, "GET", path)[1]["data"], len(kc.api(clerk, "GET", f"{path}/events")[1]["data"]),
                records.rows(clerk, "agent_claim/claim"), records.rows(clerk, "agent_claim/claim_line"))
    before = state()

    status, new = save("ap_clerk", kind="create", fields={
        "store": "STORE_A", "_lines": {"claim_line": {"create": [{"item": "Lamp"}, {}]}}})
    rt.check("a new record with lines is kept, with what it still lacks",
             status == 200 and [m["name"] for m in new["missing"]] == ["reason", "_lines.claim_line.create.1.item"],
             f"{status} {new}")
    status, change = save("ap_clerk", kind="change", recordId=near, fields={"receipt": "R-1"})
    rt.check("a change is kept with the version it was judged on",
             status == 200 and change["recordVersion"] == before[0]["version"] and not change["outdated"],
             f"{status} {change}")
    status, step = save("ap_clerk", kind="action", recordId=near, action="approve", unsure="Is the receipt lost?")
    rt.check("a step is kept, with the field it still needs",
             status == 200 and [m["name"] for m in step["missing"]] == ["receipt"], f"{status} {step}")
    status, body = kc.api(core["ap_clerk"], "PUT", f"/preparations/{change['id']}", {
        **WHY, "fields": {"receipt": "R-2"}, "unsure": "The number is hard to read."})
    rt.check("the agent corrects what it prepared",
             status == 200 and body["data"]["fields"] == {"receipt": "R-2"} and body["data"]["unsure"], f"{status} {body}")

    refused = {
        "an unknown field": save("ap_clerk", kind="change", recordId=near, fields={"nope": 1}),
        "a value of the wrong type": save("ap_clerk", kind="change", recordId=near, fields={"amount": "many"}),
        "a value over the bound": save("ap_clerk", kind="create", fields={"amount": 101}),
        "a proposal without grounds": save("ap_clerk", kind="change", recordId=near, fields={"amount": 1}, grounds=" "),
        "a change of nothing": save("ap_clerk", kind="change", recordId=near, fields={"amount": 5}),
        "a rejection without a note": save("ap_clerk", kind="action", recordId=near, action="reject"),
        "a line nobody can add": save("ap_clerk", kind="create", fields={"_lines": {"memo": {"create": [{}]}}}),
    }
    rt.check("what the write would refuse is refused with 400", {s for s, _ in refused.values()} == {400}, str(refused))
    closed = {
        "a field another role fills": save("ap_clerk", kind="change", recordId=near, fields={"verdict": "x"}),
        "another unit": save("ap_clerk", kind="create", fields={"reason": "x", "store": "STORE_B"}),
        "a step of another role": save("ap_buyer", kind="action", recordId=near, action="approve"),
        "a type open for reading only": save("ap_clerk", entity="memo", kind="create", fields={"title": "x"}),
        "a closed type": save("ap_clerk", entity="secret", kind="create", fields={"title": "x"}),
        "the status": save("ap_clerk", kind="change", recordId=near, fields={"status": "approved"}),
    }
    rt.check("what the person may not do is refused with 403", {s for s, _ in closed.values()} == {403}, str(closed))
    rt.check("a record out of reach is not found",
             save("ap_clerk", kind="change", recordId=far, fields={"amount": 1})[0] == 404)
    rt.check("a stale version is refused", save(
        "ap_clerk", kind="change", recordId=near, fields={"amount": 1}, version=before[0]["version"] + 9)[0] == 409)
    rt.check("a person does not save one themselves",
             kc.api(clerk, "POST", "/preparations", {**AT, **WHY, "kind": "create", "fields": {}})[0] == 403)
    rt.check("no record, line or line of history changed", state() == before, str(state())[:400])
    number = [kc.api(buyer, "GET", f"/data/agent_claim/claim/{i}")[1]["data"]["number"] for i in (
        far, records.create(buyer, "agent_claim/claim", reason="Next", store="STORE_B"))]
    rt.check("and no number was used up", int(number[1][3:]) == int(number[0][3:]) + 1, str(number))

    rt.check("the person sees what waits, for one record too",
             waiting(clerk) == [step["id"], change["id"], new["id"]]
             and waiting(clerk, f"?model=agent_claim&entity=claim&recordId={near}") == [step["id"], change["id"]],
             str(waiting(clerk)))
    ways = [kc.api(token, method, f"/preparations/{change['id']}")[0]
            for token in (kc.token("ap_other"), core["ap_other"], admin, buyer) for method in ("GET", "DELETE")]
    rt.check("nobody else reads or discards it, an ADMIN included", set(ways) == {404}, str(ways))

    submitting(save, clerk, kc.token("ap_other"), buyer, admin)
    through_the_tools(connected["ap_clerk"], clerk, buyer)
    kc.api(clerk, "PATCH", path, {"amount": 6})
    now = {p["id"]: p["outdated"] for p in kc.api(clerk, "GET", "/preparations")[1]["data"]
           if p["id"] in (step["id"], change["id"], new["id"])}
    rt.check("once the record changed they are out of date, the new record is not",
             now == {step["id"]: True, change["id"]: True, new["id"]: False}, str(now))
    apply(admin, CLAIM.replace("label: Agent claims", "label: Agent claims again"))
    rt.check("a new version of the model puts that one out of date too",
             kc.api(clerk, "GET", f"/preparations/{new['id']}")[1]["data"]["outdated"])
    apply(admin, CLAIM.replace("agents: prepare", "agents: read"))
    rt.check("with the switch lowered to read none is shown or taken", waiting(clerk) == []
             and save("ap_clerk", kind="change", recordId=near, fields={"receipt": "R"})[0] == 403)
    apply(admin, CLAIM)

    rt.check("the person discards one", kc.api(clerk, "DELETE", f"/preparations/{step['id']}")[0] == 200
             and step["id"] not in waiting(clerk))
    log = kc.api(admin, "GET", "/audit-logs?action=AGENT_PREPARE&size=50")[1]["data"]["items"]
    mine = [e for e in log if e["targetId"] == str(change["id"])]
    rt.check("the audit log keeps what the agent did, without its content",
             {e["metadata"]["what"] for e in mine} == {"saved", "changed"} and "R-2" not in str(mine), str(mine)[:400])

    for step in ("retire", "remove?confirm=agent_claim"):
        status, body = kc.api(admin, "POST", f"/models/agent_claim/{step}")
        assert status == 200, (status, body)
    apply(admin, CLAIM)
    rt.check("removing the model removes them", waiting(kc.token("ap_clerk")) == []
             and kc.api(clerk, "GET", f"/preparations/{new['id']}")[0] == 404)

    failed = [case for case, ok in rt.results if not ok]
    print(f"\n{len(rt.results) - len(failed)}/{len(rt.results)} passed", failed)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
