package app.logis.core.mail;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** HTTP responses for files of a stored mail: attachments and the raw mail (change open-files). */
public final class MailFiles {

    private MailFiles() {
    }

    /** Inline only when asked for and the type is one the browser shows itself (PDF, JPEG, PNG, WebP). */
    public static ResponseEntity<byte[]> response(MailView.File file, boolean inline) {
        return response(file.fileName(), file.contentType(), file.content(), inline && file.inline());
    }

    static ResponseEntity<byte[]> response(String fileName, String contentType, byte[] content, boolean inline) {
        var disposition = inline ? ContentDisposition.inline() : ContentDisposition.attachment();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition.filename(fileName, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(content);
    }
}
