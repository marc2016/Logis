package app.logis.core.users;

import app.logis.core.auth.PasskeyService;
import app.logis.core.auth.RecoveryCodeService;
import app.logis.core.mail.EmailAddress;
import app.logis.core.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

/**
 * User management by admins (see spec user-management).
 */
@Service
@Transactional
class UserAdminService {

    static final String LAST_ADMIN = "Es muss mindestens ein aktiver Admin bestehen bleiben";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final RecoveryCodeService recoveryCodes;
    private final PasskeyService passkeys;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final PasswordLinks links;

    UserAdminService(UserRepository users, PasswordEncoder encoder, RecoveryCodeService recoveryCodes, PasskeyService passkeys, Clock clock,
            ApplicationEventPublisher events, PasswordLinks links) {
        this.links = links;
        this.passkeys = passkeys;
        this.users = users;
        this.encoder = encoder;
        this.recoveryCodes = recoveryCodes;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    List<User> list() {
        return users.findAllByOrderByUsernameAsc();
    }

    /** Users whose invitation is still open (change user-invitations). */
    @Transactional(readOnly = true)
    java.util.Set<Long> pendingInvitations() {
        return links.pendingInvitations();
    }

    /**
     * Creates the user without a usable password and mails a link to choose one (spec user-management, „Create
     * users“). A failed send rolls the user back.
     */
    User invite(String username, String displayName, String email, Role role) {
        var name = username.trim();
        var address = EmailAddress.require(email, EmailAddress.INVALID);
        if (users.existsByUsernameIgnoreCase(name)) {
            throw ApiException.conflict("Benutzername ist bereits vergeben");
        }
        links.requireMail();
        var display = displayName == null || displayName.isBlank() ? name : displayName.trim();
        var user = new User(name, display, role, encoder.encode(PasswordLinks.unusableSecret()), clock.instant());
        user.setEmail(address);
        users.saveAndFlush(user);
        links.send(user, PasswordLinks.Purpose.INVITE);
        events.publishEvent(new UserCreatedEvent(user.getId(), user.getDisplayName()));
        return user;
    }

    /** A new invitation link; only while the invitation is open. */
    User resendInvitation(Long id) {
        var user = load(id);
        if (!links.pendingInvitations().contains(id)) {
            throw ApiException.conflict("Die Einladung wurde bereits angenommen.");
        }
        links.send(user, PasswordLinks.Purpose.INVITE);
        return user;
    }

    User update(Long actingUserId, Long id, String displayName, String email, Role role, Boolean enabled) {
        var user = load(id);
        // An address set by an admin takes effect without confirmation.
        var address = email == null ? null : EmailAddress.require(email, EmailAddress.INVALID);
        if (enabled != null && !enabled && Objects.equals(actingUserId, id)) {
            throw ApiException.badRequest("Du kannst dein eigenes Konto nicht deaktivieren.");
        }
        boolean losesAdmin = user.getRole() == Role.ADMIN && user.isEnabled()
                && ((role != null && role != Role.ADMIN) || (enabled != null && !enabled));
        if (losesAdmin) {
            var activeAdmins = users.lockActiveAdmins();
            if (activeAdmins.size() <= 1) {
                throw ApiException.conflict(LAST_ADMIN);
            }
        }
        if (displayName != null && !displayName.isBlank()) {
            user.setDisplayName(displayName.trim());
        }
        if (role != null) {
            user.setRole(role);
        }
        if (address != null) {
            user.setEmail(address);
        }
        if (enabled != null && enabled != user.isEnabled()) {
            user.setEnabled(enabled);
            if (!enabled) {
                user.invalidateSessions();
            }
        }
        return user;
    }

    /** The old password stops working at once; the user chooses a new one through a mailed link. */
    User resetPassword(Long id) {
        var user = load(id);
        links.requireMail();
        user.setPasswordHash(encoder.encode(PasswordLinks.unusableSecret()));
        user.setPasswordChangeRequired(false);
        links.send(user, PasswordLinks.Purpose.RESET);
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        user.invalidateSessions();
        return user;
    }

    User resetTotp(Long id) {
        var user = load(id);
        user.setTotpSecretEnc(null);
        user.setTotpLastStep(null);
        recoveryCodes.deleteAll(user.getId());
        passkeys.deleteAll(user.getId());
        user.invalidateSessions();
        return user;
    }

    private User load(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("Benutzer nicht gefunden"));
    }
}
