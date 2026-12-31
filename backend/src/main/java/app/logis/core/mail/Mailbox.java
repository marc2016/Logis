package app.logis.core.mail;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An IMAP mailbox of a user, who can share it with others; the password is stored encrypted. */
@Entity
@Table(name = "mailboxes", schema = "core")
class Mailbox {

    static final String SHARE_TYPE = "mailbox";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Who set the mailbox up; its mails are processed with their rights. */
    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private Long ownerUserId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String host;

    @Column(nullable = false)
    private int port;

    @Column(nullable = false)
    private String username;

    @Column(name = "password_enc", nullable = false)
    private String passwordEnc;

    /** The folders Logis fetches, each with its own time of the last poll. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mailbox_folders", schema = "core", joinColumns = @JoinColumn(name = "mailbox_id"))
    @OrderBy("name")
    private List<MailboxFolder> folders = new ArrayList<>();

    @Column(name = "use_tls", nullable = false)
    private boolean useTls;

    @Column(name = "cutoff_date", nullable = false)
    private LocalDate cutoffDate;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "last_poll_at")
    private Instant lastPollAt;

    @Column(name = "last_error")
    private String lastError;

    /** The owner allows admins to export pseudonymized copies of their mails. */
    @Column(name = "admin_export_allowed", nullable = false)
    private boolean adminExportAllowed;

    @Column(name = "admin_export_allowed_at")
    private Instant adminExportAllowedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Mailbox() {
    }

    Mailbox(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    Long getId() {
        return id;
    }

    String getName() {
        return name;
    }

    Long getOwnerUserId() {
        return ownerUserId;
    }

    String getHost() {
        return host;
    }

    int getPort() {
        return port;
    }

    String getUsername() {
        return username;
    }

    String getPasswordEnc() {
        return passwordEnc;
    }

    List<String> getFolders() {
        return folders.stream().map(MailboxFolder::name).toList();
    }

    /** Whether the settings lead to the same account, so that its folders are the ones known already. */
    boolean sameAccount(String host, String username) {
        return host.equalsIgnoreCase(this.host) && username.equals(this.username);
    }

    /**
     * Where a poll starts in each folder: at the cut-off date, or one day before the folder's last successful poll if
     * that is later. A newly chosen folder therefore starts at the cut-off date.
     */
    Map<String, LocalDate> pollStarts(ZoneId zone) {
        var starts = new LinkedHashMap<String, LocalDate>();
        for (var folder : folders) {
            var last = folder.lastPollAt() == null ? cutoffDate
                    : LocalDate.ofInstant(folder.lastPollAt(), zone).minusDays(1);
            starts.put(folder.name(), last.isAfter(cutoffDate) ? last : cutoffDate);
        }
        return starts;
    }

    boolean isUseTls() {
        return useTls;
    }

    LocalDate getCutoffDate() {
        return cutoffDate;
    }

    boolean isEnabled() {
        return enabled;
    }

    Instant getLastPollAt() {
        return lastPollAt;
    }

    String getLastError() {
        return lastError;
    }

    void apply(String name, String host, int port, String username, String passwordEnc, Collection<String> folders,
            boolean useTls, LocalDate cutoffDate, boolean enabled) {
        choose(folders, sameAccount(host, username));
        this.name = name;
        this.host = host;
        this.port = port;
        this.username = username;
        this.passwordEnc = passwordEnc;
        this.useTls = useTls;
        this.cutoffDate = cutoffDate;
        this.enabled = enabled;
    }

    /** Folders that stay chosen keep their time of the last poll, unless they belong to another account now. */
    private void choose(Collection<String> names, boolean sameAccount) {
        var known = new HashMap<String, MailboxFolder>();
        if (sameAccount) {
            folders.forEach(folder -> known.put(folder.name(), folder));
        }
        var chosen = names.stream().map(name -> known.getOrDefault(name, new MailboxFolder(name, null))).toList();
        folders.clear();
        folders.addAll(chosen);
    }

    /** Records a successful poll of these folders. */
    void foldersPolled(Collection<String> names, Instant at) {
        folders.replaceAll(folder -> names.contains(folder.name()) ? new MailboxFolder(folder.name(), at) : folder);
    }

    boolean isAdminExportAllowed() {
        return adminExportAllowed;
    }

    Instant getAdminExportAllowedAt() {
        return adminExportAllowedAt;
    }

    void allowAdminExport(boolean allowed, Instant now) {
        if (allowed != adminExportAllowed) {
            this.adminExportAllowed = allowed;
            this.adminExportAllowedAt = allowed ? now : null;
        }
    }

    void polled(Instant at, String error) {
        if (error == null) {
            this.lastPollAt = at;
        }
        this.lastError = error == null ? null : error.length() > 255 ? error.substring(0, 255) : error;
    }
}
