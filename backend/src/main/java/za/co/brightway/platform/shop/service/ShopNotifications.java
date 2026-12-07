package za.co.brightway.platform.shop.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import za.co.brightway.platform.shared.config.AppProperties;
import za.co.brightway.platform.shared.mail.MailPort;
import za.co.brightway.platform.shop.domain.OrderItem;
import za.co.brightway.platform.shop.domain.ShopOrder;

/** Emails about orders and bank details. Every value from a user is HTML-escaped. Failures never block an order. */
@Component
class ShopNotifications {

    private static final Logger log = LoggerFactory.getLogger(ShopNotifications.class);

    private final MailPort mail;
    private final AppProperties props;

    ShopNotifications(MailPort mail, AppProperties props) {
        this.mail = mail;
        this.props = props;
    }

    void newOrderToOwner(String to, String businessName, ShopOrder order, List<OrderItem> items) {
        String link = props.mail().baseUrl() + "/shop?order=" + order.getId();
        StringBuilder body = new StringBuilder()
                .append("<p>You have a new order on your website.</p>")
                .append("<p><strong>Order ").append(order.getOrderNumber()).append("</strong> from ")
                .append(esc(order.getCustomerName())).append(" (").append(esc(order.getCustomerPhone())).append(")</p>")
                .append(itemsTable(items, order))
                .append("<p>").append(ShopOrder.DELIVERY.equals(order.getFulfilment())
                        ? "Delivery to: " + esc(order.getDeliveryAddress()) : "Collection").append("</p>")
                .append("<p>Payment: ").append(ShopOrder.EFT.equals(order.getPaymentMethod())
                        ? "EFT with reference " + order.paymentReference() + ". Check your bank before you send the order."
                        : "Cash").append("</p>");
        if (order.getNote() != null) {
            body.append("<p>Note from the customer: ").append(esc(order.getNote())).append("</p>");
        }
        body.append("<p><a href=\"").append(link).append("\">Open the order</a></p>");
        send(to, "New order " + order.getOrderNumber() + " for " + businessName, body.toString());
    }

    void orderToCustomer(String businessName, ShopOrder order, List<OrderItem> items, String paymentHtml) {
        if (order.getCustomerEmail() == null) {
            return;
        }
        String body = "<p>Hi " + esc(order.getCustomerName()) + ",</p>"
                + "<p>Thank you for your order with " + esc(businessName) + ". Your order number is <strong>"
                + order.getOrderNumber() + "</strong>.</p>"
                + itemsTable(items, order)
                + paymentHtml;
        send(order.getCustomerEmail(), "Your order " + order.getOrderNumber() + " with " + businessName, body);
    }

    void bankDetailsChanged(String to, String businessName, String last4, boolean removed) {
        String what = removed
                ? "The bank details for your online shop were removed."
                : "The bank details for your online shop were changed. Customers will now pay into the account ending in "
                        + esc(last4) + ".";
        send(to, "Your shop bank details changed",
                "<p>" + what + "</p><p>Business: " + esc(businessName) + "</p>"
                        + "<p>If this wasn't you, log in, change your password and check your bank details straight away, "
                        + "then contact us through the Support page.</p>");
    }

    private String itemsTable(List<OrderItem> items, ShopOrder order) {
        StringBuilder t = new StringBuilder("<table cellpadding=\"4\">");
        for (OrderItem i : items) {
            t.append("<tr><td>").append(i.getQuantity()).append(" x ").append(esc(i.getName())).append("</td><td>")
                    .append(ShopInput.rands(i.getLineTotalCents())).append("</td></tr>");
        }
        if (order.getDeliveryCents() > 0) {
            t.append("<tr><td>Delivery</td><td>").append(ShopInput.rands(order.getDeliveryCents())).append("</td></tr>");
        }
        t.append("<tr><td><strong>Total</strong></td><td><strong>").append(ShopInput.rands(order.getTotalCents()))
                .append("</strong></td></tr></table>");
        return t.toString();
    }

    private void send(String to, String subject, String html) {
        if (to == null || to.isBlank()) {
            return;
        }
        try {
            mail.send(to, subject, html);
        } catch (RuntimeException e) {
            log.warn("Could not send shop email '{}'", subject, e);
        }
    }

    static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}
