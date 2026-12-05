package za.co.brightway.platform.identity.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.identity.service.IdentityService;
import za.co.brightway.platform.shared.config.AppProperties;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "bw_refresh";
    private final IdentityService identity;
    private final boolean secureCookie;
    public AuthController(IdentityService identity, AppProperties props) {
        this.identity = identity;
        this.secureCookie = props.security().cookieSecure();
    }



    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password, String totpCode) {
    }

    public record TokenRequest(@NotBlank String token) {
    }

    public record ResetRequest(@NotBlank String token, @NotBlank String newPassword) {
    }

    public record EmailRequest(@Email @NotBlank String email) {
    }

    public record AuthResponse(String accessToken, long refreshExpiresInSeconds, Map<String, Object> user) {
    }

    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, String>> verifyEmail(@RequestBody TokenRequest request) {
        identity.verifyEmail(request.token());
        return ResponseEntity.ok(Map.of("message", "Your email is confirmed. You can log in now."));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request, HttpServletResponse response) {
        var tokens = identity.login(request.email(), request.password(), request.totpCode());
        setRefreshCookie(response, tokens.refreshToken(), tokens.refreshExpiresInSeconds());
        return ResponseEntity.ok(new AuthResponse(tokens.accessToken(), tokens.refreshExpiresInSeconds(),
                Map.of("email", "hidden")));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@CookieValue(value = REFRESH_COOKIE, required = false) String cookieToken,
                                                HttpServletRequest request,
                                                HttpServletResponse response) {
        String raw = cookieToken != null ? cookieToken : bearerOrJson(request);
        if (raw == null || raw.isBlank()) {
            return ResponseEntity.status(401).build();
        }
        var tokens = identity.refresh(raw);
        setRefreshCookie(response, tokens.refreshToken(), tokens.refreshExpiresInSeconds());
        return ResponseEntity.ok(new AuthResponse(tokens.accessToken(), tokens.refreshExpiresInSeconds(),
                Map.of("email", "hidden")));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(value = REFRESH_COOKIE, required = false) String cookieToken,
                                        HttpServletResponse response) {
        if (cookieToken != null) {
            identity.logout(cookieToken);
        }
        clearRefreshCookie(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@RequestBody EmailRequest request) {
        identity.requestPasswordReset(request.email());
        return ResponseEntity.ok(Map.of("message",
                "If that email is registered, we've sent you a reset link."));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, String>> resendVerification(@RequestBody EmailRequest request) {
        identity.resendVerification(request.email());
        return ResponseEntity.ok(Map.of("message",
                "If that email is waiting to be confirmed, we've sent a new link."));
    }
    /** Opened from the link sent to a new email address. Public so it works on a phone that is not signed in. */
    @PostMapping("/confirm-email-change")
    public ResponseEntity<Map<String, String>> confirmEmailChange(@RequestBody TokenRequest request) {
        identity.confirmEmailChange(request.token());
        return ResponseEntity.ok(Map.of("message", "Your new email address is confirmed. Use it the next time you log in."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@RequestBody ResetRequest request) {
        identity.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Your password is updated. You can log in now."));
    }

    private String bearerOrJson(HttpServletRequest request) {
        String header = request.getHeader("X-Refresh-Token");
        return header;
    }

    private void setRefreshCookie(HttpServletResponse response, String raw, long maxAgeSeconds) {
        writeRefreshCookie(response, raw, maxAgeSeconds, secureCookie);
    }

    /** Shared with AccountController, which issues a new session after a password change. */
    static void writeRefreshCookie(HttpServletResponse response, String raw, long maxAgeSeconds, boolean secure) {
        Cookie cookie = new Cookie(REFRESH_COOKIE, raw);
        cookie.setHttpOnly(true);
        cookie.setSecure(secure); // COOKIE_SECURE=true once the site is served over HTTPS
        cookie.setAttribute("SameSite", "Strict");
        cookie.setPath("/api/v1/auth");
        cookie.setMaxAge((int) maxAgeSeconds);
        response.addCookie(cookie);
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(REFRESH_COOKIE, "");
        cookie.setHttpOnly(true);
        cookie.setSecure(secureCookie);
        cookie.setAttribute("SameSite", "Strict");
        cookie.setPath("/api/v1/auth");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }
}
