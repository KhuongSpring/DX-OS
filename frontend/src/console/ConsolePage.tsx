// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import { Navigate, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogContentText, DialogTitle, MenuItem, Skeleton, Snackbar, Tab, Tabs, TextField } from "@mui/material";
import PageHeader from "../shell/PageHeader";
import {
  DRAFTS_CHANGED,
  getProjectScope,
  getSchema,
  listTemplates,
  type Draft,
  type ProjectScope,
  type Template,
  createDraft,
  saveDraft,
} from "./api";
import { getChatStatus, type ChatStatus } from "./chatApi";
import AgentsTab from "./AgentsTab";
import AiServiceTab from "./AiServiceTab";
import ChatTab from "./ChatTab";
import { conversation, conversationHeld } from "./conversation";
import DraftReview from "./DraftReview";
import DraftsTab from "./DraftsTab";
import { describeSchema } from "./formGuide";
import { heldState } from "./heldState";
import EditorTab, { writtenOn, type EditedDraft } from "./EditorTab";
import ModelsTab from "./ModelsTab";
import QuickStart from "./QuickStart";
import TemplatesTab from "./TemplatesTab";
import { registerModelSchema } from "./monacoSetup";
import OutboxTab from "./OutboxTab";
import ProjectMembersPanel from "./ProjectMembersPanel";
import ProjectsTab from "./ProjectsTab";
import AppsTab from "./AppsTab";
import DataCatalogTab from "./DataCatalogTab";
import UsersTab from "./UsersTab";
import { useBack, useLeave } from "../shell/back";
import { guardUnsavedWork } from "../shell/unsavedWork";
import { ApiError } from "../shell/api";
import { modelsChanged } from "../admin/api";
import { t } from "../shell/t";

const BLANK = `# SPDX-License-Identifier: Apache-2.0
format: 1
name: my_model
roles:
  - name: USER
entities:
  item:
    fields:
      title: {type: text, label: ${t("Tiêu đề")}, required: true}
    access: {USER: all}
`;

// The file in the editor, kept while other pages show.
const editor = heldState<{
  text: string;
  // The text as it was loaded or last applied; a different text in the editor is work not yet applied.
  baseline: string;
  source: string;
  // The draft whose file is in the editor, if it came from one.
  draft: EditedDraft | null;
  // The running version the file was opened from.
  base: { model: string; version: number } | null;
  // The scenario of the template in the editor, kept with the draft or the model it becomes.
  scenario: string | null;
}>({ text: BLANK, baseline: BLANK, source: t("Tệp mới"), draft: null, base: null, scenario: null });

const editorHeld = () => editor.get().text !== editor.get().baseline;

guardUnsavedWork(() => editorHeld() || conversationHeld());

// The whole control panel for the platform administrator; an administrator of projects gets only
// the people of those projects.
export default function ConsolePage() {
  const [scope, setScope] = useState<ProjectScope | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getProjectScope().then(setScope, (e: unknown) => setError(e instanceof Error ? e.message : t("Không đọc được dữ liệu của bảng điều khiển")));
  }, []);

  if (error) return <Alert severity="error">{error}</Alert>;
  if (!scope) return <Skeleton height={48} />;
  if (scope.global) return <FullConsole />;
  const administered = scope.projects.filter((project) => project.level === "ADMIN");
  if (administered.length === 0) return <Alert severity="warning">{t("Tài khoản này không quản trị dự án nào.")}</Alert>;
  return <ScopedConsole projects={administered} />;
}

// The part of the address under /console.
const useSection = () => useLocation().pathname.replace(/^\/console\/?/, "").replace(/\/$/, "");

// What an administrator of projects does: gives the roles of their models and keeps the members.
function ScopedConsole({ projects }: { projects: ProjectScope["projects"] }) {
  const section = useSection();
  const [project, setProject] = useState(projects[0].name);
  if (section !== "users" && section !== "members") return <Navigate to="/console/users" replace />;
  return (
    <Box sx={{ contain: "inline-size" }}>
      <PageHeader
        title={section === "users" ? t("Người dùng") : t("Thành viên dự án")}
        subtitle={t("Quản lý người dùng của các dự án bạn quản trị.")}
      />
      {section === "users" && <UsersTab limited />}
      {section === "members" && (
        <Box>
          {projects.length > 1 && (
            <TextField select size="small" label={t("Dự án")} value={project} onChange={(event) => setProject(event.target.value)} sx={{ width: 260, maxWidth: "100%", mb: 2 }}>
              {projects.map((item) => (
                <MenuItem key={item.name} value={item.name}>
                  {item.label}
                </MenuItem>
              ))}
            </TextField>
          )}
          <ProjectMembersPanel project={project} global={false} />
        </Box>
      )}
    </Box>
  );
}

const MODELS = "/console/models";
const TEMPLATES = "/console/models/templates";
const CHAT = "/console/models/chat";
const EDITOR = "/console/models/editor";

const INTEGRATIONS = [
  { section: "integrations", label: t("Hàng đợi sự kiện") },
  { section: "integrations/apps", label: t("Ứng dụng ngoài") },
  { section: "integrations/agents", label: t("Agent (MCP)") },
  { section: "integrations/ai", label: t("Dịch vụ AI") },
];

const SECTIONS = ["models", "models/templates", "models/chat", "models/editor", "drafts", "data", "users", "projects", ...INTEGRATIONS.map((item) => item.section)];

// The control panel of the implementer: see the models, start a new one, write it, see the plan, apply, and
// review the saved drafts. ?draft=<id> opens the review of that draft.
function FullConsole() {
  const section = useSection();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const asked = Number(params.get("draft"));
  const reviewed = Number.isInteger(asked) && asked > 0 ? asked : null;
  const { text, baseline, source, draft, base, scenario } = editor.use();
  const { messages, draft: chatDraft } = conversation.use();
  const [schema, setSchema] = useState<Record<string, unknown> | null>(null);
  const [templates, setTemplates] = useState<Template[]>([]);
  // Offered only when a language model is configured.
  const [chat, setChat] = useState<ChatStatus | null>(null);
  const [refresh, setRefresh] = useState(0);
  const [note, setNote] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  // A draft the conversation saves shows in the lists at once.
  useEffect(() => {
    if (chatDraft) setRefresh((value) => value + 1);
  }, [chatDraft]);

  useEffect(() => {
    Promise.all([getSchema(), listTemplates()]).then(
      ([loadedSchema, loadedTemplates]) => {
        const described = describeSchema(loadedSchema);
        registerModelSchema(described);
        setSchema(described);
        setTemplates(loadedTemplates);
      },
      (e: unknown) => setError(e instanceof Error ? e.message : t("Không đọc được dữ liệu của bảng điều khiển")),
    );
  }, []);

  useEffect(() => {
    void getChatStatus().then(setChat);
  }, []);

  useEffect(() => {
    window.dispatchEvent(new Event(DRAFTS_CHANGED));
  }, [refresh]);

  // What waits for an answer while the editor holds changes that are not applied.
  const [pending, setPending] = useState<{ content: string; label: string; draft: EditedDraft | null; running: { model: string; version: number } | null; scenario: string | null } | null>(null);

  const open = (content: string, label: string, from: EditedDraft | null, running: { model: string; version: number } | null = null, tested: string | null = null) => {
    editor.set({ text: content, baseline: content, source: label, draft: from, base: running, scenario: tested });
    navigate(EDITOR);
  };

  // Opening a model or a template replaces the text; the editor asks first when that would lose changes.
  const edit = (content: string, label: string, from: EditedDraft | null = null, running: { model: string; version: number } | null = null, tested: string | null = null) => {
    if (!editorHeld()) open(content, label, from, running, tested);
    else setPending({ content, label, draft: from, running, scenario: tested });
  };

  const [keeping, setKeeping] = useState(false);
  const [unkept, setUnkept] = useState<string[]>([]);
  const dismiss = () => {
    setPending(null);
    setUnkept([]);
  };
  // Saves the work in the editor as a draft, then opens what was asked for.
  const keepThenOpen = async () => {
    if (!pending) return;
    setKeeping(true);
    setUnkept([]);
    try {
      const kept = draft ? await saveDraft(draft.id, text, draft.revision) : await createDraft(text, writtenOn(text, base), scenario ?? undefined);
      setNote(t("Đã lưu bản nháp #{id}", { id: kept.id }));
      setRefresh((value) => value + 1);
      open(pending.content, pending.label, pending.draft, pending.running, pending.scenario);
      setPending(null);
    } catch (e) {
      setUnkept(e instanceof ApiError && Array.isArray(e.data) ? (e.data as string[]) : [e instanceof Error ? e.message : t("Không xử lý được")]);
    } finally {
      setKeeping(false);
    }
  };

  const leave = useLeave();
  // Saving and applying take a moment; a person who has gone to another page by then stays there.
  const leaveFrom = (page: string, target: string) => {
    if (window.location.pathname + window.location.search === page) leave(target);
  };
  // What was sent is no longer unsaved, unless another file was opened while it was on its way.
  const settled = (sent: string) => {
    if (editor.get().baseline === baseline) editor.set({ baseline: sent, draft: null });
  };
  const backToList = useBack("/console/drafts");
  const review = (id: number) => navigate(`/console/drafts?draft=${id}`);
  const editDraft = (item: Draft) =>
    edit(item.content ?? "", t("Bản nháp #{id}: {model}", { id: item.id, model: item.model }), {
      id: item.id,
      revision: item.revision,
      baseVersion: item.baseVersion,
      currentVersion: item.currentVersion,
      stale: item.stale,
    });
  // A draft that is applied or discarded no longer takes what the editor holds.
  const closed = (id: number, text: string) => {
    if (editor.get().draft?.id === id) editor.set({ draft: null });
    setNote(text);
    setRefresh((value) => value + 1);
  };

  if (error) return <Alert severity="error">{error}</Alert>;
  // An address of the console without a section, such as the review link an agent is given.
  if (!SECTIONS.includes(section)) return <Navigate to={reviewed === null ? MODELS : `/console/drafts?draft=${reviewed}`} replace />;

  const unapplied = editorHeld();
  // An open conversation stays readable when the AI service cannot be reached.
  const chatting = chat?.enabled || messages.length > 0;

  // The layout grows to the narrowest width of its content, so the page stays as wide as the screen.
  return (
    <Box sx={{ contain: "inline-size" }}>
      {section === "models" && (
        <PageHeader
          title={t("Mô hình")}
          subtitle={t("Dựng, thay đổi và theo dõi các mô hình nghiệp vụ. Sửa tệp mô hình là đổi nghiệp vụ, không đổi mã.")}
        />
      )}
      {section === "models/templates" && <PageHeader title={t("Mẫu có sẵn")} back={MODELS} />}
      {section === "models/chat" && <PageHeader title={t("Sinh mô hình từ mô tả")} back={MODELS} />}
      {section === "models/editor" && <PageHeader title={t("Soạn và áp dụng: {source}", { source })} back={draft ? `/console/drafts?draft=${draft.id}` : MODELS} />}
      {section === "drafts" && reviewed === null && (
        <PageHeader title={t("Bản nháp")} subtitle={t("Bản nháp mô hình chờ người xem lại rồi áp dụng.")} />
      )}
      {section === "data" && <PageHeader title={t("Danh mục dữ liệu")} />}
      {section.startsWith("integrations") && (
        <>
          <PageHeader title={t("Tích hợp")} subtitle={t("Sự kiện gửi ra, ứng dụng ngoài, Agent kết nối vào hệ thống và dịch vụ AI soạn mô hình.")} />
          <Tabs value={section} onChange={(_, next: string) => navigate(`/console/${next}`)} sx={{ mb: 2.5, borderBottom: 1, borderColor: "divider" }}>
            {INTEGRATIONS.map((item) => (
              <Tab key={item.section} value={item.section} label={item.label} />
            ))}
          </Tabs>
        </>
      )}
      {section === "users" && <PageHeader title={t("Người dùng")} />}
      {section === "projects" && <PageHeader title={t("Dự án")} />}
      {!schema && (
        <Box>
          <Skeleton height={48} />
          <Skeleton height={48} />
          <Skeleton height={48} />
        </Box>
      )}
      {schema && section === "models" && (
        <QuickStart
          chat={chat?.enabled ?? false}
          chatOff={chat !== null && !chat.enabled}
          onAiService={() => navigate("/console/integrations/ai")}
          talking={messages.length > 0}
          writing={unapplied ? source : null}
          onTemplate={() => navigate(TEMPLATES)}
          onChat={() => navigate(CHAT)}
          onAgent={() => navigate("/agent")}
          onBlank={() => edit(BLANK, t("Tệp mới"))}
          onResume={() => navigate(EDITOR)}
        />
      )}
      {schema && section === "models" && (
        <ModelsTab
          refresh={refresh}
          onBrowse={() => navigate(TEMPLATES)}
          onOpen={(model, content, version) => edit(content, t("{model}, phiên bản {version}", { model, version }), null, { model, version })}
          onChanged={(message) => {
            modelsChanged();
            setNote(message);
            setRefresh((value) => value + 1);
          }}
        />
      )}
      {schema && section === "models/templates" && (
        <TemplatesTab templates={templates} onUse={(template) => edit(template.content, t("Mẫu {name}", { name: t(template.name) }), null, null, template.scenario)} />
      )}
      {schema && section === "models/chat" && chatting && <ChatTab onReview={review} />}
      {section === "models/chat" && chat && !chatting && (
        <Alert severity="info" action={<Button color="inherit" size="small" onClick={() => navigate("/console/integrations/ai")}>{t("Xem cách bật")}</Button>}>
          {t("Chưa cấu hình dịch vụ AI nên chưa soạn bằng lời được.")}
        </Alert>
      )}
      {schema && section === "models/editor" && (
        <EditorTab
          text={text}
          changed={unapplied}
          schema={schema}
          templates={templates}
          draft={draft}
          onDraftSaved={(id, sent) => {
            settled(sent);
            setNote(t("Đã lưu bản nháp #{id}", { id }));
            setRefresh((value) => value + 1);
            leaveFrom(EDITOR, `/console/drafts?draft=${id}`);
          }}
          base={base}
          scenario={scenario}
          onText={(next) => editor.set({ text: next })}
          onApplied={(message, sent) => {
            modelsChanged();
            settled(sent);
            setNote(message);
            setRefresh((value) => value + 1);
            leaveFrom(EDITOR, MODELS);
          }}
        />
      )}
      {schema && section === "integrations" && <OutboxTab />}
      {schema && section === "integrations/apps" && <AppsTab />}
      {schema && section === "integrations/agents" && <AgentsTab />}
      {schema && section === "integrations/ai" && <AiServiceTab />}
      {schema && section === "users" && <UsersTab />}
      {schema && section === "data" && <DataCatalogTab />}
      {schema && section === "projects" && <ProjectsTab />}
      {schema && section === "drafts" && reviewed === null && <DraftsTab refresh={refresh} onReview={review} />}
      {schema && section === "drafts" && reviewed !== null && (
        <DraftReview
          key={reviewed}
          id={reviewed}
          onBack={backToList}
          onEdit={editDraft}
          onApplied={(id, text) => {
            modelsChanged();
            closed(id, text);
            leaveFrom(`/console/drafts?draft=${id}`, MODELS);
          }}
          onDiscarded={(id, text) => {
            closed(id, text);
            leaveFrom(`/console/drafts?draft=${id}`, "/console/drafts");
          }}
        />
      )}
      <Dialog open={pending !== null} onClose={() => !keeping && dismiss()} maxWidth="sm" fullWidth>
        <DialogTitle>{t("Thay bản đang soạn?")}</DialogTitle>
        <DialogContent>
          <DialogContentText>{t("Bản đang soạn có thay đổi chưa áp dụng. Mở “{source}” sẽ thay nó và các thay đổi đó sẽ mất.", { source: pending?.label ?? "" })}</DialogContentText>
          {unkept.length > 0 && (
            <Alert severity="error" sx={{ mt: 1.5 }}>
              {t("Chưa lưu được bản nháp.")}
              {unkept.map((problem) => (
                <div key={problem}>{problem}</div>
              ))}
            </Alert>
          )}
        </DialogContent>
        <DialogActions>
          <Button disabled={keeping} onClick={dismiss}>
            {t("Hủy")}
          </Button>
          <Button
            color="warning"
            disabled={keeping}
            onClick={() => {
              if (pending) open(pending.content, pending.label, pending.draft, pending.running, pending.scenario);
              dismiss();
            }}
          >
            {t("Thay thế")}
          </Button>
          <Button variant="contained" disabled={keeping} onClick={() => void keepThenOpen()}>
            {t("Lưu bản nháp rồi mở")}
          </Button>
        </DialogActions>
      </Dialog>
      <Snackbar open={note !== null} autoHideDuration={6000} onClose={() => setNote(null)} message={note ?? ""} />
    </Box>
  );
}
