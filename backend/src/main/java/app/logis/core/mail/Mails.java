package app.logis.core.mail;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API for handlers: look at a mail, process waiting mails again, mark mails of a record. */
@Service
public class Mails {

    /** What a handler may know about a stored mail. */
    public record MailSummary(Long id, Long ownerUserId, String handler, String result, String source, String subjectName) {
    }

    private final StoredMailRepository mails;
    private final MailService service;

    Mails(StoredMailRepository mails, MailService service) {
        this.mails = mails;
        this.service = service;
    }

    /** Fetches new mails of the user's own mailboxes now, synchronously. */
    public void pollNow(Long ownerUserId) {
        service.ownMailboxes(ownerUserId).forEach(service::poll);
    }

    /** Fetches the mails of the user's own mailboxes from a date once, synchronously. */
    public void fetchOlder(Long ownerUserId, java.time.LocalDate from) {
        service.ownMailboxes(ownerUserId).forEach(mailboxId -> service.fetchOlder(mailboxId, from));
    }

    /** A mail the user may work with; 404 for one they cannot see or a deleted one, 403 if they may only read it. */
    @Transactional(readOnly = true)
    public MailSummary getEditable(Long userId, Long mailId) {
        var m = service.editable(userId, mailId);
        return new MailSummary(m.getId(), m.getOwnerUserId(), m.getHandler(), m.getResult(), m.getSource(), m.getSubjectName());
    }

    /**
     * Processes the owner's mails of this handler, result, source and subject again, e.g. after a mapping; only those
     * the acting user may work with.
     */
    public void reprocessWaiting(Long userId, Long ownerUserId, String handler, String result, String source, String subjectName) {
        for (var mail : mails.findWaiting(ownerUserId, handler, result, source, subjectName)) {
            if (service.canEdit(userId, mail)) {
                service.handle(mail);
            }
        }
    }

    /** Sets the result of all mails linked to a record, e.g. when a created booking is discarded. */
    @Transactional
    public void markByLink(String linkType, Long linkId, String result) {
        mails.markByLink(linkType, linkId, result);
    }
}
