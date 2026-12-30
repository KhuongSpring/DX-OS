// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Suspense, createContext, lazy, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { Route, useLocation } from "react-router-dom";
import { Box, ButtonBase, Chip, Collapse, ListItemIcon, ListItemText, ListSubheader, MenuItem, Typography, useMediaQuery } from "@mui/material";
import AccountTreeOutlinedIcon from "@mui/icons-material/AccountTreeOutlined";
import ApiOutlinedIcon from "@mui/icons-material/ApiOutlined";
import ExpandLessIcon from "@mui/icons-material/ExpandLess";
import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import FolderOutlinedIcon from "@mui/icons-material/FolderOutlined";
import LayersOutlinedIcon from "@mui/icons-material/LayersOutlined";
import PeopleOutlineIcon from "@mui/icons-material/PeopleOutline";
import ManageAccountsOutlinedIcon from "@mui/icons-material/ManageAccountsOutlined";
import EventSeatOutlinedIcon from "@mui/icons-material/EventSeatOutlined";
import FactCheckOutlinedIcon from "@mui/icons-material/FactCheckOutlined";
import HubIcon from "@mui/icons-material/Hub";
import SmartToyOutlinedIcon from "@mui/icons-material/SmartToyOutlined";
import SupportAgentOutlinedIcon from "@mui/icons-material/SupportAgentOutlined";
import TableChartOutlinedIcon from "@mui/icons-material/TableChartOutlined";
import {
  Admin,
  AppBar,
  CustomRoutes,
  Layout,
  Logout,
  Menu,
  Resource,
  UserMenu,
  usePermissions,
  useSidebarState,
  useStore,
  type LayoutProps,
} from "react-admin";
import { DRAFTS_CHANGED, listDrafts } from "../console/api";
import { ACCOUNT_URL } from "../shell/auth";
import { Trail } from "../shell/back";
import { i18nProvider } from "../shell/i18n";
import HelpButton from "../shell/HelpButton";
import LanguageSwitch from "../shell/LanguageSwitch";
import { darkTheme, lightTheme } from "../shell/theme";
import { listModels, MODELS_CHANGED } from "./api";
import InsightsOutlinedIcon from "@mui/icons-material/InsightsOutlined";
import { getProjectScope } from "../console/api";
import authProvider from "./authProvider";
import { createDataProvider } from "./dataProvider";
import InboxPage from "./InboxPage";
import LiveRefresh from "./LiveRefresh";
import { uiIcon } from "./uiIcons";
import { inMenu } from "./lines";
import { screens } from "./resources";
import { statsTargets, modelTitles, resourceName, type EntityMeta, type ModelMeta } from "./types";
import { useAssistantEnabled } from "../assistant/api";
import { t } from "../shell/t";

// The control panel and its editor are loaded only when an administrator opens it.
const ConsolePage = lazy(() => import("../console/ConsolePage"));
const CalendarPage = lazy(() => import("./CalendarPage"));
const StatsPage = lazy(() => import("./StatsPage"));
const AssistantPage = lazy(() => import("../assistant/AssistantPage"));
const MyAgentPage = lazy(() => import("../agents/MyAgentPage"));

// One icon per process family, so a menu reads at a glance.
const FAMILY_ICONS = {
  approval: <FactCheckOutlinedIcon />,
  work_item: <SupportAgentOutlinedIcon />,
  reservation: <EventSeatOutlinedIcon />,
} as Record<string, JSX.Element>;

const entityIcon = (entity: EntityMeta) =>
  uiIcon(entity.ui?.icon) ?? FAMILY_ICONS[entity.process?.family ?? ""] ?? <TableChartOutlinedIcon />;


function Brand() {
  return (
    <Box sx={{ display: "flex", alignItems: "center", gap: 1, flex: 1 }}>
      <HubIcon color="primary" />
      <Typography sx={{ fontWeight: 800, letterSpacing: 0.3, display: { xs: "none", sm: "block" } }} color="primary">
        DX-OS
      </Typography>
    </Box>
  );
}

// Password, OTP and sessions are Keycloak's own page, which opens in a new tab.
const AccountItem = () => (
  <MenuItem component="a" href={ACCOUNT_URL} target="_blank" rel="noopener noreferrer">
    <ListItemIcon>
      <ManageAccountsOutlinedIcon fontSize="small" />
    </ListItemIcon>
    <ListItemText>{t("Tài khoản của tôi")}</ListItemText>
  </MenuItem>
);

const AppTopBar = () => (
  <AppBar
    userMenu={
      <UserMenu>
        <AccountItem />
        <Logout />
      </UserMenu>
    }
    color="inherit"
    elevation={0}
    sx={{ backgroundColor: "background.paper", color: "text.primary", borderBottom: 1, borderColor: "divider" }}
  >
    <Brand />
    <HelpButton />
    <LanguageSwitch />
  </AppBar>
);

// The entities that name no group come first, then each named group in the order it first appears.
function menuGroups(entities: EntityMeta[]) {
  const groups: { group: string | null; items: EntityMeta[] }[] = [{ group: null, items: [] }];
  for (const entity of entities) {
    const name = entity.ui?.menu?.group ?? null;
    let found = groups.find((candidate) => candidate.group === name);
    if (!found) {
      found = { group: name, items: [] };
      groups.push(found);
    }
    found.items.push(entity);
  }
  return groups.filter((group) => group.items.length > 0);
}

const MENU_HEADING = { background: "transparent", lineHeight: "32px", mt: 1, fontSize: 11, fontWeight: 700, letterSpacing: 0.6, textTransform: "uppercase" } as const;
// With more models than this, a model starts closed unless the page shown belongs to it.
const OPEN_MODELS = 4;

// The entries of one model, which a person can close to keep a long menu short.
function ModelSection({ model, title, many, children }: { model: string; title: string; many: number; children: ReactNode }) {
  const { pathname } = useLocation();
  const [chosen, setChosen] = useStore<boolean | null>(`dxos.menu.${model}`, null);
  const here = pathname.includes(`/${model}-`);
  const [wide] = useSidebarState();
  // The narrow sidebar has no headings to open a model with, so it shows every entry.
  const open = !wide || (chosen ?? (many <= OPEN_MODELS || here));
  return (
    <Box>
      <ListSubheader disableSticky disableGutters sx={MENU_HEADING}>
        <ButtonBase onClick={() => setChosen(!open)} aria-expanded={open} sx={{ width: "100%", justifyContent: "space-between", px: 2, font: "inherit", letterSpacing: "inherit", textTransform: "inherit", textAlign: "left" }}>
          <Box component="span" sx={{ minWidth: 0, overflowWrap: "anywhere" }}>{title}</Box>
          {open ? <ExpandLessIcon fontSize="small" /> : <ExpandMoreIcon fontSize="small" />}
        </ButtonBase>
      </ListSubheader>
      <Collapse in={open} unmountOnExit>{children}</Collapse>
    </Box>
  );
}

// Below this width an open sidebar leaves too little room for the page.
const NARROW = "(max-width: 1023.95px)";

// Closes the sidebar when the window becomes narrow and opens it again when there is room; the person can still toggle it.
function FitSidebar() {
  const narrow = useMediaQuery(NARROW, { noSsr: true });
  const [open, setOpen] = useSidebarState();
  const [fitted, setFitted] = useStore("dxos.sidebar.fitted", false);
  // biome-ignore lint/correctness/useExhaustiveDependencies: acts only when the width crosses the limit
  useEffect(() => {
    if (narrow && open) {
      setFitted(true);
      setOpen(false);
    } else if (!narrow && fitted) {
      setFitted(false);
      setOpen(true);
    }
  }, [narrow]);
  return null;
}

// The drafts that wait for a person, counted again on each page change and when the console changes one.
function DraftsLabel() {
  const { pathname, search } = useLocation();
  const [count, setCount] = useState(0);
  const [changed, setChanged] = useState(0);
  useEffect(() => {
    const again = () => setChanged((value) => value + 1);
    window.addEventListener(DRAFTS_CHANGED, again);
    return () => window.removeEventListener(DRAFTS_CHANGED, again);
  }, []);
  // biome-ignore lint/correctness/useExhaustiveDependencies: a new page or a change counts again
  useEffect(() => {
    listDrafts("open", 0, 1).then((page) => setCount(page.totalElements), () => setCount(0));
  }, [pathname, search, changed]);
  return (
    <Box component="span" sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 1 }}>
      {t("Bản nháp")}
      {count > 0 && <Chip component="span" size="small" color="primary" label={count} aria-label={t("{n} bản nháp đang chờ xem", { n: count })} />}
    </Box>
  );
}

const MenuModels = createContext<{ models: ModelMeta[]; assistantEnabled: boolean }>({ models: [], assistantEnabled: false });

// The entities are grouped under their model, so two models that both have a "Hồ sơ" stay apart.
function AppMenu() {
  const { models, assistantEnabled } = useContext(MenuModels);
  const titleOf = modelTitles(models);
  const { permissions } = usePermissions();
  const admin = Array.isArray(permissions) && permissions.includes("ADMIN");
  // An account that administers a project reaches the people of that project in the console.
  const [projectAdmin, setProjectAdmin] = useState(false);
  useEffect(() => {
    if (!Array.isArray(permissions) || admin) return;
    getProjectScope().then(
      (scope) => setProjectAdmin(scope.projects.some((project) => project.level === "ADMIN")),
      () => setProjectAdmin(false),
    );
  }, [permissions, admin]);
  const reachable = models.map((model) => ({
    model,
    // The model file may order the entities and put some of them under a heading of their own.
    entities: model.entities
      .filter((entity) => entity.canRead && inMenu(model, entity))
      .map((entity, position) => ({ entity, position }))
      .sort((a, b) => (a.entity.ui?.menu?.order ?? 0) - (b.entity.ui?.menu?.order ?? 0) || a.position - b.position)
      .map(({ entity }) => entity),
  }));
  return (
    <Menu>
      <Menu.DashboardItem primaryText={t("Hộp việc")} />
      {statsTargets(models).length > 0 && <Menu.Item to="/stats" primaryText={t("Thống kê")} leftIcon={<InsightsOutlinedIcon />} />}
      {assistantEnabled && <Menu.Item to="/assistant" primaryText={t("Trợ lý nghiệp vụ")} leftIcon={<SupportAgentOutlinedIcon />} />}
      <Menu.Item to="/agent" primaryText={t("Agent của tôi")} leftIcon={<SmartToyOutlinedIcon />} />
      {reachable
        .filter((group) => group.entities.length > 0)
        .map(({ model, entities }, _, shown) => {
          const items = menuGroups(entities).map(({ group, items }) => (
            <Box key={group ?? ""}>
              {group && (
                <ListSubheader disableSticky sx={{ background: "transparent", lineHeight: "28px", pl: 3, fontSize: 11, fontWeight: 600 }}>
                  {group}
                </ListSubheader>
              )}
              {items.map((entity) => (
                <Menu.ResourceItem key={entity.name} name={resourceName(model.name, entity.name)} />
              ))}
            </Box>
          ));
          return models.length > 1 ? (
            <ModelSection key={model.name} model={model.name} title={titleOf(model.name)} many={shown.length}>{items}</ModelSection>
          ) : (
            <Box key={model.name}>{items}</Box>
          );
        })}
      {(admin || projectAdmin) && (
        <Box>
          <ListSubheader disableSticky sx={MENU_HEADING}>
            {t("Quản trị")}
          </ListSubheader>
          {admin ? (
            <>
              <Menu.Item to="/console/models" primaryText={t("Mô hình")} leftIcon={<LayersOutlinedIcon />} />
              <Menu.Item to="/console/drafts" primaryText={<DraftsLabel />} leftIcon={<FactCheckOutlinedIcon />} />
              <Menu.Item to="/console/data" primaryText={t("Danh mục dữ liệu")} leftIcon={<AccountTreeOutlinedIcon />} />
              <Menu.Item to="/console/integrations" primaryText={t("Tích hợp")} leftIcon={<ApiOutlinedIcon />} />
              <Menu.Item to="/console/users" primaryText={t("Người dùng")} leftIcon={<PeopleOutlineIcon />} />
              <Menu.Item to="/console/projects" primaryText={t("Dự án")} leftIcon={<FolderOutlinedIcon />} />
            </>
          ) : (
            <>
              <Menu.Item to="/console/users" primaryText={t("Người dùng")} leftIcon={<PeopleOutlineIcon />} />
              <Menu.Item to="/console/members" primaryText={t("Thành viên dự án")} leftIcon={<FolderOutlinedIcon />} />
            </>
          )}
        </Box>
      )}
    </Menu>
  );
}

// Defined once, so a new read of the models redraws the menu without mounting the page again.
const AppLayout = ({ children }: LayoutProps) => (
  <Layout menu={AppMenu} appBar={AppTopBar}>
    <FitSidebar />
    <LiveRefresh />
    <Trail />
    {children}
  </Layout>
);

// Reads the metadata of the applied models and builds one resource per entity the user can reach.
export default function AdminApp() {
  const [models, setModels] = useState<ModelMeta[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    listModels().then(setModels, (e: unknown) => setError(e instanceof Error ? e.message : t("Không đọc được metadata")));
    // A later read that fails keeps the screens as they are.
    const reload = () => void listModels().then(setModels, () => undefined);
    window.addEventListener(MODELS_CHANGED, reload);
    return () => window.removeEventListener(MODELS_CHANGED, reload);
  }, []);
  const assistantEnabled = useAssistantEnabled(models);

  const byResource = useMemo(() => {
    const map: Record<string, EntityMeta> = {};
    models?.forEach((model) => {
      model.entities.forEach((entity) => {
        map[resourceName(model.name, entity.name)] = entity;
      });
    });
    return map;
  }, [models]);
  const dataProvider = useMemo(() => createDataProvider((resource) => byResource[resource]), [byResource]);
  // Built only when the models are read again. A component made during a render is a new one, so
  // each change of address would mount the page again and read it twice.
  const dashboard = useMemo(() => () => <InboxPage models={models ?? []} />, [models]);
  const resources = useMemo(
    () =>
      (models ?? []).flatMap((model) =>
        model.entities.map((entity) => {
          const views = screens(model, entity, modelTitles(models ?? [])(model.name));
          return (
            <Resource
              key={resourceName(model.name, entity.name)}
              name={resourceName(model.name, entity.name)}
              options={{ label: entity.label }}
              icon={() => entityIcon(entity)}
              list={views.list}
              show={views.show}
              create={entity.canWrite ? views.create : undefined}
              edit={entity.canWrite ? views.edit : undefined}
              recordRepresentation="id"
            />
          );
        }),
      ),
    [models],
  );

  if (error) return <p className="section-subtitle">{error}</p>;
  if (!models) return <div className="login-screen" />;

  return (
    <MenuModels.Provider value={{ models, assistantEnabled }}>
      <Admin
        dataProvider={dataProvider}
        authProvider={authProvider}
        dashboard={dashboard}
        layout={AppLayout}
        theme={lightTheme}
        darkTheme={darkTheme}
        i18nProvider={i18nProvider}
        requireAuth
        disableTelemetry
      >
        <CustomRoutes>
          <Route path="/assistant" element={<Suspense fallback={<p className="section-subtitle">{t("Đang tải...")}</p>}><AssistantPage /></Suspense>} />
          <Route path="/agent" element={<Suspense fallback={<p className="section-subtitle">{t("Đang tải...")}</p>}><MyAgentPage models={models} /></Suspense>} />
          <Route
            path="/console/*"
            element={
              <Suspense fallback={<p className="section-subtitle">{t("Đang tải...")}</p>}>
                <ConsolePage />
              </Suspense>
            }
          />
          <Route
            path="/calendar/:resource"
            element={
              <Suspense fallback={<p className="section-subtitle">{t("Đang tải...")}</p>}>
                <CalendarPage byResource={byResource} />
              </Suspense>
            }
          />
          <Route
            path="/stats"
            element={
              <Suspense fallback={<p className="section-subtitle">{t("Đang tải...")}</p>}>
                <StatsPage models={models} />
              </Suspense>
            }
          />
          <Route
            path="/stats/:resource"
            element={
              <Suspense fallback={<p className="section-subtitle">{t("Đang tải...")}</p>}>
                <StatsPage models={models} />
              </Suspense>
            }
          />
        </CustomRoutes>
        {resources}
      </Admin>
    </MenuModels.Provider>
  );
}
