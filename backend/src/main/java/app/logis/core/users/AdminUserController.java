package app.logis.core.users;

import app.logis.core.auth.LogisPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
class AdminUserController {

    private final UserAdminService service;

    AdminUserController(UserAdminService service) {
        this.service = service;
    }

    /** Returned view - without hashes, secrets or codes. */
    record UserView(Long id, String username, String displayName, String email, Role role, boolean enabled,
            boolean totpEnabled, Instant lastLoginAt, Instant createdAt, boolean invitationPending) {

        static UserView of(User u, java.util.Set<Long> pending) {
            return new UserView(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(), u.getRole(),
                    u.isEnabled(), u.isTotpEnabled(), u.getLastLoginAt(), u.getCreatedAt(), pending.contains(u.getId()));
        }
    }

    record CreateUserRequest(
            @NotBlank(message = "Bitte einen Benutzernamen angeben.")
            @Pattern(regexp = "[A-Za-z0-9._-]{3,64}",
                    message = "Benutzername: 3-64 Zeichen, nur Buchstaben, Ziffern, Punkt, Binde- und Unterstrich.")
            String username,
            @Size(max = 128, message = "Der Anzeigename darf hoechstens 128 Zeichen lang sein.") String displayName,
            String email,
            @NotNull(message = "Bitte eine Rolle waehlen.") Role role) {
    }

    record UpdateUserRequest(
            @Size(max = 128, message = "Der Anzeigename darf hoechstens 128 Zeichen lang sein.") String displayName,
            String email,
            Role role,
            Boolean enabled) {
    }

    @GetMapping
    List<UserView> list() {
        var pending = service.pendingInvitations();
        return service.list().stream().map(u -> UserView.of(u, pending)).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    UserView create(@Valid @RequestBody CreateUserRequest body) {
        return view(service.invite(body.username(), body.displayName(), body.email(), body.role()));
    }

    @PatchMapping("/{id}")
    UserView update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest body,
            @AuthenticationPrincipal LogisPrincipal principal) {
        return view(service.update(principal.userId(), id, body.displayName(), body.email(), body.role(), body.enabled()));
    }

    @PostMapping("/{id}/reset-password")
    UserView resetPassword(@PathVariable Long id) {
        return view(service.resetPassword(id));
    }

    @PostMapping("/{id}/resend-invitation")
    UserView resendInvitation(@PathVariable Long id) {
        return view(service.resendInvitation(id));
    }

    private UserView view(User user) {
        return UserView.of(user, service.pendingInvitations());
    }

    @PostMapping("/{id}/reset-totp")
    UserView resetTotp(@PathVariable Long id) {
        return view(service.resetTotp(id));
    }
}
