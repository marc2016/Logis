package app.logis.core.users;

import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Public API for modules: the own e-mail address and display name of the acting user, e.g. for a copy of a mail
 * they send (change utility-statement-mail) or to sign a mail text (change owner-use-request). Never used to look up
 * other users' data; {@link #isActive} only tells whether an account still exists and is enabled.
 */
@Service
@NamedInterface("users")
@Transactional(readOnly = true)
public class UserContacts {

    private final UserRepository users;

    UserContacts(UserRepository users) {
        this.users = users;
    }

    /** The address of the acting user, if they have one. */
    public Optional<String> ownEmail(Long actingUserId) {
        return users.findById(actingUserId).map(User::getEmail).filter(e -> !e.isBlank());
    }

    /** The display name of the acting user, for signing texts they send themselves. */
    public String ownDisplayName(Long actingUserId) {
        return users.findById(actingUserId).map(User::getDisplayName).orElse("");
    }

    /** Whether the user exists and is not disabled, e.g. before serving a secret link they created. */
    public boolean isActive(Long userId) {
        return users.findById(userId).filter(User::isEnabled).isPresent();
    }
}
