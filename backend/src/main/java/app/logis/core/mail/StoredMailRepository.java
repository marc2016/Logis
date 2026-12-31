package app.logis.core.mail;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface StoredMailRepository extends JpaRepository<StoredMail, Long> {

    boolean existsByOwnerUserIdAndMessageId(Long ownerUserId, String messageId);

    /** The mails of these mailboxes, and the user's own mails whose mailbox was removed. */
    @Query("select m from StoredMail m where (m.mailboxId in :mailboxIds or (m.mailboxId is null "
            + "and m.ownerUserId = :userId)) and m.result <> 'DELETED' order by m.receivedAt desc, m.id desc")
    List<StoredMail> findVisible(Collection<Long> mailboxIds, Long userId);

    @Query("select m from StoredMail m where m.id = :id and m.result <> 'DELETED'")
    Optional<StoredMail> findExisting(Long id);

    @Query("select m from StoredMail m where m.ownerUserId = :ownerUserId and m.handler = :handler "
            + "and m.result = :result and lower(m.source) = lower(:source) "
            + "and lower(m.subjectName) = lower(:subjectName) order by m.receivedAt, m.id")
    List<StoredMail> findWaiting(Long ownerUserId, String handler, String result, String source, String subjectName);

    @Modifying
    @Query("update StoredMail m set m.result = :result where m.linkType = :linkType and m.linkId = :linkId")
    int markByLink(String linkType, Long linkId, String result);
}
