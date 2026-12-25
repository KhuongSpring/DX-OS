// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { alpha, Box, Card, Chip, FormControlLabel, Switch, Table, TableBody, TableCell, TableHead, TableRow, Typography, type Theme } from "@mui/material";
import { t } from "../shell/t";
import type { EntitySummary, Line, Mark, Summary } from "./reviewSummary";

const MARK: Record<Exclude<Mark, "same">, { label: string; color: "success" | "warning" | "error" }> = {
  added: { label: t("Mới"), color: "success" },
  changed: { label: t("Đổi"), color: "warning" },
  removed: { label: t("Bỏ"), color: "error" },
};

const tint = (mark: Mark) => (mark === "same" ? undefined : (theme: Theme) => alpha(theme.palette[MARK[mark].color].main, 0.1));

function Tag({ mark }: { mark: Mark }) {
  if (mark === "same") return null;
  return <Chip size="small" variant="outlined" color={MARK[mark].color} label={MARK[mark].label} sx={{ height: 20, mr: 0.75 }} />;
}

// The text of a line: the earlier one struck through before the new one, a removed one struck through.
function Wording({ line }: { line: Line }) {
  if (line.mark === "changed") {
    return (
      <>
        <Box component="del" sx={{ color: "text.secondary" }}>
          {line.before}
        </Box>
        {" → "}
        <Box component="ins" sx={{ textDecoration: "none", fontWeight: 600 }}>
          {line.text}
        </Box>
      </>
    );
  }
  return line.mark === "removed" ? <del>{line.text}</del> : <>{line.text}</>;
}

function Lines({ title, lines, empty }: { title: string; lines: Line[]; empty: string }) {
  return (
    <Box sx={{ minWidth: 0 }}>
      <Typography variant="subtitle2" color="text.secondary" sx={{ mb: 0.5 }}>
        {title}
      </Typography>
      {lines.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {empty}
        </Typography>
      )}
      <Box component="ul" sx={{ m: 0, p: 0, listStyle: "none", typography: "body2", overflowWrap: "anywhere" }}>
        {lines.map((line) => (
          <Box component="li" key={line.key} data-mark={line.mark} sx={{ mb: 0.25, py: 0.4, px: 0.75, borderRadius: 1, bgcolor: tint(line.mark) }}>
            <Tag mark={line.mark} />
            <Wording line={line} />
            {line.losesData && (
              <Typography component="span" variant="caption" color="error" sx={{ ml: 0.75 }}>
                {t("dữ liệu đã lưu bị xóa")}
              </Typography>
            )}
          </Box>
        ))}
      </Box>
    </Box>
  );
}

function Access({ summary, only }: { summary: Summary; only: boolean }) {
  const rows = only ? summary.rows.filter((row) => row.mark !== "same") : summary.rows;
  return (
    <Box sx={{ minWidth: 0 }}>
      <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 0.5 }}>
        {t("Vai và quyền")}
      </Typography>
      {rows.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          {t("Vai và quyền không đổi.")}
        </Typography>
      ) : (
        <Box sx={{ overflowX: "auto" }}>
          <Table size="small" sx={{ width: "auto", "& td, & th": { minWidth: 180, pr: 5 } }}>
            <TableHead>
              <TableRow>
                <TableCell>{t("Vai")}</TableCell>
                {summary.columns.map((column) => (
                  <TableCell key={column.name}>
                    <Tag mark={column.mark} />
                    {column.label}
                  </TableCell>
                ))}
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow key={row.role} data-mark={row.mark}>
                  <TableCell sx={{ bgcolor: row.mark === "added" || row.mark === "removed" ? tint(row.mark) : undefined }}>
                    {row.mark !== "same" && row.mark !== "changed" && <Tag mark={row.mark} />}
                    <Box component={row.mark === "removed" ? "del" : "span"} sx={{ fontWeight: 600 }}>
                      {row.role}
                    </Box>
                    {row.description && (
                      <Typography variant="caption" color="text.secondary" display="block">
                        {row.description}
                      </Typography>
                    )}
                  </TableCell>
                  {row.cells.map((cell) => (
                    <TableCell key={cell.key} sx={{ bgcolor: tint(cell.mark) }}>
                      {cell.text ? (
                        <>
                          <Tag mark={cell.mark} />
                          <Wording line={cell} />
                        </>
                      ) : (
                        <Typography variant="body2" color="text.disabled">
                          {t("Không có quyền")}
                        </Typography>
                      )}
                    </TableCell>
                  ))}
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      )}
    </Box>
  );
}

function Entity({ entity, only, notes }: { entity: EntitySummary; only: boolean; notes: string[] }) {
  const pick = (lines: Line[]) => (only ? lines.filter((line) => line.mark !== "same") : lines);
  return (
    <Box sx={{ pt: 2, borderTop: 1, borderColor: "divider" }} data-mark={entity.mark}>
      <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1 }}>
        <Tag mark={entity.mark} />
        {entity.title}
      </Typography>
      <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "minmax(0, 2fr) minmax(0, 3fr)" } }}>
        <Lines title={t("Thông tin lưu")} lines={pick(entity.fields)} empty={only ? t("Không đổi.") : t("Không có trường nào.")} />
        <Lines title={t("Quy trình")} lines={pick(entity.steps)} empty={only ? t("Không đổi.") : t("Không có quy trình duyệt.")} />
      </Box>
      {notes.length > 0 && (
        <Typography variant="body2" sx={{ mt: 1 }}>
          {t("Thay đổi khác, xem ở tệp mô hình: {list}.", { list: notes.join(", ") })}
        </Typography>
      )}
    </Box>
  );
}

// What the draft declares; against an earlier version every line says whether it is new, changed or
// removed. notes holds, by entity, the changes the sentences do not spell out.
export default function ChangeSummary({ summary, previous, notes }: { summary: Summary; previous: number | null; notes: Record<string, string[]> }) {
  const compared = previous !== null;
  const [onlyChanges, setOnlyChanges] = useState(true);
  const only = compared && onlyChanges;
  const noted = (entity: EntitySummary) => notes[entity.name] ?? [];
  const shown = only ? summary.entities.filter((entity) => entity.mark !== "same" || noted(entity).length > 0) : summary.entities;
  const quiet = summary.entities.filter((entity) => !shown.includes(entity));
  const units = only ? summary.units.filter((line) => line.mark !== "same") : summary.units;
  const label = only ? summary.label.filter((line) => line.mark !== "same") : summary.label;
  const heading = compared ? t("Tóm tắt thay đổi so với phiên bản {version}", { version: previous }) : t("Tóm tắt mô hình mới");
  return (
    <Card component="section" aria-label={heading} sx={{ p: 2.5, display: "grid", gap: 2, gridTemplateColumns: "minmax(0, 1fr)" }}>
      <Box sx={{ display: "flex", alignItems: "center", gap: 1, flexWrap: "wrap" }}>
        <Typography variant="h6">{heading}</Typography>
        {compared &&
          (["added", "changed", "removed"] as const).map((mark) => (
            <Chip key={mark} size="small" color={summary.counts[mark] ? MARK[mark].color : "default"} label={`${MARK[mark].label}: ${summary.counts[mark]}`} />
          ))}
        <Box sx={{ flexGrow: 1 }} />
        {compared && <FormControlLabel control={<Switch size="small" checked={onlyChanges} onChange={(event) => setOnlyChanges(event.target.checked)} />} label={t("Chỉ xem phần thay đổi")} />}
      </Box>
      {label.length > 0 && <Lines title={t("Nhãn mô hình")} lines={label} empty="" />}
      <Access summary={summary} only={only} />
      {units.length > 0 && <Lines title={t("Đơn vị")} lines={units} empty="" />}
      {shown.map((entity) => (
        <Entity key={entity.name} entity={entity} only={only} notes={noted(entity)} />
      ))}
      {quiet.length > 0 && (
        <Typography variant="body2" color="text.secondary" sx={{ pt: 2, borderTop: 1, borderColor: "divider" }}>
          {t("Không đổi: {list}.", { list: quiet.map((entity) => entity.title).join(", ") })}
        </Typography>
      )}
    </Card>
  );
}
