package app.logis.core.documents;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.mail.MailFiles;
import app.logis.core.mail.MailView;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
class DocumentController {

    private final DocumentService service;

    DocumentController(DocumentService service) {
        this.service = service;
    }

    @GetMapping
    List<DocumentService.Metadata> list(@RequestParam String ownerType, @RequestParam Long ownerId,
            @AuthenticationPrincipal LogisPrincipal me) {
        return service.list(me.userId(), ownerType, ownerId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    DocumentService.Metadata upload(@RequestParam String ownerType, @RequestParam Long ownerId,
            @RequestParam MultipartFile file, @RequestParam(required = false) String category,
            @AuthenticationPrincipal LogisPrincipal me) throws IOException {
        return service.upload(me.userId(), ownerType, ownerId, file.getOriginalFilename(), file.getBytes(), category);
    }

    record CategoryRequest(String category) {
    }

    @org.springframework.web.bind.annotation.PatchMapping("/{id}")
    DocumentService.Metadata changeCategory(@PathVariable Long id,
            @org.springframework.web.bind.annotation.RequestBody CategoryRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return service.changeCategory(me.userId(), id, body.category());
    }

    /** Types the browser shows itself (images without HEIC, PDFs); only these are sent inline. */
    private static final java.util.Set<String> INLINE = java.util.Set.of("image/jpeg", "image/png", "image/webp",
            "application/pdf");

    @GetMapping("/{id}")
    ResponseEntity<byte[]> download(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inline,
            @AuthenticationPrincipal LogisPrincipal me) {
        var file = service.download(me.userId(), id);
        var disposition = inline && INLINE.contains(file.contentType()) ? ContentDisposition.inline()
                : ContentDisposition.attachment();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }

    /** The mail view of a stored mail (change open-files). */
    @GetMapping("/{id}/mail")
    MailView mail(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return MailView.parse(service.mail(me.userId(), id).content());
    }

    @GetMapping("/{id}/mail/attachments/{index}")
    ResponseEntity<byte[]> mailAttachment(@PathVariable Long id, @PathVariable int index,
            @RequestParam(defaultValue = "false") boolean inline, @AuthenticationPrincipal LogisPrincipal me) {
        return MailFiles.response(service.mailAttachment(me.userId(), id, index), inline);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        service.delete(me.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
