package app.logis.core.mail;

import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.ReceivedDateTerm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Predicate;

/** IMAP via Jakarta Mail; folders are opened read-only and bodies are read with PEEK, so nothing changes. */
@Component
class JakartaImapClient implements ImapClient {

    private static final Logger log = LoggerFactory.getLogger(JakartaImapClient.class);

    private static final int TIMEOUT_MS = 20_000;

    private final Clock clock;

    JakartaImapClient(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void test(Config config, Collection<String> folders) {
        try (var store = connect(config)) {
            for (var name : folders) {
                try {
                    var folder = store.getFolder(name);
                    folder.open(Folder.READ_ONLY);
                    folder.close(false);
                } catch (MessagingException e) {
                    throw new FolderException(name, e);
                }
            }
        } catch (MessagingException e) {
            throw new ImapException(e.getMessage(), e);
        }
    }

    @Override
    public List<FolderInfo> folders(Config config) {
        try (var store = connect(config)) {
            var found = new ArrayList<ListedFolder>();
            for (var folder : store.getDefaultFolder().list("*")) {
                var name = folder.getFullName();
                found.add(new ListedFolder(INBOX.equalsIgnoreCase(name) ? INBOX : name, folder.getSeparator(),
                        (folder.getType() & Folder.HOLDS_MESSAGES) != 0));
            }
            return tree(found);
        } catch (MessagingException e) {
            throw new ImapException(e.getMessage(), e);
        }
    }

    /** A folder as the server lists it, with the character that separates it from its subfolders. */
    record ListedFolder(String name, char separator, boolean selectable) {

        /** The full names of the folders above, outermost first. */
        private List<String> ancestors() {
            var result = new ArrayList<String>();
            // Without hierarchy the server reports no separator.
            for (int i = separator == 0 ? -1 : name.indexOf(separator); i >= 0; i = name.indexOf(separator, i + 1)) {
                result.add(name.substring(0, i));
            }
            return result;
        }

        private List<String> path() {
            var result = ancestors();
            result.add(name);
            return result;
        }
    }

    /** Parents before their subfolders, siblings by name, the inbox first. */
    static List<FolderInfo> tree(List<ListedFolder> found) {
        var byName = new TreeMap<String, ListedFolder>();
        found.forEach(folder -> byName.putIfAbsent(folder.name(), folder));
        return byName.values().stream().sorted(Comparator.comparing(ListedFolder::path, JakartaImapClient::compare))
                .map(folder -> {
                    var parents = folder.ancestors().stream().filter(byName::containsKey).toList();
                    var label = parents.isEmpty() ? folder.name()
                            : folder.name().substring(parents.getLast().length() + 1);
                    return new FolderInfo(folder.name(), label, parents.size(), folder.selectable());
                }).toList();
    }

    private static int compare(List<String> a, List<String> b) {
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) {
            var left = a.get(i);
            var right = b.get(i);
            if (!left.equals(right)) {
                if (left.equals(INBOX) || right.equals(INBOX)) {
                    return left.equals(INBOX) ? -1 : 1;
                }
                var byText = left.compareToIgnoreCase(right);
                return byText != 0 ? byText : left.compareTo(right);
            }
        }
        return Integer.compare(a.size(), b.size());
    }

    @Override
    public List<String> fetchSince(Config config, Map<String, LocalDate> sinceByFolder, Predicate<String> known,
            Listener listener) {
        try (var store = connect(config)) {
            // Counting first gives the progress one total for all folders.
            var counts = new LinkedHashMap<String, Integer>();
            var failed = new ArrayList<String>();
            for (var entry : sinceByFolder.entrySet()) {
                attempt(store, entry.getKey(), failed, folder -> counts.put(entry.getKey(),
                        search(folder, start(entry.getValue())).length));
            }
            listener.onTotal(counts.values().stream().mapToInt(Integer::intValue).sum());
            for (var entry : counts.entrySet()) {
                attempt(store, entry.getKey(), failed, folder -> read(folder, start(sinceByFolder.get(entry.getKey())),
                        entry.getValue(), known, listener));
            }
            return failed;
        } catch (MessagingException e) {
            throw new ImapException(e.getMessage(), e);
        }
    }

    private interface FolderAction {
        void run(Folder folder) throws MessagingException, IOException;
    }

    /** Opens the folder for the action and records it as failed if that does not work, unless the connection is lost. */
    private static void attempt(Store store, String name, List<String> failed, FolderAction action) {
        try {
            var folder = store.getFolder(name);
            folder.open(Folder.READ_ONLY);
            try {
                action.run(folder);
            } finally {
                if (folder.isOpen()) {
                    folder.close(false);
                }
            }
        } catch (MessagingException | IOException e) {
            if (!store.isConnected()) {
                throw new ImapException(e.getMessage(), e);
            }
            log.info("Reading a mail folder failed: {}", e.getMessage());
            failed.add(name);
        }
    }

    /** The day starts in the user's zone; the IMAP search is by date only, so the exact start is checked per mail. */
    private static Instant start(LocalDate since) {
        return since.atStartOfDay(MailService.ZONE).toInstant();
    }

    private static Message[] search(Folder folder, Instant since) throws MessagingException {
        return folder.search(new ReceivedDateTerm(ComparisonTerm.GE, Date.from(since)));
    }

    /** Reads the first {@code count} found mails; mails that arrived after counting are left to the next fetch. */
    private void read(Folder folder, Instant since, int count, Predicate<String> known, Listener listener)
            throws MessagingException, IOException {
        var messages = search(folder, since);
        for (int i = 0; i < Math.min(count, messages.length); i++) {
            var message = messages[i];
            var received = message.getReceivedDate() != null ? message.getReceivedDate() : message.getSentDate();
            if (received != null && received.toInstant().isBefore(since)) {
                listener.onSkipped();
                continue;
            }
            var ids = message.getHeader("Message-ID");
            var raw = new ByteArrayOutputStream();
            var messageId = ids != null && ids.length > 0 ? ids[0].trim() : null;
            if (messageId != null && known.test(messageId)) {
                listener.onSkipped();
                continue;
            }
            message.writeTo(raw);
            if (messageId == null) {
                // Without a Message-ID the content identifies the mail.
                messageId = "<sha256:" + sha256(raw.toByteArray()) + ">";
                if (known.test(messageId)) {
                    listener.onSkipped();
                    continue;
                }
            }
            listener.onMail(new FetchedMail(messageId, received == null ? clock.instant() : received.toInstant(),
                    raw.toByteArray()));
        }
    }

    private static Store connect(Config config) throws MessagingException {
        var protocol = config.useTls() ? "imaps" : "imap";
        var props = new Properties();
        props.setProperty("mail.store.protocol", protocol);
        props.setProperty("mail." + protocol + ".peek", "true");
        props.setProperty("mail." + protocol + ".connectiontimeout", String.valueOf(TIMEOUT_MS));
        props.setProperty("mail." + protocol + ".timeout", String.valueOf(TIMEOUT_MS));
        props.setProperty("mail.mime.allowutf8", "true");
        if (config.useTls()) {
            props.setProperty("mail.imaps.ssl.checkserveridentity", "true");
        }
        var store = Session.getInstance(props).getStore(protocol);
        store.connect(config.host(), config.port(), config.username(), config.password());
        return store;
    }

    private static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
