package app.logis.core.mail;

/**
 * Sends plain-text system mails through the outgoing mail server the admin configured (spec outgoing-mail). Part
 * of the public API of the core.
 */
public interface MailSender {

    /** Whether an outgoing mail server is configured. */
    boolean configured();

    /** Sends a plain-text mail; throws {@link MailSendException} if sending is not set up or failed. */
    default void send(String to, String subject, String text) {
        send(new Message(java.util.List.of(to), java.util.List.of(), subject, text, java.util.List.of()));
    }

    /** Sends one mail to several addresses with copies and attachments (change utility-statement-mail). */
    void send(Message message);

    record Attachment(String fileName, String contentType, byte[] content) {
    }

    record Message(java.util.List<String> to, java.util.List<String> cc, String subject, String text,
            java.util.List<Attachment> attachments) {
    }

    class MailSendException extends RuntimeException {

        private final boolean notConfigured;

        public MailSendException(String message, boolean notConfigured, Throwable cause) {
            super(message, cause);
            this.notConfigured = notConfigured;
        }

        /** Sending is not set up: no server was asked. */
        public boolean notConfigured() {
            return notConfigured;
        }
    }
}
