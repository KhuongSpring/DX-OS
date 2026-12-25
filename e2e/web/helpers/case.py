# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Setup for the browser checks of a record that someone else changes.

seed REASON: makes sure the onestop model runs, a student and an officer exist, and the student has filed one request with that reason; prints its id.
fill COUNT: the same setup, then the student files COUNT requests, so the officer has more than a column of the board holds.
edit ID REASON: the student changes the reason of that request, as a second person would while the officer has the page open.
model: an administrator applies a new version of the onestop model, as would happen while the officer has the page open.
pair TITLE: makes sure a model whose approval takes an accountant and a director runs, with one person for each, and files one request; prints its id.
agree ID: the accountant agrees to that request, as would happen while the director has the page open.
"""
import json
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "api"))
import kc  # noqa: E402

REQUEST = "/data/onestop/request"
TEMPLATE = os.path.join(kc.REPO, "backend", "dx-engine", "src", "main", "resources", "templates", "onestop.yaml")
PAIR = """format: 1
name: pair
label: Hai bên đồng ý
roles:
  - {name: ACCOUNTANT, description: Kế toán, staff: true}
  - {name: DIRECTOR, description: Giám đốc, staff: true}
entities:
  request:
    label: Đề nghị
    fields:
      title: {type: text, label: Tên, required: true}
    access: {ACCOUNTANT: all, DIRECTOR: all}
    process:
      family: approval
      handler: [ACCOUNTANT, DIRECTOR]
      allow_self_decision: true
      actions:
        approve: {approvals: [ACCOUNTANT, DIRECTOR]}
"""


def running(name, content):
    kc.ensure_client()
    kc.ensure_user("admin1", ["ADMIN"])
    admin = kc.token("admin1")
    status, models = kc.api(admin, "GET", "/models")
    if not any(model.get("model") == name for model in models["data"]):
        status, answer = kc.api(admin, "POST", "/models/apply", content, "application/yaml")
        assert status == 200, (status, answer)


def seed(reason):
    with open(TEMPLATE, encoding="utf-8") as template:
        running("onestop", template.read())
    kc.ensure_user("stu1", ["onestop/STUDENT"])
    kc.ensure_user("off1", ["onestop/OFFICER"], ["DAO_TAO"])
    status, created = kc.api(kc.token("stu1"), "POST", REQUEST, {"reason": reason, "kind": "Phúc khảo", "department": "DAO_TAO"})
    assert status == 200 or status == 201, (status, created)
    print(json.dumps({"id": created["data"]["id"]}))


def fill(count):
    seed("Board seed")
    student = kc.token("stu1")
    for number in range(int(count)):
        status, created = kc.api(student, "POST", REQUEST, {"reason": f"Board card {number}", "kind": "Phúc khảo", "department": "DAO_TAO"})
        assert status == 200 or status == 201, (status, created)


def edit(record, reason):
    status, answer = kc.api(kc.token("stu1"), "PATCH", f"{REQUEST}/{record}", {"reason": reason})
    assert status == 200, (status, answer)


def model():
    admin = kc.token("admin1")
    status, models = kc.api(admin, "GET", "/models")
    version = next(entry["version"] for entry in models["data"] if entry["model"] == "onestop")
    with open(TEMPLATE, encoding="utf-8") as template:
        content = template.read().replace("Sinh viên nộp hồ sơ", f"Sinh viên nộp hồ sơ (bản {version + 1})")
    status, answer = kc.api(admin, "POST", f"/models/apply?base={version}", content, "application/yaml")
    assert status == 200, (status, answer)


def pair(title):
    running("pair", PAIR)
    kc.ensure_user("acc1", ["pair/ACCOUNTANT"])
    kc.ensure_user("dir1", ["pair/DIRECTOR"])
    status, created = kc.api(kc.token("acc1"), "POST", "/data/pair/request", {"title": title})
    assert status == 200 or status == 201, (status, created)
    print(json.dumps({"id": created["data"]["id"]}))


def agree(record):
    status, answer = kc.api(kc.token("acc1"), "POST", f"/data/pair/request/{record}/actions/approve", {})
    assert status == 200, (status, answer)


if __name__ == "__main__":
    if sys.argv[1] == "seed":
        seed(sys.argv[2])
    elif sys.argv[1] == "fill":
        fill(sys.argv[2])
    elif sys.argv[1] == "edit":
        edit(sys.argv[2], sys.argv[3])
    elif sys.argv[1] == "pair":
        pair(sys.argv[2])
    elif sys.argv[1] == "agree":
        agree(sys.argv[2])
    else:
        model()
