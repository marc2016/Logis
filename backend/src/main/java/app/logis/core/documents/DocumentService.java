package app.logis.core.documents;

import app.logis.core.files.FileType;
import app.logis.core.mail.MailView;
import app.logis.core.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Stores documents in {@code core.documents}; access is decided by the owner type. */
@Service
@Transactional
class DocumentService {

    static final long MAX_BYTES = 10L * 1024 * 1024;
    static final String INVALID_FILE = "Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB";
    private static final String NOT_FOUND = "Dokument nicht gefunden";

    private final JdbcTemplate jdbc;
    private final Map<String, DocumentOwnerType> ownerTypes;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DocumentService(JdbcTemplate jdbc, List<DocumentOwnerType> ownerTypes, Clock clock,
            ApplicationEventPublisher events) {
        this.events = events;
        this.jdbc = jdbc;
        this.ownerTypes = ownerTypes.stream().collect(Collectors.toMap(DocumentOwnerType::type, Function.identity()));
        this.clock = clock;
    }

    /** {@code category}: null for owner types without categories, else a key ({@code OTHER} for old documents). */
    record Metadata(Long id, String fileName, String contentType, long sizeBytes, Instant createdAt, String category) {
    }

    record Download(String fileName, String contentType, byte[] content) {
    }

    private record Owner(String type, Long id) {
    }

    @Transactional(readOnly = true)
    List<Metadata> list(Long userId, String ownerType, Long ownerId) {
        var type = requireRead(userId, ownerType, ownerId);
        return jdbc.query("SELECT id, file_name, content_type, size_bytes, created_at, category FROM core.documents "
                        + "WHERE owner_type = ? AND owner_id = ? ORDER BY created_at, id",
                (rs, i) -> new Metadata(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4),
                        rs.getTimestamp(5).toInstant(), shown(type, rs.getString(6))),
                ownerType, ownerId);
    }

    Metadata upload(Long userId, String ownerType, Long ownerId, String originalName, byte[] content) {
        return upload(userId, ownerType, ownerId, originalName, content, null);
    }

    Metadata upload(Long userId, String ownerType, Long ownerId, String originalName, byte[] content,
            String category) {
        requireWrite(userId, ownerType, ownerId);
        var key = category(ownerTypes.get(ownerType), category);
        if (content.length == 0 || content.length > MAX_BYTES) {
            throw ApiException.badRequest(INVALID_FILE);
        }
        var contentType = FileType.detect(content)
                .or(() -> FileType.isMail(content) ? java.util.Optional.of(FileType.MAIL) : java.util.Optional.empty())
                .orElseThrow(() -> ApiException.badRequest(INVALID_FILE));
        var fileName = fileName(originalName);
        var now = clock.instant();
        var keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO core.documents "
                    + "(owner_type, owner_id, file_name, content_type, size_bytes, content, created_at, category) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, ownerType);
            ps.setLong(2, ownerId);
            ps.setString(3, fileName);
            ps.setString(4, contentType);
            ps.setInt(5, content.length);
            ps.setBytes(6, content);
            ps.setTimestamp(7, Timestamp.from(now));
            ps.setString(8, key);
            return ps;
        }, keys);
        var id = ((Number) keys.getKeys().get("id")).longValue();
        return new Metadata(id, fileName, contentType, content.length, now, key);
    }

    /** Changes the category of a document; only for owner types with categories. */
    Metadata changeCategory(Long userId, Long documentId, String category) {
        var owner = owner(documentId);
        requireWrite(userId, owner.type(), owner.id());
        var type = ownerTypes.get(owner.type());
        if (type.categories().isEmpty() || category == null) {
            throw ApiException.badRequest(INVALID_CATEGORY);
        }
        jdbc.update("UPDATE core.documents SET category = ? WHERE id = ?", category(type, category), documentId);
        return list(userId, owner.type(), owner.id()).stream().filter(m -> m.id().equals(documentId)).findFirst()
                .orElseThrow();
    }

    static final String INVALID_CATEGORY = "Bitte eine gültige Kategorie wählen.";

    /** The key to store: the default for none, rejected if not allowed. */
    private static String category(DocumentOwnerType type, String requested) {
        var allowed = type.categories();
        if (allowed.isEmpty()) {
            if (requested != null && !requested.isBlank()) {
                throw ApiException.badRequest(INVALID_CATEGORY);
            }
            return null;
        }
        if (requested == null || requested.isBlank()) {
            return allowed.getLast();
        }
        if (!allowed.contains(requested)) {
            throw ApiException.badRequest(INVALID_CATEGORY);
        }
        return requested;
    }

    /** Documents stored before categories existed count as the default. */
    private static String shown(DocumentOwnerType type, String stored) {
        if (type.categories().isEmpty()) {
            return null;
        }
        return stored != null && type.categories().contains(stored) ? stored : type.categories().getLast();
    }

    @Transactional(readOnly = true)
    Download download(Long userId, Long documentId) {
        var owner = owner(documentId);
        requireRead(userId, owner.type(), owner.id());
        return jdbc.queryForObject("SELECT file_name, content_type, content FROM core.documents WHERE id = ?",
                (rs, i) -> new Download(rs.getString(1), rs.getString(2), rs.getBytes(3)), documentId);
    }

    /** A stored mail document; other documents count as not found. */
    @Transactional(readOnly = true)
    Download mail(Long userId, Long documentId) {
        var file = download(userId, documentId);
        if (!FileType.MAIL.equals(file.contentType())) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return file;
    }

    /** An attachment of a stored mail document. */
    @Transactional(readOnly = true)
    MailView.File mailAttachment(Long userId, Long documentId, int index) {
        return MailView.attachment(mail(userId, documentId).content(), index)
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    void delete(Long userId, Long documentId) {
        var owner = owner(documentId);
        requireWrite(userId, owner.type(), owner.id());
        jdbc.update("DELETE FROM core.documents WHERE id = ?", documentId);
        events.publishEvent(new DocumentDeleted(owner.type(), owner.id(), documentId));
    }

    private Owner owner(Long documentId) {
        return jdbc.query("SELECT owner_type, owner_id FROM core.documents WHERE id = ?",
                        (rs, i) -> new Owner(rs.getString(1), rs.getLong(2)), documentId)
                .stream().findFirst().orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    private DocumentOwnerType requireRead(Long userId, String ownerType, Long ownerId) {
        var type = ownerType == null ? null : ownerTypes.get(ownerType);
        if (type == null || ownerId == null || !type.canRead(ownerId, userId)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return type;
    }

    private void requireWrite(Long userId, String ownerType, Long ownerId) {
        if (!requireRead(userId, ownerType, ownerId).canWrite(ownerId, userId)) {
            throw ApiException.forbidden("Dafür fehlt die Berechtigung.");
        }
    }

    /** Keeps only the last path segment, without control characters, at most 255 characters. */
    static String fileName(String original) {
        var name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            name = "Dokument";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
