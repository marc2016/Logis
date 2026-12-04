package app.logis.core.mail;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** The mail view of change open-files. All values are invented. */
class MailViewTest {

    private static final Session SESSION = Session.getInstance(new Properties());
    private static final byte[] PDF = "%PDF-1.4\n%Test\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13};

    private static MimeMessage message(Object content, String type) throws Exception {
        var message = new MimeMessage(SESSION);
        message.setFrom(new InternetAddress("erika@example.org", "Erika Musterfrau", "UTF-8"));
        message.setRecipients(Message.RecipientType.TO, "info@example.org");
        message.setRecipients(Message.RecipientType.CC, "kopie@example.org");
        message.setSubject("Anreise am Freitag", "UTF-8");
        message.setSentDate(Date.from(java.time.Instant.parse("2027-05-03T08:15:00Z")));
        if (content instanceof MimeMultipart multipart) {
            message.setContent(multipart);
        } else {
            message.setContent(content, type);
        }
        message.saveChanges();
        return message;
    }

    private static byte[] bytes(MimeMessage message) throws Exception {
        var out = new ByteArrayOutputStream();
        message.writeTo(out);
        return out.toByteArray();
    }

    private static MimeBodyPart part(Object content, String type) throws Exception {
        var part = new MimeBodyPart();
        part.setContent(content, type);
        return part;
    }

    private static MimeBodyPart file(String name, String type, byte[] content) throws Exception {
        var part = part(content, type);
        part.setFileName(name);
        part.setDisposition("attachment");
        return part;
    }

    private static MimeBodyPart embedded(String contentId, byte[] content) throws Exception {
        var part = part(content, "image/png");
        part.setContentID("<" + contentId + ">");
        part.setDisposition("inline");
        part.setFileName("logo.png");
        return part;
    }

    @Test
    void plainTextMail() throws Exception {
        var view = MailView.parse(bytes(message("Hallo,\nwir kommen gegen 18 Uhr.\n", "text/plain; charset=UTF-8")));
        assertThat(view.readable()).isTrue();
        assertThat(view.from()).isEqualTo("Erika Musterfrau <erika@example.org>");
        assertThat(view.to()).containsExactly("info@example.org");
        assertThat(view.cc()).containsExactly("kopie@example.org");
        assertThat(view.subject()).isEqualTo("Anreise am Freitag");
        assertThat(view.date()).isEqualTo("2027-05-03T08:15:00Z");
        assertThat(view.html()).isNull();
        assertThat(view.text()).isEqualTo("Hallo,\nwir kommen gegen 18 Uhr.");
        assertThat(view.attachments()).isEmpty();
    }

    @Test
    void htmlMailWithTableEmbeddedImageAndAttachment() throws Exception {
        var html = "<html><body><img src=\"cid:logo@example\" alt=\"Logo\"><table border=\"1\">"
                + "<tr><td style=\"color: red\">Anreise</td><td>03.05.2027</td></tr></table></body></html>";
        var related = new MimeMultipart("related", part(html, "text/html; charset=UTF-8"), embedded("logo@example", PNG));
        var relatedPart = new MimeBodyPart();
        relatedPart.setContent(related);
        var mixed = new MimeMultipart("mixed", relatedPart, file("Rechnung.pdf", "application/octet-stream", PDF),
                file("Daten.xlsx", "application/vnd.ms-excel", new byte[] {'P', 'K', 3, 4}));
        var raw = bytes(message(mixed, null));

        var view = MailView.parse(raw);
        assertThat(view.html()).contains("<table border=\"1\">").contains("style=\"color: red\"")
                .contains("src=\"data:image/png;base64,");
        assertThat(view.text()).contains("Anreise\t03.05.2027");
        assertThat(view.attachments()).extracting(MailView.AttachmentInfo::fileName)
                .containsExactly("Rechnung.pdf", "Daten.xlsx");
        var pdf = view.attachments().getFirst();
        assertThat(pdf.contentType()).isEqualTo("application/pdf");
        assertThat(pdf.inline()).isTrue();
        assertThat(view.attachments().get(1).contentType()).isEqualTo("application/octet-stream");
        assertThat(view.attachments().get(1).inline()).isFalse();

        var file = MailView.attachment(raw, pdf.index()).orElseThrow();
        assertThat(file.content()).isEqualTo(PDF);
        assertThat(file.inline()).isTrue();
        assertThat(MailView.attachment(raw, 99)).isEmpty();
        assertThat(MailView.attachment(raw, -1)).isEmpty();
    }

    @Test
    void forwardedMailWithAttachment() throws Exception {
        var original = message(new MimeMultipart("mixed", part("Buchungsbestätigung 250905", "text/plain; charset=UTF-8"),
                file("Bestaetigung.pdf", "application/pdf", PDF)), null);
        var forwardPart = new MimeBodyPart();
        forwardPart.setContent(original, "message/rfc822");
        var outer = message(new MimeMultipart("mixed", part("Siehe unten.", "text/plain; charset=UTF-8"), forwardPart), null);
        outer.setSubject("WG: Anreise am Freitag");
        outer.saveChanges();

        var view = MailView.parse(bytes(outer));
        assertThat(view.text()).isEqualTo("Siehe unten.");
        assertThat(view.forwarded()).isNotNull();
        assertThat(view.forwarded().text()).isEqualTo("Buchungsbestätigung 250905");
        assertThat(view.forwarded().subject()).isEqualTo("Anreise am Freitag");
        assertThat(view.attachments()).extracting(MailView.AttachmentInfo::fileName).containsExactly("Bestaetigung.pdf");
    }

    @Test
    void unreadableFile() {
        assertThat(MailView.parse("Kein Mailinhalt, nur Text.\n\nMehr".getBytes(StandardCharsets.UTF_8)).readable())
                .isFalse();
        assertThat(MailView.parse(PDF).readable()).isFalse();
        assertThat(MailView.parse(new byte[0]).readable()).isFalse();
    }

    @Test
    void removesScriptsFormsEventsAndRemoteSources() throws Exception {
        var html = "<p onclick=\"alert(1)\">Hallo</p><script>alert(2)</script>"
                + "<a href=\"javascript:alert(3)\">böse</a><a href=\"https://example.org/info\">Info</a>"
                + "<img src=\"https://tracker.example.org/pixel.gif\" alt=\"Pixel\">"
                + "<img src=\"cid:missing\"><img srcset=\"https://example.org/a.png 1x\">"
                + "<form action=\"https://example.org/\"><input name=\"x\"><button>Senden</button></form>"
                + "<div style=\"background: url(https://example.org/bg.png); color: blue\">Text</div>"
                + "<div style=\"width: expression(alert(4))\">x</div>"
                + "<style>body { background: url(https://example.org/x.png) }</style>"
                + "<iframe src=\"https://example.org/\"></iframe><svg><script>alert(5)</script></svg>"
                + "<object data=\"https://example.org/x.swf\"></object><base href=\"https://example.org/\">";
        var view = MailView.parse(bytes(message(html, "text/html; charset=UTF-8")));
        var out = view.html();
        assertThat(out).doesNotContainIgnoringCase("script").doesNotContainIgnoringCase("onclick")
                .doesNotContainIgnoringCase("javascript").doesNotContain("tracker.example.org")
                .doesNotContainIgnoringCase("<form").doesNotContainIgnoringCase("<input")
                .doesNotContainIgnoringCase("url(").doesNotContainIgnoringCase("expression")
                .doesNotContainIgnoringCase("<style").doesNotContainIgnoringCase("<iframe")
                .doesNotContainIgnoringCase("<object").doesNotContainIgnoringCase("<base")
                .doesNotContain("srcset").doesNotContain("cid:");
        assertThat(out).contains("Hallo").contains("color: blue")
                .contains("<a href=\"https://example.org/info\" target=\"_blank\" rel=\"noopener noreferrer\">Info</a>")
                .contains("alt=\"Pixel\"");
    }

    @Test
    void embeddedImagesStopAtTheLimit() throws Exception {
        var big = new byte[(int) MailView.MAX_EMBEDDED_BYTES - 5];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        var html = "<img src=\"cid:a\"><img src=\"cid:b\">";
        var related = new MimeMultipart("related", part(html, "text/html; charset=UTF-8"), embedded("a", big),
                embedded("b", PNG.clone()));
        var view = MailView.parse(bytes(message(related, null)));
        assertThat(view.html().split("data:image/png", -1)).hasSize(2);
        assertThat(view.attachments()).isEmpty();
    }
}
