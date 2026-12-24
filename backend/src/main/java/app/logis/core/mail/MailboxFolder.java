package app.logis.core.mail;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.Instant;

/** A chosen folder of a mailbox; {@code lastPollAt} is empty until it has been polled successfully. */
@Embeddable
record MailboxFolder(@Column(name = "name", nullable = false) String name,
        @Column(name = "last_poll_at") Instant lastPollAt) {
}
