# Contributing to DX-OS

🇻🇳 [Tiếng Việt](./CONTRIBUTING.md) | 🇬🇧 **English**

Thank you for your interest.
This document says how to report a bug, set up an environment and send a change.
The design direction is in [`docs/dynamic-core/README.md`](./docs/dynamic-core/README.md) (Vietnamese), the architecture in [`docs/en/ARCHITECTURE_EN.md`](./docs/en/ARCHITECTURE_EN.md).
Everyone takes part under [`CODE_OF_CONDUCT.md`](./CODE_OF_CONDUCT.md) (Vietnamese).

## Bugs and suggestions

- **Bugs:** [create a bug report](https://github.com/KhuongSpring/DX-OS/issues/new?template=bug_report.yml) with the steps to reproduce and the version.
- **Features:** [create a feature request](https://github.com/KhuongSpring/DX-OS/issues/new?template=feature_request.yml).
- **Security vulnerabilities:** do not post them in public, follow [`SECURITY.md`](./SECURITY.md) (Vietnamese).

## Setting up an environment

You need Docker with Compose v2, JDK 21, Node 22 and Python 3.

```bash
deploy/make_env.sh                          # generates deploy/.env
cd deploy && docker compose up -d --build   # brings up the whole stack
cd ../backend && ./mvnw verify              # builds and tests the backend
cd ../frontend && npm install && npm run dev
```

## Repository structure

| Folder | Tier | Content |
|---|---|---|
| `backend/dx-model` | Core | The model file format: reading and checking |
| `backend/dx-core` | Core | Shared library: security, audit, storage, state, Keycloak client |
| `backend/dx-engine` | Core | The core service: applying models, the common API, Flowable |
| `backend/dx-monitor` | Application | Monitoring and tracing screens |
| `frontend` | Application | The react-admin interface built from metadata, in Vietnamese and English |
| `assistant` | Application | Business assistant: a Node.js service that suggests the value of a field with a classifier trained by the project ([`assistant/README.md`](./assistant/README.md), Vietnamese) |
| `authoring` | Application | The service that writes models with AI on behalf of the administrator ([`authoring/README.md`](./authoring/README.md), Vietnamese) |
| `portal` | Application | The page that links the addresses and shows the state of the services |
| `sso` | Core | Keycloak realm |
| `deploy` | Shared | Compose, the APISIX gateway, the installer and the `dxos` command, operation scripts |
| `examples` | Outside the core | Sample programs, with guides in Vietnamese: [`history-witness`](./examples/history-witness/README.md), [`itot-simulator`](./examples/itot-simulator/README.md), [`order_approval`](./examples/order_approval/README.md), [`appliance-store`](./examples/appliance-store/README.md), [`model-repo`](./examples/model-repo/README.md) and [`effort-benchmark`](./examples/effort-benchmark/README.md) |
| `tools` | Tools | Developer tools, such as counting the code written by the project and training the record classifier ([`classifier`](./tools/classifier/README.md), Vietnamese) |
| `e2e` | Testing | Automated checks on a running stack: the API (`api/`), the web interface with Playwright (`web/`) and sample invalid model files (`fixtures/`) |
| `website` | Documentation | The documentation site (Docusaurus), published to GitHub Pages |
| `docs` | Documentation | Divided into folders numbered in reading order (`01_start` to `05_reference`): guides to testing, model files, the API, operation, monitoring, integration, reporting and file storage; the design direction is in `dynamic-core/` |
| `sbom` | Licenses | CycloneDX component lists of the backend, the web interface, the assistant and the documentation site |
| `LICENSES` | Licenses | The full license texts of the repository, following the REUSE standard |
| `.github` | Shared | CI workflows, issue and pull request templates, branch rules, check scripts |

## Process

1. Create a branch from `Khuong/main`, the integration branch; `main` receives only released versions.
   Name the branch `<type>/<issue number>-<short description>`, for example `feat/272-prometheus-metrics`, where the type is `feat`, `fix`, `docs`, `refactor`, `test` or `chore`.
   Team members create branches directly in the repository; anyone outside the team forks the repository, creates the branch in the fork and sends the pull request from there.
2. Keep changes small, with one purpose each.
   A new feature comes with an automated check: a backend test in `backend/*/src/test`, a Vitest test in `frontend/src` when it is pure logic of the web interface, or a check in an `e2e/api/check_*.py` script when the feature runs only on a real stack.
   For a bug fix, add a check that catches that very bug when it is possible.
   Write only test cases whose failure would do harm: faults that break the system or lose data, wrong permissions or wrong business logic, bugs that have happened before.
   Do not write tests only for form (ordinary input, the wording of an error message, formatting, trivial cases); still write one when an input rule or an error message decides behavior or is a bug that has happened.
   One behavior per test, and short files.
3. Run the check commands in the table below before you send the change.
4. Send the pull request to `Khuong/main` and fill in the checklist of the template, with `Closes #<issue number>` when the pull request is enough to close the issue.
   When a check is red because of a network fault or the rate limit of a service that the job downloads from (Maven Central, the GitHub API), CI runs it again by itself, with no need to rerun it by hand.
   The image build step retries inside the job up to three times, and the `Rerun` workflow reruns the failed jobs of a run up to twice when every failed job has a fault of that kind; the list of faults is in [`.github/scripts/transient_errors.txt`](.github/scripts/transient_errors.txt).
   `Rerun` reads the log of a failed job up to three times, and once more after a minute if it has not been able to read it at all (the reason it could not be read is in the job summary), and waits one to two minutes before the rerun, so that the rate limit of the service has time to pass.
   Compile errors, broken tests and wrong licenses are not rerun.
   The `Platform` workflow builds the five images of the repository once in the `images` job and keeps them in the Actions cache under the hash of the files that make them; the jobs that need the stack load the images from there, so a commit that changes none of those files rebuilds nothing.
   The `Rerun` workflow takes effect only when it is on `main`, because GitHub triggers `workflow_run` only from the default branch.
   A pull request to `main` must have green checks as the ruleset in [`.github/rulesets/README.md`](.github/rulesets/README.md) (Vietnamese) requires.

| Changed part | Check command |
|---|---|
| Backend | `./mvnw spotless:check`, then `./mvnw verify` in `backend/`; the test groups and how to measure coverage are in [`docs/04_operate/TESTING.md`](./docs/04_operate/TESTING.md) (Vietnamese), "Test của backend" |
| Frontend | `npx tsc --noEmit`, `npm run lint`, then `npm test` in `frontend/` |
| Whole stack | The `e2e/api/check_*.py` scripts in the order given in [`docs/04_operate/TESTING.md`](./docs/04_operate/TESTING.md), section 4, on a newly built stack |
| Licenses | `python3 .github/scripts/check_licenses.py`; `python3 .github/scripts/check_license_inventory.py check`; `python3 .github/scripts/check_license_texts.py` (needs the network) |
| License headers | `pipx run --spec reuse==6.3.0 reuse lint` |
| The core code has no words of a business domain | `python3 .github/scripts/check_core_vocabulary.py` |
| Classifier | `python3 -m unittest discover -s tools/classifier/tests`; `python3 tools/classifier/evaluate.py --task <task> --input tools/classifier/eval/acceptance/<task>.csv --check` |
| Licenses of the versions in use | `GITHUB_TOKEN=... python3 .github/scripts/check_upstream_licenses.py` and `python3 -m unittest discover -s .github/scripts/tests` |
| References between documents | `python3 .github/scripts/check_doc_refs.py` |
| Documentation site | `npm run build` in `website/` |
| Interface in the browser | See [`e2e/README.md`](./e2e/README.md) (Vietnamese) |
| Workflow | `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:1.7.12` |

## Conventions

- **Commits:** in English, in the imperative, with the issue number at the end of the subject, for example `feat: add the approval template (#123)`.
- **Code:** Java 21, formatted with google-java-format (run `./mvnw spotless:apply`); comments are short, describe the current behavior and are in English.
- **API:** `@Operation` descriptions are in English; every response is wrapped in `ApiResponse`.
- **CI job names:** a verb and its object, at most four words, such as `Test the API`; the verb says what kind of work it is: `Build`, `Test`, `Check`, `Validate`, `Lint`, `Scan`, `Plan`, `Package`, `Publish`, `Rerun` or `Summarize`, and a matrix variant goes in parentheses at the end.
  A job name is the name of a required check in `.github/rulesets/main.json`, so two workflows never use the same name; when you rename a job, change the ruleset too and import it again on GitHub, and `check_workflow_names.py` checks these rules.
- **Documents:** in Vietnamese, one sentence per line, describing only the current state.
- **English versions of documents:** the `<NAME>_EN.md` files in `docs/en/` (for example `docs/en/03_integrate/API_EN.md`), `README_EN.md` and `CONTRIBUTING_EN.md` at the root, and the pages written for the documentation site in `website/i18n/en/`.
  When you edit one side, edit the other in the same pull request, then run `python3 .github/scripts/check_translations.py --stamp <file>` to record that the two match; the `Docs` step of CI is red when the two drift apart, and the script checks only that they still have the same structure and are still confirmed, not whether the translation is right.
- **Issues and pull requests:** write them in Vietnamese or English; the team reads and answers both.
- **Backend messages:** write them in English with an `errorCode`; each new message needs a translation pattern in `frontend/src/shell/backendMessages.ts`, otherwise the interface shows the English text as it is.
- **The core code holds no entity, role or flow name of a business domain**; the business is in the model file.
  `check_core_vocabulary.py` keeps this with a narrow list of domain words (at the top of the script); examples in the code use neutral words, and the words of a domain appear only in the model templates and in the translations of template names.
- **License headers:** the two lines `SPDX-FileCopyrightText: 2026 HaUI-ImplSolution` and `SPDX-License-Identifier: Apache-2.0` at the top of every source file; files that cannot hold a comment (or that are already released, such as SQL migrations) are declared in `REUSE.toml`; `reuse lint` checks both.

## Common situations

| Situation | What to do |
|---|---|
| Your branch is behind `Khuong/main` | `git fetch origin`, `git rebase origin/Khuong/main`, resolve the conflicts, then `git push --force-with-lease` |
| You opened the pull request to `main` by mistake | Click **Edit** next to the title and change the base branch to `Khuong/main`; `main` receives only releases |
| A conflict in a lock file (`package-lock.json`...) | Take the version of `Khuong/main`, run the package installer again to regenerate the lock file, then commit |
| Wrong commit message, not pushed yet | `git commit --amend` |
| Wrong commit message, already pushed to your own branch | `git commit --amend`, then `git push --force-with-lease`; never do this on `Khuong/main` or `main` |
| You committed a secret by mistake | Change that secret at once, because it counts as leaked, tell the team, and only then remove it from the code; gitleaks reports it on the pull request |
| A merged pull request causes a fault | Open a `git revert <sha>` pull request to `Khuong/main`; do not rewrite the history of `Khuong/main` or `main` |

## Dependencies and data

- Use only components under licenses approved by the OSI; `check_licenses.py` blocks licenses outside the list, except for a few packages with a reason in `.github/licenses/dependency-exceptions.json`.
  When you add an exception to that file, name it in section 7 of [`DEPENDENCIES.txt`](./DEPENDENCIES.txt) (Vietnamese) and section 4 of `website/docs/dependencies.md` too, in the same pull request.
  Training data is under open data licenses; CC-BY-4.0 is accepted only in the classifier data paths named in `check_licenses.py`.
- Do not fork, patch or package the source code of another project into the repository; use the original and configure it.
- When you change a dependency, regenerate the SBOM as described in [`sbom/README.md`](./sbom/README.md) (Vietnamese) and run `python3 .github/scripts/check_license_inventory.py generate` (add `--maven` when you change Maven) to update [`docs/05_reference/DEPENDENCY_INVENTORY.md`](./docs/05_reference/DEPENDENCY_INVENTORY.md) (Vietnamese), where every package, including dev, test and build plugin packages, has its version and license; the role of the top-level components is in the tables of [`DEPENDENCIES.txt`](./DEPENDENCIES.txt).
- Each image that the project releases copies `LICENSE`, `NOTICE` and the license texts of the libraries it contains into `/licenses`; the copies of `LICENSE` and `NOTICE` are in the `licenses/` folder next to each Dockerfile (the build context does not see the root folder), and `check_licenses.py` blocks them when they differ from the original files.
  When you change a Java library, run `python3 .github/scripts/check_third_party_notices.py generate`; when you change a third-party image, run `python3 .github/scripts/check_image_packages.py generate`.
- Dependabot opens pull requests only for patch and minor versions; major versions, other long-term support lines and other base images are upgraded by hand, after checking the OSI license, the support period and compatibility (see [`.github/dependabot.yml`](.github/dependabot.yml)).
- Images (including images copied in with `COPY --from`), releases downloaded with `ADD`, models and weight files, documents and archives must be declared in [`.github/licenses/component-catalog.json`](.github/licenses/component-catalog.json) with an allowed license; `check_licenses.py` checks this catalog.
  `check_upstream_licenses.py` reads the license of the original project at the exact version in use of each image and download, on every pull request and every week: a license that differs from the declared one, is outside the OSI list, cannot be determined or cannot be read turns the job red, so a Dependabot pull request that changes an image tag is checked at the very version it proposes.
  The answers of GitHub are kept in the CI cache, so each run asks only about versions it has not met, and the weekly run does not use the cache.
  When the rate limit runs out, the script waits if the limit resets within a minute, or tries once more without the token, then reports the reset time; each refusal is printed to the log.
  A catalog entry that cannot be read that way states how it was verified (`refs`, `text`) or the reason in `unverified`.
  `check_licenses.py sbom <file>` checks the licenses of the SBOM regenerated from the pull request, so a new version of a Maven or npm library is checked before `sbom/` is regenerated.
- Do not put passwords, keys or real data into the repository; `deploy/.env` stays outside Git.

## AI tools

Part of the code, documents and data of the project is written with the help of AI tools (Claude by Anthropic and Codex by OpenAI).
Many commits carry the `Co-Authored-By` line of the tool, but not every commit that used a tool carries it.
The data of the classifier was written by Claude and no part of it by Codex; its origin and terms are in its data card.
The tool only writes drafts: the person who sends the pull request reads, runs and answers for every line as if they had written it.
Every change to `Khuong/main` and `main` goes through a pull request and the CI checks, including changes written by a tool.
Outside contributors may use AI tools under the same conditions, and must make sure that what they send does not copy code or documents under a license outside the OSI list (see the section below).
Do not put secrets or real data into AI tools.

## License of contributions

Contributions, including code, documents, images, videos and diagrams, are licensed under the Apache License 2.0 like the whole project (section 5 of the license), unless you clearly say otherwise in the pull request.
Code, documents or images taken from elsewhere must have a license that is approved by the OSI and compatible with Apache-2.0, be declared in [`DEPENDENCIES.txt`](./DEPENDENCIES.txt) or `REUSE.toml`, and have their source named in the pull request description.

## Releases

A release is a lightweight tag `vX.Y.Z` on `main`, with its section in [`CHANGELOG.md`](./CHANGELOG.md) (Vietnamese).
Pushing the tag makes the `Release Package` workflow create the GitHub Release with the `.tar.gz` package, the `.sha256` file and the SBOM; the workflow accepts only tags that are on `main`.
Then run the `Release Images` workflow by hand on the tag to build the images and push them to GHCR, because the installer `dxos-install.sh` pulls the images by that tag.

## Adding a new business

Write a model file after the templates in [`backend/dx-engine/src/main/resources/templates/`](./backend/dx-engine/src/main/resources/templates); to show it in the template library, put the file there and declare it in `index.json`.
Apply it with `POST /api/v1/models/apply`, `dxos apply <file>` or `dxos start <file>...`; the core code needs no change.
After that, `python3 e2e/api/check_conformance.py <model name>` checks that the model keeps the guardrails of the core.
Field types, constraints, `required_when` and the `ui:` block are described in [`docs/en/02_build/MODEL_EN.md`](./docs/en/02_build/MODEL_EN.md); the OpenAPI document of a model at `GET /api/v1/meta/models/{model}/openapi` is for generating a client, and an outside service registers with `dxos client add`.
If the business needs a capability that the model file cannot declare yet, open an issue that describes it: a new capability is added only when at least three domains need it and it can be declared without new syntax.
