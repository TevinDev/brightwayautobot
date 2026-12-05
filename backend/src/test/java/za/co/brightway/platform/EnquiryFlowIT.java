package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class EnquiryFlowIT extends ApiTestSupport {

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> send(String sub, Map<String, Object> body) {
        HttpHeaders json = new HttpHeaders();
        json.setContentType(MediaType.APPLICATION_JSON);
        return rest.postForEntity("/api/v1/public/sites/" + sub + "/enquiries", new HttpEntity<>(body, json), Map.class);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void visitorMessageReachesOnlyTheOwnersInbox() {
        Owner owner = newOwner("Enquiry Salon");
        Owner other = newOwner("Other Salon");
        String sub = (String) createAndPublishSite(owner, "salon-beauty").get("subdomain");

        ResponseEntity<Map> sent = send(sub, Map.of("name", "Sam Visitor", "contact", "sam@example.co.za",
                "message", "Do you have space on Saturday? <script>alert(1)</script>"));
        assertThat(status(sent)).isEqualTo(200);
        // The owner is emailed, with the visitor's text escaped.
        verify(mail, atLeastOnce()).send(eq(owner.email()), contains("Sam Visitor"), contains("&lt;script&gt;"));

        Map<String, Object> inbox = call(HttpMethod.GET, biz(owner) + "/enquiries", owner, null).getBody();
        List<Map<String, Object>> items = (List<Map<String, Object>>) inbox.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("status")).isEqualTo("NEW");
        assertThat(((Number) inbox.get("newCount")).intValue()).isEqualTo(1);

        // Another business cannot see it, or change it.
        assertThat(status(call(HttpMethod.GET, biz(owner) + "/enquiries", other, null))).isEqualTo(404);
        String id = (String) items.get(0).get("id");
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/enquiries/" + id + "/status", other,
                Map.of("status", "READ")))).isEqualTo(404);

        ResponseEntity<Map> read = call(HttpMethod.POST, biz(owner) + "/enquiries/" + id + "/status", owner,
                Map.of("status", "READ"));
        assertThat(status(read)).isEqualTo(200);
        Map<String, Object> after = call(HttpMethod.GET, biz(owner) + "/enquiries", owner, null).getBody();
        assertThat(((Number) after.get("newCount")).intValue()).isZero();
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/enquiries/" + id + "/status", owner,
                Map.of("status", "BOGUS")))).isEqualTo(400);
    }

    @Test
    @SuppressWarnings("rawtypes")
    void badInputAndUnpublishedSitesAreRefused() {
        Owner owner = newOwner("Strict Salon");
        String sub = (String) createAndPublishSite(owner, "salon-beauty").get("subdomain");

        assertThat(status(send(sub, Map.of("name", "", "contact", "a@b.co.za", "message", "Hello there")))).isEqualTo(400);
        assertThat(status(send(sub, Map.of("name", "Sam", "contact", "not-a-contact", "message", "Hello there"))))
                .isEqualTo(400);
        assertThat(status(send(sub, Map.of("name", "Sam", "contact", "0721234567", "message", "x")))).isEqualTo(400);
        assertThat(status(send(sub, Map.of("name", "Sam", "contact", "072 123 4567", "message", "Hello there"))))
                .isEqualTo(200);
        assertThat(status(send("no-such-site", Map.of("name", "Sam", "contact", "a@b.co.za", "message", "Hello there"))))
                .isEqualTo(404);

        // Honeypot: looks successful, nothing is stored.
        assertThat(status(send(sub, Map.of("name", "Bot", "contact", "bot@example.co.za", "message", "Buy now",
                "website", "http://spam.example")))).isEqualTo(200);
        Map<?, ?> inbox = call(HttpMethod.GET, biz(owner) + "/enquiries", owner, null).getBody();
        assertThat((List<?>) inbox.get("items")).hasSize(1);

        // Unpublished sites take no messages.
        assertThat(status(call(HttpMethod.POST, biz(owner) + "/website/unpublish", owner, null))).isEqualTo(200);
        assertThat(status(send(sub, Map.of("name", "Sam", "contact", "a@b.co.za", "message", "Hello there"))))
                .isEqualTo(404);
    }
}
