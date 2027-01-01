# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Checks of the webhook for the history lines of records.

Run after check_users.py on the same stack (it applies the onestop model when it is missing):
    python3 e2e/api/check_events.py
The script starts a receiver on this machine, restarts the backend with its address, and leaves the
backend without a webhook at the end.
"""
import hashlib
import hmac
import json
import os
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import check_api as rt
import kc

SECRET = "check-events-secret"
KEYS = {"schemaVersion", "eventId", "model", "entity", "recordId", "action", "fromStatus", "toStatus", "actor",
        "actorName", "prepared", "at", "hash"}
BASE = "/data/onestop/request"
received = []
mode = {"answer": 200}
lock = threading.Lock()
# The backend looks at the outbox and sweeps for overdue records often, so a check waits seconds, not minutes.
FAST = {"DXOS_OUTBOX_POLL_MS": "500", "DXOS_OVERDUE_SWEEP_MS": "5000"}
SETTLE = 3


class Receiver(BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0)))
        good = "sha256=" + hmac.new(SECRET.encode(), body, hashlib.sha256).hexdigest()
        with lock:
            code = mode["answer"]
            received.append({"code": code, "body": json.loads(body), "signed": self.headers.get("X-Dxos-Signature") == good,
                             "header": self.headers.get("X-Dxos-Event-Id"), "type": self.headers.get("Content-Type")})
        self.send_response(code)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def log_message(self, *args):
        pass


def start_backend(extra_env=None):
    env = dict(os.environ, **FAST, **(extra_env or {}))
    subprocess.run(rt.COMPOSE + ["up", "-d", "backend"], capture_output=True, text=True, cwd=f"{rt.REPO}/deploy", env=env)
    assert rt.wait_api(), "backend did not come back"


def gateway():
    # The address of this machine as the backend container sees it, on the default network of the stack: the backend
    # is on other networks too.
    container = rt.sh(rt.COMPOSE + ["ps", "-q", "backend"]).stdout.strip()
    networks = json.loads(rt.sh(["docker", "inspect", "-f", "{{json .NetworkSettings.Networks}}", container]).stdout)
    return next(network["Gateway"] for name, network in networks.items() if name.endswith("_default"))


def delivered(event_id=None, code=200):
    with lock:
        return [r for r in received if r["code"] == code and (event_id is None or r["body"]["eventId"] == event_id)]


def wait_for(condition, seconds):
    end = time.time() + seconds
    while time.time() < end:
        if condition():
            return True
        time.sleep(0.5)
    return condition()


def count(sql):
    return int(rt.psql(sql)[1])


def act(token, record, action, body=None):
    return kc.api(token, "POST", f"{BASE}/{record}/actions/{action}", body or {})


def main():
    assert rt.wait_api(), "the backend does not answer"
    kc.ensure_client()
    kc.ensure_user("admin1", ["ADMIN"])
    admin = kc.token("admin1")
    status, models = kc.api(admin, "GET", "/models")
    if not any(m.get("model") == "onestop" for m in models["data"]):
        status, _ = kc.api(admin, "POST", "/models/apply", rt.read("backend/dx-engine/src/main/resources/templates/onestop.yaml"), rt.YAML)
        assert status == 200, status
    kc.ensure_user("stu1", ["onestop/STUDENT"])
    officer_id = kc.ensure_user("off1", ["onestop/OFFICER"], ["DAO_TAO"])
    stu, off = kc.token("stu1"), kc.token("off1")

    server = ThreadingHTTPServer(("0.0.0.0", 0), Receiver)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    webhook = {"DXOS_WEBHOOK_URL": f"http://{gateway()}:{server.server_port}/hook", "DXOS_WEBHOOK_SECRET": SECRET}
    first_line = count("select coalesce(max(id), 0) from engine.record_event") + 1
    queued = count("select count(*) from engine.outbox where topic = 'record.event'")
    start_backend(webhook)

    status, created = kc.api(stu, "POST", BASE, {"reason": "secret reason", "kind": "Phúc khảo", "department": "DAO_TAO"})
    record = created["data"]["id"]
    kc.api(stu, "PATCH", f"{BASE}/{record}", {"reason": "second reason"})
    kc.api(off, "POST", f"{BASE}/{record}/assign", {"assignee": officer_id})
    act(off, record, "return", {"note": "secret note"})
    act(stu, record, "resubmit")
    status, note = kc.api(stu, "POST", "/data/onestop/request_note", {"request": record, "note": "secret note two"})
    kc.api(stu, "DELETE", f"/data/onestop/request_note/{note['data']['id']}")
    act(off, record, "approve")
    wait_for(lambda: len(delivered()) >= 10, 30)
    got = sorted(delivered(), key=lambda r: r["body"]["eventId"])

    rt.check("EV-01 every change of the record reaches the webhook once, in the order of eventId",
             [r["body"]["action"] for r in got] == ["created", "updated", "assigned", "return", "resubmit", "created", "lines_changed", "deleted", "lines_changed", "approve"],
             str([r["body"]["action"] for r in got]))
    rt.check("EV-02 each request is signed with the secret and carries its event id", bool(got) and all(r["signed"] and r["header"] == str(r["body"]["eventId"]) and r["type"] == "application/json" for r in got))
    rt.check("EV-03 the message holds only ids, statuses, the actor, the time and the hash of the line", bool(got) and all(set(r["body"]) - {"webUrl"} == KEYS and r["body"]["schemaVersion"] == 1 for r in got))
    hashes = rt.psql("select string_agg(id || ':' || hash, ',' order by id) from engine.record_event where id in ("
                     + ",".join(str(r["body"]["eventId"]) for r in got) + ")")[1]
    rt.check("EV-03 and the hash is the one the history chain holds",
             hashes == ",".join(f"{r['body']['eventId']}:{r['body']['hash']}" for r in got), hashes[:120])
    rt.check("EV-04 no content of the record or of a note is in the message", "secret" not in json.dumps([r["body"] for r in got]))
    # The core mode has no web app, so webUrl is absent there.
    rt.check("EV-28 webUrl, when present, opens the record on the web app",
             bool(got) and all(r["body"].get("webUrl") is None or r["body"]["webUrl"].endswith(f"/onestop-{r['body']['entity']}/{r['body']['recordId']}/show") for r in got))
    rt.check("EV-05 the statuses of a step are before and after", got[9]["body"]["fromStatus"] == "submitted" and got[9]["body"]["toStatus"] == "approved" and got[9]["body"]["actor"] != "system")
    lines = count(f"select count(*) from engine.record_event where id >= {first_line}")
    queued_now = count("select count(*) from engine.outbox where topic = 'record.event'") - queued
    rt.check("EV-06 every line of the history has one message in the outbox", lines == queued_now and lines >= 8, f"{lines} lines, {queued_now} messages")

    boundary = "dxosevents"
    upload = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"evidence-name.pdf\"\r\nContent-Type: application/pdf\r\n\r\n").encode() + b"%PDF-1.4 x" + f"\r\n--{boundary}--\r\n".encode()
    status, open_record = kc.api(stu, "POST", BASE, {"reason": "with a file", "kind": "Phúc khảo", "department": "DAO_TAO"})
    status, _ = kc.api(stu, "POST", f"{BASE}/{open_record['data']['id']}/files?field=evidence", upload, f"multipart/form-data; boundary={boundary}")
    wait_for(lambda: any(r["body"]["action"] == "file_added" for r in delivered()), 30)
    files = [r for r in delivered() if r["body"]["action"] == "file_added"]
    rt.check("EV-07 an attachment is reported without its file name", status == 200 and len(files) == 1 and "evidence-name" not in json.dumps(files[0]["body"]))

    mode["answer"] = 500
    status, late = kc.api(stu, "POST", BASE, {"reason": "while the receiver fails", "kind": "Hoãn thi", "department": "DAO_TAO"})
    event = count(f"select max(id) from engine.record_event where record_id = {late['data']['id']} and entity = 'request'")
    wait_for(lambda: len(delivered(event, 500)) >= 2, 40)
    tried = len(delivered(event, 500))
    mode["answer"] = 200
    ok = wait_for(lambda: len(delivered(event)) >= 1, 120)
    time.sleep(SETTLE)
    rt.check("EV-08 a message the receiver refused is tried again and delivered once when it answers", tried >= 2 and ok and len(delivered(event)) == 1, f"{tried} refused, {len(delivered(event))} delivered")

    status, stale = kc.api(stu, "POST", BASE, {"reason": "late", "kind": "Hoãn thi", "department": "DAO_TAO"})
    stale_id = stale["data"]["id"]
    rt.psql(f"update m_onestop.request set handle_by = now() - interval '1 hour' where id = {stale_id}")
    overdue = lambda: [r for r in delivered() if r["body"]["action"] == "overdue" and r["body"]["recordId"] == stale_id]
    rt.check("EV-09 a record past its deadline is reported once with the system as the actor", wait_for(overdue, 40) and len(overdue()) == 1 and overdue()[0]["body"]["actor"] == "system" and overdue()[0]["signed"])

    # A message the receiver always refuses stops after the set number of tries; a retry gives one more.
    start_backend({**webhook, "DXOS_OUTBOX_MAX_ATTEMPTS": "3"})
    mode["answer"] = 500
    status, doomed = kc.api(stu, "POST", BASE, {"reason": "receiver never answers", "kind": "Hoãn thi", "department": "DAO_TAO"})
    doomed_event = count(f"select max(id) from engine.record_event where record_id = {doomed['data']['id']} and entity = 'request'")
    doomed_where = f"topic = 'record.event' and payload->>'eventId' = '{doomed_event}'"
    wait_for(lambda: count(f"select count(*) from engine.outbox where {doomed_where} and next_attempt_at = 'infinity'") == 1, 90)
    wait_for(lambda: False, SETTLE)
    status, listing = kc.api(admin, "GET", "/outbox?status=stopped&size=100")
    mine = [m for m in listing["data"]["page"]["items"] if json.loads(m["payload"]).get("eventId") == doomed_event]
    rt.check("EV-13 a message stops after the set number of tries and the console lists it as stopped",
             len(delivered(doomed_event, 500)) == 3 and len(mine) == 1 and mine[0]["stopped"] and mine[0]["next_attempt_at"] is None
             and listing["data"]["counts"]["stopped"] >= 1,
             f"{len(delivered(doomed_event, 500))} tries, listed {len(mine)}")
    status, _ = kc.api(admin, "POST", f"/outbox/{mine[0]['id']}/retry")
    wait_for(lambda: len(delivered(doomed_event, 500)) >= 4, 30)
    wait_for(lambda: False, SETTLE)
    rt.check("EV-14 a retry gives a stopped message one more try and it stops again",
             status == 200 and len(delivered(doomed_event, 500)) == 4
             and count(f"select count(*) from engine.outbox where {doomed_where} and next_attempt_at = 'infinity' and delivered_at is null") == 1,
             f"{len(delivered(doomed_event, 500))} tries")
    mode["answer"] = 200
    kc.api(admin, "POST", f"/outbox/{mine[0]['id']}/retry")
    rt.check("EV-15 a stopped message is delivered by a retry once the receiver answers",
             wait_for(lambda: len(delivered(doomed_event)) == 1, 30)
             and count(f"select count(*) from engine.outbox where {doomed_where} and delivered_at is not null") == 1)

    # The object of a removed file is deleted after the delay; while the store is down the delete is tried again.
    bucket = next(line.split("=", 1)[1].strip() for line in open(kc.ENV_FILE) if line.startswith("S3_BUCKET="))
    start_backend({**webhook, "DXOS_FILE_DELETE_DELAY": "25s"})
    status, holder = kc.api(stu, "POST", BASE, {"reason": "with a file to remove", "kind": "Phúc khảo", "department": "DAO_TAO"})
    held = holder["data"]["id"]
    kc.api(stu, "POST", f"{BASE}/{held}/files?field=evidence", upload, f"multipart/form-data; boundary={boundary}")
    key = rt.psql(f"select object_key from engine.attachment where model = 'onestop' and entity = 'request' and record_id = {held}")[1]
    file_id = rt.psql(f"select id from engine.attachment where object_key = '{key}'")[1]
    # The store answers on S3 only, signed with the key of the container.
    in_store = lambda: rt.sh(rt.COMPOSE + ["exec", "-T", "seaweedfs", "sh", "-c",
                                          'curl -s -o /dev/null -w "%{http_code}" -I --aws-sigv4 "aws:amz:us-east-1:s3" '
                                          '--user "$AWS_ACCESS_KEY_ID:$AWS_SECRET_ACCESS_KEY" '
                                          f'"http://127.0.0.1:8333/{bucket}/{key}"']).stdout.strip() == "200"
    stored = in_store()
    status, _ = kc.api(stu, "DELETE", f"{BASE}/{held}/files/{file_id}")
    waiting = count(f"select count(*) from engine.outbox where topic = 'file.delete' and idempotency_key = 'file.delete:{key}' "
                    "and delivered_at is null and next_attempt_at > now() + interval '10 seconds'")
    rt.check("EV-16 a removed file leaves the store only after the delay", stored and status == 200 and waiting == 1 and in_store(),
             f"stored {stored}, {waiting} waiting")
    rt.sh(rt.COMPOSE + ["stop", "seaweedfs"])
    delete_where = f"topic = 'file.delete' and idempotency_key = 'file.delete:{key}'"
    wait_for(lambda: count(f"select attempts from engine.outbox where {delete_where}") >= 1, 90)
    refused = count(f"select attempts from engine.outbox where {delete_where} and delivered_at is null")
    rt.sh(rt.COMPOSE + ["up", "-d", "--wait", "seaweedfs"])
    wait_for(lambda: count(f"select count(*) from engine.outbox where {delete_where} and delivered_at is not null") == 1, 90)
    rt.check("EV-17 the delete is tried again while the store is down and the object is gone once it is back",
             refused >= 1 and not in_store(), f"{refused} refused tries, in store: {in_store()}")

    start_backend({**webhook, "ENGINE_FAULT_AFTER_DECISION": "true"})
    status, fresh = kc.api(stu, "POST", BASE, {"reason": "rollback", "kind": "Hoãn thi", "department": "DAO_TAO"})
    # Only this record is counted: the sweep for overdue records may write lines of other records meanwhile.
    rid = fresh["data"]["id"]
    lines = f"select count(*) from engine.record_event where entity = 'request' and record_id = {rid}"
    messages = f"select count(*) from engine.outbox where topic = 'record.event' and entity = 'request' and record_id = {rid}"
    sent = lambda: len([r for r in received if r["body"]["recordId"] == rid])
    # The line of the creation is delivered first; the snapshot is taken once it has arrived, however slow the runner is.
    assert wait_for(lambda: sent() == 1, 60), "the creation line did not reach the receiver"
    wait_for(lambda: False, SETTLE)
    before_lines = count(lines)
    before_messages = count(messages)
    seen = sent()
    status, _ = act(off, rid, "approve")
    wait_for(lambda: False, SETTLE)
    rt.check("EV-10 a decision that is rolled back leaves no line, no message and no request",
             status == 500 and count(lines) == before_lines and count(messages) == before_messages and sent() == seen,
             f"status {status}, lines {count(lines)}/{before_lines}, messages {count(messages)}/{before_messages}, sent {sent()}/{seen}")

    rt.psql("insert into engine.outbox (topic, idempotency_key, model, entity, record_id, payload, delivered_at) values "
            "('record.event', 'check-old', 'onestop', 'request', 1, '{}', now() - interval '40 days'), "
            "('record.event', 'check-recent', 'onestop', 'request', 1, '{}', now() - interval '1 day')")
    start_backend({"DXOS_WEBHOOK_URL": "", "DXOS_WEBHOOK_SECRET": ""})
    seen = len(received)
    lines_before = count("select count(*) from engine.record_event")
    messages_before = count("select count(*) from engine.outbox where topic = 'record.event'")
    kc.api(stu, "PATCH", f"{BASE}/{fresh['data']['id']}", {"reason": "no webhook"})
    wait_for(lambda: False, SETTLE)
    rt.check("EV-11 without an address the history is written and nothing is queued or sent",
             count("select count(*) from engine.record_event") == lines_before + 1
             and count("select count(*) from engine.outbox where topic = 'record.event'") == messages_before and len(received) == seen)
    rt.check("EV-12 a message delivered long ago is deleted and a recent one is kept",
             count("select count(*) from engine.outbox where idempotency_key = 'check-old'") == 0
             and count("select count(*) from engine.outbox where idempotency_key = 'check-recent'") == 1)
    rt.psql("delete from engine.outbox where idempotency_key = 'check-recent'")

    status, body = kc.api(admin, "GET", "/history/verify")
    rt.check("EV-18 the history chain is intact", status == 200 and body["data"]["intact"] is True and body["data"]["firstBreak"] is None, str(body.get("data")))
    code, first = rt.psql("select min(id) from engine.record_event")
    rt.psql(f"update engine.record_event set action = action || 'x' where id = {first}")
    status, body = kc.api(admin, "GET", "/history/verify")
    broken = (body.get("data") or {}).get("firstBreak") or {}
    rt.check("EV-19 a changed line is named as the first break", status == 200 and body["data"]["intact"] is False
             and str(broken.get("id")) == first and broken.get("reason") == "its content was changed", str(body.get("data")))
    rt.psql(f"update engine.record_event set action = left(action, length(action) - 1) where id = {first}")
    status, body = kc.api(admin, "GET", "/history/verify")
    rt.check("EV-20 the chain is intact again once the line is put back", status == 200 and body["data"]["intact"] is True, str(body.get("data")))

    # EV-21 to EV-23: a receiver that kept the hashes sees a rewrite that recomputes the whole chain.
    sys.path.insert(0, os.path.join(kc.REPO, "examples", "history-witness"))
    import witness

    def read_feed():
        found, after = {}, 0
        while True:
            status, page = kc.api(admin, "GET", f"/events?after={after}&size=500")
            for item in page["data"]["items"]:
                found[int(item["eventId"])] = item["hash"]
            if not page["data"]["more"]:
                return found
            after = int(page["data"]["next"])

    def rewrite_chain(line, suffix_change):
        change = "action || 'x'" if suffix_change else "left(action, length(action) - 1)"
        rt.psql("DO $$ DECLARE r record; before text; BEGIN "
                f"SELECT hash INTO before FROM engine.record_event WHERE id < {line} ORDER BY id DESC LIMIT 1; "
                f"FOR r IN SELECT id FROM engine.record_event WHERE id >= {line} ORDER BY id LOOP "
                f"UPDATE engine.record_event SET prev_hash = before, action = CASE WHEN id = {line} THEN {change} ELSE action END WHERE id = r.id; "
                "UPDATE engine.record_event e SET hash = engine.record_event_hash(before, e) WHERE e.id = r.id RETURNING e.hash INTO before; "
                "END LOOP; END $$")

    kept = read_feed()
    matched, changed, gone = witness.compare(kept, read_feed())
    rt.check("EV-21 the hashes a receiver kept match the system", matched == len(kept) and not changed and not gone, f"{matched}/{len(kept)} {changed[:3]} {gone[:3]}")
    line = min(kept)
    rewrite_chain(line, True)
    status, body = kc.api(admin, "GET", "/history/verify")
    matched, changed, gone = witness.compare(kept, read_feed())
    rt.check("EV-22 a rewrite that recomputes the chain is seen by the receiver", changed[:1] == [line] and not gone and matched == 0, f"changed {changed[:3]} gone {gone[:3]} matched {matched}; verify says {(body.get('data') or {}).get('intact')}")
    rewrite_chain(line, False)
    matched, changed, gone = witness.compare(kept, read_feed())
    rt.check("EV-23 and nothing differs once the line is put back", matched == len(kept) and not changed and not gone, f"{matched}/{len(kept)} {changed[:3]} {gone[:3]}")
    # EV-24 to EV-27: the hash is versioned, and a v3 line keeps its name, note and detail out of it.
    code, line_v3 = rt.psql("select id from engine.record_event where hash_version = 3 and actor <> 'system' order by id limit 1")
    code, hash_before = rt.psql(f"select hash from engine.record_event where id = {line_v3}")
    rt.check("EV-24 new lines use hash version 3", line_v3.isdigit(), line_v3)
    anchor_status, _ = kc.api(admin, "POST", "/history/anchor")
    rt.psql(f"update engine.record_event set actor_name = 'Removed User', note = 'removed note', detail = '{{\"removed\":true}}' where id = {line_v3}")
    status, body = kc.api(admin, "GET", "/history/verify")
    code, hash_after = rt.psql(f"select hash from engine.record_event where id = {line_v3}")
    rt.check("EV-25 the name, note and detail of a v3 line can change without breaking the chain or its anchor",
             anchor_status == 200 and status == 200 and body["data"]["intact"] is True and body["data"]["anchors"] > 0 and hash_before == hash_after,
             str(body.get("data")))
    rt.psql(f"update engine.record_event set actor = actor || 'x' where id = {line_v3}")
    status, body = kc.api(admin, "GET", "/history/verify")
    broken = (body.get("data") or {}).get("firstBreak") or {}
    rt.check("EV-26 changing who did a v3 line breaks the chain at that line",
             status == 200 and body["data"]["intact"] is False and str(broken.get("id")) == line_v3, str(body.get("data")))
    rt.psql(f"update engine.record_event set actor = left(actor, length(actor) - 1) where id = {line_v3}")
    code, legacy = rt.psql("insert into engine.record_event (model, entity, record_id, action, actor, actor_name, hash_version) "
                           "values ('onestop', 'request', 0, 'legacy_check', 'legacy-user', 'Legacy User', 1) returning id")
    legacy = legacy.splitlines()[0]  # psql prints the command tag after the returned row
    rt.psql(f"update engine.record_event e set prev_hash = p.hash, hash = engine.record_event_hash(p.hash, e) "
            f"from (select hash from engine.record_event where id < {legacy} order by id desc limit 1) p where e.id = {legacy}")
    status, body = kc.api(admin, "GET", "/history/verify")
    rt.check("EV-27 a v1 line written after v3 lines still verifies in the same chain",
             status == 200 and body["data"]["intact"] is True, str(body.get("data")))
    server.shutdown()

    failed = [case for case, ok in rt.results if not ok]
    print(f"\n{len(rt.results) - len(failed)}/{len(rt.results)} passed", failed)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
