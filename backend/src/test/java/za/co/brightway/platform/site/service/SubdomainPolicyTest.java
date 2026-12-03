package za.co.brightway.platform.site.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class SubdomainPolicyTest {

    @Test
    void slugDropsApostrophesAndJoinsWords() {
        assertThat(SubdomainPolicy.slugFrom("Thandi's Salon")).isEqualTo("thandis-salon");
        assertThat(SubdomainPolicy.slugFrom("  Sipho & Sons  Plumbing!! ")).isEqualTo("sipho-sons-plumbing");
    }

    @Test
    void slugFallsBackWhenNothingUsable() {
        assertThat(SubdomainPolicy.slugFrom("!!!")).isEqualTo("my-business");
        assertThat(SubdomainPolicy.slugFrom("A")).isEqualTo("a-business");
        assertThat(SubdomainPolicy.slugFrom("WWW")).isEqualTo("www-site");
    }

    @Test
    void slugIsCappedAtMaxLength() {
        String slug = SubdomainPolicy.slugFrom("Braithwaite Interiors And Furniture Restoration Studio");
        assertThat(slug.length()).isLessThanOrEqualTo(SubdomainPolicy.MAX_LENGTH);
        assertThat(SubdomainPolicy.isValid(slug)).isTrue();
    }

    @Test
    void validityRules() {
        assertThat(SubdomainPolicy.isValid("good-name")).isTrue();
        assertThat(SubdomainPolicy.isValid("ab")).isFalse();
        assertThat(SubdomainPolicy.isValid("-leading")).isFalse();
        assertThat(SubdomainPolicy.isValid("trailing-")).isFalse();
        assertThat(SubdomainPolicy.isValid("double--hyphen")).isFalse();
        assertThat(SubdomainPolicy.isValid("UPPER")).isFalse();
        assertThat(SubdomainPolicy.isValid("has space")).isFalse();
        assertThat(SubdomainPolicy.isValid("a".repeat(32))).isFalse();
    }

    @Test
    void suggestionSkipsTakenAndReservedNames() {
        Set<String> taken = Set.of("thandis-salon", "thandis-salon-2");
        assertThat(SubdomainPolicy.uniqueSuggestion("thandis-salon", taken::contains)).isEqualTo("thandis-salon-3");
        assertThat(SubdomainPolicy.uniqueSuggestion("shop", c -> false)).isEqualTo("shop");
    }
}
