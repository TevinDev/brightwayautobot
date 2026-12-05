package za.co.brightway.platform.enquiries.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.mail.MailPort;

/** Tells the owner about a new enquiry. Every visitor-supplied value is HTML-escaped. Failures never block the visitor. */
@Component
class EnquiryNotifications {

    private static final Logger log = LoggerFactory.getLogger(EnquiryNotifications.class);

    private final MailPort mail;
    private final AppProperties props;

    EnquiryNotifications(MailPort mail, AppProperties props) {
        this.mail = mail;
        this.props = props;
    }

    void newEnquiry(String to, String businessName, String name, String contact, String message) {
        if (to == null || to.isBlank()) {
            return;
        }
        String body = "<p>Someone sent you a message through your website.</p>"
                + "<p><strong>From:</strong> " + esc(name) + "<br>"
                + "<strong>How to reach them:</strong> " + esc(contact) + "</p>"
                + "<p>" + esc(message).replace("\n", "<br>") + "</p>"
                + "<p><a href=\"" + props.mail().baseUrl() + "/enquiries\">Open your messages</a></p>"
                + "<p>Reply to them directly using the details above.</p>";
        try {
            mail.send(to, "New message for " + businessName + " from " + name, body);
        } catch (RuntimeException e) {
            log.warn("Could not send enquiry email", e);
        }
    }

    static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}
