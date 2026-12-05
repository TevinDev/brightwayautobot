package za.co.brightway.platform.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.repo.UserRepository;

/**
 * Creates the first administrator from environment variables, once. The authenticator secret is
 * generated here and logged one time; scan it into an authenticator app and clear the log.
 * Further staff accounts are created by an administrator (not yet built) or directly in the database.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TotpService totp;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder, TotpService totp,
                          @Value("${brightway.admin-bootstrap.email:}") String email,
                          @Value("${brightway.admin-bootstrap.password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.totp = totp;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        if (password.length() < 12) {
            log.error("ADMIN_BOOTSTRAP_PASSWORD must be at least 12 characters. No administrator was created.");
            return;
        }
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        String secret = totp.newSecret();
        User admin = new User(email, null, "Platform Administrator", encoder.encode(password));
        admin.verifyEmail();
        admin.makeStaff(User.Role.ADMIN, totp.encrypt(secret));
        users.save(admin);
        log.warn("Administrator {} created. Add this to an authenticator app now (shown once): {}",
                email, totp.otpauthUri("Brightway", email, secret));
    }
}
