package za.co.brightway.platform.identity.web;

import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.service.IdentityService;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.web.CurrentUser;

/** The signed-in person's own account settings: name and phone, email, password and two-step sign-in. */
@RestController
@RequestMapping("/api/v1/account")
public class AccountController {

    public record ProfileRequest(String fullName, String phone) {
    }

    public record PasswordRequest(String currentPassword, String newPassword) {
    }

    public record EmailRequest(String newEmail, String currentPassword) {
    }

    public record PasswordOnly(String currentPassword) {
    }

    public record CodeRequest(String code) {
    }

    public record DisableRequest(String currentPassword, String code) {
    }

    private final IdentityService identity;
    private final boolean staffTwoFactor;
    private final boolean secureCookie;

    public AccountController(IdentityService identity, AppProperties props) {
        this.identity = identity;
        this.secureCookie = props.security().cookieSecure();
        this.staffTwoFactor = props.security().staffTwoFactor();
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> get() {
        return view(identity.requireUser(CurrentUser.get()));
    }

    @PutMapping("/profile")
    public ResponseEntity<Map<String, Object>> profile(@RequestBody ProfileRequest r) {
        return view(identity.updateProfile(CurrentUser.get(), r.fullName(), r.phone()));
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, Object>> password(@RequestBody PasswordRequest r, HttpServletResponse response) {
        var tokens = identity.changePassword(CurrentUser.get(), r.currentPassword(), r.newPassword());
        AuthController.writeRefreshCookie(response, tokens.refreshToken(), tokens.refreshExpiresInSeconds(), secureCookie);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", tokens.accessToken());
        body.put("message", "Your password is changed. Other devices have been signed out.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/email")
    public ResponseEntity<Map<String, Object>> email(@RequestBody EmailRequest r) {
        return view(identity.requestEmailChange(CurrentUser.get(), r.newEmail(), r.currentPassword()));
    }

    @DeleteMapping("/email")
    public ResponseEntity<Map<String, Object>> cancelEmail() {
        return view(identity.cancelEmailChange(CurrentUser.get()));
    }

    @PostMapping("/two-factor/setup")
    public ResponseEntity<Map<String, Object>> setup(@RequestBody PasswordOnly r) {
        var s = identity.startTwoFactor(CurrentUser.get(), r.currentPassword());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("secret", s.secret());
        body.put("otpauthUri", s.otpauthUri());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/two-factor/enable")
    public ResponseEntity<Map<String, Object>> enable(@RequestBody CodeRequest r) {
        return view(identity.enableTwoFactor(CurrentUser.get(), r.code()));
    }

    @PostMapping("/two-factor/disable")
    public ResponseEntity<Map<String, Object>> disable(@RequestBody DisableRequest r) {
        return view(identity.disableTwoFactor(CurrentUser.get(), r.currentPassword(), r.code()));
    }

    private ResponseEntity<Map<String, Object>> view(User u) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", u.getEmail());
        body.put("pendingEmail", u.getPendingEmail());
        body.put("fullName", u.getFullName());
        body.put("phone", u.getPhone());
        body.put("role", u.getRole().name());
        body.put("twoFactorEnabled", u.isTwoFactorEnabled());
        body.put("twoFactorRequired", u.isStaff() && staffTwoFactor);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
