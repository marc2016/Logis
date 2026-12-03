package app.logis.core.users;

import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Public API for modules: the own e-mail address of the acting user, e.g. for a copy of a mail they send (change
 * utility-statement-mail). Never used to look up other users.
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
}
