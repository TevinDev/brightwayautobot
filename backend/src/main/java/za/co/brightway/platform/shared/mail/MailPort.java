package za.co.brightway.platform.shared.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Outbound mail abstraction. SMTP implementation added when credentials exist. */
public interface MailPort {

    void send(String to, String subject, String htmlBody);

    @Component
    class Console implements MailPort {
        private static final Logger log = LoggerFactory.getLogger(Console.class);

        @Value("${spring.profiles.active:local}")
        private String profile;

        @Override
        public void send(String to, String subject, String htmlBody) {
            // Dev/test implementation: log instead of sending. Explicitly NOT a production sender.
            log.info("[MAIL mode=console profile={}] to={} subject={} body={}", profile, to, subject, htmlBody);
        }
    }
}
