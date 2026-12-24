package app.logis.core.mail;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Read-only access to the folders of an IMAP account. */
interface ImapClient {

    String INBOX = "INBOX";

    record Config(String host, int port, String username, String password, boolean useTls) {
    }

    /**
     * A folder of the account.
     *
     * @param name       full name, which identifies the folder
     * @param label      name below its parent
     * @param depth      number of listed folders above it
     * @param selectable whether it can hold mails
     */
    record FolderInfo(String name, String label, int depth, boolean selectable) {
    }

    record FetchedMail(String messageId, Instant receivedAt, byte[] raw) {
    }

    /** Receives the mails of a fetch one by one, while their folder is still open. */
    interface Listener {

        /** Number of mails the search found in all folders; called once before any mail. */
        void onTotal(int total);

        /** A mail that is not known yet, downloaded completely. */
        void onMail(FetchedMail mail);

        /** A found mail that is known already or older than the requested date. */
        void onSkipped();
    }

    /**
     * Connects, logs in and opens the folders; throws {@link FolderException} for a folder that cannot be opened and
     * {@link ImapException} otherwise.
     */
    void test(Config config, Collection<String> folders);

    /** All folders of the account in tree order, the inbox first. */
    List<FolderInfo> folders(Config config);

    /**
     * Hands mails received on or after the date given for their folder to the listener, downloading only those whose
     * Message-ID {@code known} does not accept yet. Never changes flags or content of the folders. A folder that
     * cannot be read does not stop the others.
     *
     * @return the folders that could not be read
     */
    List<String> fetchSince(Config config, Map<String, LocalDate> sinceByFolder, Predicate<String> known,
            Listener listener);

    class ImapException extends RuntimeException {
        ImapException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    class FolderException extends ImapException {
        private final String folder;

        FolderException(String folder, Throwable cause) {
            super(cause.getMessage(), cause);
            this.folder = folder;
        }

        String folder() {
            return folder;
        }
    }
}
