# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Checks of the command line of deploy/dxos (plan, apply, lint, conformance, archive, projects) and of the IT/OT simulator.

They run the real scripts against the stack that deploy/.env describes and apply a model of their
own, so they need nothing from the scripts before them:
    python3 e2e/api/check_cli.py
Needs docker (the archive reads the database through a DuckDB container, which downloads its
postgres and httpfs extensions on the first run). Settings: DXOS_ENV_FILE, DXOS_BASE_URL, DXOS_PROJECT.
"""
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time

import check_api as rt
import kc

YAML = "application/yaml"
INVALID = sorted(glob.glob(os.path.join(kc.REPO, "e2e", "fixtures", "invalid-models", "*.yaml")))
VALID = sorted(glob.glob(os.path.join(kc.REPO, "backend", "dx-engine", "src", "main", "resources", "templates", "*.yaml"))
               + glob.glob(os.path.join(kc.REPO, "examples", "model-repo", "models", "*.yaml")))

DXOS = os.path.join(os.path.dirname(kc.ENV_FILE), "dxos")
SIMULATOR = os.path.join(kc.REPO, "examples", "itot-simulator", "simulator.py")

MODEL = """format: 0
name: {name}
roles:
  - name: SENSOR
  - name: TECH
    staff: true
entities:
  incident:
    label: Incident
    fields:
      device: {{type: text, required: true}}
      metric: {{type: text, required: true}}
      reading: {{type: number, required: true}}
      threshold: {{type: number, required: true}}
      observation: {{type: text, required: true, unique: true}}
{fields}    access: {{SENSOR: own, TECH: all}}
    process: {{family: work_item, handler: TECH}}
"""
DETAIL = "      detail: {type: text}\n"
PLACE = "      place: {type: text}\n"


def run(command, **kw):
    done = subprocess.run(command, capture_output=True, text=True, **kw)
    return done.returncode, done.stdout, done.stderr


def dxos(work, *args):
    # The gateway limits sign-ins per minute and the scripts before this one use part of it. A command refused for
    # that has done nothing yet, so it is run again in the next minute.
    for _ in range(5):
        code, out, err = run([DXOS, *args], cwd=work)
        if "Too many login attempts" not in out + err:
            break
        time.sleep(30)
    return code, out, err


def plan(work, file):
    code, out, err = dxos(work, "plan", "--json", file)
    try:
        return code, json.loads(out)["data"]
    except (ValueError, KeyError):
        return code, {"raw": out + err}


def plan_problems(body):
    """The problems of a refused model file in the plan answer, as (line, column, message)."""
    found = []
    for text in body.get("data") or []:
        match = re.match(r"line (\d+), column (\d+): (.*)$", text)
        found.append((int(match[1]), int(match[2]), match[3]) if match else (0, 0, text))
    return sorted(found)


def lint_problems(out):
    """The problems dxos lint printed, as (line, column, message)."""
    found = []
    for text in out.splitlines():
        match = re.match(r".+?:(\d+):(\d+): (.*)$", text)
        if match:
            found.append((int(match[1]), int(match[2]), match[3]))
        elif not text.endswith(": ok") and not text.startswith("Checked the file alone"):
            found.append((0, 0, text.split(": ", 1)[1] if ": " in text else text))
    return sorted(found)


def versions(admin, name):
    status, body = kc.api(admin, "GET", f"/models/{name}/versions")
    return body["data"] if status == 200 else []


def incidents(token, name):
    status, body = kc.api(token, "GET", f"/data/{name}/incident?size=200")
    return body["data"]["items"] if status == 200 else None


def listing(admin, path):
    status, body = kc.api(admin, "GET", path)
    return body["data"] if status == 200 else []


def project_view(admin, project):
    return next((p for p in listing(admin, "/projects") if p["name"] == project), None)


def check(case, ok, detail=""):
    # The output of the commands is shown only for a check that fails.
    rt.check(case, ok, "" if ok else detail)


def lint_and_conformance(admin, work, name):
    # lint: the reader of the backend without the stack, and the same problems as a plan gives.
    assert INVALID, "no invalid model file to lint"
    for path in INVALID:
        status, refused = kc.api(admin, "POST", "/models/plan", open(path, encoding="utf-8").read(), YAML)
        code, out, err = dxos(work, "lint", path)
        check(f"CLI-34 lint gives the problems of a plan for {os.path.basename(path)}",
              code == 1 and status == 400 and lint_problems(out) == plan_problems(refused) != [], f"{code} {out[-300:]} {err[-200:]} {status} {str(refused)[:300]}")
    code, out, err = dxos(work, "lint", *VALID)
    check("CLI-35 lint accepts the templates and the example models", code == 0 and out.count(": ok") == len(VALID), f"{code} {out[-300:]} {err[-200:]}")
    code, out, err = dxos(work, "lint", "missing.yaml")
    check("CLI-36 lint exits 2 for a file it cannot read", code == 2, f"{code} {out[-200:]} {err[-200:]}")

    # conformance: the barriers of the core hold for the applied model.
    code, out, err = dxos(work, "conformance", name)
    check("CLI-37 conformance passes for the applied model", code == 0 and "FAIL" not in out and "passed" in out, f"{code} {out[-400:]} {err[-300:]}")
    code, out, err = dxos(work, "conformance", f"{name}x")
    check("CLI-38 conformance exits 1 for a model that is not applied", code == 1 and "FAIL" in out, f"{code} {out[-200:]} {err[-200:]}")


def schedule_checks(work, check):
    """The daily archive timer: its units are written, handed to systemd and removed. A stub stands in for systemctl,
    since a CI runner has no user session of systemd to start a timer in."""
    stub_dir = os.path.join(work, "stub-bin")
    os.makedirs(stub_dir)
    calls = os.path.join(work, "systemctl.log")
    with open(os.path.join(stub_dir, "systemctl"), "w") as handle:
        handle.write(f'#!/bin/sh\necho "$@" >> "{calls}"\n')
    os.chmod(os.path.join(stub_dir, "systemctl"), 0o755)
    config = os.path.join(work, "xdg")
    env = dict(os.environ, PATH=f"{stub_dir}:{os.environ['PATH']}", XDG_CONFIG_HOME=config)
    units = os.path.join(config, "systemd", "user")

    def read(path):
        return open(path).read() if os.path.isfile(path) else ""

    code, out, err = run([DXOS, "archive", "schedule", "install"], cwd=work, env=env)
    service, timer = read(os.path.join(units, "dxos-archive.service")), read(os.path.join(units, "dxos-archive.timer"))
    deploy = os.path.dirname(DXOS)
    check("CLI-48 schedule install writes a service that runs archive auto and logs to archive.log",
          code == 0 and f"ExecStart={deploy}/dxos archive auto" in service and f"append:{deploy}/archive.log" in service, f"{code} {err[-200:]} {service}")
    check("CLI-49 and a daily timer that runs a missed day at the next start",
          "OnCalendar=*-*-* 03:30:00" in timer and "Persistent=true" in timer and "WantedBy=timers.target" in timer, timer)
    log = read(calls)
    check("CLI-50 and hands the timer to the user's systemd and starts it",
          "--user daemon-reload" in log and "--user enable --now dxos-archive.timer" in log, log)
    code, out, err = run([DXOS, "archive", "schedule", "uninstall"], cwd=work, env=env)
    check("CLI-51 schedule uninstall stops the timer and removes both units",
          code == 0 and "--user disable --now dxos-archive.timer" in read(calls)
          and not os.path.exists(os.path.join(units, "dxos-archive.service")) and not os.path.exists(os.path.join(units, "dxos-archive.timer")),
          f"{code} {err[-200:]}")
    code, out, err = run([DXOS, "archive", "schedule"], cwd=work, env=env)
    check("CLI-52 schedule without install or uninstall is refused with its usage", code != 0 and "usage: dxos archive schedule" in err, f"{code} {err[-200:]}")


def main():
    kc.ensure_client()
    kc.ensure_user("admin1", ["ADMIN"])
    admin = kc.token("admin1")
    name = f"cli{int(time.time())}"
    work = tempfile.mkdtemp(prefix="dxos-cli-")
    stamp = int(time.time())
    pa, pb, app, loose = f"pa{stamp}", f"pb{stamp}", f"pc{stamp}", f"pl{stamp}"
    try:
        write = lambda file, fields: open(os.path.join(work, file), "w").write(MODEL.format(name=name, fields=fields))
        write("v1.yaml", DETAIL)
        write("v2.yaml", DETAIL + PLACE)
        write("v3.yaml", DETAIL)

        # plan and apply: a new model, the same file again, a safe change, then a change that loses data.
        code, data = plan(work, "v1.yaml")
        check("CLI-01 plan prints the plan of a new model and exits 0", code == 0 and data.get("action") == "create" and data.get("level") == "SAFE", str(data)[:200])
        code, out, err = dxos(work, "apply", "v1.yaml")
        check("CLI-02 apply of a new model applies it", code == 0 and f"Applied model {name}: version 1" in out and [v["version"] for v in versions(admin, name)] == [1], f"{code} {out[-200:]} {err}")
        code, out, err = dxos(work, "apply", "v1.yaml")
        check("CLI-03 apply of the same file changes nothing and exits 0", code == 0 and "Nothing to apply" in out and len(versions(admin, name)) == 1, f"{code} {out} {err}")
        code, data = plan(work, "v2.yaml")
        check("CLI-04 plan of an added field is SAFE", code == 0 and data.get("level") == "SAFE" and data.get("action") != "unchanged", str(data)[:200])
        code, out, err = dxos(work, "apply", "v2.yaml")
        check("CLI-05 a SAFE change applies without --accept", code == 0 and len(versions(admin, name)) == 2, f"{code} {out[-200:]} {err}")
        code, data = plan(work, "v3.yaml")
        check("CLI-06 plan of a dropped field is LOSS", code == 0 and data.get("level") == "LOSS", str(data)[:200])
        code, out, err = dxos(work, "apply", "v3.yaml")
        check("CLI-07 a LOSS change without --accept exits 1 and applies nothing", code == 1 and len(versions(admin, name)) == 2, f"{code} {out[-200:]} {err}")
        code, out, err = dxos(work, "apply", "v3.yaml", "--accept", "MIGRATION")
        check("CLI-08 --accept below the level of the plan exits 1 and applies nothing", code == 1 and len(versions(admin, name)) == 2, f"{code} {out[-200:]} {err}")
        code, out, err = dxos(work, "apply", "v3.yaml", "--accept", "LOSS")
        check("CLI-09 --accept LOSS applies it", code == 0 and len(versions(admin, name)) == 3, f"{code} {out[-200:]} {err}")
        check("CLI-10 the history names the service account of the command line as the one who applied", all(v.get("applied_by_name") == "service-account-dxos-cli" for v in versions(admin, name)), str(versions(admin, name))[:300])

        # simulator: a reading over the threshold opens one incident; sending it again is refused as a duplicate.
        kc.ensure_user("cli_tech", [f"{name}/TECH"])
        tech = kc.token("cli_tech")
        env = dict(os.environ, DXOS_ENV_FILE=kc.ENV_FILE, DXOS_BASE_URL=kc.BASE, DXOS_ITOT_STATE=os.path.join(work, "itot.json"))
        simulator = lambda *args: run([sys.executable, SIMULATOR, "--model", name, *args], env=env)
        code, out, err = simulator("setup")
        check("CLI-11 simulator setup creates its service account", code == 0, f"{code} {out} {err}")
        code, out, err = simulator("run", "--devices", "1", "--base", "100", "--threshold", "80", "--ticks", "1", "--interval", "0")
        found = incidents(tech, name)
        check("CLI-12 a reading over the threshold opens one incident", code == 0 and "created" in out and found is not None and len(found) == 1, f"{code} {out} {err} {found}")
        code, out, err = simulator("replay")
        found = incidents(tech, name)
        check("CLI-13 replay of the last observation prints duplicate, exits 0 and adds no record", code == 0 and "duplicate" in out and found is not None and len(found) == 1, f"{code} {out} {err} {found}")

        # archive: the finished record goes to Parquet; one changed byte makes the check fail.
        status, body = kc.api(tech, "POST", f"/data/{name}/incident/{found[0]['id'] if found else 0}/actions/reject", {"note": "not needed"})
        check("CLI-14 the incident is decided", status == 200, f"{status} {str(body)[:150]}")
        out_dir = os.path.join(work, "archive")
        code, out, err = dxos(work, "archive", name, "--out", out_dir)
        runs = os.listdir(os.path.join(out_dir, name)) if os.path.isdir(os.path.join(out_dir, name)) else []
        directory = os.path.join(out_dir, name, runs[0]) if runs else ""
        parquet = os.path.join(directory, "incident.parquet")
        check("CLI-15 archive writes the finished records and a manifest", code == 0 and os.path.isfile(parquet) and os.path.isfile(os.path.join(directory, "manifest.json")), f"{code} {out[-300:]} {err[-300:]}")
        code, out, err = dxos(work, "archive", "check", directory)
        check("CLI-16 archive check passes on the archive as written", code == 0 and "Archive matches its manifest" in out, f"{code} {out[-200:]} {err[-200:]}")
        with open(parquet, "r+b") as handle:
            handle.seek(8)
            original = handle.read(1)
            handle.seek(8)
            handle.write(bytes([original[0] ^ 0xFF]))
        code, out, err = dxos(work, "archive", "check", directory)
        check("CLI-17 archive check exits 1 when one byte of a Parquet file changed", code == 1 and "does not match its manifest" in err, f"{code} {out[-200:]} {err[-200:]}")
        with open(parquet, "r+b") as handle:
            handle.seek(8)
            handle.write(original)
        code, out, err = dxos(work, "archive", "check", directory)
        check("CLI-18 and passes again once the byte is back", code == 0, f"{code} {out[-200:]} {err[-200:]}")

        # archive to the object store: written once, read back from the store, and not written twice.
        code, out, err = dxos(work, "archive", name, "--store")
        run_id = next((line.split("--store ", 1)[1].strip() for line in out.splitlines() if "--store " in line), "")
        check("CLI-19 archive --store writes the finished records to the object store", code == 0 and "incident.parquet: 1 rows" in out and run_id.startswith(name + "/"), f"{code} {out[-300:]} {err[-300:]}")
        code, out, err = dxos(work, "archive", "check", "--store", run_id)
        check("CLI-20 archive check --store passes on the run in the store", code == 0 and "Archive matches its manifest" in out and "SHA-256 matches" in out, f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "auto")
        code_list, archive_list, _ = dxos(work, "archive", "list")
        runs_of_model = [line for line in archive_list.splitlines() if line.startswith(name + " ")]
        check("CLI-21 archive auto writes nothing for records newer than ARCHIVE_AFTER_DAYS and list shows the one run", code == 0 and f"{name}: nothing" in out and len(runs_of_model) == 1, f"{code} {out[-200:]} {err[-200:]} {runs_of_model}")

        # model format: preview first, replace atomically only on request, and keep future files intact.
        upgrade_file = os.path.join(work, "upgrade.yaml")
        write("upgrade.yaml", DETAIL)
        original = open(upgrade_file, encoding="utf-8").read()
        code, out, err = dxos(work, "model", "upgrade", "upgrade.yaml")
        check("CLI-22 model upgrade previews format 0 to 1 without writing", code == 0 and "-format: 0" in out and "+format: 1" in out and open(upgrade_file, encoding="utf-8").read() == original, f"{code} {out[-300:]} {err[-200:]}")
        code, out, err = dxos(work, "model", "upgrade", "--write", "upgrade.yaml")
        upgraded = open(upgrade_file, encoding="utf-8").read()
        check("CLI-23 model upgrade writes the complete current format", code == 0 and upgraded == original.replace("format: 0", "format: 1", 1), f"{code} {out[-300:]} {err[-200:]}")
        code, out, err = dxos(work, "model", "upgrade", "--write", "upgrade.yaml")
        check("CLI-24 upgrading the current format is idempotent", code == 0 and "already uses format 1" in out and open(upgrade_file, encoding="utf-8").read() == upgraded, f"{code} {out[-200:]} {err[-200:]}")
        future = upgraded.replace("format: 1", "format: 2", 1)
        open(upgrade_file, "w", encoding="utf-8").write(future)
        code, out, err = dxos(work, "model", "upgrade", "--write", "upgrade.yaml")
        check("CLI-25 a future format is refused without changing the file", code == 1 and "unsupported format 2" in out and open(upgrade_file, encoding="utf-8").read() == future, f"{code} {out[-300:]} {err[-200:]}")

        # archive query: one manifest-listed file, read only, limited to the selected run.
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "incident.parquet", "--param", "status='rejected'", "SELECT count(*) FROM archive WHERE status = $status")
        check("CLI-26 archive query reads one run with a bound parameter", code == 0 and out.strip() == "1", f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "SELECT count(*) FROM archive")
        check("CLI-27 archive query requires an explicit Parquet file", code == 1 and "--file is required" in err, f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "*.parquet", "SELECT 1")
        check("CLI-28 archive query rejects a Parquet glob", code == 1 and "one Parquet file" in err, f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "missing.parquet", "SELECT 1")
        check("CLI-29 archive query requires a manifest-listed file", code == 1 and "not listed in the archive manifest" in err, f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "../secret.parquet", "SELECT 1")
        check("CLI-30 archive query rejects a path outside the selected run", code == 1 and "Parquet file" in err, f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "incident.parquet", "DELETE FROM archive")
        check("CLI-31 archive query rejects a non-read statement", code == 1 and "SELECT, WITH, or EXPLAIN" in err, f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "incident.parquet", "SELECT * FROM read_parquet('s3://outside/secret.parquet')")
        check("CLI-32 archive query blocks SQL from reading outside the selected run", code != 0 and "file system operations are disabled by configuration" in err.lower(), f"{code} {out[-200:]} {err[-200:]}")
        code, out, err = dxos(work, "archive", "query", run_id, "--file", "incident.parquet", "SELECT count(*) FROM archive")
        check("CLI-33 archive query without parameters prints only the result", code == 0 and out.strip() == "1", f"{code} {out[-200:]} {err[-200:]}")
        schedule_checks(work, check)

        # projects: nothing is inferred, a project that holds something is not removed, and an application
        # may sit in another project than the model it calls.
        code, out, err = dxos(work, "project", "add", pa, "--label", "Alpha", "--description", "first")
        view = project_view(admin, pa)
        check("CLI-39 project add creates a project that holds nothing yet", code == 0 and view is not None and view["label"] == "Alpha" and view["models"] == [] and view["clients"] == [], f"{code} {out} {err} {view}")
        code, out, err = dxos(work, "project", "add", pb)
        view = project_view(admin, pb)
        check("CLI-40 the label of a project defaults to its name", code == 0 and view is not None and view["label"] == pb, f"{code} {out} {err} {view}")
        code, out, err = dxos(work, "client", "add", app, "--model", name, "--role", "SENSOR", "--project", pa)
        code_loose, out_loose, err_loose = dxos(work, "client", "add", loose, "--model", name, "--role", "SENSOR")
        clients = {c["name"]: c for c in listing(admin, "/clients")}
        check("CLI-41 client add --project puts the application in the project, and one without stays in none", code == 0 and code_loose == 0 and clients.get(app, {}).get("project") == pa and loose in clients and clients[loose].get("project") is None, f"{code} {err} {code_loose} {err_loose} {clients.get(app)} {clients.get(loose)}")
        code, out, err = dxos(work, "model", "project", name, pa)
        models = {m["model"]: m for m in listing(admin, "/models")}
        view = project_view(admin, pa)
        check("CLI-42 model project puts the model in the project, and the project lists the model and the application", code == 0 and models.get(name, {}).get("project") == pa and view is not None and view["models"] == [name] and [c["name"] for c in view["clients"]] == [app], f"{code} {out} {err} {view}")
        code, out, err = dxos(work, "client", "project", app, pb)
        clients = {c["name"]: c for c in listing(admin, "/clients")}
        models = {m["model"]: m for m in listing(admin, "/models")}
        check("CLI-43 an application can sit in another project than its model", code == 0 and clients.get(app, {}).get("project") == pb and models.get(name, {}).get("project") == pa, f"{code} {out} {err} {clients.get(app)} {models.get(name)}")
        code, out, err = dxos(work, "project", "remove", pa)
        check("CLI-44 a project that still holds a model is not removed", code == 1 and project_view(admin, pa) is not None, f"{code} {out} {err}")
        code, out, err = dxos(work, "model", "project", name, "nosuch")
        check("CLI-45 a project that does not exist is refused", code == 1 and models.get(name, {}).get("project") == pa, f"{code} {out} {err}")
        code, out, err = dxos(work, "model", "project", name, "-")
        code_remove, out_remove, err_remove = dxos(work, "project", "remove", pa)
        models = {m["model"]: m for m in listing(admin, "/models")}
        check("CLI-46 a model taken out of its project is in none, and the empty project is removed", code == 0 and models.get(name, {}).get("project") is None and code_remove == 0 and project_view(admin, pa) is None, f"{code} {err} {code_remove} {out_remove} {err_remove}")
        code, out, err = dxos(work, "project", "remove", pb)
        code_app, out_app, err_app = dxos(work, "client", "remove", app)
        code_free, out_free, err_free = dxos(work, "project", "remove", pb)
        check("CLI-47 a project that holds an application is not removed until the application is", code == 1 and code_app == 0 and code_free == 0 and project_view(admin, pb) is None, f"{code} {err} {code_app} {err_app} {code_free} {err_free}")

        lint_and_conformance(admin, work, name)
    finally:
        for client in (app, loose):
            dxos(work, "client", "remove", client)
        dxos(work, "model", "project", name, "-")
        for project in (pa, pb):
            dxos(work, "project", "remove", project)
        shutil.rmtree(work, ignore_errors=True)
        for username in ("cli_tech", f"cf_{name}"[:40]):
            uid = kc.kc("GET", f"/users?username={username}&exact=true")[1]
            if uid:
                kc.kc("DELETE", f"/users/{uid[0]['id']}")

    failed = [case for case, ok in rt.results if not ok]
    print(f"\n{len(rt.results) - len(failed)}/{len(rt.results)} passed", failed)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
