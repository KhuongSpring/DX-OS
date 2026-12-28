# Security policy

🇻🇳 [Tiếng Việt](./SECURITY.md) | 🇬🇧 **English**

## Supported versions

| Version | Gets security fixes |
|---|---|
| The latest release on the [Releases](https://github.com/KhuongSpring/DX-OS/releases) page | Yes |
| The `main` branch | Yes |
| Older releases | No; upgrade to the latest one |

The changes in each release are in [`CHANGELOG.md`](./CHANGELOG.md) (Vietnamese).

## Reporting a vulnerability

Do not open a public issue, pull request or discussion about a vulnerability.
Report it through GitHub's private reporting: the **Security** tab, then **Report a vulnerability** on the [security page of the repository](https://github.com/KhuongSpring/DX-OS/security/advisories/new).
Only you and the development team can read the report, and the whole conversation after that takes place in the report itself.

If you do not see the **Report a vulnerability** button, the feature is not turned on.
In that case open an issue that says only "Need a private channel to report a security vulnerability", without describing the vulnerability and without attaching anything; the team will turn the feature on or invite you to a private draft security advisory.
The project does not take vulnerability reports through the personal email or social media of its members.

A report should have:

- The affected component (web, backend, model file, gateway, SSO, AI, deploy, docs site) and the version or commit.
- The shortest steps to reproduce it, or proof-of-concept code, with any configuration that differs from the default.
- The impact as you see it: who can do what they should not be able to do.
- A suggested fix or mitigation, if you have one.
- Whether you want to be named when it is published.

Do not put real user data, `.env` files, or real passwords or keys in the report.

## Response times

DX-OS is maintained by a group of students; the times below are the team's targets, not a contractual commitment.

| Step | Target |
|---|---|
| Confirm that the report was received | Within 7 days |
| First assessment: whether it is a vulnerability, how severe it is, and the plan to fix it | Within 14 days |
| Release a fix | Critical and high severity: within 30 days; lower severity: the next release |

If one of these times passes without a response, send a reminder in the report itself.

## Scope

In scope:

- The source code of this repository and the deployment configuration in `deploy/`.
- The release packages, the installer and the workflows in `.github/workflows/`.
- The online demo run by the team, within the limits below.

When you test on the online demo:

- Use only the demo accounts or your own account, and stop as soon as you have proved the vulnerability.
- Do not run high-intensity automated scans or denial-of-service attacks.
- Do not read, change or delete other people's data, and do not keep access longer than you need to prove the vulnerability.
- The data on the demo is made-up sample data.

Out of scope:

- Vulnerabilities in upstream software (Keycloak, Apache APISIX, PostgreSQL, SeaweedFS, Flowable, ClamAV) that are not caused by the configuration in this repository; report them to the upstream project.
  If a pinned version has a published vulnerability, still report it here so that the team can upgrade it.
- The demo accounts and passwords that the team publishes for the online demo; this is by design, not a vulnerability.
  If such an account can get into the dashboard or the monitoring screens, that is still in scope.
- Installations run by other organizations: report to that organization; if the vulnerability is in the code, report it here.
- Social engineering (including phishing), physical attacks on the computers of members, and automated scan results that do not show an impact.

## Disclosure

- Do not publish it (issues, articles, social media, conferences) before the fix is released, or before the date both sides have agreed on.
- The vulnerability is verified, fixed on a private branch and published together with the release that has the fix, and recorded in [`CHANGELOG.md`](./CHANGELOG.md).
- Reporters are credited in the release notes if they agree.
- The project does not have a bounty program for vulnerability reports yet.

## Safeguards already in the repository

- Secret scanning of the code and its history with gitleaks on every pull request.
- Static code scanning with CodeQL (Java, TypeScript, Python, workflows) on every pull request and every week; the results are in the Security tab.
- Vulnerability scanning of dependencies and third-party images with Trivy when the files that declare them change and every week.
- Dependabot proposes dependency updates.
- Each release comes with a `.tar.gz` package, a `.sha256` file and an SBOM; the installer checks the SHA-256 before it installs.
- The license of every package, including indirect ones, is checked on every pull request ([`CONTRIBUTING_EN.md`](./CONTRIBUTING_EN.md)).
- Details of the permission model, rate limits, audit trail and backups are in [`docs/en/ARCHITECTURE_EN.md`](./docs/en/ARCHITECTURE_EN.md), [`docs/en/04_operate/MONITORING_EN.md`](./docs/en/04_operate/MONITORING_EN.md) (rate limits and audit trail) and [`docs/04_operate/OPERATIONS.md`](./docs/04_operate/OPERATIONS.md) (Vietnamese; backups and incident response).
