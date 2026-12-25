// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import HaUI.ImplSolution.dxos.core.api.audit.AuditRecorder;
import HaUI.ImplSolution.dxos.core.api.dto.PageResponse;
import HaUI.ImplSolution.dxos.core.exception.KeycloakAdminException;
import HaUI.ImplSolution.dxos.engine.data.DataService;
import HaUI.ImplSolution.dxos.model.Model;
import HaUI.ImplSolution.dxos.model.Model.Document;
import HaUI.ImplSolution.dxos.model.ModelParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class DocumentRendererTest {

  private static final Map<String, String> RECORD =
      Map.of("title", "Hoãn thi", "amount", "8.000.000", "empty", "");

  private static String text(byte[] pdf) throws IOException {
    try (PDDocument document = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(document);
    }
  }

  private static Document document(List<Document.Block> body, String title) {
    return new Document("result", "Kết quả", "ket-qua", List.of(), title, body);
  }

  private static byte[] render(Document document) {
    return DocumentRenderer.render(
        document, name -> RECORD.getOrDefault(name, ""), name -> "Label " + name);
  }

  @Test
  void aPlaceholderIsReplacedByTheValueOfTheRecord() {
    assertEquals(
        "Hồ sơ Hoãn thi trị giá 8.000.000 đồng",
        DocumentRenderer.fill(
            "Hồ sơ {{title}} trị giá {{amount}} đồng", name -> RECORD.getOrDefault(name, "")));
  }

  @Test
  void aValueThatLooksLikeAReplacementIsWrittenAsItIs() {
    assertEquals("cost $1 and \\2", DocumentRenderer.fill("cost {{v}}", name -> "$1 and \\2"));
  }

  @Test
  void aPlaceholderWithoutAValueIsEmpty() {
    assertEquals("a  b", DocumentRenderer.fill("a {{missing}} b", name -> ""));
  }

  @Test
  void aTextWithoutPlaceholdersStaysAsItIs() {
    assertEquals("plain {text}", DocumentRenderer.fill("plain {text}", name -> "x"));
  }

  @Test
  void theResultIsAPdfWithTheTitleHeadingTextAndFields() throws IOException {
    Document document =
        document(
            List.of(
                new Document.Heading("Thông tin"),
                new Document.Text("Hồ sơ {{title}}"),
                new Document.Fields(List.of("amount", "empty")),
                new Document.Signatures(List.of("Người nộp", "Cán bộ"))),
            "GIẤY XÁC NHẬN {{title}}");

    byte[] pdf = render(document);

    assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    String text = text(pdf);
    assertTrue(text.contains("GIẤY XÁC NHẬN Hoãn thi"), text);
    assertTrue(text.contains("Thông tin"), text);
    assertTrue(text.contains("Hồ sơ Hoãn thi"), text);
    assertTrue(text.contains("Label amount"), text);
    assertTrue(text.contains("8.000.000"), text);
    assertTrue(text.contains("Người nộp"), text);
    assertTrue(text.contains("Cán bộ"), text);
  }

  @Test
  void aFieldWithoutAValueShowsADash() throws IOException {
    String text = text(render(document(List.of(new Document.Fields(List.of("empty"))), null)));

    assertTrue(text.contains(DocumentRenderer.EMPTY), text);
  }

  @Test
  void aDocumentWithoutATitleStillRenders() throws IOException {
    String text = text(render(document(List.of(new Document.Text("just text")), "  ")));

    assertTrue(text.contains("just text"), text);
  }

  // The amount on a voucher has to be read as it is said, group by group.
  @Test
  void aNumberIsReadInWords() {
    Map.of(
            "0", "Không",
            "15", "Mười lăm",
            "21", "Hai mươi mốt",
            "1005000", "Một triệu không trăm linh năm nghìn",
            "1000000005", "Một tỷ không trăm linh năm",
            "2100000.05", "Hai triệu một trăm nghìn phẩy không năm",
            "-115", "Âm một trăm mười lăm")
        .forEach(
            (number, read) -> assertEquals(read, Numbers.words(new BigDecimal(number)), number));
  }

  @Test
  void thePrintedPaperGroupsNumbersAddsUpTheLinesAndReadsTheTotal() throws IOException {
    Model model =
        ModelParser.parse(
            """
            format: 1
            name: shop
            roles: [{name: A}]
            entities:
              claim:
                fields:
                  total: {type: number}
                access: {A: all}
                documents:
                  voucher:
                    file: voucher-{{total}}
                    body:
                      - text: "{{total}}. {{total|words}} đồng"
                      - lines: {entity: line, fields: [item, amount], total: [amount]}
              line:
                owner_via: claim
                fields:
                  claim: {type: reference, to: claim, required: true}
                  item: {type: text}
                  amount: {type: number}
                access: {A: all}
            """);
    DataService data = mock(DataService.class);
    when(data.get(any(), any(), anyLong()))
        .thenReturn(Map.of("total", new BigDecimal("2100000.5")));
    List<Map<String, Object>> lines =
        List.of(
            Map.of("item", "Giấy", "amount", new BigDecimal("850000")),
            Map.of("item", "Mực", "amount", new BigDecimal("1250000.5")),
            Map.of("item", "Kẹp"));
    when(data.list(any(), any(), any())).thenReturn(new PageResponse<>(lines, 0, 200, 3, 1));

    var printed =
        new DocumentService(data, mock(AuditRecorder.class))
            .print(model, model.entities().get("claim"), 1, "voucher");

    String text = text(printed.content());
    assertTrue(text.contains("2.100.000,5. Hai triệu một trăm nghìn phẩy năm đồng"), text);
    assertTrue(text.contains("Cộng 2.100.000,5"), text);
    assertEquals("voucher-2100000.5.pdf", printed.file());
  }

  @Test
  void aNameThatCannotBeAskedKeepsThePrintListAndIsNotLoggedAsPrinted() {
    Model model =
        ModelParser.parse(
            """
            format: 1
            name: shop
            roles: [{name: A}]
            entities:
              claim:
                fields: {title: {type: text}}
                access: {A: all}
                documents:
                  plain: {body: [{text: "{{title}}"}]}
                  named: {file: "p-{{created_by}}", body: [{text: "{{title}}"}]}
                  signed: {body: [{text: "{{created_by}}"}]}
            """);
    var claim = model.entities().get("claim");
    DataService data = mock(DataService.class);
    when(data.get(any(), any(), anyLong())).thenReturn(Map.of("title", "Giấy", "created_by", "u1"));
    when(data.accountName("u1")).thenThrow(new KeycloakAdminException("down"));
    AuditRecorder audit = mock(AuditRecorder.class);
    var service = new DocumentService(data, audit);

    assertEquals(3, service.list(model, claim, 1).size());
    assertEquals("p-u1.pdf", service.print(model, claim, 1, "named").file());
    verify(audit, times(1)).record(any());

    // The paper itself never shows an id in place of a name it could not ask.
    assertThrows(KeycloakAdminException.class, () -> service.print(model, claim, 1, "signed"));
    verify(audit, times(1)).record(any());
  }

  @Test
  void anAmountInANarrowTableIsNotSplit() throws IOException {
    List<String> columns = List.of("item", "unit", "count", "price", "amount", "tax", "paid");
    List<String> row =
        List.of("Màn hình", "chiếc", "5", "18.500.000", "92.500.000", "9.250.000", "101.750.000");

    byte[] pdf =
        DocumentRenderer.render(
            document(List.of(new Document.Lines("line", columns, List.of())), null),
            name -> "",
            name -> name,
            lines -> new DocumentRenderer.Table(columns, List.of(row), List.of()));

    assertTrue(text(pdf).contains("101.750.000"), text(pdf));
  }

  // Long words in most columns leave little for the short ones: the page still has to come out, and
  // the amount beside them keeps its digits together.
  @Test
  void aTableFullOfLongWordsStillPrintsItsShortColumns() throws IOException {
    List<String> columns = List.of("i", "b", "c", "d", "e", "f", "g", "h");
    List<String> row = new ArrayList<>(List.of("i"));
    row.addAll(Collections.nCopies(4, "W".repeat(30)));
    row.addAll(List.of("x", "y", "101.750.000"));

    byte[] pdf = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> table(columns, row));

    assertTrue(text(pdf).contains("101.750.000"), text(pdf));
  }

  // A column is only squeezed when the page is full, so a long total keeps its digits together.
  @Test
  void aLongAmountIsNotSplitWhileThePageHasRoom() throws IOException {
    String amount = "1.234.567.890.123.456.789.012.345";

    String printed =
        text(table(List.of("a", "b", "c", "d", "amount"), List.of("x", "1", "2", "3", amount)));

    assertTrue(printed.contains(amount), printed);
  }

  // A pasted token or address is one word: printing it must not take minutes.
  @Test
  void aVeryLongWordStillPrintsPromptly() {
    Document document = document(List.of(new Document.Text("a".repeat(8000))), null);

    assertTimeoutPreemptively(Duration.ofSeconds(20), () -> render(document));
  }

  private static byte[] table(List<String> columns, List<String> row) {
    return DocumentRenderer.render(
        document(List.of(new Document.Lines("line", columns, List.of())), null),
        name -> "",
        name -> name,
        lines -> new DocumentRenderer.Table(columns, List.of(row), List.of()));
  }
}
