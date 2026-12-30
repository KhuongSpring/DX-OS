// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.write;

import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.engine.exception.ModelValidationException;
import HaUI.ImplSolution.dxos.engine.files.AttachmentService;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Entity;
import HaUI.ImplSolution.dxos.model.Model.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

// Writes a record together with its lines and files in one transaction. The lines of a record are
// the records of the entities without a process whose owner_via leads to it; each is written with
// the same rules as on its own.
@Service
public class RecordWriter {

  public static final String LINES = "_lines";
  private static final int MAX_LINES = 200;

  private final DataService data;
  private final AttachmentService attachments;

  public RecordWriter(DataService data, AttachmentService attachments) {
    this.data = data;
    this.attachments = attachments;
  }

  // The files are keyed by the field of the record, or by entity.index.field for the line created
  // at that index. They are stored before the process starts.
  @Transactional
  public Map<String, Object> create(
      Model model,
      Entity entity,
      Map<String, Object> body,
      Map<String, List<MultipartFile>> files) {
    Map<String, Object> fields = new LinkedHashMap<>(body);
    Map<String, Lines> lines = read(model, entity, fields.remove(LINES));
    Map<String, List<MultipartFile>> left = new LinkedHashMap<>(files);
    Map<String, List<MultipartFile>> own = take(entity, "", left);
    return data.oneEntryForNew(
        entity,
        () ->
            insert(
                model,
                entity,
                fields,
                own,
                id -> {
                  lines.forEach((name, change) -> write(model, id, change, left));
                  requireAllTaken(left);
                }));
  }

  // Judges a record and its lines as create does, without writing them. What still needs a value is
  // returned, that of a line named after its place in the request.
  @Transactional
  public List<DataService.MissingField> judgeNew(
      Model model, Entity entity, Map<String, Object> body) {
    Map<String, Object> fields = new LinkedHashMap<>(body);
    Map<String, Lines> lines = read(model, entity, fields.remove(LINES));
    List<DataService.MissingField> missing =
        new ArrayList<>(data.judgeNew(model, entity, fields, false).missing());
    lines.forEach(
        (name, change) -> {
          if (!change.update().isEmpty() || !change.delete().isEmpty()) {
            throw new ModelValidationException(
                LINES + "." + name, "takes only create with a new record");
          }
          for (int i = 0; i < change.create().size(); i++) {
            Map<String, Object> values = change.create().get(i);
            String place = LINES + "." + name + ".create." + i;
            at(
                place,
                () -> {
                  requireUnset(change.entity(), values);
                  return data.judgeNew(model, change.entity(), values, true).missing().stream()
                      .map(
                          field ->
                              new DataService.MissingField(
                                  place + "." + field.name(), field.label()))
                      .map(missing::add)
                      .toList();
                });
          }
        });
    return missing;
  }

  // Whether a request would write something else than what was proposed; id is null for a new
  // record. Lines are proposed with a new record only.
  public boolean differs(
      Model model,
      Entity entity,
      Long id,
      Map<String, Object> submitted,
      Map<String, Object> proposed) {
    if (data.differs(model, entity, id, submitted, proposed)) {
      return true;
    }
    Map<String, Lines> sent = read(model, entity, submitted.get(LINES));
    Map<String, Lines> offered = read(model, entity, proposed.get(LINES));
    Set<String> names = new HashSet<>(sent.keySet());
    names.addAll(offered.keySet());
    return names.stream()
        .anyMatch(
            name -> {
              Lines mine = sent.get(name);
              List<Map<String, Object>> made = mine == null ? List.of() : mine.create();
              List<Map<String, Object>> asked =
                  offered.containsKey(name) ? offered.get(name).create() : List.of();
              if (made.size() != asked.size()
                  || mine != null && !(mine.update().isEmpty() && mine.delete().isEmpty())) {
                return true;
              }
              Entity line = (mine == null ? offered.get(name) : mine).entity();
              return IntStream.range(0, made.size())
                  .anyMatch(i -> data.differs(model, line, null, made.get(i), asked.get(i)));
            });
  }

  @Transactional
  public Map<String, Object> update(
      Model model,
      Entity entity,
      long id,
      Map<String, Object> body,
      Map<String, List<MultipartFile>> files) {
    Map<String, Object> fields = new LinkedHashMap<>(body);
    Map<String, Lines> lines = read(model, entity, fields.remove(LINES));
    Map<String, List<MultipartFile>> left = new LinkedHashMap<>(files);
    Map<String, List<MultipartFile>> own = take(entity, "", left);
    boolean changesRecord = fields.keySet().stream().anyMatch(name -> !"version".equals(name));
    Runnable write =
        () -> {
          if (changesRecord || lines.isEmpty() && own.isEmpty()) {
            data.update(model, entity, id, fields, names(own));
          } else {
            data.requireVersion(model, entity, id, fields);
          }
          data.oneEntry(
              () -> {
                own.forEach(
                    (field, uploads) ->
                        uploads.forEach(
                            upload -> attachments.add(model, entity, id, field, upload)));
                lines.forEach((name, change) -> write(model, id, change, left));
                return null;
              });
        };
    if (lines.isEmpty()) {
      write.run();
    } else {
      Map<Entity, List<Long>> held = new LinkedHashMap<>();
      lines.values().forEach(change -> held.put(change.entity(), change.held()));
      data.writeWithLines(model, entity, id, held, write);
    }
    requireAllTaken(left);
    return data.get(model, entity, id);
  }

  // A trial has no files, so the file fields of what it creates count as filled.
  private Map<String, Object> insert(
      Model model,
      Entity entity,
      Map<String, Object> values,
      Map<String, List<MultipartFile>> files,
      LongConsumer withRecord) {
    boolean trial = model.isTrial();
    return data.create(
        model,
        entity,
        values,
        trial ? data.trialFiles(entity) : names(files),
        id -> {
          if (trial) {
            data.fillTrialFiles(model, entity, id);
          } else {
            store(model, entity, id, files);
          }
          withRecord.accept(id);
        });
  }

  private record Lines(
      Entity entity,
      List<Map<String, Object>> create,
      List<Map<String, Object>> update,
      List<Long> delete) {

    // The lines that exist already.
    List<Long> held() {
      List<Long> ids = new ArrayList<>(delete);
      for (int i = 0; i < update.size(); i++) {
        ids.add(id(update.get(i).get("id"), LINES + "." + entity.name() + ".update." + i + ".id"));
      }
      return ids;
    }
  }

  private void write(
      Model model, long parent, Lines lines, Map<String, List<MultipartFile>> files) {
    Entity child = lines.entity();
    String at = LINES + "." + child.name() + ".";
    for (int i = 0; i < lines.delete().size(); i++) {
      long line = lines.delete().get(i);
      at(
          at + "delete." + i,
          () -> {
            requireLineOf(model, child, parent, line);
            data.delete(model, child, line);
            return null;
          });
    }
    for (int i = 0; i < lines.update().size(); i++) {
      Map<String, Object> values = new LinkedHashMap<>(lines.update().get(i));
      long line = id(values.remove("id"), at + "update." + i + ".id");
      at(
          at + "update." + i,
          () -> {
            requireUnset(child, values);
            requireLineOf(model, child, parent, line);
            return data.update(model, child, line, values);
          });
    }
    for (int i = 0; i < lines.create().size(); i++) {
      Map<String, Object> values = new LinkedHashMap<>(lines.create().get(i));
      Map<String, List<MultipartFile>> own = take(child, child.name() + "." + i + ".", files);
      at(
          at + "create." + i,
          () -> {
            requireUnset(child, values);
            values.put(child.ownerVia(), parent);
            return insert(model, child, values, own, id -> {});
          });
    }
  }

  private void requireLineOf(Model model, Entity child, long parent, long line) {
    Object owner = data.get(model, child, line).get(child.ownerVia());
    if (!(owner instanceof Number number) || number.longValue() != parent) {
      throw new ModelValidationException("id", "is not a line of this record");
    }
  }

  private static void requireUnset(Entity child, Map<String, Object> values) {
    if (values.containsKey(child.ownerVia())) {
      throw new ModelValidationException(child.ownerVia(), "is set by the record");
    }
  }

  // The problems of one line are named after its place in the request.
  private static void at(String place, Supplier<Object> work) {
    try {
      work.get();
    } catch (ModelValidationException e) {
      Map<String, String> errors = new LinkedHashMap<>();
      e.fieldErrors().forEach((field, message) -> errors.put(place + "." + field, message));
      throw new ModelValidationException(errors);
    }
  }

  private void store(Model model, Entity entity, long id, Map<String, List<MultipartFile>> files) {
    files.forEach(
        (field, uploads) ->
            uploads.forEach(upload -> attachments.addWithRecord(model, entity, id, field, upload)));
  }

  // Removes and returns the files of the file fields of the entity under the prefix.
  private static Map<String, List<MultipartFile>> take(
      Entity entity, String prefix, Map<String, List<MultipartFile>> files) {
    Map<String, List<MultipartFile>> taken = new LinkedHashMap<>();
    for (Field field : entity.fields().values()) {
      List<MultipartFile> uploads = files.remove(prefix + field.name());
      if (uploads != null) {
        taken.put(field.name(), uploads);
      }
    }
    return taken;
  }

  private static Map<String, String> names(Map<String, List<MultipartFile>> files) {
    Map<String, String> names = new LinkedHashMap<>();
    files.forEach(
        (field, uploads) -> names.put(field, String.valueOf(uploads.get(0).getOriginalFilename())));
    return names;
  }

  private static void requireAllTaken(Map<String, List<MultipartFile>> files) {
    if (!files.isEmpty()) {
      Map<String, String> errors = new LinkedHashMap<>();
      files.keySet().forEach(part -> errors.put(part, "is not a file field of what is written"));
      throw new ModelValidationException(errors);
    }
  }

  private static Map<String, Lines> read(Model model, Entity parent, Object given) {
    Map<String, Lines> lines = new LinkedHashMap<>();
    if (given == null) {
      return lines;
    }
    int count = 0;
    for (Map.Entry<String, Object> item : object(given, LINES).entrySet()) {
      String at = LINES + "." + item.getKey();
      Entity child =
          model
              .entity(item.getKey())
              .filter(candidate -> isLineOf(candidate, parent))
              .orElseThrow(
                  () -> new ModelValidationException(at, "is not a line of " + parent.name()));
      Map<String, Object> change = object(item.getValue(), at);
      if (!List.of("create", "update", "delete").containsAll(change.keySet())) {
        throw new ModelValidationException(at, "takes create, update and delete");
      }
      List<Long> delete = new ArrayList<>();
      list(change.get("delete"), at + ".delete")
          .forEach(value -> delete.add(id(value, at + ".delete")));
      Lines read =
          new Lines(
              child,
              objects(change.get("create"), at + ".create"),
              objects(change.get("update"), at + ".update"),
              delete);
      count += read.create().size() + read.update().size() + read.delete().size();
      lines.put(child.name(), read);
    }
    if (count > MAX_LINES) {
      throw new ModelValidationException(LINES, "at most " + MAX_LINES + " lines in one request");
    }
    return lines;
  }

  private static boolean isLineOf(Entity child, Entity parent) {
    if (child.process() != null || child.ownerVia() == null) {
      return false;
    }
    Field via = child.fields().get(child.ownerVia());
    return via != null && parent.name().equals(via.to());
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> object(Object value, String at) {
    if (value instanceof Map<?, ?> map) {
      return (Map<String, Object>) map;
    }
    throw new ModelValidationException(at, "must be an object");
  }

  private static List<?> list(Object value, String at) {
    if (value == null) {
      return List.of();
    }
    if (value instanceof List<?> items) {
      return items;
    }
    throw new ModelValidationException(at, "must be a list");
  }

  private static List<Map<String, Object>> objects(Object value, String at) {
    return list(value, at).stream().map(item -> object(item, at)).toList();
  }

  private static long id(Object value, String at) {
    if (value instanceof Integer || value instanceof Long) {
      return ((Number) value).longValue();
    }
    throw new ModelValidationException(at, "must be the id of a line");
  }
}
