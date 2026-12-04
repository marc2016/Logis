package app.logis.core.files;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/** Allowed file types, recognised by their signature (magic bytes), not by name or declared type. */
public final class FileType {

    private static final Set<String> HEIF_BRANDS = Set.of("heic", "heix", "heim", "heis", "hevc", "hevx", "mif1",
            "msf1");

    private FileType() {
    }

    public static Optional<String> detect(byte[] content) {
        if (startsWith(content, 0, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
            return Optional.of("application/pdf");
        }
        if (startsWith(content, 0, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return Optional.of("image/jpeg");
        }
        if (startsWith(content, 0, new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})) {
            return Optional.of("image/png");
        }
        if (startsWith(content, 0, ascii("RIFF")) && startsWith(content, 8, ascii("WEBP"))) {
            return Optional.of("image/webp");
        }
        if (startsWith(content, 4, ascii("ftyp")) && content.length >= 12
                && HEIF_BRANDS.contains(new String(content, 8, 4, StandardCharsets.US_ASCII))) {
            return Optional.of("image/heic");
        }
        return Optional.empty();
    }

    /** Content type of a mail file ({@code .eml}). */
    public static final String MAIL = "message/rfc822";

    private static final int MAX_HEADER_BYTES = 64 * 1024;

    /**
     * Whether the content is a mail: a header block of only valid header lines (field or folded continuation) up
     * to the first empty line, within 64 KB, that contains a {@code From} field. Mails have no signature, so this
     * is the check instead.
     */
    public static boolean isMail(byte[] content) {
        var limit = Math.min(content.length, MAX_HEADER_BYTES);
        var pos = 0;
        var from = false;
        var fields = 0;
        while (pos < limit) {
            var newline = indexOf(content, (byte) '\n', pos, limit);
            if (newline < 0) {
                if (limit < content.length) {
                    return false;
                }
                newline = limit;
            }
            var lineEnd = newline > pos && content[newline - 1] == '\r' ? newline - 1 : newline;
            if (lineEnd == pos) {
                return from;
            }
            if (content[pos] == ' ' || content[pos] == '\t') {
                if (fields == 0 || !validValue(content, pos, lineEnd)) {
                    return false;
                }
            } else {
                var colon = fieldNameEnd(content, pos, lineEnd);
                if (colon < 0 || !validValue(content, colon + 1, lineEnd)) {
                    return false;
                }
                fields++;
                from |= colon - pos == 4
                        && new String(content, pos, 4, StandardCharsets.US_ASCII).equalsIgnoreCase("from");
            }
            pos = newline + 1;
        }
        return from && limit == content.length;
    }

    private static int indexOf(byte[] content, byte value, int from, int to) {
        for (var i = from; i < to; i++) {
            if (content[i] == value) {
                return i;
            }
        }
        return -1;
    }

    /** Position of the colon after a field name of printable ASCII, or -1. */
    private static int fieldNameEnd(byte[] content, int start, int end) {
        for (var i = start; i < end; i++) {
            var b = content[i];
            if (b == ':') {
                return i > start ? i : -1;
            }
            if (b < 33 || b > 126) {
                return -1;
            }
        }
        return -1;
    }

    /** Field values: no control characters except tab; bytes above ASCII are allowed (UTF-8 headers). */
    private static boolean validValue(byte[] content, int start, int end) {
        for (var i = start; i < end; i++) {
            var b = content[i] & 0xFF;
            if (b < 32 && b != '\t' || b == 127) {
                return false;
            }
        }
        return true;
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static boolean startsWith(byte[] content, int offset, byte[] prefix) {
        return content.length >= offset + prefix.length
                && Arrays.equals(content, offset, offset + prefix.length, prefix, 0, prefix.length);
    }
}
