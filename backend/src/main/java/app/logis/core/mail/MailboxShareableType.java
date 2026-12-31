package app.logis.core.mail;

import app.logis.core.sharing.ShareRole;
import app.logis.core.sharing.ShareableType;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;

/**
 * Mailboxes are shared for reading or editing only. Whoever set the mailbox up stays its single owner: mails are
 * processed with their rights, and only they handle the connection data (design D2 of mail-multiple-mailboxes).
 */
@Component
class MailboxShareableType implements ShareableType {

    @Override
    public String type() {
        return Mailbox.SHARE_TYPE;
    }

    @Override
    public Set<ShareRole> allowedRoles() {
        return EnumSet.of(ShareRole.VIEWER, ShareRole.EDITOR);
    }

    @Override
    public String roleNotAllowed() {
        return "Für Postfächer gibt es nur die Rollen Lesen und Bearbeiten";
    }
}
