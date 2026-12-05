package za.co.brightway.platform.shared.payment.payfast;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * PayFast settings shared by the platform and by shops, and the server-to-server confirmation PayFast asks
 * every merchant to make: the notification's fields are posted back and PayFast answers VALID or INVALID.
 */
@Component
public class PayfastClient {

    private static final Logger log = LoggerFactory.getLogger(PayfastClient.class);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final boolean sandbox;
    private final String apiBaseUrl;

    public PayfastClient(@Value("${brightway.payments.payfast.sandbox:true}") boolean sandbox,
                         @Value("${brightway.payments.api-base-url:http://localhost:8080}") String apiBaseUrl) {
        this.sandbox = sandbox;
        this.apiBaseUrl = apiBaseUrl.endsWith("/") ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1) : apiBaseUrl;
    }

    /** True while PayFast's practice system is used. One switch for the platform and every shop. */
    public boolean sandbox() {
        return sandbox;
    }

    /** Public address of this backend, which PayFast calls with payment notifications. */
    public String apiBaseUrl() {
        return apiBaseUrl;
    }

    /** Asks PayFast whether it really sent this notification. Any failure counts as not confirmed. */
    public boolean confirm(PayfastSupport.Credentials credentials, String paramString) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + credentials.host() + "/eng/query/validate"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(paramString))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 && "VALID".equalsIgnoreCase(response.body().trim());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.warn("Could not confirm a PayFast notification", e);
            return false;
        }
    }
}
