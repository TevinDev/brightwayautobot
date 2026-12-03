package za.co.brightway.platform.identity.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.identity.auth.JwtService;
import za.co.brightway.platform.identity.auth.SessionTokens;
import za.co.brightway.platform.identity.domain.EmailToken;
import za.co.brightway.platform.identity.domain.RefreshToken;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.repo.EmailTokenRepository;
import za.co.brightway.platform.identity.repo.RefreshTokenRepository;
import za.co.brightway.platform.identity.repo.UserRepository;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.mail.MailPort;

@Service
public class IdentityService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration VERIFY_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofMinutes(30);

    private final UserRepository users;
    private final EmailTokenRepository emailTokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final MailPort mail;
    private final AppProperties props;

    public IdentityService(UserRepository users, EmailTokenRepository emailTokens,
                            RefreshTokenRepository refreshTokens, PasswordEncoder encoder,
                            JwtService jwt, MailPort mail, AppProperties props) {
        this.users = users;
        this.emailTokens = emailTokens;
        this.refreshTokens = refreshTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.mail = mail;
        this.props = props;
    }

    // ---- registration / verification ----

    @Transactional
    public User register(String email, String phone, String fullName, String password) {
        String normalizedEmail = email.toLowerCase().trim();
        String normalizedPhone = Phone.normalise(phone);
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw ApiException.conflict("EMAIL_TAKEN", "This email is already registered. Try logging in instead.");
        }
        if (!PasswordPolicy.isAcceptable(password)) {
            throw ApiException.badRequest("WEAK_PASSWORD",
                    "Your password must be at least 10 characters.");
        }
        User user = users.save(new User(normalizedEmail, normalizedPhone, fullName, encoder.encode(password)));
        issueEmailToken(user, EmailToken.Purpose.EMAIL_VERIFICATION, VERIFY_TTL);
        return user;
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        EmailToken token = emailTokens.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid."));
        if (!token.isUsable() || token.getPurpose() != EmailToken.Purpose.EMAIL_VERIFICATION) {
            throw ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid.");
        }
        token.markUsed();
        users.findById(token.getUserId())
                .orElseThrow(() -> ApiException.notFound("Account not found."))
                .verifyEmail();
    }

    // ---- login / sessions ----

    @Transactional
    public SessionTokens login(String email, String password) {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.unauthorized("Email or password is incorrect."));
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw ApiException.unauthorized("Email or password is incorrect.");
        }
        if (user.getStatus() == User.Status.SUSPENDED) {
            throw ApiException.unauthorized("This account is suspended. Please contact support.");
        }
        if (user.getStatus() != User.Status.ACTIVE) {
            if (!props.security().requireEmailVerification()) {
                // Dev-only bypass (REQUIRE_EMAIL_VERIFICATION=false): treat login as verification.
                user.verifyEmail();
            } else {
                throw ApiException.unauthorized("Please verify your email first. Check your inbox for our link.");
            }
        }
        String access = jwt.issueAccessToken(user.getId(), user.getEmail());
        IssuedRefresh refresh = issueRefresh(user.getId(), UUID.randomUUID());
        return new SessionTokens(access, refresh.raw(), refreshSeconds());
    }

    /** Issues a fresh access token and rotates the refresh token (reuse detection revokes family). */
    @Transactional
    public SessionTokens refresh(String rawRefresh) {
        RefreshToken stored = refreshTokens.findByTokenHash(hash(rawRefresh))
                .orElseThrow(() -> ApiException.unauthorized("Please log in again."));
        if (!stored.isUsable()) {
            // possible reuse/theft: revoke the whole family
            refreshTokens.findByFamilyId(stored.getFamilyId()).forEach(t -> {
                t.revoke();
                refreshTokens.save(t);
            });
            throw ApiException.unauthorized("Please log in again.");
        }
        User user = users.findById(stored.getUserId())
                .orElseThrow(() -> ApiException.unauthorized("Please log in again."));
        if (user.getStatus() != User.Status.ACTIVE) {
            throw ApiException.unauthorized("Please log in again.");
        }
        stored.revoke();
        refreshTokens.save(stored);
        IssuedRefresh next = issueRefresh(user.getId(), stored.getFamilyId());
        String access = jwt.issueAccessToken(user.getId(), user.getEmail());
        return new SessionTokens(access, next.raw(), refreshSeconds());
    }

    @Transactional
    public void logout(String rawRefresh) {
        refreshTokens.findByTokenHash(hash(rawRefresh)).ifPresent(t -> {
            t.revoke();
            refreshTokens.save(t);
        });
    }

    // ---- password reset ----

    @Transactional
    public void requestPasswordReset(String email) {
        users.findByEmailIgnoreCase(email).ifPresent(user ->
                issueEmailToken(user, EmailToken.Purpose.PASSWORD_RESET, RESET_TTL));
        // always silent: no account enumeration
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        if (!PasswordPolicy.isAcceptable(newPassword)) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Your password must be at least 10 characters.");
        }
        EmailToken token = emailTokens.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid."));
        if (!token.isUsable() || token.getPurpose() != EmailToken.Purpose.PASSWORD_RESET) {
            throw ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid.");
        }
        token.markUsed();
        User user = users.findById(token.getUserId())
                .orElseThrow(() -> ApiException.notFound("Account not found."));
        user.updatePassword(encoder.encode(newPassword));
        refreshTokens.findByUserId(user.getId()).forEach(t -> {
            t.revoke();
            refreshTokens.save(t);
        });
    }

    public User requireUser(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("Account not found."));
    }

    // ---- helpers ----

    private IssuedRefresh issueRefresh(UUID userId, UUID familyId) {
        String raw = randomToken();
        RefreshToken token = refreshTokens.save(new RefreshToken(userId, hash(raw), familyId,
                Instant.now().plus(Duration.ofDays(props.security().refreshTokenDays()))));
        return new IssuedRefresh(token, raw);
    }

    private record IssuedRefresh(RefreshToken entity, String raw) {
    }

    private void issueEmailToken(User user, EmailToken.Purpose purpose, Duration ttl) {
        String raw = randomToken();
        emailTokens.save(new EmailToken(user.getId(), hash(raw), purpose, Instant.now().plus(ttl)));
        String heading = purpose == EmailToken.Purpose.EMAIL_VERIFICATION ? "Confirm your email" : "Reset your password";
        String path = purpose == EmailToken.Purpose.EMAIL_VERIFICATION
                ? "/verify-email?token=" + raw
                : "/reset-password?token=" + raw;
        String link = props.mail().baseUrl() + path;
        mail.send(user.getEmail(), heading,
                "<p>Hi " + user.getFullName() + ",</p><p><a href=\"" + link + "\">" + heading + "</a></p>"
                        + "<p>This link expires in " + (purpose == EmailToken.Purpose.EMAIL_VERIFICATION ? "24 hours" : "30 minutes") + ".</p>");
    }

    private long refreshSeconds() {
        return Duration.ofDays(props.security().refreshTokenDays()).toSeconds();
    }

    static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** SA mobile number normalisation to E.164 (+27...). */
    static final class Phone {
        static String normalise(String input) {
            if (input == null) {
                return null;
            }
            String digits = input.replaceAll("[^0-9+]", "").trim();
            if (digits.startsWith("0") && digits.length() == 10) {
                digits = "+27" + digits.substring(1);
            } else if (digits.startsWith("27") && digits.length() == 11) {
                digits = "+" + digits;
            } else if (!digits.startsWith("+") && digits.length() == 9 && digits.startsWith("7")) {
                digits = "+27" + digits;
            }
            if (!digits.matches("\\+27\\d{9}")) {
                throw ApiException.badRequest("INVALID_PHONE",
                        "Enter a valid South African cellphone number, e.g. 072 123 4567.");
            }
            return digits;
        }
    }

    static final class PasswordPolicy {
        static boolean isAcceptable(String password) {
            return password != null && password.length() >= 10;
        }
    }
}
