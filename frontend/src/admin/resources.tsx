// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Fragment, useRef, type ReactNode } from "react";
import {
  AutocompleteInput,
  BooleanField,
  BooleanInput,
  Button,
  Create,
  CreateButton,
  DatagridConfigurable,
  DateField,
  DateInput,
  FormDataConsumer,
  Edit,
  EditButton,
  FileField,
  FileInput,
  FilterButton,
  FunctionField,
  List,
  AutocompleteArrayInput,
  ChipField,
  NumberField,
  ReferenceArrayField,
  ReferenceArrayInput,
  ReferenceField,
  ReferenceInput,
  SingleFieldList,
  SelectColumnsButton,
  SelectInput,
  Show,
  SimpleForm,
  SimpleList,
  TextField,
  SearchInput,
  TextInput,
  SaveButton,
  SelectArrayInput,
  Toolbar,
  TopToolbar,
  maxLength,
  maxValue,
  useListContext,
  useStore,
  minValue,
  regex,
  required,
  type Validator,
  useRecordContext,
  useSaveContext,
  useShowContext,
} from "react-admin";
import { Alert, Box, Button as MuiButton, Card, TextField as MuiTextField, ToggleButton, ToggleButtonGroup, Tooltip, Typography, useMediaQuery, type Theme } from "@mui/material";
import ViewKanbanOutlinedIcon from "@mui/icons-material/ViewKanbanOutlined";
import ViewListOutlinedIcon from "@mui/icons-material/ViewListOutlined";
import EventIcon from "@mui/icons-material/Event";
import InsightsOutlinedIcon from "@mui/icons-material/InsightsOutlined";
import { Labeled, useGetIdentity, useNotify } from "react-admin";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { BulkBar } from "./BulkActions";
import { ActionButtons, ApprovalsPanel, AssignPanel, FilesPanel, HistoryPanel, type Loaded, useApprovals, useHistory, useSteps } from "./caseParts";
import CodeField from "./CodeField";
import DateTimeViInput from "./DateTimeViInput";
import NumberViInput from "./NumberViInput";
import ExportCsvButton from "./ExportCsvButton";
import KanbanBoard from "./KanbanBoard";
import PrintButton from "./PrintButton";
import { EditReadFailed, ReadFailed, useRecordRead } from "./RecordRead";
import RecordAssistant from "../assistant/RecordAssistant";
import { MAX_TEXT_LENGTH, MAX_UPLOAD_BYTES, preparationSettled } from "./api";
import { ChildPanels, childEntities, LineFileInput, LineFileMissing, LineInputs, lineEntities, lineSource, LineValues, prepareWrite, useLines, useRecordsAbove, useTotals } from "./lines";
import { conditionFields, conditionMet, conditionText, missingFields, surelyMet } from "./condition";
import { leftToServer, newValues, startingValues } from "./defaults";
import { addedUp, copied, howCalculated, withCalculated } from "./formula";
import { useModelColumns } from "./listColumns";
import { PersonField, PersonInput, PersonName } from "./people";
import { filledByAgent, PreparationCard, PreparationMissing, PreparationsFailed, preparedLines, useAskedPreparation, usePreparations, type Asked } from "./preparations";
import { StatusChip } from "./StatusChip";
import { allStates, hasDeadline, isCalculated, isClosed, isEditLocked, optionLabel, own, resourceName, unitLabels, type EntityMeta, type FieldMeta, type ModelMeta, type Preparation, type ProcessCondition, type Waiting } from "./types";
import PageHeader, { BackLink } from "../shell/PageHeader";
import { useLeave } from "../shell/back";
import { t } from "../shell/t";
import { formatDate, formatDateTime, formatNumber, intlLocale, timeAgo } from "../shell/format";

interface Catalog {
  model: string;
  units: Record<string, string>;
  entities: Record<string, EntityMeta>;
}

// The value of a field on a phone list card, formatted as the detail page shows it.
function mobileFieldValue(field: FieldMeta, value: unknown, units: Catalog["units"]): string {
  switch (field.type) {
    case "number":
      return formatNumber(value);
    case "date":
      return formatDate(value);
    default:
      return optionLabel(field, value, units);
  }
}

// The field that names a record when another record refers to it.
export function displayField(entity: EntityMeta | undefined): string {
  const texts = entity?.fields.filter((field) => field.type === "text") ?? [];
  const preferred = ["name", "title", "code"].map((n) => texts.find((f) => f.name === n)).find(Boolean);
  return (preferred ?? texts[0])?.name ?? "id";
}

// The filter a typed text puts on the records a reference input offers: a part of the name that shows them.
export function searchOf(field: string) {
  return (text: string) => {
    if (text === "") return {};
    if (field !== "id") return { [field]: { like: text } };
    return /^\d+$/.test(text) ? { id: text } : { id: -1 };
  };
}

const DATE_OPTIONS = { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" } as const;

function statusField(entity: EntityMeta) {
  return (
    <FunctionField
      key="status"
      source="status"
      label={t("Trạng thái")}
      render={(record: { status: string; overdue?: boolean }) => (
        <StatusChip entity={entity} status={record.status} overdue={record.overdue} />
      )}
    />
  );
}

function outputField(field: FieldMeta, catalog: Catalog) {
  if (field.multiple && field.type === "reference") {
    const target = catalog.entities[field.reference ?? ""];
    return (
      <ReferenceArrayField
        key={field.name}
        source={field.name}
        label={field.label}
        reference={resourceName(catalog.model, field.reference ?? "")}
        sortable={false}
      >
        <SingleFieldList linkType="show">
          <ChipField source={displayField(target)} size="small" />
        </SingleFieldList>
      </ReferenceArrayField>
    );
  }
  if (field.multiple) {
    return (
      <FunctionField
        key={field.name}
        source={field.name}
        sortable={false}
        label={field.label}
        render={(record: Record<string, unknown>) => {
          const values = record[field.name];
          return Array.isArray(values) && values.length > 0 ? values.map((value) => optionLabel(field, value, catalog.units)).join(", ") : "—";
        }}
      />
    );
  }
  switch (field.type) {
    case "boolean":
      return <BooleanField key={field.name} source={field.name} label={field.label} />;
    case "date":
      return (
        <DateField
          key={field.name}
          source={field.name}
          label={field.label}
          locales={intlLocale()}
          options={{ day: "2-digit", month: "2-digit", year: "numeric", timeZone: "UTC" }}
          emptyText="—"
        />
      );
    case "number":
      return <NumberField key={field.name} source={field.name} label={field.label} locales={intlLocale()} emptyText="—" />;
    case "datetime":
      return <DateField key={field.name} source={field.name} label={field.label} locales={intlLocale()} showTime options={DATE_OPTIONS} emptyText="—" />;
    case "unit":
      return (
        <FunctionField
          key={field.name}
          source={field.name}
          label={field.label}
          render={(record: Record<string, string>) => catalog.units[record[field.name]] ?? record[field.name]}
        />
      );
    case "user":
      return <PersonField key={field.name} source={field.name} label={field.label} />;
    case "reference": {
      const target = catalog.entities[field.reference ?? ""];
      return (
        <ReferenceField
          key={field.name}
          source={field.name}
          label={field.label}
          reference={resourceName(catalog.model, field.reference ?? "")}
          link="show"
        >
          <TextField source={displayField(target)} />
        </ReferenceField>
      );
    }
    default:
      return <TextField key={field.name} source={field.name} label={field.label} emptyText="—" />;
  }
}

// Columns a list has but hides until the model file or the person asks for them.
const EXTRA_COLUMNS = ["created_by", "assignee", "created_at", "updated_at"];

// A file chosen on the form is sent with the record.
function fileInput(field: FieldMeta, fields: FieldMeta[], hint: string | undefined, required = field.required) {
  return (
    <FileInput
      key={field.name}
      source={field.name}
      label={required && !field.required ? `${field.label} *` : field.label}
      maxSize={MAX_UPLOAD_BYTES}
      validate={rules(field, fields)}
      helperText={[hint, limitHint(field, fields)].filter(Boolean).join(" · ") || undefined}
    >
      <FileField source="src" title="title" />
    </FileInput>
  );
}

// An existing record without a file that has a condition keeps its input: the condition may read a copy or a
// total the form cannot work out, so the answer of the API needs a place to show.
function MissingFileInput({ field, fields, hint }: { field: FieldMeta; fields: FieldMeta[]; hint?: string }) {
  const record = useRecordContext();
  if (record?.[field.name]) return null;
  return (
    <RequiredWhenInput field={field} fields={fields} build={(required) => fileInput(field, fields, hint, required)} />
  );
}

// Which file fields a form takes: all of them on a new record, none on an edit, where files have
// their own panel, and on a line only while the line is new.
type FileMode = "all" | "none" | "line";

// The inputs of a form: in the groups the model file declares, with the fields it did not list last.
function formInputs(given: EntityMeta, catalog: Catalog, files: FileMode = "none") {
  // An input shows the default, so emptying one that may not be empty is refused at once. A default the server fills is
  // only named, so its input on a new record may stay empty.
  const entity = { ...given, fields: given.fields.map((field) => (field.mandatory && (files === "none" || !leftToServer(field)) ? { ...field, required: true } : field)) };
  const filled = (field: FieldMeta) =>
    field.type === "datetime" ? t("Để trống thì lấy lúc tạo hồ sơ") : t("Để trống thì lấy {value}", { value: String(field.defaultValue) });
  const hintOf = (field: FieldMeta, fresh: boolean) =>
    [entity.ui?.hints?.[field.name], fresh && leftToServer(field) && filled(field)].filter(Boolean).join(" · ") || undefined;
  // A code is made when the record is created and cannot be typed or changed. The record a line
  // belongs to is the one of the form.
  const fields = entity.fields.filter((field) => field.type !== "code" && field.writable !== false && !(files === "line" && field.name === entity.ownerVia));
  const input = (field: FieldMeta) =>
    field.type === "file" ? (
      files === "line" ? (
        <RequiredWhenInput
          key={field.name}
          field={field}
          fields={entity.fields}
          // row is the line itself; without it the values are those of the record the lines belong to.
          build={(needed, row) =>
            row?.id ? (
              field.requiredWhen && !row[field.name] ? <LineFileMissing source={field.name} label={field.label} needed={needed} /> : null
            ) : (
              <LineFileInput
                source={field.name}
                label={needed && !field.required ? `${field.label} *` : field.label}
                hint={entity.ui?.hints?.[field.name]}
                validate={field.required ? required() : undefined}
              />
            )
          }
        />
      ) : field.requiredWhen ? (
        files === "all" ? (
          <RequiredWhenInput
            key={field.name}
            field={field}
            fields={entity.fields}
            build={(needed) => fileInput(field, entity.fields, entity.ui?.hints?.[field.name], needed)}
          />
        ) : (
          <MissingFileInput key={field.name} field={field} fields={entity.fields} hint={entity.ui?.hints?.[field.name]} />
        )
      ) : files === "all" ? (
        fileInput(field, entity.fields, entity.ui?.hints?.[field.name])
      ) : null
    ) : isCalculated(field) ? (
      <CalculatedInput key={field.name} field={field} fields={entity.fields} entities={catalog.entities} hint={entity.ui?.hints?.[field.name]} />
    ) : field.requiredWhen || leftToServer(field) ? (
      <RequiredWhenInput
        key={field.name}
        field={field}
        fields={entity.fields}
        build={(required, row) => inputField(field, catalog, entity.fields, hintOf(field, files === "all" || (files === "line" && !row?.id)), required)}
      />
    ) : (
      inputField(field, catalog, entity.fields, hintOf(field, false))
    );
  const groups = files === "line" ? undefined : entity.ui?.form?.groups;
  if (!groups || groups.length === 0) return fields.map(input);
  const listed = new Set(groups.flatMap((group) => group.fields));
  const rest = fields.filter((field) => !listed.has(field.name));
  const heading = (label: string) => (
    <Typography variant="subtitle2" sx={{ fontWeight: 700, mt: 1, mb: 1.5, width: "100%" }}>
      {label}
    </Typography>
  );
  const sections = groups.map((group) => (
    <Fragment key={group.label}>
      {heading(group.label)}
      {group.fields.map((name) => fields.find((field) => field.name === name)).filter((field): field is FieldMeta => field !== undefined).map(input)}
    </Fragment>
  ));
  if (rest.length > 0) {
    sections.push(
      <Fragment key="__rest">
        {heading(t("Khác"))}
        {rest.map(input)}
      </Fragment>,
    );
  }
  return sections;
}

// A validator is handed the values of the whole form; an input of a line is judged on those of its line.
function rowOf(given: Record<string, unknown>, source = ""): Record<string, unknown> {
  return source
    .split(".")
    .slice(0, -1)
    .reduce<Record<string, unknown>>((values, key) => (values?.[key] ?? {}) as Record<string, unknown>, given);
}

// The rules the API checks, so a form reports a problem before it sends the record.
function rules(field: FieldMeta, fields: FieldMeta[]) {
  const checks: Validator[] = [];
  if (field.required) checks.push(required());
  // A condition on a total of the lines or on a copy is left to the API, which holds every line and copies.
  const unseen = new Set([...addedUp(fields), ...copied(fields)]);
  const known = (condition: ProcessCondition) => !conditionFields(condition).some((name) => unseen.has(name));
  const when = field.requiredWhen;
  if (when) {
    checks.push((value: unknown, given: Record<string, unknown>, props?: { finalSource?: string }) => {
      const all = withCalculated(rowOf(given, props?.finalSource), fields);
      return surelyMet(when, all, unseen) && (value === undefined || value === null || value === "" || (Array.isArray(value) && value.length === 0))
        ? t("Bắt buộc nhập khi {condition}", { condition: conditionText(when, fields) })
        : undefined;
    });
  }
  const valid = field.validWhen;
  if (valid && known(valid)) {
    // A record in which a field the condition reads is empty is not judged, as the server does.
    const read = conditionFields(valid);
    checks.push((value: unknown, given: Record<string, unknown>, props?: { finalSource?: string }) => {
      const all = withCalculated(rowOf(given, props?.finalSource), fields);
      return isEmptyValue(value) || read.some((name) => isEmptyValue(all[name])) || conditionMet(valid, all)
        ? undefined
        : t("Phải thỏa: {condition}", { condition: conditionText(valid, fields) });
    });
  }
  if (field.type === "text") {
    checks.push(maxLength(MAX_TEXT_LENGTH, t("Tối đa {max} ký tự", { max: formatNumber(MAX_TEXT_LENGTH) })));
  }
  if (field.type === "number") {
    if (field.min != null) checks.push(minValue(Number(field.min)));
    if (field.max != null) checks.push(maxValue(Number(field.max)));
  }
  if (field.type === "date") {
    const { min, max } = field;
    if (min != null) checks.push((value) => (typeof value === "string" && value !== "" && value < min ? t("Từ ngày {date} trở đi", { date: min }) : undefined));
    if (max != null) checks.push((value) => (typeof value === "string" && value !== "" && value > max ? t("Đến hết ngày {date}", { date: max }) : undefined));
  }
  if (field.type === "text" && field.pattern) {
    checks.push(regex(new RegExp(`^(?:${field.pattern})$`), t("Không đúng định dạng")));
  }
  return checks.length > 0 ? checks : undefined;
}

// The limits of a number or a date, and the condition that makes a field required, as a line under the input.
function limitHint(field: FieldMeta, fields: FieldMeta[]): string | undefined {
  const parts: string[] = [];
  if (field.type === "number" || field.type === "date") {
    if (field.min != null && field.max != null) parts.push(t("Từ {min} đến {max}", { min: field.min, max: field.max }));
    else if (field.min != null) parts.push(t("Từ {min} trở lên", { min: field.min }));
    else if (field.max != null) parts.push(t("Tối đa {max}", { max: field.max }));
  }
  if (field.requiredWhen) parts.push(t("Bắt buộc khi {condition}", { condition: conditionText(field.requiredWhen, fields) }));
  if (field.validWhen) parts.push(t("Phải thỏa: {condition}", { condition: conditionText(field.validWhen, fields) }));
  return parts.length > 0 ? parts.join(" · ") : undefined;
}

const isEmptyValue = (value: unknown) => value === undefined || value === null || value === "" || (Array.isArray(value) && value.length === 0);

// A calculated field is shown while the form is filled and is never sent: the server works the value out.
function CalculatedInput({ field, fields, entities, hint }: { field: FieldMeta; fields: FieldMeta[]; entities: Catalog["entities"]; hint?: string }) {
  const totals = useTotals(fields);
  return (
    <FormDataConsumer>
      {({ formData, scopedFormData }) => {
        const record = scopedFormData ?? totals(formData);
        // A formula and a total of the lines are shown as they are worked out while the form is filled; a copy is what the record holds.
        const value = field.formula ? (withCalculated(record ?? {}, fields)[field.name] ?? null) : (record?.[field.name] ?? null);
        const how = howCalculated(field, fields, entities);
        return (
          <MuiTextField
            label={field.label}
            value={
              value === null || value === undefined || value === ""
                ? ""
                : typeof value === "number"
                  ? formatNumber(value)
                  : typeof value === "boolean"
                    ? value
                      ? t("Có")
                      : t("Không")
                    : String(value)
            }
            helperText={[hint, how].filter(Boolean).join(" · ")}
            disabled
            fullWidth
            size="small"
            margin="dense"
          />
        );
      }}
    </FormDataConsumer>
  );
}

// A field whose requirement depends on another one is marked required while its condition holds.
function RequiredWhenInput({
  field,
  fields,
  build,
}: {
  field: FieldMeta;
  fields: FieldMeta[];
  // row is the line the input is on, undefined outside the lines.
  build: (required: boolean, row: Record<string, unknown> | undefined) => JSX.Element | null;
}) {
  const totals = useTotals(fields);
  return (
    <FormDataConsumer>
      {({ formData, scopedFormData }) => {
        const values = scopedFormData ?? totals(formData);
        const held = field.requiredWhen != null && surelyMet(field.requiredWhen, withCalculated(values, fields), copied(fields));
        return build(field.required || held, scopedFormData);
      }}
    </FormDataConsumer>
  );
}

function inputField(field: FieldMeta, catalog: Catalog, fields: FieldMeta[], hint?: string, required = field.required) {
  const validate = rules(field, fields);
  const helperText = [hint, limitHint(field, fields)].filter(Boolean).join(" · ") || undefined;
  const mark = (label: string) => (required && !field.required ? `${label} *` : label);
  switch (field.type) {
    case "number":
      return <NumberViInput key={field.name} source={field.name} label={mark(field.label)} validate={validate} helperText={helperText} />;
    case "boolean":
      return <BooleanInput key={field.name} source={field.name} label={mark(field.label)} helperText={helperText} />;
    case "date":
      return <DateInput key={field.name} source={field.name} label={mark(field.label)} validate={validate} helperText={helperText} />;
    case "datetime":
      return <DateTimeViInput key={field.name} source={field.name} label={mark(field.label)} isRequired={field.required} helperText={helperText} />;
    case "choice":
    case "unit": {
      const given = field.writableUnits ?? field.options;
      const choices = given.map((option) => ({ id: option, name: optionLabel(field, option, catalog.units) }));
      return field.multiple ? (
        <SelectArrayInput key={field.name} source={field.name} label={mark(field.label)} choices={choices} validate={validate} helperText={helperText} />
      ) : (
        <SelectInput
          key={field.name}
          source={field.name}
          label={mark(field.label)}
          choices={choices}
          validate={validate}
          helperText={helperText}
          defaultValue={field.writableUnits?.length === 1 ? field.writableUnits[0] : undefined}
        />
      );
    }
    case "reference": {
      const target = catalog.entities[field.reference ?? ""];
      if (field.multiple) {
        return (
          <ReferenceArrayInput
            key={field.name}
            source={field.name}
            label={mark(field.label)}
            reference={resourceName(catalog.model, field.reference ?? "")}
          >
            <AutocompleteArrayInput
              label={mark(field.label)}
              optionText={displayField(target)}
              filterToQuery={searchOf(displayField(target))}
              noOptionsText={t("Không có kết quả khớp")}
              validate={validate}
              helperText={helperText}
            />
          </ReferenceArrayInput>
        );
      }
      return (
        <ReferenceInput
          key={field.name}
          source={field.name}
          label={mark(field.label)}
          reference={resourceName(catalog.model, field.reference ?? "")}
        >
          <AutocompleteInput
            label={mark(field.label)}
            optionText={displayField(target)}
            filterToQuery={searchOf(displayField(target))}
            noOptionsText={t("Không có kết quả khớp")}
            validate={validate}
            helperText={helperText}
          />
        </ReferenceInput>
      );
    }
    case "user":
      return <PersonInput key={field.name} source={field.name} label={mark(field.label)} required={field.required} model={catalog.model} helperText={helperText} />;
    case "file":
      return null;
    default:
      return <TextInput key={field.name} source={field.name} label={mark(field.label)} validate={validate} helperText={helperText} />;
  }
}

// The readable code of a record when its entity has a field of that type.
function codeOf(entity: EntityMeta, record: Record<string, unknown>): string | null {
  const field = entity.fields.find((candidate) => candidate.type === "code");
  const value = field ? record[field.name] : null;
  return typeof value === "string" && value !== "" ? value : null;
}

function ShowActions({ model, entity, approvals, steps, parentClosed }: { model: string; entity: EntityMeta; approvals: Loaded<Waiting[]>; steps: ReturnType<typeof useSteps>; parentClosed: boolean }) {
  const record = useRecordContext();
  const { data: identity } = useGetIdentity();
  const closed = isClosed(entity, record) || isEditLocked(entity, record, entity, identity?.id as string | undefined) || parentClosed;
  return (
    <Box sx={{ display: "flex", alignItems: "center", flexWrap: "wrap", gap: 0.5 }}>
      {entity.canWrite && !closed && <EditButton label={t("Sửa")} />}
      <ActionButtons model={model} entity={entity} approvals={approvals} steps={steps} canFill={entity.canWrite && !closed} />
      <PrintButton model={model} entity={entity} />
    </Box>
  );
}

// A value as text: a person by name, a record by its number.
function proposedValue(field: FieldMeta | undefined, value: unknown, units: Catalog["units"]): ReactNode {
  if (isEmptyValue(value)) return "—";
  if (!field) return String(value);
  if (Array.isArray(value)) return value.map((item) => (field.type === "reference" ? `#${item}` : optionLabel(field, item, units))).join(", ");
  if (field.type === "user") return <PersonName id={String(value)} />;
  if (field.type === "boolean") return value === true ? t("Có") : t("Không");
  if (field.type === "datetime") return formatDateTime(String(value));
  return field.type === "reference" ? `#${value}` : mobileFieldValue(field, value, units);
}

// What the agent of the person prepared for this record, above everything they can press.
function RecordPreparations({ meta, entity, catalog, steps, editable }: { meta: ModelMeta; entity: EntityMeta; catalog: Catalog; steps: ReturnType<typeof useSteps>; editable: boolean }) {
  const record = useRecordContext();
  const [params, setParams] = useSearchParams();
  const enabled = entity.agents === "prepare" && record?.id !== undefined;
  const { items, failed, retry } = usePreparations(enabled, { model: meta.name, entity: entity.name, recordId: Number(record?.id) });
  const asked = params.get("preparation");
  const seen = useRef<string | null>(null);
  if (!record || !enabled) return asked ? <PreparationMissing asked={{ state: "gone" }} /> : null;
  // One that was here and is not any more was settled on this page, which the person already knows.
  const here = asked !== null && items?.some((item) => String(item.id) === asked);
  if (here) seen.current = asked;
  const dropAsked = () => setParams((held) => { held.delete("preparation"); return held; }, { replace: true });
  const ordered = [...(items ?? [])].sort((a, b) => Number(String(b.id) === asked) - Number(String(a.id) === asked));
  return (
    <>
      {failed && <PreparationsFailed retry={retry} />}
      {asked !== null && items && !here && seen.current !== asked && <PreparationMissing asked={{ state: "gone" }} />}
      {ordered.map((item) => {
        const step = item.kind === "action" ? steps.allowed.find((action) => action.name === item.action) : undefined;
        // Told by the record on the page, so filling a field or adding a file clears it.
        const files = entity.fields.filter((field) => field.type === "file" && step?.require?.includes(field.name) && !record[field.name]);
        const missing = (item.kind === "action" ? (step ? [...missingFields(step, entity.fields, record), ...files] : []) : item.missing).map((field) => field.label);
        const blocked = item.kind === "action" ? !step || missing.length > 0 || !conditionMet(step.when, record) : !editable;
        const values = Object.entries(item.fields ?? {}).filter(([name]) => name !== "_lines");
        return (
          <PreparationCard key={item.id} preparation={item} entity={entity} missing={missing} onDiscarded={String(item.id) === asked ? dropAsked : undefined}
            next={item.kind === "action" ? t("Bước này chưa được thực hiện; nó chờ chính bạn bấm.") : t("Hồ sơ chưa đổi gì; nội dung này chờ chính bạn lưu.")}
            open={
              item.kind === "action" ? (
                <MuiButton variant="contained" disabled={blocked || steps.busy} onClick={() => step && steps.open(step, item)}>{t("Xem và thực hiện")}</MuiButton>
              ) : (
                <MuiButton variant="contained" disabled={blocked} component={Link} to={`/${resourceName(meta.name, entity.name)}/${record.id}?preparation=${item.id}`}>{t("Mở form đã điền")}</MuiButton>
              )
            }>
            {values.length > 0 && (
              <Box sx={{ display: "grid", gap: 0.75 }}>
                {values.map(([name, value]) => {
                  const field = entity.fields.find((candidate) => candidate.name === name);
                  return (
                    <Typography key={name} component="div" variant="body2" sx={{ overflowWrap: "anywhere", whiteSpace: "pre-line" }}>
                      <b>{field?.label ?? name}</b>: {proposedValue(field, record[name], catalog.units)} → {proposedValue(field, value, catalog.units)}
                    </Typography>
                  );
                })}
              </Box>
            )}
            {item.fields?._lines !== undefined && <Typography variant="body2">{t("Có thay đổi ở các dòng, xem trong form.")}</Typography>}
            {item.note && (
              <Typography component="div" variant="body2" sx={{ overflowWrap: "anywhere", whiteSpace: "pre-line" }}>
                <b>{t("Ghi chú")}</b>: {item.note}
              </Typography>
            )}
            {blocked && missing.length === 0 && (
              <Alert severity="info">{item.kind === "action" ? t("Lúc này bạn chưa thực hiện được bước này trên hồ sơ.") : t("Lúc này bạn không sửa được hồ sơ này.")}</Alert>
            )}
          </PreparationCard>
        );
      })}
    </>
  );
}

// The record as a page: who and what it is on top, its details and history beside the people and files.
function ShowBody({ meta, entity, catalog }: { meta: ModelMeta; entity: EntityMeta; catalog: Catalog }) {
  const record = useRecordContext();
  // Hidden until it is known, so a button of a closed record never shows up first.
  const above = useRecordsAbove(meta, entity, record);
  const parentClosed = !above || above.final || above.holds(entity);
  const model = meta.name;
  const history = useHistory(model, entity);
  const approvals = useApprovals(model, entity, history.data?.length);
  const steps = useSteps(model, entity, approvals);
  const { data: identity } = useGetIdentity();
  const { error, refetch } = useShowContext();
  const failed = <ReadFailed error={error} retry={refetch} />;
  if (!record) return failed;
  const title = record[displayField(entity)] ?? `#${record.id}`;
  const overdueShown = hasDeadline(entity.process);
  const editable = entity.canWrite && !parentClosed && !isClosed(entity, record) && !isEditLocked(entity, record, entity, identity?.id as string | undefined);
  return (
    <Box>
      {failed}
      <RecordPreparations meta={meta} entity={entity} catalog={catalog} steps={steps} editable={editable} />
      <Card sx={{ p: 2.5, mb: 2, display: "flex", gap: 2, alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
        <Box sx={{ minWidth: 0 }}>
          <Typography variant="caption" color="text.secondary">
            {entity.label} · {t("Mã")} {codeOf(entity, record) ?? record.id}
          </Typography>
          <Typography variant="h5" sx={{ my: 0.5, overflowWrap: "anywhere" }}>
            {title}
          </Typography>
          <Box sx={{ display: "flex", alignItems: "center", gap: 1, flexWrap: "wrap" }}>
            {entity.hasProcess && <StatusChip entity={entity} status={record.status} overdue={record.overdue} />}
            <Typography variant="body2" color="text.secondary">
              {t("Tạo {when}", { when: timeAgo(record.created_at) })}
            </Typography>
          </Box>
        </Box>
        <ShowActions model={model} entity={entity} approvals={approvals} steps={steps} parentClosed={parentClosed} />
      </Card>
      <Box sx={{ display: "grid", gap: 2, alignItems: "start", gridTemplateColumns: { xs: "1fr", md: "minmax(0, 2fr) minmax(0, 1fr)" } }}>
        <Box sx={{ display: "grid", gap: 2 }}>
          <Card sx={{ p: 2.5 }}>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 2 }}>
              {t("Thông tin")}
            </Typography>
            <Box sx={{ display: "grid", gap: 2.5, gridTemplateColumns: "repeat(auto-fill, minmax(220px, 1fr))" }}>
              {entity.fields
                .filter((field) => field.type !== "file")
                .map((field) => (
                  <Labeled key={field.name} label={field.label} sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
                    {field.type === "code" ? <CodeField source={field.name} /> : outputField(field, catalog)}
                  </Labeled>
                ))}
              <Labeled label={t("Người tạo")} sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
                <PersonField source="created_by" />
              </Labeled>
              <Labeled label={t("Tạo lúc")}>
                <DateField source="created_at" locales={intlLocale()} showTime options={DATE_OPTIONS} />
              </Labeled>
              {overdueShown && (
                <Labeled label={t("Hạn xử lý")}>
                  <DateField source="handle_by" locales={intlLocale()} showTime options={DATE_OPTIONS} emptyText="—" />
                </Labeled>
              )}
              {entity.hasProcess && record.decided_at && (
                <Labeled label={t("Quyết định lúc")}>
                  <DateField source="decided_at" locales={intlLocale()} showTime options={DATE_OPTIONS} />
                </Labeled>
              )}
            </Box>
          </Card>
          <ChildPanels model={meta} entity={entity} columns={(child) => lineColumns(child, catalog)} />
          <HistoryPanel entity={entity} history={history} lines={childEntities(meta, entity)} />
        </Box>
        <Box sx={{ display: "grid", gap: 2 }}>
          {entity.hasProcess && <ApprovalsPanel approvals={approvals} />}
          {entity.hasProcess && <AssignPanel model={model} entity={entity} />}
          <RecordAssistant key={`${model}/${entity.name}/${record.id}`} model={model} entity={entity} />
          <FilesPanel model={model} entity={entity} parentClosed={parentClosed} />
        </Box>
      </Box>
    </Box>
  );
}

// The columns of the list of child records on the page of their parent.
function lineColumns(child: EntityMeta, catalog: Catalog) {
  return [
    ...child.fields.filter((field) => field.name !== child.ownerVia).map((field) => outputField(field, catalog)),
    ...(child.hasProcess ? [statusField(child)] : []),
  ];
}

// The inputs of the lines of a record, for each entity whose records belong to it.
function lineInputs(lines: EntityMeta[], catalog: Catalog) {
  return lines.map((child) => <LineInputs key={child.name} child={child} inputs={formInputs(child, catalog, "line")} />);
}

// A new record can be saved as it opens, since its defaults may be all it needs; an empty required field is
// pointed out on saving.
function CreateToolbar() {
  const { saving } = useSaveContext();
  return (
    <Toolbar>
      <SaveButton alwaysEnable={!saving} />
    </Toolbar>
  );
}

const preparationOf = (asked: Asked): Preparation | undefined => (asked.state === "ready" ? asked.preparation : undefined);
// The number a save names. One already used stays named, so a second save is refused rather than writing twice.
const submittedFrom = (asked: Asked) => (asked.state === "ready" && asked.ended !== "gone" ? asked.preparation.id : undefined);

// What the agent prepared, above the form it filled.
function FormPreparation({ asked, entity, next, onDiscarded }: { asked: Asked; entity: EntityMeta; next: string; onDiscarded: () => void }) {
  const preparation = preparationOf(asked);
  if (!preparation || (asked.state === "ready" && asked.ended)) return <PreparationMissing asked={asked} />;
  return <PreparationCard preparation={preparation} entity={entity} missing={preparation.missing.map((field) => field.label)} next={next} onDiscarded={onDiscarded} />;
}

// The lines of the form, with a word on those the agent filled.
const markedLines = (lines: EntityMeta[], preparation: Preparation | undefined) =>
  lines.map((child) => (own(preparation?.fields?._lines as Record<string, unknown> | undefined, child.name) !== undefined ? { ...child, label: t("{label} (Agent điền)", { label: child.label }) } : child));

// The form of a new record, shown once the signed-in person is known, as a default may be them.
function CreateForm({ entity, catalog, lines, asked }: { entity: EntityMeta; catalog: Catalog; lines: EntityMeta[]; asked: Asked }) {
  const { data: identity, isPending } = useGetIdentity();
  // Taken once: the form starts over when these change, which would drop what was typed.
  const starting = useRef<Record<string, unknown>>(undefined);
  if (isPending || asked.state === "loading") return null;
  const me = identity?.id as string | undefined;
  const preparation = preparationOf(asked);
  const { _lines: _, ...given } = preparation?.fields ?? {};
  starting.current ??= {
    ...startingValues(entity.fields, me),
    ...given,
    ...preparedLines(preparation?.fields, {}, (name) => startingValues(lines.find((child) => child.name === name)?.fields ?? [], me)),
  };
  return (
    <SimpleForm sx={FORM_SX} toolbar={<CreateToolbar />} defaultValues={starting.current}>
      {formInputs(filledByAgent(entity, given), catalog, "all")}
      {lineInputs(markedLines(lines, preparation), catalog)}
    </SimpleForm>
  );
}

// The form of an existing record, shown once its lines are read.
function EditForm({ entity, catalog, lines: allLines, loaded, asked }: { entity: EntityMeta; catalog: Catalog; lines: EntityMeta[]; asked: Asked; loaded: { current: Record<string, Record<string, unknown>[]> } }) {
  const record = useRecordContext();
  const { data: identity, isPending } = useGetIdentity();
  // The lines that a person held by the lock cannot change stay off the form, so saving the record never carries one.
  const lines = allLines.filter((child) => !isEditLocked(entity, record, child, identity?.id as string | undefined));
  const found = useLines(catalog.model, lines, record?.id);
  if (isPending || asked.state === "loading" || (lines.length > 0 && !found)) return null;
  loaded.current = found ?? {};
  const me = identity?.id as string | undefined;
  const preparation = preparationOf(asked);
  const { _lines: _, ...given } = preparation?.fields ?? {};
  const rows = {
    ...Object.fromEntries(Object.entries(loaded.current).map(([name, held]) => [lineSource(name), held])),
    ...preparedLines(preparation?.fields, loaded.current, (name) => startingValues(lines.find((child) => child.name === name)?.fields ?? [], me)),
  };
  return (
    <LineValues value={{ lines, before: loaded.current }}>
      <SimpleForm
        sx={FORM_SX}
        // What the agent filled is there to be saved as it is.
        toolbar={preparation ? <CreateToolbar /> : entity.hasProcess ? SAVE_ONLY : undefined}
        record={preparation ? { ...record, ...given } : record}
        defaultValues={rows}
      >
        {formInputs(filledByAgent(entity, given), catalog)}
        {lineInputs(markedLines(lines, preparation), catalog)}
      </SimpleForm>
    </LineValues>
  );
}

// Inputs fill the card, so a long text or a list of choices is as wide as the form.
// Room for the name of a person in the filter bar, which sizes an input by its content.
const FILTER_WIDTH = 220;
const FORM_SX = { "& .MuiFormControl-root, & .RaInput-input": { width: "100%" } };
// A record with a process is withdrawn by its owner, never deleted.
const SAVE_ONLY = (
  <Toolbar>
    <SaveButton />
  </Toolbar>
);

// A form stays at a readable width in the middle of the page.
const FORM_PAGE = { width: "100%", maxWidth: 760, mx: "auto", pt: 1 };

// The screens of one entity, built from its metadata.
export function screens(model: ModelMeta, entity: EntityMeta, title: string) {
  const catalog: Catalog = {
    model: model.name,
    units: unitLabels(model),
    entities: Object.fromEntries(model.entities.map((e) => [e.name, e])),
  };
  // Words typed here match, ignoring case and diacritics, any text, code or single-choice field.
  const searchable = entity.fields.some(
    (field) => !field.multiple && (field.type === "text" || field.type === "code" || field.type === "choice"),
  );
  const filters = [
    ...(searchable ? [<SearchInput key="q" source="q" alwaysOn placeholder={t("Tìm theo chữ")} />] : []),
    ...(entity.hasProcess
      ? [
          <SelectInput
            key="status"
            source="status"
            alwaysOn
            label={t("Trạng thái")}
            choices={allStates(entity).map((state) => ({ id: state.name, name: t(state.label) }))}
          />,
        ]
      : []),
    ...entity.fields.flatMap((field) => {
      const choices = [
        ...field.options.map((option) => ({ id: option, name: optionLabel(field, option, catalog.units) })),
        ...(field.formerOptions ?? []).map((option) => ({ id: option.name, name: t("{label} (đã bỏ)", { label: option.label }) })),
      ];
      if (field.type === "boolean") {
        return [
          <SelectInput
            key={field.name}
            source={field.name}
            label={field.label}
            choices={[
              { id: "true", name: t("Có") },
              { id: "false", name: t("Không") },
            ]}
          />,
        ];
      }
      if (field.type === "date") {
        return [
          <DateInput key={`${field.name}.gte`} source={`${field.name}.gte`} label={t("{label} từ", { label: field.label })} />,
          <DateInput key={`${field.name}.lte`} source={`${field.name}.lte`} label={t("{label} đến", { label: field.label })} />,
        ];
      }
      if (field.type === "user") return [<PersonInput key={field.name} source={field.name} label={field.label} model={model.name} minWidth={FILTER_WIDTH} />];
      if (field.type === "reference") {
        // The records of an entity the person cannot read are not there to choose from.
        const target = catalog.entities[field.reference ?? ""];
        if (!target) return [];
        const source = field.multiple ? `${field.name}.contains` : field.name;
        return [
          <ReferenceInput key={field.name} source={source} label={field.label} reference={resourceName(model.name, target.name)}>
            <AutocompleteInput
              label={field.label}
              optionText={displayField(target)}
              filterToQuery={searchOf(displayField(target))}
              noOptionsText={t("Không có kết quả khớp")}
            />
          </ReferenceInput>,
        ];
      }
      // A field with several values is filtered by one option it holds.
      if ((field.type === "choice" || field.type === "unit") && field.multiple) {
        return [<SelectInput key={field.name} source={`${field.name}.contains`} label={field.label} choices={choices} />];
      }
      return field.type === "choice" || field.type === "unit"
        ? [<SelectInput key={field.name} source={field.name} label={field.label} choices={choices} />]
        : [];
    }),
    ...(entity.hasProcess ? [<PersonInput key="assignee" source="assignee" label={t("Người xử lý")} model={model.name} minWidth={FILTER_WIDTH} />] : []),
    <PersonInput key="created_by" source="created_by" label={t("Người tạo")} model={model.name} minWidth={FILTER_WIDTH} />,
  ];

  // A person who handles records can take one action on several of them at once.
  const bulk = entity.hasProcess && entity.canHandle && (entity.handlerActions?.length ?? 0) > 0;
  const calendar = entity.process?.booking != null;
  // The filters, the sort and the columns a person picks are kept in the browser, one set per entity.
  const viewKey = `dxos.view.${resourceName(model.name, entity.name)}`;
  const ListActions = () => {
    const [view, setView] = useStore<"list" | "board">(viewKey, "list");
    const { setFilters } = useListContext();
    // The board shows every record by state, so it takes no filter or search.
    const board = view === "board" && entity.hasProcess;
    const show = (next: "list" | "board") => {
      if (next === "board") setFilters({}, {});
      setView(next);
    };
    return (
    <TopToolbar>
      {entity.hasProcess && (
        <ToggleButtonGroup exclusive size="small" value={view} onChange={(_, next: "list" | "board" | null) => next && show(next)} sx={{ mr: 0.5 }}>
          <ToggleButton value="list" aria-label={t("Danh sách")}>
            <Tooltip title={t("Danh sách")}>
              <ViewListOutlinedIcon fontSize="small" />
            </Tooltip>
          </ToggleButton>
          <ToggleButton value="board" aria-label={t("Bảng theo trạng thái")}>
            <Tooltip title={t("Bảng theo trạng thái")}>
              <ViewKanbanOutlinedIcon fontSize="small" />
            </Tooltip>
          </ToggleButton>
        </ToggleButtonGroup>
      )}
      {!board && <FilterButton />}
      {!board && <SelectColumnsButton />}
      {!board && <ExportCsvButton entity={entity} units={catalog.units} lines={childEntities(model, entity).filter((child) => !child.hasProcess)} titleOf={(name) => displayField(catalog.entities[name])} />}
      {calendar && (
        <Button component={Link} to={`/calendar/${resourceName(model.name, entity.name)}`} label={t("Lịch")}>
          <EventIcon />
        </Button>
      )}
      {entity.hasProcess && (
        <Button component={Link} to={`/stats/${resourceName(model.name, entity.name)}`} label={t("Thống kê")}>
          <InsightsOutlinedIcon />
        </Button>
      )}
    </TopToolbar>
    );
  };

  // The model file may choose the columns and the sort a list opens with; what a person picks later with
  // the Columns button is kept in the browser and wins over it.
  // Without a choice, a record with a process opens by the latest change, so a record just resubmitted comes first,
  // and a work item also names its holder.
  const listUi = entity.ui?.list;
  const shown = listUi?.columns ?? null;
  const known = [...entity.fields.filter((field) => field.type !== "file").map((field) => field.name), ...(entity.hasProcess ? ["status"] : [])];
  const usual = entity.process?.family === "work_item" ? ["assignee", "updated_at"] : entity.hasProcess ? ["updated_at"] : [];
  const omit = [
    ...known.filter((name) => shown !== null && !shown.includes(name)),
    ...EXTRA_COLUMNS.filter((name) => !(shown ?? usual).includes(name)),
  ];
  const defaultSort = listUi?.sort
    ? { field: listUi.sort.replace(/^-/, ""), order: listUi.sort.startsWith("-") ? ("DESC" as const) : ("ASC" as const) }
    : entity.hasProcess
      ? { field: "updated_at", order: "DESC" as const }
      : { field: "id", order: "DESC" as const };

  // The records as a table, or, for an entity with a process, by state; the choice is kept in the browser.
  const ListBody = () => {
    const [view, setView] = useStore<"list" | "board">(viewKey, "list");
    const { setFilters } = useListContext();
    useModelColumns(resourceName(model.name, entity.name), shown, omit);
    // A phone shows each record as a row of text, not a table that needs sideways scrolling.
    const phone = useMediaQuery((theme: Theme) => theme.breakpoints.down("sm"));
    if (view === "board" && entity.hasProcess) {
      return (
        <KanbanBoard
          entity={entity}
          titleField={displayField(entity)}
          onAll={(status) => {
            setFilters({ status }, {});
            setView("list");
          }}
        />
      );
    }
    if (phone) {
      const titleField = displayField(entity);
      const detail = entity.fields.filter((field) => field.name !== titleField && ["code", "text", "choice", "unit", "number", "date"].includes(field.type));
      return (
        <SimpleList
          rowClick="show"
          primaryText={(record: Record<string, unknown>) => String(record[titleField] ?? `#${record.id}`)}
          secondaryText={(record: { status?: string; overdue?: boolean } & Record<string, unknown>) => (
            <Box component="span" sx={{ display: "flex", flexWrap: "wrap", alignItems: "center", gap: 0.5 }}>
              {entity.hasProcess && record.status && <StatusChip entity={entity} status={record.status} overdue={record.overdue} />}
              {detail
                .filter((field) => record[field.name] != null && record[field.name] !== "")
                .slice(0, 2)
                .map((field) => (
                  <Box component="span" key={field.name} sx={{ fontSize: 13 }}>
                    {field.label}: {mobileFieldValue(field, record[field.name], catalog.units)}
                  </Box>
                ))}
              {shown?.includes("created_by") && (
                <Box component="span" sx={{ fontSize: 13, overflowWrap: "anywhere" }}>
                  {t("Người tạo")}: <PersonName id={String(record.created_by)} />
                </Box>
              )}
            </Box>
          )}
          tertiaryText={(record: Record<string, unknown>) => (typeof record.updated_at === "string" ? timeAgo(record.updated_at) : "")}
        />
      );
    }
    return (
      <DatagridConfigurable
        rowClick="show"
        omit={omit}
        bulkActionButtons={bulk ? <span /> : false}
        bulkActionsToolbar={bulk ? <BulkBar model={model.name} entity={entity} /> : undefined}
      >
        {entity.fields.filter((field) => field.type === "code").map((field) => outputField(field, catalog))}
        <TextField source="id" label={t("Mã")} />
        {entity.fields.filter((field) => field.type !== "code").map((field) => outputField(field, catalog))}
        {entity.hasProcess && statusField(entity)}
        {entity.hasProcess && <PersonField source="assignee" label={t("Người xử lý")} />}
        <DateField source="created_at" label={t("Tạo lúc")} locales={intlLocale()} showTime options={DATE_OPTIONS} />
        <DateField source="updated_at" label={t("Cập nhật lúc")} locales={intlLocale()} showTime options={DATE_OPTIONS} />
        {/* Last: the columns a person picked are kept in the browser by position. */}
        <PersonField source="created_by" label={t("Người tạo")} />
      </DatagridConfigurable>
    );
  };

  const retiredNote = model.retired && (
    <Alert severity="info" sx={{ mb: 2 }}>
      {t("Mô hình này đã ngừng dùng, liên hệ quản trị viên để mở lại.")}
    </Alert>
  );

  const EntityList = () => {
    const [view] = useStore<"list" | "board">(viewKey, "list");
    return (
      <Box sx={{ pt: 1 }}>
        <PageHeader title={entity.label} subtitle={title} actions={entity.canWrite ? <CreateButton variant="contained" /> : undefined} />
        {retiredNote}
        <List
          filters={view === "board" && entity.hasProcess ? undefined : filters}
          actions={<ListActions />}
          sort={defaultSort}
          exporter={false}
          pagination={view === "board" && entity.hasProcess ? false : undefined}
        >
          <ListBody />
        </List>
      </Box>
    );
  };

  const back = `/${resourceName(model.name, entity.name)}`;
  const shownAt = (id: unknown) => `${back}/${encodeURIComponent(String(id))}/show`;

  // Keyed by the record, so one reached from another of the same kind starts its panels afresh.
  const EntityShow = () => {
    const { id } = useParams();
    const reading = useRecordRead(back);
    return (
      <Box sx={{ pt: 1 }}>
        <BackLink to={back} />
        {retiredNote}
        <Show key={id} actions={false} component="div" queryOptions={reading}>
          <ShowBody meta={model} entity={entity} catalog={catalog} />
        </Show>
      </Box>
    );
  };

  // A saved form leaves the history, so the way back from the record does not open the form again.
  const lines = lineEntities(model, entity);

  const EntityCreate = () => {
    const leave = useLeave();
    const notify = useNotify();
    const asked = useAskedPreparation("create", model.name, entity.name);
    const preparation = preparationOf(asked)?.id;
    return (
      <Box sx={FORM_PAGE}>
        <PageHeader title={t("Tạo {what}", { what: entity.label })} back={back} />
        <FormPreparation asked={asked} entity={entity} next={t("Xem và sửa rồi bấm Lưu. Chưa có gì được gửi.")} onDiscarded={() => leave("/")} />
        <Create
          key={preparation}
          transform={(data: Record<string, unknown>) => prepareWrite(entity, lines, newValues(entity.fields, data))}
          mutationOptions={{
            meta: { preparation: submittedFrom(asked) },
            onSuccess: (record: { id: unknown }) => {
              if (preparation !== undefined) preparationSettled();
              notify("ra.notification.created", { type: "info", messageArgs: { smart_count: 1 } });
              leave(shownAt(record.id));
            },
          }}
        >
          <LineValues value={{ lines, before: {} }}>
            <CreateForm entity={entity} catalog={catalog} lines={lines} asked={asked} />
          </LineValues>
        </Create>
      </Box>
    );
  };

  const EntityEdit = () => {
    const { id } = useParams();
    const leave = useLeave();
    const notify = useNotify();
    const reading = useRecordRead(back);
    const asked = useAskedPreparation("change", model.name, entity.name, id);
    const preparation = preparationOf(asked)?.id;
    // The lines the form was opened with, to tell which ones were changed or removed.
    const loaded = useRef<Record<string, Record<string, unknown>[]>>({});
    return (
      <Box sx={FORM_PAGE}>
        <PageHeader title={t("Sửa {what}", { what: entity.label })} back={back} />
        <FormPreparation asked={asked} entity={entity} next={t("Xem và sửa rồi bấm Lưu. Hồ sơ chưa đổi gì.")} onDiscarded={() => leave(shownAt(id))} />
        <Edit
          key={`${id}/${preparation}`}
          mutationMode="pessimistic"
          actions={false}
          queryOptions={reading}
          error={<EditReadFailed />}
          transform={(data: Record<string, unknown>) => prepareWrite(entity, lines, data, loaded.current)}
          mutationOptions={{
            meta: { preparation: submittedFrom(asked) },
            onSuccess: (record: { id: unknown }) => {
              if (preparation !== undefined) preparationSettled();
              notify("ra.notification.updated", { type: "info", messageArgs: { smart_count: 1 } });
              leave(shownAt(record.id));
            },
          }}
        >
          <EditForm entity={entity} catalog={catalog} lines={lines} loaded={loaded} asked={asked} />
        </Edit>
      </Box>
    );
  };

  return { list: EntityList, show: EntityShow, create: EntityCreate, edit: EntityEdit };
}
