// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import HaUI.ImplSolution.dxos.engine.apply.TemplateResolver;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ProcessDiagramServiceTest {

  private final ProcessDiagramService diagrams =
      new ProcessDiagramService(new TemplateResolver(new CatalogService(null, new ObjectMapper())));

  @Test
  void aFileThatExtendsATemplateIsDrawnWithTheProcessOfTheTemplate() {
    var diagram = diagrams.diagram("extends: purchase_request\nname: my_purchase\n", false);

    assertTrue(diagram.valid(), () -> diagram.errors().toString());
    assertEquals("request", diagram.processes().get(0).entity());
    assertNull(diagram.merged());
  }

  // The form places a problem by its line, so it must know which text the line belongs to.
  @Test
  void theLinesOfAProblemAreThoseOfTheMergedFileOnlyAfterAMerge() {
    var merged =
        diagrams.diagram(
            "extends: asset_register\nname: school\nentities:\n  asset:\n    fields:\n      price: null\n",
            true);
    var unmerged = diagrams.diagram("extends: asset_register\n", true);

    assertFalse(merged.valid());
    int line = merged.errors().get(0).line();
    assertTrue(merged.merged().lines().toList().get(line - 1).contains("price"));
    assertFalse(unmerged.valid());
    assertEquals(1, unmerged.errors().get(0).line());
    assertNull(unmerged.merged());
  }
}
