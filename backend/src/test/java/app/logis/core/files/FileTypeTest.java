package app.logis.core.files;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class FileTypeTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void mailWithHeadersAndBody() {
        var mail = bytes("Return-Path: <erika@example.org>\r\nFrom: Erika Musterfrau <erika@example.org>\r\n"
                + "To: info@example.org\r\nSubject: =?UTF-8?Q?K=C3=BCndigung?=\r\n"
                + "Content-Type: text/plain;\r\n\tcharset=UTF-8\r\n\r\nHallo,\r\n\r\nviele Grüße\r\n");
        assertThat(FileType.isMail(mail)).isTrue();
        assertThat(FileType.detect(mail)).isEmpty();
    }

    @Test
    void mailWithUnixLineEndingsAndUtf8Header() {
        assertThat(FileType.isMail(bytes("from: Jürgen <j@example.org>\nSubject: Grüße\n\nText"))).isTrue();
    }

    @Test
    void headersOnly() {
        assertThat(FileType.isMail(bytes("From: a@example.org\nSubject: leer"))).isTrue();
    }

    @Test
    void noFromField() {
        assertThat(FileType.isMail(bytes("To: a@example.org\nSubject: x\n\nText"))).isFalse();
    }

    @Test
    void plainText() {
        assertThat(FileType.isMail(bytes("Sehr geehrte Damen und Herren,\n\nFrom: here"))).isFalse();
        assertThat(FileType.isMail(bytes("From me to you\n\nText"))).isFalse();
    }

    @Test
    void zipOrWordFile() {
        var zip = new byte[] {'P', 'K', 3, 4, 20, 0, 6, 0, 'F', 'r', 'o', 'm', ':', ' ', 'x', '\n', '\n'};
        assertThat(FileType.isMail(zip)).isFalse();
    }

    @Test
    void controlCharactersInValue() {
        assertThat(FileType.isMail(bytes("From: a\u0000b\n\nx"))).isFalse();
    }

    @Test
    void continuationBeforeAnyField() {
        assertThat(FileType.isMail(bytes(" folded\nFrom: a@example.org\n\nx"))).isFalse();
    }

    @Test
    void headerBlockLongerThanLimit() {
        var longValue = "x".repeat(70 * 1024);
        assertThat(FileType.isMail(bytes("From: a@example.org\nX-Long: " + longValue + "\n\nText"))).isFalse();
    }

    @Test
    void empty() {
        assertThat(FileType.isMail(new byte[0])).isFalse();
    }
}
