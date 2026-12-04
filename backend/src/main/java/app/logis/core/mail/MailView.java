package app.logis.core.mail;

import app.logis.core.files.FileType;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A stored mail as the mail view shows it (change open-files, design D2/D5): header fields, a sanitized HTML body
 * and the plain text, a mail forwarded as attachment, and the attachments with their index in
 * {@link MailAttachments#of} order. The HTML keeps no scripts, forms or remote sources; embedded images become
 * {@code data:} URIs.
 */
public record MailView(boolean readable, String from, List<String> to, List<String> cc, Instant date,
        String subject, String html, String text, MailView forwarded, List<AttachmentInfo> attachments) {

    /** An attachment as listed; {@code contentType} is taken from the content's signature, else octet-stream. */
    public record AttachmentInfo(int index, String fileName, long sizeBytes, String contentType, boolean inline) {
    }

    /** One attachment's content for download or inline display. */
    public record File(String fileName, String contentType, boolean inline, byte[] content) {
    }

    static final String OCTET_STREAM = "application/octet-stream";
    private static final Set<String> INLINE_TYPES = Set.of("application/pdf", "image/jpeg", "image/png",
            "image/webp");
    private static final Set<String> EMBEDDED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp",
            "image/gif");
    static final long MAX_EMBEDDED_BYTES = 2L * 1024 * 1024;

    private static final Session SESSION = Session.getInstance(utf8());

    private static Properties utf8() {
        var p = new Properties();
        p.setProperty("mail.mime.allowutf8", "true");
        return p;
    }

    private static MailView unreadable() {
        return new MailView(false, null, List.of(), List.of(), null, null, null, null, null, List.of());
    }

    /** The view of a raw mail; {@code readable} is false when the bytes are not a mail. */
    public static MailView parse(byte[] raw) {
        if (raw == null || raw.length == 0 || !FileType.isMail(raw)) {
            return unreadable();
        }
        try {
            var message = new MimeMessage(SESSION, new ByteArrayInputStream(raw));
            var listed = new ArrayList<AttachmentInfo>();
            var all = MailAttachments.of(raw);
            var body = body(message, new int[] {0});
            for (var i = 0; i < all.size(); i++) {
                var a = all.get(i);
                if (a.contentId() != null && body.usedContentIds().contains(a.contentId())) {
                    continue;
                }
                var type = contentType(a.content());
                listed.add(new AttachmentInfo(i, displayName(a, i), a.content().length, type,
                        INLINE_TYPES.contains(type)));
            }
            return body.view().withAttachments(listed);
        } catch (MessagingException | IOException | RuntimeException e) {
            return unreadable();
        }
    }

    /** The attachment at the index of {@link MailAttachments#of}, empty for an unknown index. */
    public static Optional<File> attachment(byte[] raw, int index) {
        if (raw == null || raw.length == 0) {
            return Optional.empty();
        }
        var all = MailAttachments.of(raw);
        if (index < 0 || index >= all.size()) {
            return Optional.empty();
        }
        var a = all.get(index);
        var type = contentType(a.content());
        return Optional.of(new File(displayName(a, index), type, INLINE_TYPES.contains(type), a.content()));
    }

    private MailView withAttachments(List<AttachmentInfo> list) {
        return new MailView(readable, from, to, cc, date, subject, html, text, forwarded, List.copyOf(list));
    }

    private static String contentType(byte[] content) {
        return FileType.detect(content).orElse(OCTET_STREAM);
    }

    private static String displayName(MailAttachments.Attachment a, int index) {
        return a.fileName() == null || a.fileName().isBlank() ? "Anhang " + (index + 1) : a.fileName();
    }

    private record Body(MailView view, Set<String> usedContentIds) {
    }

    /** Header fields and body of a message; a mail forwarded as attachment becomes {@code forwarded}. */
    private static Body body(Message message, int[] embeddedBytes) throws MessagingException, IOException {
        var images = new HashMap<String, Embedded>();
        collectEmbedded(message, images);
        var used = new HashSet<String>();
        var rawHtml = find(message, "text/html");
        var plain = find(message, "text/plain");
        var html = rawHtml == null ? null : sanitize(rawHtml, images, used, embeddedBytes);
        var text = plain != null ? plain.strip()
                : rawHtml != null ? MailContent.normalize(MailContent.htmlToText(rawHtml)) : "";
        var inner = attachedMessage(message);
        MailView forwarded = null;
        if (inner != null) {
            var innerBody = body(inner, embeddedBytes);
            used.addAll(innerBody.usedContentIds());
            forwarded = innerBody.view();
        }
        var date = message.getSentDate() != null ? message.getSentDate() : message.getReceivedDate();
        var view = new MailView(true, first(message.getFrom()), addresses(message.getRecipients(Message.RecipientType.TO)),
                addresses(message.getRecipients(Message.RecipientType.CC)), date == null ? null : date.toInstant(),
                message.getSubject() == null ? "" : message.getSubject().strip(), html, text, forwarded, List.of());
        return new Body(view, used);
    }

    private static String first(Address[] addresses) {
        var all = addresses(addresses);
        return all.isEmpty() ? null : all.getFirst();
    }

    private static List<String> addresses(Address[] addresses) {
        if (addresses == null) {
            return List.of();
        }
        return Arrays.stream(addresses)
                .map(a -> a instanceof InternetAddress ia ? ia.toUnicodeString() : a.toString())
                .toList();
    }

    /** First body part of the type that is not an attachment, without descending into an attached mail. */
    private static String find(Part part, String type) throws MessagingException, IOException {
        if (part.isMimeType(type) && !Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())
                && part.getFileName() == null) {
            return String.valueOf(part.getContent());
        }
        if (part.isMimeType("multipart/*") && part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                var found = find(multipart.getBodyPart(i), type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Message attachedMessage(Part part) throws MessagingException, IOException {
        if (part.isMimeType("multipart/*") && part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                var child = multipart.getBodyPart(i);
                if (child.isMimeType("message/rfc822") && child.getContent() instanceof Message inner) {
                    return inner;
                }
                var found = attachedMessage(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private record Embedded(String contentType, byte[] content) {
    }

    /** Images with a Content-ID in this message, not in an attached mail. */
    private static void collectEmbedded(Part part, Map<String, Embedded> found)
            throws MessagingException, IOException {
        if (part.isMimeType("multipart/*") && part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                collectEmbedded(multipart.getBodyPart(i), found);
            }
            return;
        }
        var ids = part.getHeader("Content-ID");
        if (ids == null || ids.length == 0 || part.isMimeType("message/rfc822")) {
            return;
        }
        var id = ids[0].trim();
        if (id.startsWith("<") && id.endsWith(">")) {
            id = id.substring(1, id.length() - 1);
        }
        try (var in = part.getInputStream()) {
            var content = in.readAllBytes();
            var type = embeddedType(content);
            if (type != null) {
                found.put(id, new Embedded(type, content));
            }
        }
    }

    private static final byte[] GIF87 = "GIF87a".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] GIF89 = "GIF89a".getBytes(StandardCharsets.US_ASCII);

    private static String embeddedType(byte[] content) {
        if (startsWith(content, GIF87) || startsWith(content, GIF89)) {
            return "image/gif";
        }
        return FileType.detect(content).filter(EMBEDDED_IMAGE_TYPES::contains).orElse(null);
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        return content.length >= prefix.length && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static final Safelist SAFELIST = Safelist.relaxed()
            .addTags("center", "font", "hr", "small", "big", "s", "strike", "sup", "sub", "abbr")
            .addAttributes(":all", "style", "align", "valign", "width", "height", "bgcolor", "dir", "lang", "title")
            .addAttributes("table", "border", "cellpadding", "cellspacing")
            .addAttributes("td", "nowrap")
            .addAttributes("font", "color", "face", "size")
            .removeProtocols("img", "src", "http", "https")
            .addProtocols("img", "src", "data");

    /** CSS that can load something: {@code url()}, {@code image-set()}, old IE expressions and imports. */
    private static final Pattern UNSAFE_CSS = Pattern.compile("(?i)url\\s*\\(|image-set\\s*\\(|expression\\s*\\(|@import|behavior\\s*:|-moz-binding");

    /**
     * Keeps formatting, drops scripts, forms, style blocks and every remote source. Embedded images ({@code cid:})
     * become {@code data:} URIs as long as all of them together stay within {@link #MAX_EMBEDDED_BYTES}.
     */
    static String sanitize(String html, Map<String, Embedded> images, Set<String> used, int[] embeddedBytes) {
        var document = Jsoup.parse(html);
        for (var img : document.select("img")) {
            var src = img.attr("src").trim();
            img.removeAttr("srcset");
            if (src.regionMatches(true, 0, "cid:", 0, 4)) {
                var id = src.substring(4);
                var image = images.get(id);
                if (image != null && embeddedBytes[0] + image.content().length <= MAX_EMBEDDED_BYTES) {
                    embeddedBytes[0] += image.content().length;
                    used.add(id);
                    img.attr("src", "data:" + image.contentType() + ";base64,"
                            + Base64.getEncoder().encodeToString(image.content()));
                    continue;
                }
                if (image != null) {
                    used.add(id);
                }
            }
            img.removeAttr("src");
        }
        for (var styled : document.select("[style]")) {
            var cleaned = Arrays.stream(styled.attr("style").split(";"))
                    .filter(d -> !UNSAFE_CSS.matcher(d).find())
                    .reduce((a, b) -> a + ";" + b).orElse("");
            styled.attr("style", cleaned);
        }
        var clean = Jsoup.parseBodyFragment(Jsoup.clean(document.body().html(), "", SAFELIST,
                new Document.OutputSettings().prettyPrint(false)));
        clean.outputSettings().prettyPrint(false);
        for (var link : clean.select("a[href]")) {
            link.attr("target", "_blank").attr("rel", "noopener noreferrer");
        }
        return clean.body().html();
    }
}
