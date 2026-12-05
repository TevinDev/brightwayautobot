package za.co.brightway.platform.support.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.mail.MailPort;

/** Emails about support requests. Every customer-supplied value is HTML-escaped. A failed email never blocks the request. */
@Component
class SupportNotifications {

    private static final Logger log = LoggerFactory.getLogger(SupportNotifications.class);

    private final MailPort mail;
    private final AppProperties props;

    SupportNotifications(MailPort mail, AppProperties props) {
        this.mail = mail;
        this.props = props;
    }

    /** Tells the Brightway team a customer wrote in. Does nothing when SUPPORT_EMAIL is not set. */
    void toTeam(String subject, String businessName, String customerEmail, String message, boolean isNew) {
        String to = props.mail().supportEmail();
        if (to == null || to.isBlank()) {
            return;
        }
        String body = "<p>" + (isNew ? "A customer opened a support request." : "A customer replied.") + "</p>"
                + "<p><strong>Website:</strong> " + esc(businessName) + "<br>"
                + "<strong>Customer:</strong> " + esc(customerEmail) + "</p>"
                + "<p>" + esc(message).replace("\n", "<br>") + "</p>"
                + "<p><a href=\"" + props.mail().baseUrl() + "/admin\">Open the admin area</a></p>";
        send(to, (isNew ? "New support request: " : "Customer replied: ") + subject, body);
    }

    /** Tells the customer the team replied. */
    void toCustomer(String to, String subject, String message) {
        if (to == null || to.isBlank()) {
            return;
        }
        String body = "<p>The Brightway team replied to your support request.</p>"
                + "<p>" + esc(message).replace("\n", "<br>") + "</p>"
                + "<p><a href=\"" + props.mail().baseUrl() + "/support\">Open your support requests</a> to reply.</p>";
        send(to, "Re: " + subject, body);
    }

    private void send(String to, String subject, String body) {
        try {
            mail.send(to, subject, body);
        } catch (RuntimeException e) {
            log.warn("Could not send support email", e);
        }
    }

    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}
