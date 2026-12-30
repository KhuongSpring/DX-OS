# DX-OS

![DX-OS: an open-source core for record-and-workflow systems](website/static/img/banner-en.png)

🇻🇳 [Tiếng Việt](./README.md) | 🇬🇧 **English**

> **An open-source dynamic core for record-and-workflow systems.**
> Declare a business in one model file; DX-OS builds the database, the accounts and roles, a permissioned API, the approval workflow and the screens.
> Changing the business means changing the file, not the code.

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](./LICENSE)
[![Release](https://img.shields.io/github/v/release/KhuongSpring/DX-OS)](https://github.com/KhuongSpring/DX-OS/releases)
[![SBOM](https://img.shields.io/badge/SBOM-CycloneDX-informational.svg)](./sbom/README.md)
[![REUSE status](https://api.reuse.software/badge/github.com/KhuongSpring/DX-OS)](https://api.reuse.software/info/github.com/KhuongSpring/DX-OS)
[![OpenSSF Best Practices](https://www.bestpractices.dev/projects/16682/badge)](https://www.bestpractices.dev/projects/16682)
[![OpenSSF Scorecard](https://api.securityscorecards.dev/projects/github.com/KhuongSpring/DX-OS/badge)](https://scorecard.dev/viewer/?uri=github.com/KhuongSpring/DX-OS)
[![CI](https://github.com/KhuongSpring/DX-OS/actions/workflows/ci-platform.yml/badge.svg)](https://github.com/KhuongSpring/DX-OS/actions/workflows/ci-platform.yml)

**[Quick start](./docs/en/01_start/QUICKSTART_EN.md)** · **[Docs](https://khuongspring.github.io/DX-OS/en/)** · **[Features](./docs/en/01_start/FEATURES_EN.md)** · **[Architecture](./docs/en/ARCHITECTURE_EN.md)** · **[Roadmap](./ROADMAP.md)** · **[Changes by version](./CHANGELOG.md)**

Every organization runs on processes, but most of them live in habits, loose files and messages: hard to check, hard to change, and not yet safe to hand to AI.
DX-OS turns a process into a model file: the system builds and enforces exactly what the file says, every step leaves a trace, and the decision always stays with a person.
That lets an organization give work to AI and still stay in control.
The longer-term goal is a shared library of processes, where organizations take a process, adapt it to themselves and connect with each other; this part is not built yet, see the [roadmap](./ROADMAP.md).

It is assembled from open-source software under OSI-approved licenses, installed on your own machine, and the data never leaves it.

## Highlights

- **One file builds the whole system:** the tables, accounts, roles, workflow, screens and API documents are all generated from the model file.
- **AI helps, people decide:** AI can only save a draft, and reads records only of the types opened to it; applying and approving always stay with a person.
- **Try before you apply:** run a draft as each role without touching real records.
- **Change the business while it runs:** preview the impact, keep the old data, go back to the previous version.
- **Workflow and permissions that cannot be bypassed:** nobody approves their own record, overdue work is flagged on its own, and the history carries a check that points to a deleted, inserted or core-edited line.
- **Connect to other systems:** every change is sent out with a signature, and each model has its own API document.

The full list is in [`docs/en/01_start/FEATURES_EN.md`](./docs/en/01_start/FEATURES_EN.md); each feature is matched with its test in the [evidence matrix](https://khuongspring.github.io/DX-OS/docs/evidence-matrix).

## Quick start

You need a Linux machine (or WSL2 on Windows) with Docker and Compose v2; no source code is needed.

```bash
curl -fsSL https://github.com/KhuongSpring/DX-OS/releases/latest/download/dxos-install.sh | bash
dxos start
```

1. On the first run `dxos start` pulls the images, waits for every service and creates the `admin` account with a temporary password printed on screen.
2. Sign in at `http://localhost:9080/console` as `admin` and change the password.
3. Open **Model**, click **From a template**, pick one, preview the plan and apply it.

To see sample data, run `dxos demo`; a walk through one round of submitting, handling and approving is in [`docs/01_start/DEMO.md`](./docs/01_start/DEMO.md) (Vietnamese).

## Documentation

The documentation site: <https://khuongspring.github.io/DX-OS/en/>; the full index is in [`docs/README.md`](./docs/README.md) (Vietnamese).

| You need | See |
|---|---|
| From a clean machine to a working process | [`docs/en/01_start/QUICKSTART_EN.md`](./docs/en/01_start/QUICKSTART_EN.md) |
| Writing a model file | [`docs/en/02_build/MODEL_EN.md`](./docs/en/02_build/MODEL_EN.md) |
| Connect your application, call the API, webhooks | [`docs/en/01_start/CONNECT_EN.md`](./docs/en/01_start/CONNECT_EN.md), [`docs/en/03_integrate/README_EN.md`](./docs/en/03_integrate/README_EN.md) |
| Deploy, the `dxos` commands, backup, troubleshooting | [`docs/04_operate/DEPLOY.md`](./docs/04_operate/DEPLOY.md), [`docs/04_operate/OPERATIONS.md`](./docs/04_operate/OPERATIONS.md) (Vietnamese) |
| Third-party components and licenses | [`DEPENDENCIES.txt`](./DEPENDENCIES.txt), [`NOTICE`](./NOTICE), [`sbom/`](./sbom/README.md) |

## Known limits

- One installation runs on one machine with Docker Compose; it does not run several copies of the core.
- AI authoring needs an AI service or an assistant of the user's own, which the platform does not ship; a draft can miss the intent, so the person who applies it must read it again.
- Digital signatures, a secrets vault, field-level masking and multi-tenancy between organizations are outside the core; the deployer adds them at its edge.

The full list and the reasons are in [`BACKLOG.md`](./docs/dynamic-core/BACKLOG.md).

## Contributing

- **Report a bug or suggest a feature:** [open an issue](https://github.com/KhuongSpring/DX-OS/issues/new/choose).
- **Send code:** read [`CONTRIBUTING_EN.md`](./CONTRIBUTING_EN.md) and follow [`CODE_OF_CONDUCT_EN.md`](./CODE_OF_CONDUCT_EN.md).
- **Security vulnerabilities:** do not post them in public, follow [`SECURITY_EN.md`](./SECURITY_EN.md).

## Team

| Name | GitHub |
|---|---|
| Phạm Minh Khương | [@KhuongSpring](https://github.com/KhuongSpring) |
| Nguyễn Đình Duy Khánh | [@nddKhanh](https://github.com/nddKhanh) |
| Trần Quang Tùng | [@tung51652-alt](https://github.com/tung51652-alt) |

## Contributors

Thank you to everyone who has contributed to DX-OS.

<p>
  <a href="https://github.com/nddKhanh"><img src="https://images.weserv.nl/?url=github.com/nddKhanh.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@nddKhanh" title="@nddKhanh"></a>
  <a href="https://github.com/tung51652-alt"><img src="https://images.weserv.nl/?url=github.com/tung51652-alt.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@tung51652-alt" title="@tung51652-alt"></a>
  <a href="https://github.com/ysfce"><img src="https://images.weserv.nl/?url=github.com/ysfce.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@ysfce" title="@ysfce"></a>
  <a href="https://github.com/Lazorisnotgood"><img src="https://images.weserv.nl/?url=github.com/Lazorisnotgood.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@Lazorisnotgood" title="@Lazorisnotgood"></a>
  <a href="https://github.com/shi1720"><img src="https://images.weserv.nl/?url=github.com/shi1720.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@shi1720" title="@shi1720"></a>
  <a href="https://github.com/Hiue259"><img src="https://images.weserv.nl/?url=github.com/Hiue259.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@Hiue259" title="@Hiue259"></a>
</p>

## License

DX-OS is released under the [Apache License 2.0](./LICENSE), including the source code, documents, screenshots, videos and diagrams.
Third-party components keep their own licenses, all approved by the OSI except a few small exceptions such as data (including the data of the record classifier, CC-BY-4.0), fonts, build tools and tools that run only in CI; section 7 of [`DEPENDENCIES.txt`](./DEPENDENCIES.txt) lists the exceptions with their reasons, and [`NOTICE`](./NOTICE) sums them up.
ClamAV (GPL-2.0) runs as a separate service and talks over the network, with no code linked to DX-OS.

## References

[DX-OS textbook](https://opendigitransform.gitbook.io/dx-os)

## Thank you for the stars

Every star helps more people find DX-OS.

<a href="https://www.star-history.com/#KhuongSpring/DX-OS&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=KhuongSpring/DX-OS&type=Date&theme=dark">
    <img src="https://api.star-history.com/svg?repos=KhuongSpring/DX-OS&type=Date" width="640" alt="Chart of the DX-OS stars over time">
  </picture>
</a>
