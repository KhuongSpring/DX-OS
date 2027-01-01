// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  FormControlLabel,
  List,
  ListItem,
  ListItemText,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import type { Plan, Violation } from "./api";
import { CHANGE_KIND, RULE, label } from "./labels";
import { t } from "../shell/t";

const LEVELS: Record<string, { label: string; color: "success" | "warning" | "error"; text: string }> = {
  SAFE: { label: t("An toàn"), color: "success", text: t("Áp dụng được ngay, không cần chuyển dữ liệu.") },
  MIGRATION: { label: t("Cần chuyển dữ liệu"), color: "warning", text: t("Dữ liệu hiện có được chuyển sang cấu trúc mới.") },
  LOSS: {
    label: t("Mất dữ liệu"),
    color: "error",
    text: t("Một số dữ liệu sẽ bị xóa. Hãy sao lưu bằng deploy/backup.sh trước khi xác nhận."),
  },
};

// A role declared again while people still hold it gives them its access back.
const REGRANT = {
  label: t("Cần xác nhận"),
  color: "warning" as const,
  text: t("Người đang giữ vai được khai báo lại sẽ có lại quyền của vai đó."),
};

// A role that gets more access to an entity has it at once, for everyone who holds the role.
const WIDEN = {
  label: t("Cần xác nhận"),
  color: "warning" as const,
  text: t("Vai được mở rộng quyền; người đang giữ vai có quyền mới ngay khi áp dụng."),
};
const WIDENS = ["GRANT_ACCESS", "WIDEN_ACCESS"];

// Records opened to agents are reached by them at once, and leave for the AI service of each person.
const AGENTS = {
  label: t("Cần xác nhận"),
  color: "warning" as const,
  text: t("Agent của người dùng được đọc hoặc soạn sẵn thêm hồ sơ ngay khi áp dụng."),
};

// Tables that no longer match a file that did not change are put back in line with it.
const REPAIR = {
  label: t("Cần xác nhận"),
  color: "warning" as const,
  text: t("Cấu trúc bảng đã lệch khỏi mô hình; áp dụng sẽ sửa lại cho khớp."),
};

export const confirmLabel = (level: string, moves: boolean, regrants: boolean, widens: boolean, repairs: boolean, agents = false) => {
  if (level === "LOSS") return t("Tôi hiểu dữ liệu sẽ mất và đã sao lưu");
  const parts = [
    ...(moves ? [t("chuyển dữ liệu")] : []),
    ...(regrants ? [t("trả lại quyền cho người đang giữ vai")] : []),
    ...(widens ? [t("mở rộng quyền của vai")] : []),
    ...(agents ? [t("mở thêm hồ sơ cho Agent của người dùng")] : []),
    ...(repairs ? [t("sửa cấu trúc bảng cho khớp mô hình")] : []),
  ];
  return t("Tôi xác nhận {parts}", { parts: parts.length ? parts.join(t(" và ")) : t("chuyển dữ liệu") });
};

interface Props {
  plan: Plan;
  busy: boolean;
  applyLabel?: string;
  // Without onApply the plan is only read.
  onApply?: (accept?: string) => void;
  // Puts the confirmation and the button above the list of changes.
  actionFirst?: boolean;
  // Leaves out the table of changes and the statements, which are shown elsewhere.
  brief?: boolean;
}

// What applying a model would do, and the button that does it once the risk is accepted.
const FLOW_PARTS: [string, string][] = [
  ["states added: ", t("Thêm trạng thái: ")],
  ["states removed: ", t("Bỏ trạng thái: ")],
  ["actions added: ", t("Thêm hành động: ")],
  ["actions removed: ", t("Bỏ hành động: ")],
];

// What the plan says changed in the steps of a process, in the language of the interface.
export function flowDetail(text: string): string {
  return text
    .split("; ")
    .map((part) => {
      if (part === "steps of existing actions") return t("Đổi nơi đi, nơi đến hoặc người làm của hành động có sẵn");
      const known = FLOW_PARTS.find(([english]) => part.startsWith(english));
      return known ? known[1] + part.slice(known[0].length) : part;
    })
    .join("; ");
}

// The changes of the process that open records do not take: they finish under the rules they have.
const KEPT_BY_OPEN = ["CHANGE_FLOW", "CHANGE_DEADLINE", "CHANGE_CALENDAR", "CHANGE_SELF_DECISION", "CHANGE_COMPLETION"];

// What the apply means for the records of each entity that are still open.
export function openRecordNotes(plan: Plan): string[] {
  return Object.entries(plan.openRecords).map(([entity, n]) => {
    const values = { n, entity: plan.labels[entity] ?? entity };
    const kinds = plan.changes.filter((change) => change.entity === entity).map((change) => change.kind);
    if (!kinds.some((kind) => KEPT_BY_OPEN.includes(kind))) return t("Thay đổi áp dụng ngay cho cả {n} hồ sơ {entity} đang mở.", values);
    if (kinds.every((kind) => KEPT_BY_OPEN.includes(kind))) return t("{n} hồ sơ {entity} đang mở giữ nguyên luật cũ. Hồ sơ tạo từ bây giờ theo luật mới.", values);
    return t("{n} hồ sơ {entity} đang mở giữ nguyên trạng thái, hành động và hạn cũ; nhãn, vai và người xử lý đổi ngay.", values);
  });
}

// The rows that do not meet a rule of the model, counted by rule.
function RuleRows({ items }: { items: Violation[] }) {
  return (
    <List dense>
      {items.map((item) => (
        <ListItem key={`${item.entity}-${item.field}-${item.rule}`}>
          <ListItemText
            primary={`${item.entity}${item.field ? `.${item.field}` : ""}: ${label(RULE, item.rule)}, ${t("{n} dòng", { n: item.rows })}`}
            secondary={item.sample.length ? t("Ví dụ mã dòng: {ids}", { ids: item.sample.join(", ") }) : undefined}
          />
        </ListItem>
      ))}
    </List>
  );
}

// The changes of a plan one by one, and the statements it runs.
export function ChangeTable({ plan }: { plan: Plan }) {
  return (
    <>
      {plan.changes.length > 0 && (
        <Table size="small" sx={{ mt: 1.5 }}>
          <TableHead>
            <TableRow>
              <TableCell>{t("Thay đổi")}</TableCell>
              <TableCell>{t("Loại hồ sơ")}</TableCell>
              <TableCell>{t("Trường")}</TableCell>
              <TableCell>{t("Mức")}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {plan.changes.map((change, index) => {
              const changeLevel =
                change.level === "MIGRATION" && change.kind === "ADD_ROLE"
                  ? REGRANT
                  : change.level === "MIGRATION" && WIDENS.includes(change.kind)
                    ? WIDEN
                    : change.level === "MIGRATION" && change.kind === "OPEN_AGENTS"
                      ? AGENTS
                      : change.level === "MIGRATION" && change.kind === "REPAIR_SCHEMA"
                        ? REPAIR
                        : (LEVELS[change.level] ?? LEVELS.SAFE);
              return (
                <TableRow key={`${change.kind}-${change.entity}-${change.field}-${index}`}>
                  <TableCell>
                    {label(CHANGE_KIND, change.kind)}
                    {change.detail && (
                      <Typography variant="caption" color="text.secondary" display="block">
                        {change.kind === "CHANGE_FLOW" ? flowDetail(change.detail) : change.detail}
                      </Typography>
                    )}
                  </TableCell>
                  <TableCell>{plan.labels[change.entity] ?? change.entity}</TableCell>
                  <TableCell>{change.field ?? "—"}</TableCell>
                  <TableCell>
                    <Chip size="small" variant="outlined" color={changeLevel.color} label={changeLevel.label} />
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      )}
      {plan.statements.length > 0 && (
        <details style={{ marginTop: 12 }}>
          <summary style={{ cursor: "pointer" }}>{t("Câu lệnh SQL sẽ chạy ({n})", { n: plan.statements.length })}</summary>
          <pre style={{ overflow: "auto", maxHeight: 220, fontSize: 12 }}>{plan.statements.join(";\n")}</pre>
        </details>
      )}
    </>
  );
}

export default function PlanPanel({ plan, busy, applyLabel = t("Áp dụng"), onApply, actionFirst, brief }: Props) {
  const [accepted, setAccepted] = useState(false);
  const confirmed = plan.changes.filter((change) => change.level === "MIGRATION");
  const regrants = confirmed.some((change) => change.kind === "ADD_ROLE");
  const widens = confirmed.some((change) => WIDENS.includes(change.kind));
  const repairs = confirmed.some((change) => change.kind === "REPAIR_SCHEMA");
  const agents = confirmed.some((change) => change.kind === "OPEN_AGENTS");
  const moves = confirmed.some((change) => !["ADD_ROLE", "REPAIR_SCHEMA", "OPEN_AGENTS", ...WIDENS].includes(change.kind));
  const level =
    plan.level === "MIGRATION" && !moves
      ? regrants
        ? REGRANT
        : widens
          ? WIDEN
          : agents
            ? AGENTS
            : REPAIR
      : (LEVELS[plan.level] ?? LEVELS.SAFE);
  const unchanged = plan.action === "unchanged";
  const blocked = plan.action === "rejected";
  const needsConfirm = !unchanged && !blocked && plan.level !== "SAFE";
  const open = blocked ? [] : openRecordNotes(plan);
  const action = (
    <>
      {onApply && needsConfirm && (
        <FormControlLabel
          sx={{ mt: 1 }}
          control={<Checkbox checked={accepted} onChange={(event) => setAccepted(event.target.checked)} />}
          label={confirmLabel(plan.level, moves, regrants, widens, repairs, agents)}
        />
      )}
      {onApply && !unchanged && !blocked && (
        <Box sx={{ mt: 1.5 }}>
          <Button
            variant="contained"
            color={plan.level === "LOSS" ? "error" : "primary"}
            disabled={busy || (needsConfirm && !accepted)}
            onClick={() => onApply(needsConfirm ? plan.level : undefined)}
          >
            {plan.action === "repair" ? t("Sửa phần lệch") : applyLabel}
          </Button>
        </Box>
      )}
    </>
  );

  return (
    <Box>
      <Box sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap", mb: 1.5 }}>
        <Typography variant="h6">{t("Kế hoạch")}</Typography>
        <Chip size="small" color={level.color} label={level.label} />
        <Typography variant="body2" color="text.secondary">
          {t("{model}: phiên bản {from} → {to}", { model: plan.model, from: plan.fromVersion, to: plan.version })}
        </Typography>
      </Box>
      {unchanged && <Alert severity="info">{t("Mô hình đang chạy đã giống tệp này, không có gì để áp dụng.")}</Alert>}
      {plan.action === "repair" && (
        <Alert severity="info" sx={{ mb: 1 }}>
          {t("Tệp không đổi nhưng nơi lưu dữ liệu hoặc phần vai, đăng nhập của mô hình đã lệch khỏi tệp; áp dụng sẽ sửa phần lệch và giữ nguyên phiên bản.")}
        </Alert>
      )}
      {plan.rejections.map((text) => (
        <Alert key={text} severity="error" sx={{ mb: 1 }}>
          {text}
        </Alert>
      ))}
      {plan.questions.map((text) => (
        <Alert key={text} severity="warning" sx={{ mb: 1 }}>
          {text}
        </Alert>
      ))}
      {plan.violations.length > 0 && (
        <Alert severity="error" sx={{ mb: 1 }}>
          {t("Dữ liệu hiện có vi phạm quy tắc của mô hình:")}
          <RuleRows items={plan.violations} />
        </Alert>
      )}
      {plan.closedRows.length > 0 && (
        <Alert severity="info" sx={{ mb: 1 }}>
          {t("Hồ sơ đã đóng chưa hợp quy tắc của mô hình vẫn giữ nguyên giá trị, vì không ai sửa được nữa:")}
          <RuleRows items={plan.closedRows} />
        </Alert>
      )}
      {!unchanged && !blocked && <Alert severity={level.color}>{level.text}</Alert>}
      {open.map((note) => (
        <Alert key={note} severity="info" sx={{ mt: 1 }}>
          {note}
        </Alert>
      ))}
      {plan.impacts.map((impact) => (
        <Alert key={`${impact.entity}-${impact.action}`} severity="warning" sx={{ mt: 1 }}>
          {t("Hành động {action} của {entity} sẽ cần {fields}: {rows} hồ sơ đang ở {states} chưa có, và hành động từ chối chúng đến khi được bổ sung.", {
            action: impact.action,
            entity: impact.entity,
            fields: impact.fields.join(", "),
            rows: impact.rows,
            states: impact.states.join(", "),
          })}
        </Alert>
      ))}
      {actionFirst && action}
      {!brief && <ChangeTable plan={plan} />}
      {!actionFirst && action}
    </Box>
  );
}
