// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttachmentProcessorTest {

  private static final byte[] RAR4 = {'R', 'a', 'r', '!', 0x1A, 0x07, 0x00, 1, 2, 3};
  private static final byte[] RAR5 = {'R', 'a', 'r', '!', 0x1A, 0x07, 0x01, 0x00, 1, 2};

  private final AttachmentProcessor processor = new AttachmentProcessor(List.of("zip", "pdf"));

  @Test
  void aRarArchiveIsRefusedWhateverItsNameSays() {
    assertThrows(IllegalArgumentException.class, () -> processor.process(RAR4, "evidence.zip"));
    assertThrows(IllegalArgumentException.class, () -> processor.process(RAR5, "evidence.pdf"));
  }

  @Test
  void aRarArchiveIsRefusedWhenEveryExtensionIsAccepted() {
    AttachmentProcessor open = new AttachmentProcessor(List.of());
    assertThrows(IllegalArgumentException.class, () -> open.process(RAR4, "evidence.rar"));
  }

  @Test
  void aZipFileIsAccepted() {
    byte[] zip = "PK\u0003\u0004zip".getBytes(StandardCharsets.ISO_8859_1);
    assertEquals("zip", processor.process(zip, "evidence.zip").extension());
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.ISO_8859_1);
  }

  @Test
  void aFileWhoseOpeningBytesDoNotMatchItsExtensionIsRefused() {
    AttachmentProcessor open = new AttachmentProcessor(List.of());
    byte[] html = bytes("<html><script>alert(1)</script></html>");
    for (String name : List.of("a.pdf", "a.png", "a.jpg", "a.gif", "a.webp", "a.docx", "a.xls")) {
      assertThrows(IllegalArgumentException.class, () -> open.process(html, name), name);
    }
  }

  @Test
  void aFileThatMatchesItsExtensionIsAccepted() {
    AttachmentProcessor open = new AttachmentProcessor(List.of());
    assertEquals("pdf", open.process(bytes("\n%PDF-1.7 body"), "a.pdf").extension());
    assertEquals("png", open.process(bytes("\u0089PNG\r\n\u001a\nrest"), "a.png").extension());
    assertEquals("jpg", open.process(bytes("\u00ff\u00d8\u00ffrest"), "a.jpg").extension());
    assertEquals("gif", open.process(bytes("GIF89arest"), "a.gif").extension());
    assertEquals("webp", open.process(bytes("RIFF1234WEBPrest"), "a.webp").extension());
    assertEquals("docx", open.process(bytes("PK\u0003\u0004rest"), "a.docx").extension());
    assertEquals(
        "docx",
        open.process(bytes("\u00d0\u00cf\u0011\u00e0\u00a1\u00b1\u001a\u00e1x"), "locked.docx")
            .extension());
    assertEquals("doc", open.process(bytes("{\\rtf1 text"), "a.doc").extension());
    assertEquals("zip", open.process(bytes("PK\u0005\u0006rest"), "empty.zip").extension());
    assertEquals(
        "xls",
        open.process(bytes("\u00d0\u00cf\u0011\u00e0\u00a1\u00b1\u001a\u00e1x"), "a.xls")
            .extension());
  }

  @Test
  void aTypeWithoutASignatureIsNotCompared() {
    AttachmentProcessor open = new AttachmentProcessor(List.of());
    assertEquals("txt", open.process(bytes("<html>"), "a.txt").extension());
    assertEquals("csv", open.process(bytes("a,b"), "a.csv").extension());
  }
}
