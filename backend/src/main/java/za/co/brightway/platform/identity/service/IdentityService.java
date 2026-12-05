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
import org.springframework.web.util.HtmlUtils;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.identity.auth.JwtService;
import za.co.brightway.platform.identity.auth.LoginAttempts;
import za.co.brightway.platform.identity.auth.TotpService;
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
    private final TotpService totp;
    private final LoginAttempts attempts;

    public IdentityService(UserRepository users, EmailTokenRepository emailTokens,
                            RefreshTokenRepository refreshTokens, PasswordEncoder encoder,
                            JwtService jwt, MailPort mail, AppProperties props,
                            TotpService totp, LoginAttempts attempts) {
        this.totp = totp;
        this.attempts = attempts;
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
    public User register(String email, String phone, String fullName, String password, String termsVersion) {
        String normalizedEmail = email.toLowerCase().trim();
        String normalizedPhone = Phone.normalise(phone);
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw ApiException.conflict("EMAIL_TAKEN", "This email is already registered. Try logging in instead.");
        }
        if (!PasswordPolicy.isAcceptable(password)) {
            throw ApiException.badRequest("WEAK_PASSWORD",
                    "Your password must be at least 10 characters.");
        }
        User newUser = new User(normalizedEmail, normalizedPhone, fullName, encoder.encode(password));
        newUser.acceptTerms(termsVersion);
        User user = users.save(newUser);
        issueEmailToken(user, EmailToken.Purpose.EMAIL_VERIFICATION, VERIFY_TTL);
        return user;
    }

    /** Sends a new confirmation link. Silent when the email is unknown or already confirmed (no account enumeration). */
    @Transactional
    public void resendVerification(String email) {
        users.findByEmailIgnoreCase(email == null ? "" : email.trim()).ifPresent(user -> {
            if (user.getStatus() == User.Status.PENDING_VERIFICATION) {
                issueEmailToken(user, EmailToken.Purpose.EMAIL_VERIFICATION, VERIFY_TTL);
            }
        });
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

    @Transactional(noRollbackFor = ApiException.class)
    public SessionTokens login(String email, String password, String totpCode) {
        String key = email == null ? "" : email.toLowerCase().trim();
        Instant now = Instant.now();
        attempts.ensureNotLocked(key, now);
        User user = users.findByEmailIgnoreCase(key).orElse(null);
        if (user == null || !encoder.matches(password, user.getPasswordHash())) {
            attempts.failure(key, now);
            throw ApiException.unauthorized("Email or password is incorrect.");
        }
        // Staff need the 6-digit code as well (unless STAFF_TWO_FACTOR=false), and so do customers who turned on
        // two-step sign-in. Staff always hold a secret, so their own setting decides.
        boolean needsCode = user.isStaff() ? props.security().staffTwoFactor() : user.isTwoFactorEnabled();
        if (needsCode) {
            if (user.getTotpSecret() == null) {
                throw ApiException.unauthorized("This staff account isn't ready for sign-in yet. Please ask an administrator.");
            }
            if (totpCode == null || totpCode.isBlank()) {
                throw ApiException.unauthorized("TOTP_REQUIRED", "Enter the 6-digit code from your authenticator app.");
            }
            if (!totp.verify(totp.decrypt(user.getTotpSecret()), totpCode, now)) {
                attempts.failure(key, now);
                throw ApiException.unauthorized("TOTP_INVALID", "That code is not right. Enter the current 6-digit code from your authenticator app.");
            }
        }
        attempts.success(key);
        if (user.getStatus() == User.Status.SUSPENDED) {
            throw ApiException.unauthorized("This account is suspended. Please contact support.");
        }
        if (user.getStatus() != User.Status.ACTIVE) {
            if (!props.security().requireEmailVerification()) {
                // Dev-only bypass (REQUIRE_EMAIL_VERIFICATION=false): treat login as verification.
                user.verifyEmail();
            } else {
                throw ApiException.unauthorized("EMAIL_NOT_VERIFIED", "Please verify your email first. Check your inbox for our link.");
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

    // ---- account settings (signed in) ----

    /** Wrong passwords here answer 400, not 401: a 401 would make the app sign the person out. */
    private void requireCurrentPassword(User user, String password) {
        String key = "account:" + user.getId();
        Instant now = Instant.now();
        attempts.ensureNotLocked(key, now);
        if (password == null || !encoder.matches(password, user.getPasswordHash())) {
            attempts.failure(key, now);
            throw ApiException.badRequest("WRONG_PASSWORD", "Your current password is not right.");
        }
        attempts.success(key);
    }

    @Transactional
    public User updateProfile(UUID userId, String fullName, String phone) {
        User user = requireUser(userId);
        String name = fullName == null ? "" : fullName.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (name.length() < 2 || name.length() > 120) {
            throw ApiException.badRequest("INVALID_NAME", "Please enter your name (2 to 120 characters).");
        }
        String cleanPhone = phone == null || phone.isBlank() ? null : Phone.normalise(phone);
        user.updateProfile(name, cleanPhone);
        return users.save(user);
    }

    /** Changes the password, signs out every other session and returns a fresh session for this one. */
    @Transactional(noRollbackFor = ApiException.class)
    public SessionTokens changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = requireUser(userId);
        requireCurrentPassword(user, currentPassword);
        if (!PasswordPolicy.isAcceptable(newPassword)) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Your password must be at least 10 characters.");
        }
        if (encoder.matches(newPassword, user.getPasswordHash())) {
            throw ApiException.badRequest("SAME_PASSWORD", "Choose a password that is different from your current one.");
        }
        user.updatePassword(encoder.encode(newPassword));
        users.save(user);
        refreshTokens.findByUserId(user.getId()).forEach(t -> {
            t.revoke();
            refreshTokens.save(t);
        });
        mail.send(user.getEmail(), "Your password was changed",
                "<p>Hi " + HtmlUtils.htmlEscape(user.getFullName()) + ",</p>"
                        + "<p>The password for your Brightway account was just changed and other devices were signed out.</p>"
                        + "<p>If this was not you, reset your password now: <a href=\"" + props.mail().baseUrl()
                        + "/forgot-password\">reset my password</a>.</p>");
        String access = jwt.issueAccessToken(user.getId(), user.getEmail());
        IssuedRefresh refresh = issueRefresh(user.getId(), UUID.randomUUID());
        return new SessionTokens(access, refresh.raw(), refreshSeconds());
    }

    /** Sends a confirmation link to the new address. The old address keeps working until the link is opened. */
    @Transactional(noRollbackFor = ApiException.class)
    public User requestEmailChange(UUID userId, String newEmail, String currentPassword) {
        User user = requireUser(userId);
        requireCurrentPassword(user, currentPassword);
        String email = newEmail == null ? "" : newEmail.toLowerCase().trim();
        if (email.length() > 255 || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw ApiException.badRequest("INVALID_EMAIL", "Enter a valid email address.");
        }
        if (email.equals(user.getEmail())) {
            throw ApiException.badRequest("SAME_EMAIL", "That is already your email address.");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "Another account already uses that email address.");
        }
        user.requestEmailChange(email);
        users.save(user);
        retireEmailChangeLinks(user.getId()); // an older link must never confirm this new address
        String raw = randomToken();
        emailTokens.save(new EmailToken(user.getId(), hash(raw), EmailToken.Purpose.EMAIL_CHANGE,
                Instant.now().plus(VERIFY_TTL)));
        String link = props.mail().baseUrl() + "/account/confirm-email?token=" + raw;
        mail.send(email, "Confirm your new email address",
                "<p>Hi " + HtmlUtils.htmlEscape(user.getFullName()) + ",</p>"
                        + "<p><a href=\"" + link + "\">Confirm this as your Brightway email address</a></p>"
                        + "<p>This link expires in 24 hours. Until then, keep signing in with your current email.</p>");
        mail.send(user.getEmail(), "Your email address is being changed",
                "<p>Hi " + HtmlUtils.htmlEscape(user.getFullName()) + ",</p>"
                        + "<p>Someone signed in to your Brightway account asked to change its email to "
                        + HtmlUtils.htmlEscape(email) + ". Nothing changes until that address is confirmed.</p>"
                        + "<p>If this was not you, change your password now.</p>");
        return user;
    }

    @Transactional
    public User cancelEmailChange(UUID userId) {
        User user = requireUser(userId);
        user.clearPendingEmail();
        retireEmailChangeLinks(user.getId());
        return users.save(user);
    }

    /** Opened from the link in the new inbox; works whether or not the person is signed in. */
    @Transactional
    public void confirmEmailChange(String rawToken) {
        EmailToken token = emailTokens.findByTokenHash(hash(rawToken == null ? "" : rawToken))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid."));
        if (!token.isUsable() || token.getPurpose() != EmailToken.Purpose.EMAIL_CHANGE) {
            throw ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid.");
        }
        User user = users.findById(token.getUserId())
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid."));
        String pending = user.getPendingEmail();
        if (pending == null) {
            throw ApiException.badRequest("INVALID_TOKEN", "This link is no longer valid.");
        }
        if (users.existsByEmailIgnoreCase(pending)) {
            throw ApiException.conflict("EMAIL_TAKEN", "Another account already uses that email address.");
        }
        token.markUsed();
        String old = user.getEmail();
        user.confirmEmailChange();
        users.save(user);
        mail.send(old, "Your email address was changed",
                "<p>Your Brightway account now uses " + HtmlUtils.htmlEscape(pending)
                        + ". If this was not you, contact support straight away.</p>");
    }

    private void retireEmailChangeLinks(UUID userId) {
        emailTokens.findByUserIdAndPurposeAndUsedAtIsNull(userId, EmailToken.Purpose.EMAIL_CHANGE).forEach(t -> {
            t.markUsed();
            emailTokens.save(t);
        });
    }

    public record TwoFactorSetup(String secret, String otpauthUri) {
    }

    /** Step 1 of turning on two-step sign-in: a new secret for the authenticator app. */
    @Transactional(noRollbackFor = ApiException.class)
    public TwoFactorSetup startTwoFactor(UUID userId, String currentPassword) {
        User user = requireUser(userId);
        requireCurrentPassword(user, currentPassword);
        if (user.isTwoFactorEnabled()) {
            throw ApiException.badRequest("TWO_FACTOR_ON", "Two-step sign-in is already on.");
        }
        String secret = totp.newSecret();
        user.startTwoFactorSetup(totp.encrypt(secret));
        users.save(user);
        return new TwoFactorSetup(secret, totp.otpauthUri("Brightway", user.getEmail(), secret));
    }

    /** Step 2: the first code from the app proves it is set up. */
    @Transactional
    public User enableTwoFactor(UUID userId, String code) {
        User user = requireUser(userId);
        if (user.getTotpPending() == null) {
            throw ApiException.badRequest("NO_SETUP", "Start the setup again.");
        }
        if (!totp.verify(totp.decrypt(user.getTotpPending()), code == null ? "" : code.trim(), Instant.now())) {
            throw ApiException.badRequest("TOTP_INVALID", "That code is not right. Enter the current 6-digit code from the app.");
        }
        user.enableTwoFactor();
        return users.save(user);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public User disableTwoFactor(UUID userId, String currentPassword, String code) {
        User user = requireUser(userId);
        if (user.isStaff()) {
            throw ApiException.badRequest("TWO_FACTOR_REQUIRED", "Brightway team accounts must keep two-step sign-in.");
        }
        requireCurrentPassword(user, currentPassword);
        if (!user.isTwoFactorEnabled()) {
            return user;
        }
        if (!totp.verify(totp.decrypt(user.getTotpSecret()), code == null ? "" : code.trim(), Instant.now())) {
            throw ApiException.badRequest("TOTP_INVALID", "That code is not right. Enter the current 6-digit code from the app.");
        }
        user.disableTwoFactor();
        return users.save(user);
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
                "<p>Hi " + HtmlUtils.htmlEscape(user.getFullName()) + ",</p><p><a href=\"" + link + "\">" + heading + "</a></p>"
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
