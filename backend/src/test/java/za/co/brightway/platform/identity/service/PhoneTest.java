package za.co.brightway.platform.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import za.co.brightway.platform.shared.error.ApiException;

class PhoneTest {

    @Test
    void normalisesLeadingZeroToE164() {
        assertThat(IdentityService.Phone.normalise("072 123 4567")).isEqualTo("+27721234567");
    }

    @Test
    void normalisesBare27() {
        assertThat(IdentityService.Phone.normalise("27721234567")).isEqualTo("+27721234567");
    }

    @Test
    void acceptsPlusFormat() {
        assertThat(IdentityService.Phone.normalise("+27 72 123 4567")).isEqualTo("+27721234567");
    }

    @Test
    void rejectsInternationalNonSa() {
        assertThatThrownBy(() -> IdentityService.Phone.normalise("+441234567890"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsTooShort() {
        assertThatThrownBy(() -> IdentityService.Phone.normalise("082123"))
                .isInstanceOf(ApiException.class);
    }
}
