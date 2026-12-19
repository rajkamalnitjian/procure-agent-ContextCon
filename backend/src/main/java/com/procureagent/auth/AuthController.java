package com.procureagent.auth;

import com.procureagent.approval.AppUser;
import com.procureagent.approval.AppUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Sign in, sign up, and who am I. Sign-up creates a requester who reports to their cost center's manager. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    private final AppUserRepository users;
    private final SessionTokens tokens;
    private final GoogleTokens google;

    public AuthController(AppUserRepository users, SessionTokens tokens, GoogleTokens google) {
        this.users = users;
        this.tokens = tokens;
        this.google = google;
    }

    /** A Google ID token; costCenter is only needed the first time, to create the account. */
    public record GoogleLogin(@NotBlank String credential, @Pattern(regexp = "ENG|OPS") String costCenter) {}

    /** Public: tells the sign-in page whether to show the Google button. */
    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of("googleClientId", google.clientId());
    }

    /**
     * Sign in with Google. A known email signs straight in (Google has verified it). A new email gets 409
     * NEEDS_SIGNUP with the name and email, and the page asks for the team, then calls again with costCenter.
     */
    @PostMapping("/google")
    @Transactional
    public ResponseEntity<?> google(@Valid @RequestBody GoogleLogin in) {
        GoogleTokens.GoogleUser g;
        try {
            g = google.verify(in.credential());
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.UNAUTHORIZED, e.getMessage());
        }
        AppUser u = users.findByEmailIgnoreCase(g.email()).orElse(null);
        if (u == null) {
            if (in.costCenter() == null) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("status", 409,
                        "error", "NEEDS_SIGNUP", "email", g.email(), "name", g.name()));
            }
            u = newRequester(g.name(), g.email(), in.costCenter(), null);
        }
        return ResponseEntity.ok(new Session(tokens.issue(u.id), u));
    }

    public record Login(@NotBlank String email, @NotBlank String password) {}

    public record Signup(@NotBlank @Size(max = 120) String name,
                         @NotBlank @Email @Size(max = 200) String email,
                         @NotBlank @Size(min = 8, max = 72) String password,
                         @Pattern(regexp = "ENG|OPS") String costCenter) {}

    public record Session(String token, AppUser user) {}

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody Login in) {
        AppUser u = users.findByEmailIgnoreCase(in.email().trim()).orElse(null);
        // Same answer for an unknown email and a wrong password, so the form can't be used to find accounts.
        if (u == null || u.passwordHash == null || !BCRYPT.matches(in.password(), u.passwordHash)) {
            return error(HttpStatus.UNAUTHORIZED, "That email and password don't match. Try again.");
        }
        return ResponseEntity.ok(new Session(tokens.issue(u.id), u));
    }

    @PostMapping("/signup")
    @Transactional
    public ResponseEntity<?> signup(@Valid @RequestBody Signup in) {
        String email = in.email().trim().toLowerCase();
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            return error(HttpStatus.CONFLICT, "An account with this email already exists. Sign in instead.");
        }
        AppUser u = newRequester(in.name().trim(), email, in.costCenter(), BCRYPT.encode(in.password()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new Session(tokens.issue(u.id), u));
    }

    /** A requester who reports to the first manager of their cost center. Google-only users have no password. */
    private AppUser newRequester(String name, String email, String costCenter, String passwordHash) {
        AppUser u = new AppUser();
        u.name = name;
        u.email = email;
        u.role = Role.REQUESTER.name();
        u.costCenter = costCenter;
        u.managerId = users.findByRoleAndCostCenterOrderByIdAsc(Role.MANAGER.name(), costCenter)
                .stream().findFirst().map(m -> m.id).orElse(null);
        u.passwordHash = passwordHash;
        return users.save(u);
    }

    @GetMapping("/me")
    public AppUser me() {
        return users.findById(Auth.current().id()).orElseThrow();
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("status", status.value(), "error", message));
    }
}
