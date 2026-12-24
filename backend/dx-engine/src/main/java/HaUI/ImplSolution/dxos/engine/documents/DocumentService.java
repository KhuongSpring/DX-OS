// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.documents;

import HaUI.ImplSolution.dxos.core.api.audit.AuditEvent;
import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.model.FieldType;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Document;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import HaUI.ImplSolution.dxos.model.Model.Unit;
import HaUI.ImplSolution.dxos.model.ProcessFamily;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

// Prints a record through a template of its entity. The record is read with the same call as the
// record screen, so whoever cannot read the record cannot print it, and a template only ever sees
// the values of that record.
@Service
public class DocumentService {

  public record Printed(String file, byte[] content) {}

  private static final Map<String, String> COLUMN_LABELS =
      Map.of(
          "id", "Mã",
          "status", "Trạng thái",
          "created_by", "Người tạo",
          "created_at", "Ngày tạo",
          "updated_at", "Cập nhật lần cuối",
          "decided_at", "Ngày quyết định");

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  private static final String WORDS = "|words";
  private static final String TOTAL = "Cộng";

  // A printed document has a page limit, so it never needs more lines than this.
  private static final int MAX_LINE_PAGES = 10;

  private final DataService data;
  private final AuditRecorder audit;

  public DocumentService(DataService data, AuditRecorder audit) {
    this.data = data;
    this.audit = audit;
  }

  // The templates of the entity with the name of the download and whether this record can be
  // printed now. No transaction: a file name may ask Keycloak for a name.
  public List<Map<String, Object>> list(Model model, Entity entity, long id) {
    Map<String, Object> record = data.get(model, entity, id);
    var named = fileValueOf(record, valueOf(model, entity, record));
    return entity.documents().stream()
        .map(
            document -> {
              Map<String, Object> shown = new LinkedHashMap<>();
              shown.put("name", document.name());
              shown.put("label", document.label());
              shown.put("file", fileName(document, named));
              shown.put("available", available(document, record));
              return shown;
            })
        .toList();
  }

  // Not read-only: the audit record is written after the record is read.
  public Printed print(Model model, Entity entity, long id, String name) {
    Document document =
        entity.documents().stream()
            .filter(candidate -> candidate.name().equals(name))
            .findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Document " + name + " not found"));
    Map<String, Object> record = data.get(model, entity, id);
    if (!available(document, record)) {
      throw new InvalidStateException(
          "The document " + name + " cannot be printed in the state " + record.get("status"),
          "DOCUMENT_NOT_AVAILABLE");
    }
    var value = valueOf(model, entity, record);
    byte[] content =
        DocumentRenderer.render(
            document, value, key -> labelOf(entity, key), lines -> linesOf(model, id, lines));
    Printed printed = new Printed(fileName(document, fileValueOf(record, value)), content);
    // Last: from here nothing can fail, so the log never tells of a paper nobody got.
    audit.record(
        AuditEvent.success(
            "DOCUMENT_PRINTED",
            "RECORD",
            model.name() + "/" + entity.name() + "/" + id,
            Map.of("document", name)));
    return printed;
  }

  // The lines the caller may read, in the order they were written.
  private DocumentRenderer.Table linesOf(Model model, long id, Document.Lines lines) {
    Entity child = model.entity(lines.entity()).orElseThrow();
    Map<String, String> params =
        new LinkedHashMap<>(
            Map.of("filter." + child.ownerVia(), String.valueOf(id), "sort", "id", "size", "200"));
    List<List<String>> rows = new ArrayList<>();
    Map<String, BigDecimal> sums = new LinkedHashMap<>();
    lines.total().forEach(field -> sums.put(field, BigDecimal.ZERO));
    int pages = 1;
    boolean cut = false;
    for (int page = 0; page < pages; page++) {
      params.put("page", String.valueOf(page));
      var found = data.list(model, child, params);
      pages = Math.min(found.totalPages(), MAX_LINE_PAGES);
      cut = found.totalPages() > MAX_LINE_PAGES;
      for (Map<String, Object> line : found.items()) {
        var value = valueOf(model, child, line);
        rows.add(
            lines.fields().stream()
                .map(value)
                .map(text -> text.isBlank() ? DocumentRenderer.EMPTY : text)
                .toList());
        sums.replaceAll(
            (field, sum) -> line.get(field) instanceof BigDecimal number ? sum.add(number) : sum);
      }
    }
    // The total adds up the rows printed above it; a table cut short gets none, since a paper would
    // read it as the total of every line.
    List<String> total =
        sums.isEmpty() || rows.isEmpty() || cut
            ? List.of()
            : lines.fields().stream()
                .map(field -> sums.containsKey(field) ? Numbers.grouped(sums.get(field)) : "")
                .collect(Collectors.toList());
    if (!total.isEmpty()) {
      total.set(0, TOTAL);
    }
    return new DocumentRenderer.Table(
        lines.fields().stream().map(field -> labelOf(child, field)).toList(), rows, total);
  }

  private static boolean available(Document document, Map<String, Object> record) {
    return document.when().isEmpty() || document.when().contains(record.get("status"));
  }

  private static String labelOf(Entity entity, String key) {
    return entity.field(key).map(Field::label).orElse(COLUMN_LABELS.getOrDefault(key, key));
  }

  // The text a placeholder has in a file name: a number as it is stored, and the id of an account
  // whose name cannot be asked now, since a file name is no reason to refuse the paper.
  private static Function<String, String> fileValueOf(
      Map<String, Object> record, Function<String, String> value) {
    Map<String, String> known = new HashMap<>();
    return key ->
        known.computeIfAbsent(
            key,
            wanted -> {
              if (record.get(wanted) instanceof BigDecimal number) {
                return number.stripTrailingZeros().toPlainString();
              }
              try {
                return value.apply(wanted);
              } catch (KeycloakAdminException e) {
                return String.valueOf(record.get(wanted));
              }
            });
  }

  // The name of the download: letters without accents, digits and . - _ only, ending in .pdf.
  private static String fileName(Document document, Function<String, String> value) {
    String base = DocumentRenderer.fill(document.file(), value);
    String plain =
        Normalizer.normalize(base, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .replaceAll("[^A-Za-z0-9._-]", "_");
    if (plain.length() > Document.MAX_FILE) {
      plain = plain.substring(0, Document.MAX_FILE);
    }
    return (plain.isBlank() ? document.name() : plain) + ".pdf";
  }

  // The text a placeholder or table row shows for a field or column of the record. A key named
  // several times is worked out once, since a name may be asked from Keycloak.
  private Function<String, String> valueOf(Model model, Entity entity, Map<String, Object> record) {
    Map<String, String> known = new HashMap<>();
    return key -> known.computeIfAbsent(key, wanted -> textOf(model, entity, record, wanted));
  }

  private String textOf(Model model, Entity entity, Map<String, Object> record, String key) {
    if (key.endsWith(WORDS)) {
      Object number = record.get(key.substring(0, key.length() - WORDS.length()));
      return number instanceof BigDecimal amount ? Numbers.words(amount) : "";
    }
    Object raw = record.get(key);
    if (raw == null) {
      return "";
    }
    if ("status".equals(key) && entity.process() != null) {
      return entity.process().definition().states().stream()
          .filter(state -> state.name().equals(raw))
          .map(ProcessFamily.State::label)
          .findFirst()
          .orElse(String.valueOf(raw));
    }
    if ("created_by".equals(key)) {
      return data.accountName(String.valueOf(raw)).orElse(String.valueOf(raw));
    }
    Field field = entity.fields().get(key);
    return field == null ? show(raw) : show(model, field, raw);
  }

  private String show(Model model, Field field, Object raw) {
    // A printed paper names the record or the person, not the number that is stored.
    if (field.references() && raw instanceof List<?> ids) {
      return ids.stream()
          .map(id -> data.shownName(model, field, id).orElse(String.valueOf(id)))
          .collect(Collectors.joining(", "));
    }
    if (field.type() == FieldType.REFERENCE || field.type() == FieldType.USER) {
      return data.shownName(model, field, raw).orElse(String.valueOf(raw));
    }
    if (field.type() == FieldType.UNIT) {
      return model.units().stream()
          .filter(unit -> unit.name().equals(raw))
          .map(Unit::label)
          .findFirst()
          .orElse(String.valueOf(raw));
    }
    return show(raw);
  }

  private static String show(Object raw) {
    if (raw instanceof Instant instant) {
      return DATE_TIME.format(instant.atZone(ZoneId.systemDefault()));
    }
    if (raw instanceof Boolean flag) {
      return flag ? "Có" : "Không";
    }
    if (raw instanceof BigDecimal number) {
      return Numbers.grouped(number);
    }
    if (raw instanceof List<?> items) {
      return items.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
    String text = String.valueOf(raw);
    if (text.matches("\\d{4}-\\d{2}-\\d{2}")) {
      return DATE.format(LocalDate.parse(text));
    }
    return text;
  }
}
