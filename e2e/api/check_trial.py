# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Checks the trial run of a draft and the scenario of a model on a running stack:
the scenario passes and fails as written, every built-in template passes its own, a trial leaves
nothing behind and writes nothing to the real history, the roles are played with their own rights,
a refused call carries its status, and the limit of open trials holds.

Run on any stack that is up:
    python3 e2e/api/check_trial.py
"""
import glob
import json
import os
import sys

import check_api as rt
import kc

TEMPLATES = os.path.join(kc.REPO, "backend", "dx-engine", "src", "main", "resources", "templates")
NAME = "trialprobe"
MODEL = """format: 1
name: trialprobe
roles:
  - {name: REQUESTER}
  - {name: AGENT, staff: true}
entities:
  ticket:
    fields:
      title: {type: text, required: true}
    access: {REQUESTER: own, AGENT: all}
    process: {family: work_item, handler: AGENT}
"""
SCENARIO = """arazzo: 1.0.1
info: {title: Ticket flow, version: 1.0.0}
sourceDescriptions:
  - {name: api, url: ./openapi.json, type: openapi}
workflows:
  - workflowId: handled
    steps:
      - stepId: open
        operationId: createTicket
        x-dxos-role: REQUESTER
        requestBody: {payload: {title: Broken lamp}}
        successCriteria:
          - condition: $statusCode == 201
        outputs: {id: $response.body#/data/id}
      - stepId: start
        operationId: actionTicketStart
        x-dxos-role: AGENT
        parameters:
          - {name: id, in: path, value: $steps.open.outputs.id}
        successCriteria:
          - condition: $response.body#/data/status == 'in_progress'
      - stepId: refused
        operationId: actionTicketStart
        x-dxos-role: REQUESTER
        parameters:
          - {name: id, in: path, value: $steps.open.outputs.id}
        successCriteria:
          - condition: $statusCode == 403
"""


def counts():
    return [rt.psql(f"select count(*) from {table}")[1] for table in
            ("engine.record_event", "engine.outbox", "engine.admin_event", "engine.record_counter")]


def footprint():
    return rt.psql(
        "select (select count(*) from engine.trial_run)||','||(select count(*) from engine.trial_event)"
        "||','||(select count(*) from information_schema.schemata where schema_name like 'm_dxtrial_%')"
        "||','||(select count(*) from engine.act_re_deployment where name_ like 'dxtrial_%')")[1]


def main():
    rt.wait_api()
    kc.ensure_user("trial_admin", ["ADMIN"])
    kc.ensure_user("trial_other", [])
    admin, other = kc.token("trial_admin"), kc.token("trial_other")
    before = counts()

    status, body = kc.api(admin, "POST", "/models/scenario/check", {"model": MODEL, "scenario": SCENARIO})
    rt.check("TRIAL-01 a scenario that fits the model passes the check", status == 200 and body["data"]["ok"], str(body))
    status, body = kc.api(admin, "POST", "/models/scenario/check", {"model": MODEL, "scenario": SCENARIO.replace("createTicket", "createGhost")})
    rt.check("TRIAL-02 the check names an operation the model does not have", status == 200 and not body["data"]["ok"] and "createGhost" in json.dumps(body), str(body))
    status, body = kc.api(admin, "POST", "/models/scenario/check", {"model": MODEL, "scenario": SCENARIO.replace("steps:\n      - stepId: open", "steps:\n      - stepId: open\n        onFailure: []")})
    rt.check("TRIAL-03 a key of Arazzo that is not run is refused with its line", status == 200 and not body["data"]["ok"] and "onFailure" in json.dumps(body), str(body))

    status, body = kc.api(admin, "POST", "/models/scenario/run", {"model": MODEL, "scenario": SCENARIO})
    rt.check("TRIAL-04 the scenario runs and passes", status == 200 and body["data"]["ok"], json.dumps(body)[:600])
    rt.check("TRIAL-05 nothing is left after a run", footprint() == "0,0,0,0", footprint())
    rt.check("TRIAL-06 the real history, outbox, admin events and counters did not move", counts() == before, f"{before} {counts()}")

    status, body = kc.api(admin, "POST", "/models/scenario/run", {"model": MODEL, "scenario": SCENARIO.replace("$statusCode == 403", "$statusCode == 200")})
    steps = body["data"]["workflows"][0]["steps"] if status == 200 else []
    rt.check("TRIAL-07 a failing scenario names the step", status == 200 and not body["data"]["ok"] and steps and steps[-1]["id"] == "refused" and not steps[-1]["ok"], json.dumps(body)[:600])
    rt.check("TRIAL-08 nothing is left after a failed run", footprint() == "0,0,0,0", footprint())

    broken = {}
    scenarios = sorted(glob.glob(os.path.join(TEMPLATES, "scenarios", "*.arazzo.yaml")))
    for scenario in scenarios:
        name = os.path.basename(scenario).removesuffix(".arazzo.yaml")
        with open(os.path.join(TEMPLATES, f"{name}.yaml"), encoding="utf-8") as model, open(scenario, encoding="utf-8") as steps:
            status, body = kc.api(admin, "POST", "/models/scenario/run", {"model": model.read(), "scenario": steps.read()})
        if status != 200 or not body["data"]["ok"]:
            broken[name] = body
    rt.check("TRIAL-25 the scenario of every built-in template passes", scenarios and not broken, f"{len(scenarios)} scenarios {json.dumps(broken)[:600]}")

    short = "extends: purchase_request\nname: trial_short\n"
    with open(os.path.join(TEMPLATES, "scenarios", "purchase_request.arazzo.yaml"), encoding="utf-8") as steps:
        pair = {"model": short, "scenario": steps.read()}
    checked = kc.api(admin, "POST", "/models/scenario/check", pair)
    ran = kc.api(admin, "POST", "/models/scenario/run", pair)
    saved = kc.api(admin, "POST", "/model-drafts", {"content": short, "source": "console", "scenario": pair["scenario"]})
    opened = (None, None)
    if saved[0] in (200, 201):
        opened = kc.api(admin, "POST", f"/model-drafts/{saved[1]['data']['id']}/trials")
        if opened[0] in (200, 201):
            kc.api(admin, "DELETE", f"/model-trials/{opened[1]['data']['id']}")
        kc.api(admin, "DELETE", f"/model-drafts/{saved[1]['data']['id']}")
    rt.check("TRIAL-27 a file that extends a template is checked, run, saved and tried like the complete file",
             checked[1]["data"]["ok"] and ran[0] == 200 and ran[1]["data"]["ok"] and opened[0] in (200, 201), json.dumps([checked, ran, saved, opened])[:900])

    status, body = kc.api(admin, "POST", "/model-drafts", {"model": NAME, "content": MODEL, "source": "console", "base": 0, "scenario": SCENARIO})
    rt.check("TRIAL-09 a draft keeps its scenario", status in (200, 201) and body["data"]["scenario"] is not None, str(body))
    draft, revision = body["data"]["id"], body["data"]["revision"]
    status, body = kc.api(admin, "POST", f"/model-drafts/{draft}/scenario/run")
    rt.check("TRIAL-10 the scenario of a draft runs", status == 200 and body["data"]["ok"], json.dumps(body)[:400])
    status, body = kc.api(admin, "PUT", f"/model-drafts/{draft}", {"content": MODEL, "revision": revision, "scenario": SCENARIO.replace("createTicket", "createGhost")})
    rt.check("TRIAL-11 a scenario that does not fit the model is not saved", status == 400, str(body))
    stale = [kc.api(admin, "POST", f"/model-drafts/{draft}/{what}?revision={revision + 1}") for what in ("scenario/run", "trials")]
    rt.check("TRIAL-28 a revision of the draft other than the one read is not run",
             all(status == 409 and body["data"]["reason"] == "DRAFT_CHANGED" for status, body in stale), str(stale))

    status, body = kc.api(admin, "POST", f"/model-drafts/{draft}/trials")
    rt.check("TRIAL-12 a trial of the draft opens", status in (200, 201) and body["data"]["model"].startswith("dxtrial_"), str(body))
    trial = body["data"]["id"]
    rt.check("TRIAL-13 the trial lists the roles and operations", set(body["data"]["roles"]) == {"REQUESTER", "AGENT"} and "createTicket" in body["data"]["operations"]["ticket"], str(body))
    status, body = kc.api(admin, "POST", f"/model-trials/{trial}/calls", {"role": "REQUESTER", "operationId": "createTicket", "body": {"title": "x"}})
    rt.check("TRIAL-14 a call as a role creates a record", status == 200 and body["data"]["status"] == 201, str(body))
    record = body["data"]["data"]["id"]
    status, body = kc.api(admin, "POST", f"/model-trials/{trial}/calls", {"role": "REQUESTER", "operationId": "actionTicketStart", "parameters": {"id": str(record)}})
    rt.check("TRIAL-15 a role has only its own rights", status == 200 and body["data"]["status"] == 403, str(body))
    status, body = kc.api(admin, "POST", f"/model-trials/{trial}/calls", {"role": "REQUESTER", "operationId": "createTicket", "body": {}})
    rt.check("TRIAL-26 a call with invalid data carries its 400 and the field",
             status == 200 and body["data"]["status"] == 400 and body["data"]["data"] == {"title": "is required"}, f"{status} {body}")
    status, body = kc.api(admin, "POST", f"/model-trials/{trial}/calls", {"role": "AGENT", "operationId": "eventsTicket", "parameters": {"id": str(record)}})
    rt.check("TRIAL-16 the record has its history inside the trial", status == 200 and len(body["data"]["data"]) >= 1, str(body))
    rt.check("TRIAL-17 the trial model is not listed", "dxtrial_" not in json.dumps(kc.api(admin, "GET", "/models")[1]))
    rt.check("TRIAL-18 the real history did not move while the trial is open", counts()[:3] == before[:3], f"{before} {counts()}")
    rt.check("TRIAL-19 another account cannot use the trial", kc.api(other, "POST", f"/model-trials/{trial}/calls", {"role": "AGENT", "operationId": "listTicket"})[0] in (401, 403))

    extra = []
    for _ in range(3):
        status, body = kc.api(admin, "POST", f"/model-drafts/{draft}/trials")
        if status in (200, 201):
            extra.append(body["data"]["id"])
    rt.check("TRIAL-20 at the limit the oldest trial of the same account gives way",
             len(extra) == 3 and kc.api(admin, "GET", f"/model-trials/{trial}")[0] == 404, f"{len(extra)} {body}")

    kc.ensure_user("trial_admin2", ["ADMIN"])
    status, body = kc.api(kc.token("trial_admin2"), "POST", f"/model-drafts/{draft}/trials")
    rt.check("TRIAL-24 the trials of another account stay", status == 409 and "TRIAL_LIMIT" in json.dumps(body), f"{status} {body}")

    for opened in [trial] + extra:
        kc.api(admin, "DELETE", f"/model-trials/{opened}")
    rt.check("TRIAL-21 closing again does nothing", kc.api(admin, "DELETE", f"/model-trials/{trial}")[0] == 200)
    rt.check("TRIAL-22 nothing is left after the trials are closed", footprint() == "0,0,0,0", footprint())
    status, body = kc.api(admin, "GET", "/history/verify")
    rt.check("TRIAL-23 the history chain is intact", status == 200 and body["data"].get("intact", True) is True, str(body))
    kc.api(admin, "DELETE", f"/model-drafts/{draft}")

    failed = [case for case, ok in rt.results if not ok]
    print(f"\n{len(rt.results) - len(failed)}/{len(rt.results)} passed", failed)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
