package za.co.brightway.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/** Bank transfer payments (each customer gets their own reference, staff confirm) and websites allowed per plan. */
@TestPropertySource(properties = {
        "brightway.payments.provider=eft",
        "brightway.payments.eft.bank-name=Test Bank",
        "brightway.payments.eft.account-name=Brightway Digital",
        "brightway.payments.eft.account-number=1234567890",
        "brightway.payments.eft.branch-code=250655"})
class EftPaymentsIT extends ApiTestSupport {

    private static final String STARTER = "40000000-0000-0000-0000-000000000001";

    @Autowired
    JdbcTemplate jdbc;

    private Owner staff(String role) {
        Owner o = newOwner("Staff Co " + role);
        jdbc.update("UPDATE users SET role = ? WHERE lower(email) = lower(?)", role, o.email());
        return o;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> subscribe(Owner owner, String plan) {
        var response = call(HttpMethod.POST, biz(owner) + "/billing/subscribe", owner, Map.of("planCode", plan));
        assertThat(status(response)).isEqualTo(200);
        return response.getBody();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void everyCustomerPaysWithTheirOwnReference_andStaffConfirmThePayment() {
        Owner a = newOwner("EFT A " + UUID.randomUUID().toString().substring(0, 6));
        Owner b = newOwner("EFT B " + UUID.randomUUID().toString().substring(0, 6));
        Owner finance = staff("FINANCE");

        Map<String, Object> first = subscribe(a, "BUSINESS");
        assertThat(first.get("manual")).isEqualTo(true);
        assertThat((String) first.get("reference")).matches("BW-[A-Z2-9]{8}");
        assertThat(((Map<String, String>) first.get("bankDetails")).get("accountNumber")).isEqualTo("1234567890");
        // Asking again before paying shows the same reference, and a second customer gets a different one
        assertThat(subscribe(a, "BUSINESS").get("reference")).isEqualTo(first.get("reference"));
        assertThat(subscribe(b, "BUSINESS").get("reference")).isNotEqualTo(first.get("reference"));
        // Nothing is activated until staff confirm
        assertThat(call(HttpMethod.GET, biz(a) + "/billing", a, null).getBody().get("state")).isNotEqualTo("ACTIVE");

        String paymentId = (String) first.get("paymentId");
        // A customer cannot confirm their own payment
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/payments/" + paymentId + "/confirm", a, null)))
                .isEqualTo(403);
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/payments/" + paymentId + "/confirm", finance, null)))
                .isEqualTo(200);
        assertThat(call(HttpMethod.GET, biz(a) + "/billing", a, null).getBody().get("state")).isEqualTo("ACTIVE");
        // Confirming twice is refused
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/payments/" + paymentId + "/confirm", finance, null)))
                .isEqualTo(409);
        // The admin list shows the reference
        List<Map<String, Object>> list = rest.exchange("/api/v1/admin/payments?status=PAID", HttpMethod.GET,
                new HttpEntity<>(finance.headers()), List.class).getBody();
        assertThat(list).anyMatch(p -> first.get("reference").equals(p.get("reference")));
    }

    @Test
    void websitesAllowedDependOnThePlan() {
        Owner owner = newOwner("Limit " + UUID.randomUUID().toString().substring(0, 6));
        Owner finance = staff("FINANCE");
        // Starter allows one website, so a second one is refused
        String starterPayment = (String) subscribe(owner, "STARTER").get("paymentId");
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/payments/" + starterPayment + "/confirm", finance, null)))
                .isEqualTo(200);
        var refused = call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "Second " + UUID.randomUUID().toString().substring(0, 6),
                        "businessCategory", "SALON"));
        assertThat(status(refused)).isEqualTo(409);
        assertThat(refused.getBody().get("code")).isEqualTo("TOO_MANY_WEBSITES");
        // Business allows three: two more fit, the next one does not
        String businessPayment = (String) subscribe(owner, "BUSINESS").get("paymentId");
        assertThat(status(call(HttpMethod.POST, "/api/v1/admin/payments/" + businessPayment + "/confirm", finance, null)))
                .isEqualTo(200);
        for (int i = 0; i < 2; i++) {
            assertThat(status(call(HttpMethod.POST, "/api/v1/businesses", owner,
                    Map.of("businessName", "Extra " + i + UUID.randomUUID().toString().substring(0, 6),
                            "businessCategory", "SALON")))).isEqualTo(200);
        }
        assertThat(status(call(HttpMethod.POST, "/api/v1/businesses", owner,
                Map.of("businessName", "One too many " + UUID.randomUUID().toString().substring(0, 6),
                        "businessCategory", "SALON")))).isEqualTo(409);
    }
}
