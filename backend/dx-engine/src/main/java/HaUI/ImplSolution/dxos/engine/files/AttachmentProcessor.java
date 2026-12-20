// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.files;

import HaUI.ImplSolution.dxos.core.api.storage.FileProcessor;
import HaUI.ImplSolution.dxos.core.api.storage.ProcessedFile;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Files attached to records are stored as they were sent; the name and the type are checked, and
// the opening bytes of a file whose type has a fixed signature must match its extension.
// An empty list of allowed extensions accepts every type.
@Component
public class AttachmentProcessor implements FileProcessor {

  public static final String PURPOSE = "attachment";

  private static final Pattern EXTENSION = Pattern.compile("[a-z0-9]{1,8}");

  // The signature that opens every RAR archive. The virus scan cannot open one, so it is refused
  // whatever its name says.
  private static final String RAR_SIGNATURE = "Rar!\u001a\u0007";

  private static final byte[] ZIP = {'P', 'K', 3, 4};
  private static final byte[] EMPTY_ZIP = {'P', 'K', 5, 6};
  private static final byte[] RTF = {'{', '\\', 'r', 't', 'f'};
  private static final byte[] OLE = {
    (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1
  };
  // A PDF may be preceded by a few bytes; readers look for its marker in the first 1024, so a
  // marker anywhere in that window is accepted.
  private static final int PDF_WINDOW = 1024;

  // The signatures an extension accepts; a password-protected docx, xlsx or pptx is an OLE
  // container and a doc may hold RTF.
  // An extension that is not listed (plain text, CSV) has no fixed signature and is not compared.
  private static final Map<String, List<byte[]>> SIGNATURES =
      Map.ofEntries(
          Map.entry("png", List.of(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 0x1A, 10})),
          Map.entry("jpg", List.of(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})),
          Map.entry("jpeg", List.of(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})),
          Map.entry(
              "gif",
              List.of(
                  "GIF87a".getBytes(StandardCharsets.ISO_8859_1),
                  "GIF89a".getBytes(StandardCharsets.ISO_8859_1))),
          Map.entry("zip", List.of(ZIP, EMPTY_ZIP)),
          Map.entry("docx", List.of(ZIP, OLE)),
          Map.entry("xlsx", List.of(ZIP, OLE)),
          Map.entry("pptx", List.of(ZIP, OLE)),
          Map.entry("odt", List.of(ZIP)),
          Map.entry("ods", List.of(ZIP)),
          Map.entry("odp", List.of(ZIP)),
          Map.entry("doc", List.of(OLE, RTF)),
          Map.entry("xls", List.of(OLE)),
          Map.entry("ppt", List.of(OLE)));

  private final Set<String> allowed;

  public AttachmentProcessor(
      @Value(
              "${engine.files.allowed-extensions:pdf,png,jpg,jpeg,gif,webp,"
                  + "txt,csv,md,doc,docx,xls,xlsx,ppt,pptx,odt,ods,odp,zip}")
          List<String> allowed) {
    this.allowed =
        allowed.stream()
            .map(item -> item.strip().toLowerCase(Locale.ROOT))
            .filter(item -> !item.isEmpty())
            .collect(Collectors.toSet());
  }

  @Override
  public String purpose() {
    return PURPOSE;
  }

  @Override
  public ProcessedFile process(byte[] original, String filename) {
    if (original == null || original.length == 0) {
      throw new IllegalArgumentException("The file is empty");
    }
    if (filename == null || filename.isBlank()) {
      throw new IllegalArgumentException("The file has no name");
    }
    int dot = filename.lastIndexOf('.');
    String extension = dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    if ((!allowed.isEmpty() && !allowed.contains(extension)) || isRar(original)) {
      throw new IllegalArgumentException("Files of this type are not accepted");
    }
    if (!matchesExtension(original, extension)) {
      throw new IllegalArgumentException("The content of the file does not match its type");
    }
    String contentType = URLConnection.guessContentTypeFromName(filename);
    return new ProcessedFile(
        original,
        contentType == null ? "application/octet-stream" : contentType,
        EXTENSION.matcher(extension).matches() ? extension : "bin");
  }

  private static boolean matchesExtension(byte[] content, String extension) {
    if (extension.equals("pdf")) {
      return contains(content, "%PDF-".getBytes(StandardCharsets.ISO_8859_1), PDF_WINDOW);
    }
    if (extension.equals("webp")) {
      return startsWith(content, "RIFF".getBytes(StandardCharsets.ISO_8859_1), 0)
          && startsWith(content, "WEBP".getBytes(StandardCharsets.ISO_8859_1), 8);
    }
    List<byte[]> signatures = SIGNATURES.get(extension);
    return signatures == null
        || signatures.stream().anyMatch(signature -> startsWith(content, signature, 0));
  }

  private static boolean startsWith(byte[] content, byte[] prefix, int offset) {
    return content.length >= offset + prefix.length
        && Arrays.equals(content, offset, offset + prefix.length, prefix, 0, prefix.length);
  }

  private static boolean contains(byte[] content, byte[] marker, int window) {
    int last = Math.min(content.length, window) - marker.length;
    for (int at = 0; at <= last; at++) {
      if (startsWith(content, marker, at)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isRar(byte[] content) {
    return content.length >= RAR_SIGNATURE.length()
        && new String(content, 0, RAR_SIGNATURE.length(), StandardCharsets.ISO_8859_1)
            .equals(RAR_SIGNATURE);
  }
}
