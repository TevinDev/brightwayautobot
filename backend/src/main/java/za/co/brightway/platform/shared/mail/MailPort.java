package za.co.brightway.platform.shared.mail;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
/**
 * Outbound mail abstraction. MAIL_MODE=console logs the message (development and tests only).
 * MAIL_MODE=smtp sends it through the SMTP server configured with the standard SPRING_MAIL_* settings.
 */
public interface MailPort {
    void send(String to, String subject, String htmlBody);
    @Component
    @ConditionalOnProperty(name = "brightway.mail.mode", havingValue = "console", matchIfMissing = true)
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
    /**
     * Sends through SMTP. A failed send is logged and never thrown: a mail outage must not undo a sign-up,
     * an order or a payment that has already been saved.
     */
    @Component
    @ConditionalOnProperty(name = "brightway.mail.mode", havingValue = "smtp")
    class Smtp implements MailPort {
        private static final Logger log = LoggerFactory.getLogger(Smtp.class);
        private final JavaMailSender sender;
        private final String from;
        public Smtp(ObjectProvider<JavaMailSender> sender, @Value("${brightway.mail.from}") String from) {
            this.sender = sender.getIfAvailable();
            if (this.sender == null) {
                throw new IllegalStateException("MAIL_MODE=smtp needs SPRING_MAIL_HOST (and usually "
                        + "SPRING_MAIL_USERNAME and SPRING_MAIL_PASSWORD) to be set.");
            }
            this.from = from;
        }
        @Override
        public void send(String to, String subject, String htmlBody) {
            try {
                MimeMessage message = sender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
                helper.setFrom(from);
                helper.setTo(to);
                helper.setSubject(subject);
                helper.setText(toPlainText(htmlBody), htmlBody);
                sender.send(message);
            } catch (Exception e) {
                log.error("Could not send email to {} (subject: {}): {}", to, subject, e.toString());
            }
        }
        /** A readable plain-text version for mail clients that do not show HTML. */
        static String toPlainText(String html) {
            if (html == null) {
                return "";
            }
            return html.replaceAll("(?i)<br\\s*/?>|</p>|</tr>|</li>", "\n")
                    .replaceAll("(?i)</td>", "  ")
                    .replaceAll("<[^>]+>", "")
                    .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                    .replace("&quot;", "\"").replace("&#39;", "'")
                    .replaceAll("\n{3,}", "\n\n")
                    .trim();
        }
    }

    /**
     * Sends through Resend's HTTPS API. Use this where outbound SMTP is blocked (Railway Free, Trial and
     * Hobby plans). MAIL_MODE=resend with RESEND_API_KEY, and MAIL_FROM on a domain verified in Resend.
     * Like SMTP, a failed send is logged and never thrown.
     */
    @Component
    @ConditionalOnProperty(name = "brightway.mail.mode", havingValue = "resend")
    class Resend implements MailPort {
        private static final Logger log = LoggerFactory.getLogger(Resend.class);
        private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
                new com.fasterxml.jackson.databind.ObjectMapper();
        private final java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(5)).build();
        private final String apiKey;
        private final String from;
        private final String endpoint;

        public Resend(@Value("${brightway.mail.resend.api-key:}") String apiKey,
                      @Value("${brightway.mail.from}") String from,
                      @Value("${brightway.mail.resend.api-url:https://api.resend.com/emails}") String endpoint) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("MAIL_MODE=resend needs RESEND_API_KEY to be set.");
            }
            this.apiKey = apiKey;
            this.from = from;
            this.endpoint = endpoint;
        }

        @Override
        public void send(String to, String subject, String htmlBody) {
            try {
                java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
                payload.put("from", from);
                payload.put("to", java.util.List.of(to));
                payload.put("subject", subject);
                payload.put("html", htmlBody);
                payload.put("text", Smtp.toPlainText(htmlBody));
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(endpoint))
                        .timeout(java.time.Duration.ofSeconds(10))
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", "application/json")
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(payload)))
                        .build();
                java.net.http.HttpResponse<String> response =
                        http.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 300) {
                    log.error("Resend refused the email to {} (subject: {}): HTTP {} {}", to, subject,
                            response.statusCode(), response.body());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Sending email to {} (subject: {}) was interrupted", to, subject);
            } catch (Exception e) {
                log.error("Could not send email to {} (subject: {}): {}", to, subject, e.toString());
            }
        }
    }
}
