package app.logis.core.documents;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Public API for owners: removes documents together with their owner.
 */
@Service
@Transactional
public class Documents {

    /** Types the server may store itself; uploads by users stay limited to PDF and images. */
    static final Set<String> SERVER_TYPES = Set.of("message/rfc822", "application/pdf", "text/plain");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    Documents(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Stores a file the server created itself (e.g. an imported mail) without the upload checks. The caller has
     * already checked the rights on the owner.
     */
    public Long store(String ownerType, Long ownerId, String fileName, String contentType, byte[] content) {
        return store(ownerType, ownerId, fileName, contentType, content, null);
    }

    /** As {@link #store(String, Long, String, String, byte[])} with a category key of the owner type. */
    public Long store(String ownerType, Long ownerId, String fileName, String contentType, byte[] content,
            String category) {
        if (!SERVER_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Unsupported server document type: " + contentType);
        }
        if (content.length == 0 || content.length > 25L * 1024 * 1024) {
            throw new IllegalArgumentException("Server document empty or too large: " + content.length);
        }
        return jdbc.queryForObject("INSERT INTO core.documents "
                        + "(owner_type, owner_id, file_name, content_type, size_bytes, content, created_at, category) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id", Long.class,
                ownerType, ownerId, DocumentService.fileName(fileName), contentType, content.length, content,
                Timestamp.from(clock.instant()), category);
    }

    /** Deletes all documents of the owner; call it in the same transaction that deletes the owner. */
    public void deleteAll(String ownerType, Long ownerId) {
        jdbc.update("DELETE FROM core.documents WHERE owner_type = ? AND owner_id = ?", ownerType, ownerId);
    }

    /** Deletes one document the server stored for the owner, e.g. a generated statement that is cancelled. */
    public void delete(String ownerType, Long ownerId, Long id) {
        jdbc.update("DELETE FROM core.documents WHERE owner_type = ? AND owner_id = ? AND id = ?", ownerType, ownerId, id);
    }

    /** A stored document with its content, for owners that read their own documents again. */
    public record Stored(Long id, Long ownerId, String fileName, Instant createdAt, byte[] content) {
    }

    /** Owners of this type that have at least one document of the content type. */
    @Transactional(readOnly = true)
    public List<Long> ownerIds(String ownerType, String contentType) {
        return jdbc.queryForList("SELECT DISTINCT owner_id FROM core.documents WHERE owner_type = ? "
                + "AND content_type = ? ORDER BY owner_id", Long.class, ownerType, contentType);
    }

    /** The owner's documents of the content type with their content, oldest first. */
    @Transactional(readOnly = true)
    public List<Stored> contents(String ownerType, Long ownerId, String contentType) {
        return jdbc.query("SELECT id, owner_id, file_name, created_at, content FROM core.documents "
                        + "WHERE owner_type = ? AND owner_id = ? AND content_type = ? ORDER BY created_at, id",
                (rs, i) -> new Stored(rs.getLong("id"), rs.getLong("owner_id"), rs.getString("file_name"),
                        rs.getTimestamp("created_at").toInstant(), rs.getBytes("content")),
                ownerType, ownerId, contentType);
    }

    /** Number of documents of the owner. */
    @Transactional(readOnly = true)
    public int count(String ownerType, Long ownerId) {
        return jdbc.queryForObject("SELECT count(*) FROM core.documents WHERE owner_type = ? AND owner_id = ?",
                Integer.class, ownerType, ownerId);
    }
}
