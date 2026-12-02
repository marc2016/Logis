package app.logis.core.users;

import app.logis.core.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The page „Passwort festlegen“ without signing in (spec authentication, „Choose a password through a link“;
 * design D3 of user-invitations).
 */
@RestController
@RequestMapping("/api/auth/password-link/{token}")
class PasswordLinkController {

    record LinkView(String username, PasswordLinks.Purpose purpose) {
    }

    record PasswordRequest(String password) {
    }

    private final PasswordLinks links;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    PasswordLinkController(PasswordLinks links, UserRepository users, PasswordEncoder encoder) {
        this.links = links;
        this.users = users;
        this.encoder = encoder;
    }

    @GetMapping
    @Transactional(readOnly = true)
    LinkView get(@PathVariable String token) {
        var open = require(token);
        return new LinkView(users.findById(open.userId()).orElseThrow().getUsername(), open.purpose());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void choose(@PathVariable String token, @RequestBody PasswordRequest body) {
        var open = require(token);
        PasswordPolicy.requireValid(body.password());
        var user = users.findById(open.userId()).orElseThrow();
        user.setPasswordHash(encoder.encode(body.password()));
        user.setPasswordChangeRequired(false);
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        user.invalidateSessions();
        links.markUsed(open.linkId());
    }

    /** 410 for an unknown, used or expired link and for a disabled user. */
    private PasswordLinks.Open require(String token) {
        var open = links.open(token).orElseThrow(PasswordLinkController::gone);
        if (users.findById(open.userId()).filter(User::isEnabled).isEmpty()) {
            throw gone();
        }
        return open;
    }

    private static ApiException gone() {
        return new ApiException(HttpStatus.GONE, PasswordLinks.INVALID);
    }
}
