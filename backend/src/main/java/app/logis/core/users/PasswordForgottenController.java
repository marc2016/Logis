package app.logis.core.users;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;

/**
 * „Passwort vergessen?“ (spec authentication, „Forgotten password“; design D2 of password-forgotten). The answer is
 * always the same and does not wait for a mail.
 */
@RestController
class PasswordForgottenController {

    record ForgottenRequest(String login) {
    }

    private final UserRepository users;
    private final PasswordLinks links;

    PasswordForgottenController(UserRepository users, PasswordLinks links) {
        this.users = users;
        this.links = links;
    }

    @PostMapping("/api/auth/password-forgotten")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void forgotten(@RequestBody ForgottenRequest body) {
        var login = body.login() == null ? "" : body.login().trim();
        if (login.isEmpty() || login.length() > 254) {
            return;
        }
        var found = new LinkedHashMap<Long, User>();
        users.findByUsernameIgnoreCase(login).ifPresent(u -> found.put(u.getId(), u));
        if (login.contains("@")) {
            users.findByEmailIgnoreCase(login).forEach(u -> found.putIfAbsent(u.getId(), u));
        }
        var pending = links.pendingInvitations();
        found.values().stream()
                .filter(User::isEnabled)
                .filter(u -> !pending.contains(u.getId()))
                .forEach(links::sendForgotten);
    }
}
