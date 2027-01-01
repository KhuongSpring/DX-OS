# Guide for the person who deploys

This page is for the person who installs DX-OS on a server, picks or writes the model file of a business, gives out accounts and runs the system.

> [!NOTE]
> This page only shows the way; each command and option is in [Install and operations](/developers/docs/van-hanh) (Vietnamese).
> To go from a clean machine to a working process, or to connect DX-OS to your own application, follow the [Quick start](/developers/docs/bat-dau-nhanh) and [Connect your application](/developers/docs/noi-ung-dung).

## Install and run {#cài-và-chạy}

```bash
curl -fsSL https://github.com/KhuongSpring/DX-OS/releases/latest/download/dxos-install.sh | bash
dxos start
```

| Command | What it does |
|---|---|
| `dxos start` | Starts the services and waits until they are ready; with one or more model files it applies them at startup |
| `dxos status` | Shows the state of each service and the addresses |
| `dxos doctor` | Checks the machine before you run |
| `dxos admin` | Sets a temporary password for the `admin` account; it must be changed at the first sign-in |
| `dxos demo` | Creates four trial accounts and sample records so you can see the system with work in progress |

The main addresses:

| Address | Used for |
|---|---|
| `/` | The interface of the users |
| `/console` | Your control panel |
| `/portal/` | Lists the addresses and the state of the services |

## Choose a business {#chọn-nghiệp-vụ}

Open `/console` with an `ADMIN` account.

- **Templates:** pick one of the ready templates (student one-stop service, technical support, room booking, equipment loan and others) and apply it.
- **Write and apply:** write a model file, or build it with the form.
  - The tree on the left shows the whole model.
  - Clicking a status or an arrow on the workflow diagram goes to the place to edit it.
  - An error points at exactly the section to fix, and each part has a guide that says what you can write.
- **Extend a template:** a file with the `extends` key holds only what differs from a template; the form still shows the whole model, and the names of the roles and units of the template are locked.
  How the two are merged is in [Writing a model file](../tai-lieu/viet-mo-hinh.md#mở-rộng-từ-mẫu).

> [!TIP]
> Opening another template or model while the draft has changes that are not applied makes the control panel ask first; choose Cancel to keep the draft.
> After visiting another page, go back to **Model** and choose **Keep writing** to carry on; reloading, closing the tab or signing out loses what is not saved, so the system asks first.
> When your session expires, click **Sign in again** in the dialog; signing in with the same account keeps the file you are writing.

Adding a new business means adding a model file; how to write it is in [Writing a model file](/developers/docs/viet-mo-hinh).

## Change a business that already has data {#đổi-nghiệp-vụ-khi-đã-có-dữ-liệu}

1. Open the running version in the editor (the **Edit the model** button on the **Model** page) and edit it.
2. Click **Show the plan**: the plan states the safety level, which changes can carry the data over, and which changes are refused and why.
   - An error in the file is pointed at by line and column.
   - When an action of the workflow changes, the plan says which action changes what.
   - If that action now requires one more field, the plan says how many waiting records still lack that field and will be refused until it is filled in.
   - A new rule of a field is checked only against records that are not closed; closed records keep their old values and the plan tells how many there are.
     A rule against repeats (`unique`, a key of several fields included) is checked against closed records too.
3. Click **Apply** when the plan is what you want; the running system is not stopped.
4. To go back, on the **Model** page click **History** of the model and then **Go back to the previous version**; going back also has a plan to preview.

> [!NOTE]
> A refused plan changes nothing; the system keeps running the old version.

- From the command line use `dxos plan <file>` and `dxos apply <file>`.
- To keep the model files in git and have them compared with the running system automatically, use `dxos gitops`.

## Try before you apply {#thử-trước-khi-áp-dụng}

1. On the **Drafts** page, click a draft that has a workflow and open the **Try it** tab.
   DX-OS builds a temporary copy so you can create records and click actions as each role; the real records and history are not touched.
2. On the **Scenario** tab, run the test scenario of the model: a file that describes the API calls and the condition each step must meet.
3. Select **Run the test scenario before applying** if a failing scenario should stop the apply.

- The templates that have a workflow all come with a scenario.
- When someone else has just changed the draft, the control panel does not run or apply it; it asks you to review the new one.
- How to write a scenario and the `dxos model test` command are in [Writing a model file](../tai-lieu/viet-mo-hinh.md#chạy-thử-và-kịch-bản-kiểm).

## Retire or remove a model {#ngừng-dùng-và-gỡ-một-mô-hình}

- On the **Model** page, **Retire** makes the model read-only; **Reopen** lets it be written again and moves the deadlines by the time it was retired.
- **Remove** is only on a retired model and needs the exact name of the model.

> [!WARNING]
> Removing cannot be undone: export what you need to keep first. The history of changes and the audit log stay.

Details in [Writing a model file](../tai-lieu/viet-mo-hinh.md#ngừng-dùng-và-gỡ-mô-hình).

## Letting AI write the model {#để-ai-soạn-mô-hình}

- **In words:** set the address and model name of an OpenAI-compatible AI service in `deploy/.env` and the **Model** page gets the **Generate a model from a description** button.
- **With your own agent:** the **My agent** page shows the commands that connect it; the **Integrations** → **Agent (MCP)** page is where the connections of other people are ended.
- **Applying:** every draft is on the **Drafts** page; read its review screen before applying.

> [!WARNING]
> With the in-words way, the conversation and the model files are sent to that AI service.

Settings are in [Install and operations](/developers/docs/van-hanh#kết-nối-agent-soạn-mô-hình) (Vietnamese).
To let staff read records with their agents, see [Agents that read records](/developers/docs/van-hanh#cho-nhân-viên-dùng-agent-đọc-hồ-sơ) (Vietnamese).

## Users and roles {#người-dùng-và-vai}

The **Users** page of `/console` lets you:

- Find users and create users.
- Assign and remove roles and units.
- Lock and unlock accounts.
- Reset passwords.

> [!NOTE]
> A temporary password is shown once and the user must change it at the first sign-in.
> The platform role `ADMIN` is not granted on this page but in the Keycloak Admin Console.

## Connect other systems {#nối-hệ-thống-khác}

| Task | How | Read more |
|---|---|---|
| Webhooks | Every change of a record is reported to a web address or a chat channel, signed so the receiver can verify it | [Receive webhooks](/developers/docs/webhook), [DX-OS reports to outside systems](/developers/docs/tich-hop) |
| Outside applications | **Integrations** → **Outside applications**, or `dxos client add` or `dxos connect` | [Connect your application](/developers/docs/noi-ung-dung) |
| Projects | The **Project** page or `dxos project add` | [Projects](/developers/docs/van-hanh#dự-án) (Vietnamese) |
| Event queue | Under **Integrations**, it shows the work waiting to be sent and retries it on error | [DX-OS reports to outside systems](/developers/docs/tich-hop) |
| Reporting tools | Connect through the read-only role `report_ro` | [Connecting a reporting tool](/developers/docs/bao-cao) |

- `dxos connect` is one command for every role and also writes the `.env` of the application; `dxos client add` registers an application that calls the API with exactly one role of one model.
- A project groups the models and outside applications of one integrated system so you can filter and see the reach of a change.

> [!NOTE]
> A project grants no permission and splits no data.
> A project administrator (`dxos project member add --admin`) assigns the roles of the models in the project to their own members.

## Data and safety {#dữ-liệu-và-an-toàn}

| Task | Command or place | Note |
|---|---|---|
| Data catalog | The page of the same name | Where the data of each model lives, who may see it, and where it comes from and goes to, down to each field |
| Backup | `dxos backup` | Takes an encrypted copy of the database and the files |
| Tamper-evident history | `dxos history verify` | Checks that the history chain of the records has not been edited |
| Long-term archive | `dxos archive` | Writes closed records to files for storage and checking |
| Virus scanning of uploads | `dxos av` | On by default; `dxos av off` turns it off |
| Checking model files | `dxos lint <file>` | Reports errors by line and column without a running system |
| Checking the guard rails of the core | `dxos conformance <model>` | Runs on a running stack |
| Update | `dxos update` | Installs a new version and keeps the configuration and the data |
| Pull from git | `dxos gitops` | Pulls the infrastructure from a DX-OS repository and the model files from a repository of yours, then reports drift, waits for your approval or applies on its own |

> [!WARNING]
> Keep the backup password somewhere other than the server.

How to configure `dxos gitops` is in the Pull from git section of [Install and operations](/developers/docs/van-hanh#kéo-từ-git-gitops) (Vietnamese).
