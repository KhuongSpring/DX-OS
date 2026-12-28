# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Checks of changing a model that already holds data.

Run after check_case.py on the same stack:
    python3 e2e/api/check_change.py
"""
import hashlib
import re
import sys

import check_api as rt
import kc

YAML = rt.YAML
BASE = "/data/shop/order"
V1 = """format: 0
name: shop
roles:
  - name: BUYER
  - name: SELLER
entities:
  category:
    fields:
      title: {type: text, required: true}
    access: {BUYER: read, SELLER: all}
  order:
    fields:
      item: {type: text, required: true}
      code: {type: text, unique: true}
      kind: {type: choice, options: [book, pen, bag]}
      memo: {type: text}
      category: {type: reference, to: category}
    access: {BUYER: own, SELLER: all}
    process: {family: approval, handler: SELLER}
"""


def plan(admin, content):
    status, body = kc.api(admin, "POST", "/models/plan", content, YAML)
    assert status == 200, (status, body)
    return body["data"]


def apply(admin, content, base=None, accept=None):
    query = "&".join(f"{k}={v}" for k, v in (("base", base), ("accept", accept)) if v is not None)
    return kc.api(admin, "POST", f"/models/apply?{query}", content, YAML)


def kinds(the_plan):
    return {(c["kind"], c["field"]) for c in the_plan["changes"]}


def extends_template(admin):
    template = rt.read("backend/dx-engine/src/main/resources/templates/notes.yaml")
    field = "      body: {type: text, label: Nội dung}\n"
    tag = "      tag: {type: text, label: Nhãn}\n"
    full = template.replace("name: notes\n", "name: ext_notes\n", 1).replace(field, field + tag, 1)
    short = "extends: notes\nname: ext_notes\nentities:\n  note:\n    fields:\n" + tag

    from_full, from_short = plan(admin, full), plan(admin, short)
    rt.check("T7-12 a file that extends a template plans like the complete file",
             from_short["action"] == "create" and from_short["statements"] == from_full["statements"], str(from_short["action"]))
    status, body = kc.api(admin, "POST", "/models/merge", short, YAML)
    merged = body["data"]["content"] if status == 200 else ""
    pin = f"# extends: notes sha256:{hashlib.sha256(template.encode()).hexdigest()}"
    rt.check("T7-12 merge returns the complete file with the template pinned on its first line",
             status == 200 and body["data"]["template"] == "notes" and merged.splitlines()[:1] == [pin], merged[:120])
    rt.check("T7-12 the merged file plans like the complete file",
             plan(admin, merged)["statements"] == from_full["statements"])
    status, body = kc.api(admin, "POST", "/models/merge", full, YAML)
    rt.check("T7-12 a file without extends comes back unchanged",
             status == 200 and body["data"]["template"] is None and body["data"]["content"] == full, str(status))

    status, body = kc.api(admin, "POST", "/models/plan", "extends: no_such_template\nname: ext_x\n", YAML)
    message = body["data"][0] if status == 400 and isinstance(body.get("data"), list) and body["data"] else ""
    rt.check("T7-12 an unknown template is refused and the library is listed",
             "unknown template no_such_template, available:" in message and "notes" in message, f"{status} {message}")
    status, body = kc.api(admin, "POST", "/models/plan", "extends: notes\nname: ext_x\nformat: 2\n", YAML)
    rt.check("T7-12 a problem of the file carries the line of the file",
             status == 400 and "line 3" in str(body.get("data")), f"{status} {body.get('data')}")

    broken = short.replace("{type: text, label: Nhãn}", "{type: nope}")
    status, body = kc.api(admin, "POST", "/models/plan", broken, YAML)
    rt.check("T7-12 a problem found after the merge says the lines are those of the merged file",
             status == 400 and "merged with template notes" in str(body.get("data")), f"{status} {body.get('data')}")

    refused = {}
    for guide in ("docs/02_build/MODEL.md", "docs/en/02_build/MODEL_EN.md"):
        example = re.search(r"```yaml\n(extends: .*?)```", rt.read(guide), re.S).group(1)
        status, body = kc.api(admin, "POST", "/models/plan", example, YAML)
        if status != 200:
            refused[guide] = body.get("data")
    rt.check("T7-12 the example of the guide plans", not refused, str(refused))

    status, body = apply(admin, short)
    rt.check("T7-12 apply of the extending file", status == 200 and body["data"]["status"] == "applied", f"{status} {body}")
    code, stored = rt.psql("select content from engine.model_version where model='ext_notes' and version=1")
    rt.check("T7-12 the stored version is the merged file", stored.strip() == merged.strip(), stored[:120])
    status, body = apply(admin, short)
    rt.check("T7-12 the same extending file applies as unchanged", status == 200 and body["data"]["status"] == "unchanged", f"{status} {body}")


def main():
    kc.ensure_client()
    admin = kc.token("admin1")
    status, body = apply(admin, V1)
    rt.check("T7-01 first apply goes through the same path", status == 200 and body["data"]["version"] == 1, f"{status} {body}")
    rt.check("T7-01 report role reads the new tables", rt.psql("select count(*) from m_shop.order", user="report_ro", password=kc.ENV["REPORT_DB_PASSWORD"])[0] == 0)
    collision = """format: 0
name: other
roles:
  - name: SELLER
entities:
  item:
    fields:
      title: {type: text, required: true}
    access: {SELLER: all}
"""
    collision_plan = plan(admin, collision)
    rt.check("T7-01 a role name of another model may be used again", collision_plan["action"] == "create" and not collision_plan["rejections"], str(collision_plan["rejections"]))
    again = plan(admin, V1)
    rt.check("T7-01 plan of the same file is empty", again["action"] == "unchanged" and again["statements"] == [], str(again))

    kc.ensure_user("buyer1", ["shop/BUYER"])
    kc.ensure_user("seller1", ["shop/SELLER"])
    buyer, seller = kc.token("buyer1"), kc.token("seller1")
    status, cat = kc.api(seller, "POST", "/data/shop/category", {"title": "Sách"})
    ids = []
    for i in range(5):
        status, body = kc.api(buyer, "POST", BASE, {"item": f"item {i}", "code": f"c{i}", "kind": "book", "memo": f"memo {i}", "category": cat["data"]["id"]})
        ids.append(body["data"]["id"])
    rt.check("T7-01 data exists", len(ids) == 5 and status == 200, str(ids))
    status, body = kc.api(seller, "POST", f"{BASE}/{ids[0]}/actions/approve", {})
    rt.check("T7-01 one record decided", status == 200)
    rt.psql("insert into m_shop.order (created_by, process_version, item, code) select 'seed', (select version from engine.process_version where model = 'shop' and entity = 'order'), 'bulk ' || g, 'b' || g from generate_series(1, 1000) g")

    # T7-02: a safe change needs no confirmation and no rebuild.
    v2 = V1.replace("      memo: {type: text}\n", "      memo: {type: text}\n      priority: {type: number}\n")
    the_plan = plan(admin, v2)
    rt.check("T7-02 plan level safe", the_plan["level"] == "SAFE" and ("ADD_FIELD", "priority") in kinds(the_plan) and the_plan["fromVersion"] == 1 and the_plan["version"] == 2, str(the_plan))
    rt.check("T7-02 plan shows the statement", any("priority" in s for s in the_plan["statements"]), str(the_plan["statements"]))
    code, cols = rt.psql("select count(*) from information_schema.columns where table_schema='m_shop' and table_name='order' and column_name='priority'")
    rt.check("T7-02 the plan changes nothing", cols == "0", cols)
    status, _ = apply(admin, v2)
    rt.check("T7-02 apply without base is out of date", status == 409, str(status))
    status, _ = apply(admin, v2, base=9)
    rt.check("T7-02 a stale base is refused", status == 409, str(status))
    status, body = apply(admin, v2, base=1)
    rt.check("T7-02 apply", status == 200 and body["data"]["version"] == 2, f"{status} {body}")
    status, body = kc.api(buyer, "PATCH", f"{BASE}/{ids[1]}", {"priority": 3})
    rt.check("T7-02 API serves the new field at once", status == 200 and body["data"]["priority"] == 3, f"{status} {body}")
    status, meta = kc.api(buyer, "GET", "/meta/models")
    fields = [f["name"] for m in meta["data"] if m["name"] == "shop" for e in m["entities"] if e["name"] == "order" for f in e["fields"]]
    rt.check("T7-02 metadata shows it", "priority" in fields, str(fields))

    # T7-03: rename with unique, reference and rows; the preview matches the real apply.
    v3 = v2.replace("      code: {type: text, unique: true}", "      serial: {type: text, unique: true, renamed_from: code}")
    v3 = v3.replace("      memo: {type: text}", "      note: {type: text, renamed_from: memo}")
    v3 = v3.replace("      category: {type: reference, to: category}", "      group_of: {type: reference, to: category, renamed_from: category}")
    the_plan = plan(admin, v3)
    rt.check("T7-03 rename needs a confirmation", the_plan["level"] == "MIGRATION" and {("RENAME_FIELD", "serial"), ("RENAME_FIELD", "note"), ("RENAME_FIELD", "group_of")} <= kinds(the_plan), str(the_plan["changes"]))
    rt.check("T7-03 only renames in the plan", all(s.startswith("RENAME") for s in the_plan["statements"]), str(the_plan["statements"]))
    status, _ = apply(admin, v3, base=2)
    rt.check("T7-03 refused without accept", status == 409, str(status))
    status, body = apply(admin, v3, base=2, accept="MIGRATION")
    rt.check("T7-03 apply", status == 200 and body["data"]["version"] == 3, f"{status} {body}")
    code, rows = rt.psql("select count(*), count(serial), count(note), count(group_of) from m_shop.order where created_by <> 'seed'")
    rt.check("T7-03 values are kept", rows == "5|5|5|5", rows)
    status, body = kc.api(buyer, "GET", f"{BASE}/{ids[1]}")
    rt.check("T7-03 API uses the new names", status == 200 and body["data"]["note"] == "memo 1" and body["data"]["priority"] == 3, str(body))
    status, _ = kc.api(buyer, "POST", BASE, {"item": "x", "serial": "c1"})
    rt.check("T7-03 unique still holds", status == 400, str(status))
    status, _ = kc.api(buyer, "POST", BASE, {"item": "x", "group_of": 99999})
    rt.check("T7-03 foreign key still holds", status == 400, str(status))
    same = plan(admin, v3)
    rt.check("T7-03 same file again is unchanged", same["action"] == "unchanged", str(same))

    # T7-04: rows that break a new rule stop the change and are listed.
    code, _ = rt.psql(f"update m_shop.order set note = null where id in ({ids[2]}, {ids[3]})")
    rt.psql("delete from m_shop.order where created_by = 'seed'")
    v4 = v3.replace("      note: {type: text, renamed_from: memo}", "      note: {type: text, required: true}")
    the_plan = plan(admin, v4)
    violation = the_plan["violations"][0] if the_plan["violations"] else {}
    rt.check("T7-04 violation listed with its rows", the_plan["action"] == "rejected" and violation.get("rows") == 2 and set(violation.get("sample", [])) == {ids[2], ids[3]} and violation.get("field") == "note", str(the_plan))
    status, _ = apply(admin, v4, base=3, accept="LOSS")
    rt.check("T7-04 apply is refused", status == 409, str(status))
    code, nullable = rt.psql("select is_nullable from information_schema.columns where table_schema='m_shop' and table_name='order' and column_name='note'")
    rt.check("T7-04 nothing changed", nullable == "YES", nullable)
    code, leftover = rt.psql("select count(*) from pg_constraint where conrelid='m_shop.order'::regclass and conname like '%not_null%'")
    rt.check("T7-04 no constraint left behind", leftover == "0", leftover)
    v4u = v3.replace("      item: {type: text, required: true}", "      item: {type: text, required: true, unique: true}")
    rt.psql(f"update m_shop.order set item = 'same' where id in ({ids[0]}, {ids[1]})")
    the_plan = plan(admin, v4u)
    rt.check("T7-04 duplicates listed", any(v["rule"] == "UNIQUE" and v["rows"] == 2 for v in the_plan["violations"]), str(the_plan["violations"]))
    v4o = v3.replace("options: [book, pen, bag]", "options: [pen, bag]")
    the_plan = plan(admin, v4o)
    rt.check("T7-04 removed option in use listed, the decided record apart",
             any(v["rule"] == "OPTIONS" and v["rows"] == 4 for v in the_plan["violations"])
             and [(v["rule"], v["sample"]) for v in the_plan["closedRows"]] == [("OPTIONS", [ids[0]])], str(the_plan))
    rt.psql(f"update m_shop.order set item = 'x' || id where id in ({ids[0]}, {ids[1]})")
    v4n = v3.replace("      item: {type: text, required: true}\n", "      item: {type: text, required: true}\n      source: {type: text, required: true}\n")
    the_plan = plan(admin, v4n)
    rt.check("T7-04 new required field without default", any(v["rule"] == "NEW_REQUIRED" for v in the_plan["violations"]), str(the_plan["violations"]))
    v5 = v3.replace("      item: {type: text, required: true}\n", "      item: {type: text, required: true}\n      source: {type: text, required: true, default: web}\n")
    the_plan = plan(admin, v5)
    rt.check("T7-05 required field with default", the_plan["level"] == "MIGRATION" and not the_plan["violations"] and the_plan["action"] == "change", str(the_plan))
    status, body = apply(admin, v5, base=3, accept="MIGRATION")
    rt.check("T7-05 apply", status == 200 and body["data"]["version"] == 4, f"{status} {body}")
    code, filled = rt.psql("select count(*) from m_shop.order where source = 'web'")
    rt.check("T7-05 existing rows filled", filled == "5", filled)
    status, body = kc.api(buyer, "POST", BASE, {"item": "after"})
    rt.check("T7-05 the default fills a new row", status == 200 and body["data"]["source"] == "web", f"{status} {body}")
    extra = body["data"]["id"]
    kc.api(buyer, "POST", f"{BASE}/{extra}/actions/withdraw", {})

    # T7-06: refused changes.
    v6 = v5.replace("      priority: {type: number}", "      priority: {type: text}")
    the_plan = plan(admin, v6)
    rt.check("T7-06 type change refused", the_plan["action"] == "rejected" and any("priority" in r for r in the_plan["rejections"]), str(the_plan["rejections"]))
    status, _ = apply(admin, v6, base=4, accept="LOSS")
    rt.check("T7-06 and not applied", status == 409, str(status))
    code, kind = rt.psql("select data_type from information_schema.columns where table_schema='m_shop' and table_name='order' and column_name='priority'")
    rt.check("T7-06 column unchanged", kind == "numeric", kind)

    # T7-07: losing data asks for its own confirmation; a forgotten rename is treated as a loss.
    v7 = v5.replace("      note: {type: text, renamed_from: memo}\n", "      remark: {type: text}\n")
    the_plan = plan(admin, v7)
    rt.check("T7-07 forgotten rename is a loss", the_plan["level"] == "LOSS" and ("DROP_FIELD", "note") in kinds(the_plan), str(the_plan["changes"]))
    rt.check("T7-07 the plan asks about it", any("renamed_from: note" in q for q in the_plan["questions"]), str(the_plan["questions"]))
    status, _ = apply(admin, v7, base=4, accept="MIGRATION")
    rt.check("T7-07 refused without accept=LOSS", status == 409, str(status))
    code, kept = rt.psql("select count(note) from m_shop.order")
    rt.check("T7-07 values untouched", kept == "3", kept)
    v8 = V1.split("entities:")[0] + "entities:" + v5.split("entities:")[1].split("  order:")[0]
    v8 += "  order:" + v5.split("  order:")[1].replace("      priority: {type: number}\n", "")
    the_plan = plan(admin, v8)
    rt.check("T7-07 drop field plan", the_plan["level"] == "LOSS" and any("DROP COLUMN" in s for s in the_plan["statements"]), str(the_plan["statements"]))
    status, body = apply(admin, v8, base=4, accept="LOSS")
    rt.check("T7-07 apply with accept=LOSS", status == 200 and body["data"]["version"] == 5, f"{status} {body}")
    code, cols = rt.psql("select count(*) from information_schema.columns where table_schema='m_shop' and table_name='order' and column_name='priority'")
    rt.check("T7-07 column removed", cols == "0", cols)

    # T7-08: open records are reported; a rollback is a new version.
    v9 = v8.replace("process: {family: approval, handler: SELLER}", "process: {family: approval, handler: SELLER, allow_self_decision: true}")
    the_plan = plan(admin, v9)
    rt.check("T7-08 open records reported", the_plan["openRecords"].get("order") == 4, str(the_plan["openRecords"]))
    rt.check("T7-08 a process rule change with open records is allowed and the open records keep their rules", the_plan["action"] != "rejected" and not the_plan["rejections"] and any(c["kind"] == "CHANGE_SELF_DECISION" for c in the_plan["changes"]), str(the_plan["rejections"]))
    untouched = v8.replace("  category:\n    fields:\n      title: {type: text, required: true}", "  category:\n    label: Danh mục\n    fields:\n      title: {type: text, required: true}")
    other_plan = plan(admin, untouched)
    rt.check("T7-08 a change elsewhere reports no open records", other_plan["openRecords"] == {}, str(other_plan["openRecords"]))
    rt.check("T7-08 a plan with no process change has no impacts", other_plan.get("impacts") == [], str(other_plan.get("impacts")))
    # A field an action newly requires is counted on the records waiting for that action; the plan stays SAFE.
    rt.psql(f"update m_shop.order set kind = 'pen' where id = {ids[1]}")
    rt.psql(f"update m_shop.order set kind = null where id = {ids[2]}")
    needs = v8.replace("process: {family: approval, handler: SELLER}", "process: {family: approval, handler: SELLER, actions: {approve: {require: [kind]}}}")
    needs_plan = plan(admin, needs)
    code, lacking = rt.psql("select count(*) from m_shop.order where status = 'submitted' and (kind is null or btrim(kind::text) = '')")
    code, holding = rt.psql("select count(*) from m_shop.order where status = 'submitted' and kind is not null and btrim(kind::text) <> ''")
    found = [i for i in needs_plan.get("impacts", []) if i["entity"] == "order" and i["action"] == "approve"]
    rt.check("T7-08 a field an action newly requires is counted on the waiting records that lack it, and not on those that have it",
             needs_plan["level"] == "SAFE" and len(found) == 1 and found[0]["fields"] == ["kind"] and found[0]["rows"] == int(lacking) >= 1 and int(holding) >= 1,
             f"{needs_plan['level']} {found} lacking={lacking} holding={holding}")
    for record_id in ids[1:]:
        status, _ = kc.api(buyer, "POST", f"{BASE}/{record_id}/actions/withdraw", {})
        rt.check("T7-08 open record can be closed before process rule change", status == 200, str(status))
    status, body = apply(admin, v9, base=5)
    rt.check("T7-08 apply", status == 200 and body["data"]["version"] == 6, f"{status} {body}")
    status, body = kc.api(admin, "POST", "/models/shop/rollback/plan")
    rt.check("T7-09 rollback plan", status == 200 and body["data"]["level"] == "SAFE" and body["data"]["version"] == 7, str(body))
    status, _ = kc.api(admin, "POST", "/models/shop/rollback?base=5")
    rt.check("T7-09 rollback checks the base", status == 409, str(status))
    status, body = kc.api(admin, "POST", "/models/shop/rollback?base=6")
    rt.check("T7-09 rollback is a new version", status == 200 and body["data"]["version"] == 7, f"{status} {body}")
    status, body = kc.api(admin, "POST", "/models/shop/rollback/plan")
    rt.check("T7-09 rollback of the rollback", status == 200 and body["data"]["version"] == 8, str(body))

    # T7-10: rollback of a rename keeps the values.
    rena = v9.replace("      note: {type: text, renamed_from: memo}", "      comment: {type: text, renamed_from: note}")
    status, body = apply(admin, rena, base=7, accept="MIGRATION")
    rt.check("T7-10 rename applied", status == 200, f"{status} {body}")
    status, body = kc.api(admin, "POST", "/models/shop/rollback/plan")
    rt.check("T7-10 rollback plan renames back", status == 200 and any(c["kind"] == "RENAME_FIELD" for c in body["data"]["changes"]) and all(s.startswith("RENAME") for s in body["data"]["statements"]), str(body["data"]))
    status, body = kc.api(admin, "POST", "/models/shop/rollback?base=8&accept=MIGRATION")
    rt.check("T7-10 rollback", status == 200, f"{status} {body}")
    code, kept = rt.psql("select count(note) from m_shop.order")
    rt.check("T7-10 values back under the old name", kept == "3", kept)

    # T7-11: an apply stopped after renaming is finished only by its own file.
    v11 = v8.replace("      item: {type: text, required: true}", "      title: {type: text, required: true, renamed_from: item}")
    code, version = rt.psql("select max(version) from engine.model_version where model='shop'")
    rt.sh(rt.COMPOSE + ["stop", "keycloak"])
    status, body = apply(admin, v11, base=int(version), accept="LOSS")
    rt.check("T7-11 apply stops while Keycloak is down", status >= 500, f"{status} {body}")
    code, cols = rt.psql("select count(*) from information_schema.columns where table_schema='m_shop' and table_name='order' and column_name='title'")
    rt.check("T7-11 the rename already ran", cols == "1", cols)
    status, body = apply(admin, v8, base=int(version), accept="LOSS")
    rt.check("T7-11 another file is refused", status == 409, f"{status} {body}")
    rt.sh(rt.COMPOSE + ["up", "-d", "keycloak"])
    import time
    end = time.time() + 180
    while time.time() < end:
        s, _ = kc.http("GET", f"{kc.BASE}/realms/dxos/.well-known/openid-configuration")
        if s == 200:
            break
        time.sleep(3)
    admin = kc.token("admin1")
    status, body = apply(admin, v11, base=int(version), accept="LOSS")
    rt.check("T7-11 its own file finishes it", status == 200 and body["data"]["version"] == int(version) + 1, f"{status} {body}")
    status, body = kc.api(buyer if False else kc.token("buyer1"), "GET", f"{BASE}/{ids[1]}")
    rt.check("T7-11 data is reachable", status == 200 and body["data"]["title"] == "x" + str(ids[1]), str(body))

    extends_template(kc.token("admin1"))

    failed = [case for case, ok in rt.results if not ok]
    print(f"\n{len(rt.results) - len(failed)}/{len(rt.results)} passed", failed)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
