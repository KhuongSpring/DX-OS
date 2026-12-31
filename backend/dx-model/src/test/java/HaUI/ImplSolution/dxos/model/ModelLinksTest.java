// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class ModelLinksTest {

  private final List<String> unmarked = new ArrayList<>();
  private final Set<String> marked = new TreeSet<>();

  // A key added to the schema says whether it names a part of the model, and one that does is read
  // by ModelLinks: links.yaml uses every such key.
  @Test
  void everyKeyThatNamesSomethingIsLinked() throws IOException {
    walk(new Yaml().load(read("src/main/resources/schema/model-v1.schema.json")), "", false);
    assertEquals(List.of(), unmarked, "keys without x-refers or x-refers-keys");
    assertTrue(marked.size() > 40, "keys that name something: " + marked.size());

    Set<String> linked = new TreeSet<>();
    for (var link : ModelLinks.of(ModelParser.parse(read("src/test/resources/links.yaml")))) {
      linked.add(link.key() + " " + link.kind().name().toLowerCase(Locale.ROOT));
    }
    assertEquals(marked, linked);
  }

  private static String read(String path) throws IOException {
    return Files.readString(Path.of(path), StandardCharsets.UTF_8);
  }

  // Collects "path kind" for every mark, and the keys and maps of the schema that carry none.
  private boolean walk(Map<String, Object> schema, String path, boolean isKey) {
    boolean named = false;
    if (schema.get("properties") instanceof Map<?, ?> properties) {
      for (var property : properties.entrySet()) {
        String inner = path.isEmpty() ? "" + property.getKey() : path + "." + property.getKey();
        walk(object(property.getValue()), inner, true);
        named = true;
      }
    }
    for (String keyword : List.of("additionalProperties", "items", "anyOf", "oneOf")) {
      Object value = schema.get(keyword);
      for (Object each : value instanceof List<?> list ? list : java.util.Arrays.asList(value)) {
        if (each instanceof Map<?, ?>) {
          named |= walk(object(each), path, false);
        }
      }
    }
    if (isKey && !named) {
      mark(schema, "x-refers", path);
    }
    if (schema.get("additionalProperties") instanceof Map<?, ?>) {
      mark(schema, "x-refers-keys", path);
    }
    return named;
  }

  private void mark(Map<String, Object> schema, String keyword, String path) {
    Object value = schema.get(keyword);
    if (value == null) {
      unmarked.add(path + " " + keyword);
      return;
    }
    for (Object kind : value instanceof List<?> list ? list : List.of(value)) {
      if (!"none".equals(kind)) {
        marked.add(path + " " + kind);
      }
    }
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> object(Object value) {
    return (Map<String, Object>) value;
  }
}
