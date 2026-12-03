package za.co.brightway.platform.publishing.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DomainNamesTest {

    @Test
    void normaliseStripsSchemePathPortAndCase() {
        assertThat(DomainNames.normalise("  HTTPS://Shop.CO.za/about?x=1 ")).isEqualTo("shop.co.za");
        assertThat(DomainNames.normalise("shop.co.za:8080")).isEqualTo("shop.co.za");
        assertThat(DomainNames.normalise("shop.co.za.")).isEqualTo("shop.co.za");
        assertThat(DomainNames.normalise(null)).isEmpty();
    }

    @Test
    void validNamesAndRejects() {
        assertThat(DomainNames.isValid("mybusiness.co.za")).isTrue();
        assertThat(DomainNames.isValid("www.my-business.com")).isTrue();
        assertThat(DomainNames.isValid("localhost")).isFalse();
        assertThat(DomainNames.isValid("nodots")).isFalse();
        assertThat(DomainNames.isValid("-bad.co.za")).isFalse();
        assertThat(DomainNames.isValid("bad-.co.za")).isFalse();
        assertThat(DomainNames.isValid("has space.co.za")).isFalse();
        assertThat(DomainNames.isValid("192.168.0.1")).isFalse();
        assertThat(DomainNames.isValid("a.b")).isFalse();
        assertThat(DomainNames.isValid("evil.co.za/../x")).isFalse();
    }

    @Test
    void platformDomainsAreRecognised() {
        assertThat(DomainNames.isPlatformDomain("brightwaydigital.co.za", "brightwaydigital.co.za")).isTrue();
        assertThat(DomainNames.isPlatformDomain("shop.brightwaydigital.co.za", "brightwaydigital.co.za")).isTrue();
        assertThat(DomainNames.isPlatformDomain("notbrightwaydigital.co.za", "brightwaydigital.co.za")).isFalse();
    }

    @Test
    void apexDetectionHandlesSouthAfricanSuffixes() {
        assertThat(DomainNames.isApex("shop.co.za")).isTrue();
        assertThat(DomainNames.isApex("www.shop.co.za")).isFalse();
        assertThat(DomainNames.isApex("example.com")).isTrue();
        assertThat(DomainNames.isApex("www.example.com")).isFalse();
    }
}
