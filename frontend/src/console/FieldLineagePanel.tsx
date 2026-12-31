// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Box, Table, TableBody, TableCell, TableHead, TableRow, Typography } from "@mui/material";
import type { DataCatalog, FieldLineage, LineageEdge } from "./api";
import { FIELD_TYPE_LABEL } from "./formGuide";
import { t } from "../shell/t";

type Entity = DataCatalog["entities"][number];

// The names a person reads for the codes of the model file.
export interface Names {
  entity: (code: string) => string;
  field: (code: string, entity?: string) => string;
}

// A field, or a document, of this record type by its label; one of another record type says which.
function element(name: string, names: Names, label?: string | null): string {
  const [first = "", second] = name.split(".");
  if (second === undefined) return label ?? names.field(first);
  return t("{name} của {entity}", { name: label ?? names.field(second, first), entity: names.entity(first) });
}

// One line of plain words for where a value comes from or what reads it.
function edgeText({ kind, name, detail }: LineageEdge, names: Names): string {
  switch (kind) {
    case "default":
      return t("Giá trị mặc định: {name}", { name });
    case "reference":
      return t("Lấy từ hồ sơ của {name}", { name: names.entity(name) });
    case "unit":
      return t("Chọn từ các đơn vị: {name}", { name: detail ?? "" });
    case "file":
      return t("Tệp người dùng tải lên");
    case "generated":
      return t("Sinh khi tạo hồ sơ: {name}", { name });
    case "renamed_from":
      return t("Trước đây là trường {name}", { name });
    case "required_when":
      return t("Quyết định trường {name} có bắt buộc không ({detail})", { name: names.field(name), detail: detail ?? "" });
    case "valid_when":
      return t("Quyết định giá trị của trường {name} có hợp lệ không ({detail})", { name: names.field(name), detail: detail ?? "" });
    case "formula":
      return t("Dùng để tính trường {name} ({detail})", { name: names.field(name), detail: detail ?? "" });
    case "calculated":
      return t("Tính từ các trường khác: {name}", { name });
    case "rolled_up":
      return t("Cộng hoặc đếm từ các dòng: {name}", { name });
    case "copied":
      return t("Chép từ hồ sơ mà trường tham chiếu trỏ tới: {name}", { name });
    case "require":
      return t("Hành động {name} đòi phải có giá trị", { name });
    case "when":
      return t("Điều kiện của hành động {name} ({detail})", { name, detail: detail ?? "" });
    case "rollup":
      return t("Được cộng hoặc đếm vào trường {name} ({detail})", { name: element(name, names), detail: detail ?? "" });
    case "copy":
      return t("Dùng để chép giá trị vào trường {name} ({detail})", { name: element(name, names), detail: detail ?? "" });
    case "owner":
      return t("Xác định chủ sở hữu qua {name}", { name: names.entity(name) });
    case "unique":
      return t("Thuộc khóa không trùng: {name}", { name: name.split(", ").map((field) => names.field(field)).join(", ") });
    case "booking":
      return t("Quy trình dùng để giữ chỗ");
    case "deadline":
      return t("Chọn hạn xử lý của hồ sơ");
    case "due_at":
      return t("Là hạn xử lý ở trạng thái {name}", { name: t(detail ?? name) });
    case "after":
      return t("Dùng khi hồ sơ sang trạng thái {name}", { name: t(detail ?? name) });
    case "by_field":
      return t("Người ghi trong trường thực hiện hành động {name}", { name });
    case "approvals":
      return t("Người ghi trong trường là một bên đồng ý ở hành động {name}", { name });
    case "ai_task":
      return t("Trợ lý dùng ở gợi ý {name}", { name: detail ?? name });
    case "list_column":
      return t("Là một cột của danh sách");
    case "list_sort":
      return t("Dùng để sắp xếp danh sách");
    case "form_group":
      return t("Nằm trong nhóm {name} của biểu mẫu", { name });
    case "hint":
      return t("Có gợi ý khi nhập trên biểu mẫu");
    case "document":
      return t("In trong mẫu {name}", { name: element(name, names, detail) });
    case "unit_scope":
      return t("Vai {name} chỉ xem hồ sơ cùng đơn vị", { name });
    default:
      return `${kind}: ${name}`;
  }
}

// The roles that may write a value are named on one line.
function Lines({ edges: all, names }: { edges: LineageEdge[]; names: Names }) {
  const writers = all.filter((edge) => edge.kind === "input").map((edge) => edge.name);
  const edges = all.filter((edge) => edge.kind !== "input");
  if (all.length === 0) return <Typography variant="body2">—</Typography>;
  return (
    <>
      {writers.length > 0 && <Typography variant="body2">{t("Người nhập: {roles}", { roles: writers.join(", ") })}</Typography>}
      {edges.map((edge, index) => (
        <Typography variant="body2" key={`${edge.kind}-${edge.name}-${index}`}>
          {edgeText(edge, names)}
        </Typography>
      ))}
    </>
  );
}

// The fields of one entity: what each holds, where its value comes from and what depends on it.
export default function FieldLineagePanel({ fields, lineage, names }: { fields: Entity["fields"]; lineage: FieldLineage[]; names: Names }) {
  return (
    <Box sx={{ overflowX: "auto" }}>
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>{t("Trường")}</TableCell>
            <TableCell>{t("Kiểu")}</TableCell>
            <TableCell>{t("Ràng buộc")}</TableCell>
            <TableCell>{t("Giá trị đến từ")}</TableCell>
            <TableCell>{t("Dùng vào việc gì")}</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {fields.map((field) => {
            const found = lineage.find((item) => item.field === field.name);
            const type = FIELD_TYPE_LABEL[field.type] ?? field.type;
            return (
              <TableRow key={field.name} sx={{ verticalAlign: "top" }}>
                <TableCell>
                  {field.label || field.name}
                  <Typography variant="caption" color="text.secondary" display="block">
                    {field.name}
                  </Typography>
                </TableCell>
                <TableCell>
                  {field.reference ? `${type} → ${names.entity(field.reference)}` : type}
                  {field.multiple ? ` (${t("nhiều giá trị")})` : ""}
                </TableCell>
                <TableCell>{[field.required ? t("bắt buộc") : "", field.unique ? t("không trùng") : ""].filter(Boolean).join(", ")}</TableCell>
                <TableCell>{found ? <Lines edges={found.origins} names={names} /> : "…"}</TableCell>
                <TableCell>{found ? <Lines edges={found.uses} names={names} /> : "…"}</TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
    </Box>
  );
}
