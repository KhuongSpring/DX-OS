// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Box,
  Card,
  Chip,
  MenuItem,
  TextField,
  Typography,
} from "@mui/material";
import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import { getDataCatalog, getDataLineage, listApplied, type DataCatalog, type DataLineage, type DataPoint } from "./api";
import DataQualityPanel from "./DataQualityPanel";
import FieldLineagePanel, { type Names } from "./FieldLineagePanel";
import QualityAlerts from "./QualityAlerts";
import { FAMILY_LABEL, label } from "./labels";
import { SCOPE_LABEL } from "./formGuide";
import { t } from "../shell/t";

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

const LINK_LABEL: Record<string, string> = {
  reference: t("tham chiếu"),
  owner: t("chủ sở hữu theo"),
};

// One way data comes in or goes out: its name and one sentence on what happens.
interface Flow {
  key: string;
  title: string;
  text: string;
}

function origin(point: DataPoint): Flow {
  const key = `${point.kind}-${point.name}`;
  if (point.kind === "app") {
    const project = point.project ? ` · ${point.project}` : "";
    return { key, title: t("Ứng dụng ngoài {name}", { name: point.name }) + project, text: t("Đăng nhập bằng mã ứng dụng và làm việc với vai {role}.", { role: point.detail ?? "" }) };
  }
  return { key, title: t("Người dùng giữ vai {role}", { role: point.name }), text: point.detail ?? "" };
}

// The destinations every field shares are said once, here.
function destinations(catalog: DataCatalog, entity: (code: string) => string): Flow[] {
  const flows: Flow[] = [{ key: "history", title: t("Lịch sử hồ sơ"), text: t("Các thay đổi của hồ sơ được ghi lại, kèm người làm và thời điểm.") }];
  for (const point of catalog.destinations) {
    const key = `${point.kind}-${point.name}-${point.detail}`;
    if (point.kind === "webhook") {
      flows.push({ key, title: t("Hệ thống ngoài: {name}", { name: point.name }), text: t("Mỗi thay đổi trong lịch sử hồ sơ được gửi sang hệ thống này.") });
    } else if (point.kind === "completion") {
      const [code = "", state = ""] = (point.detail ?? "").split(".");
      flows.push({ key, title: t("Hành động tự chạy: {name}", { name: point.name }), text: t("Chạy khi {entity} tới trạng thái {state}.", { entity: entity(code), state }) });
    } else if (point.kind === "feed") {
      flows.push({ key, title: t("Dòng sự kiện"), text: t("Công cụ dùng tài khoản quản trị đọc được lần lượt các thay đổi của hồ sơ.") });
    } else if (point.kind === "archive" && catalog.entities.some((item) => item.hasProcess)) {
      flows.push({ key, title: t("Lưu trữ dài hạn"), text: t("Hồ sơ đã đóng được ghi ra tệp khi quản trị hệ thống chạy lệnh lưu trữ hoặc đặt lịch cho lệnh đó.") });
    }
  }
  return flows;
}

function Flows({ title, flows }: { title: string; flows: Flow[] }) {
  return (
    <Card sx={{ p: 2, flex: 1, minWidth: 260 }}>
      <Typography variant="subtitle2" sx={{ mb: 1 }}>
        {title}
      </Typography>
      {flows.length === 0 && <Typography variant="body2">{t("Chưa có")}</Typography>}
      {flows.map((flow) => (
        <Box key={flow.key} sx={{ mb: 1 }}>
          <Typography variant="body2" sx={{ fontWeight: 600 }}>
            {flow.title}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            {flow.text}
          </Typography>
        </Box>
      ))}
    </Card>
  );
}

// The labels the model gives its codes; a code without a label is shown as it is.
function namesOf(catalog: DataCatalog, entity?: DataCatalog["entities"][number]): Names {
  return {
    entity: (code) => catalog.entities.find((item) => item.name === code)?.label || code,
    field: (code, of) => (of ? catalog.entities.find((item) => item.name === of) : entity)?.fields.find((item) => item.name === code)?.label || code,
  };
}

// Where the data of one model comes from, what it holds, who may reach it and where it goes.
export default function DataCatalogTab() {
  const [models, setModels] = useState<string[]>([]);
  const [model, setModel] = useState("");
  const [catalog, setCatalog] = useState<DataCatalog | null>(null);
  const [lineage, setLineage] = useState<DataLineage | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [quality, setQuality] = useState<string | null>(null);

  useEffect(() => {
    listApplied().then(
      (items) => {
        const names = items.map((item) => item.model);
        setModels(names);
        setModel((current) => current || names[0] || "");
      },
      (e: unknown) => setError(message(e)),
    );
  }, []);

  useEffect(() => {
    if (!model) return;
    // A slower answer for the model picked before is dropped.
    let current = true;
    setError(null);
    setCatalog(null);
    setLineage(null);
    setQuality(null);
    Promise.all([getDataCatalog(model), getDataLineage(model)]).then(
      ([value, fields]) => {
        if (!current) return;
        setCatalog(value);
        setLineage(fields);
      },
      (e: unknown) => {
        if (current) setError(message(e));
      },
    );
    return () => {
      current = false;
    };
  }, [model]);

  const openQuality = (entity: string) => {
    setQuality(entity);
    document.getElementById(`quality-${entity}`)?.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  return (
    <Box>
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("Danh mục này đọc thẳng từ mô hình đang chạy: dữ liệu nằm ở đâu, ai được xem, tham chiếu lẫn nhau ra sao, đi vào từ đâu và đi ra đâu, và từng trường được dùng vào việc gì.")}
      </Alert>
      {error && (
        <Alert severity="error" sx={{ mb: 2 }}>
          {error}
        </Alert>
      )}
      <TextField select size="small" label={t("Mô hình")} value={model} onChange={(e) => setModel(e.target.value)} sx={{ minWidth: 240, mb: 2 }}>
        {models.map((name) => (
          <MenuItem key={name} value={name}>
            {name}
          </MenuItem>
        ))}
      </TextField>
      {catalog && (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
          <Typography variant="body2" color="text.secondary">
            {catalog.project ? t("Dự án: {project}", { project: catalog.project }) : t("Chưa phân loại")}
          </Typography>
          <QualityAlerts catalog={catalog} onOpen={openQuality} />
          <Box sx={{ display: "flex", flexWrap: "wrap", gap: 2 }}>
            <Flows title={t("Dữ liệu đi vào từ")} flows={catalog.origins.map(origin)} />
            <Flows title={t("Dữ liệu đi ra tới")} flows={destinations(catalog, namesOf(catalog).entity)} />
          </Box>
          {catalog.links.length > 0 && (
            <Card sx={{ p: 2 }}>
              <Typography variant="subtitle2" sx={{ mb: 1 }}>
                {t("Liên kết giữa các loại hồ sơ")}
              </Typography>
              {catalog.links.map((link) => (
                <Typography variant="body2" key={`${link.from}-${link.via}`}>
                  {`${namesOf(catalog).entity(link.from)} · ${namesOf(catalog, catalog.entities.find((item) => item.name === link.from)).field(link.via)} → ${namesOf(catalog).entity(link.to)} (${LINK_LABEL[link.kind] ?? link.kind})`}
                </Typography>
              ))}
            </Card>
          )}
          {catalog.entities.map((entity) => (
            <Card key={entity.name} sx={{ p: 2 }}>
              <Box sx={{ display: "flex", flexWrap: "wrap", alignItems: "center", gap: 1, mb: 1 }}>
                <Typography variant="subtitle1" sx={{ fontWeight: 600 }}>
                  {entity.label || entity.name}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  {entity.name}
                </Typography>
                <Chip size="small" label={entity.rows < 0 ? t("Chưa đọc được số bản ghi") : t("{n} bản ghi", { n: entity.rows })} />
                {entity.hasProcess && <Chip size="small" color="primary" variant="outlined" label={t("Có quy trình: {family}", { family: label(FAMILY_LABEL, entity.family ?? "custom") })} />}
              </Box>
              <Box sx={{ display: "flex", flexWrap: "wrap", gap: 0.5, mb: 1 }}>
                {Object.entries(entity.access).map(([role, scope]) => (
                  <Chip key={role} size="small" variant="outlined" label={`${role}: ${SCOPE_LABEL[scope] ?? scope}`} />
                ))}
                {entity.handlers.map((role) => (
                  <Chip key={`h-${role}`} size="small" color="secondary" variant="outlined" label={t("{role} xử lý", { role })} />
                ))}
              </Box>
              <FieldLineagePanel fields={entity.fields} lineage={(lineage?.fields ?? []).filter((field) => field.entity === entity.name)} names={namesOf(catalog, entity)} />
              <Accordion
                id={`quality-${entity.name}`}
                disableGutters
                variant="outlined"
                sx={{ mt: 2 }}
                expanded={quality === entity.name}
                onChange={(_, open) => setQuality(open ? entity.name : null)}
                slotProps={{ transition: { unmountOnExit: true } }}
              >
                <AccordionSummary expandIcon={<ExpandMoreIcon />}>{t("Chất lượng dữ liệu")}</AccordionSummary>
                <AccordionDetails>
                  <DataQualityPanel key={`${catalog.model}-${entity.name}`} model={catalog.model} entity={entity.name} fieldName={namesOf(catalog, entity).field} />
                </AccordionDetails>
              </Accordion>
            </Card>
          ))}
        </Box>
      )}
    </Box>
  );
}
