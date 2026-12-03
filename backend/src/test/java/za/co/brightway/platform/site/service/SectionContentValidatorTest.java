package za.co.brightway.platform.site.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.domain.SectionType;

class SectionContentValidatorTest {

    private final SectionContentValidator validator = new SectionContentValidator();
    private final UUID owned = UUID.randomUUID();

    private Map<String, Object> clean(SectionType type, Map<String, Object> raw) {
        return validator.clean(type, raw, id -> id.equals(owned));
    }

    @Test
    void dropsUnknownFieldsAndTrimsText() {
        Map<String, Object> out = clean(SectionType.HERO,
                Map.of("headline", "  Hello there  ", "onclick", "alert(1)", "secret", "x"));
        assertThat(out).containsOnlyKeys("headline");
        assertThat(out.get("headline")).isEqualTo("Hello there");
    }

    @Test
    void keepsLineBreaksButStripsControlCharacters() {
        Map<String, Object> out = clean(SectionType.ABOUT,
                Map.of("body", "Line one\nLine two\u0000\u0007"));
        assertThat(out.get("body")).isEqualTo("Line one\nLine two");
    }

    @Test
    void rejectsMissingRequiredHeadline() {
        assertThatThrownBy(() -> clean(SectionType.HERO, Map.of("subheadline", "x")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("main heading");
    }

    @Test
    void rejectsOverlongText() {
        assertThatThrownBy(() -> clean(SectionType.HERO, Map.of("headline", "x".repeat(121))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("120");
    }

    @Test
    void rejectsNonTextValues() {
        assertThatThrownBy(() -> clean(SectionType.ABOUT, Map.of("body", List.of("nope"))))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void imageMustBeOwnedByTheBusiness() {
        Map<String, Object> ok = clean(SectionType.HERO,
                Map.of("headline", "Hi", "imageAssetId", owned.toString()));
        assertThat(ok.get("imageAssetId")).isEqualTo(owned.toString());

        assertThatThrownBy(() -> clean(SectionType.HERO,
                Map.of("headline", "Hi", "imageAssetId", UUID.randomUUID().toString())))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> clean(SectionType.HERO,
                Map.of("headline", "Hi", "imageAssetId", "../../etc/passwd")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void servicesNeedNamesAndHaveACap() {
        Map<String, Object> out = clean(SectionType.SERVICES, Map.of("items",
                List.of(Map.of("name", "Braids", "description", "Box braids", "price", "R250", "extra", "x"))));
        List<?> items = (List<?>) out.get("items");
        assertThat(items).hasSize(1);
        @SuppressWarnings("unchecked")
        Map<String, Object> firstItem = (Map<String, Object>) items.get(0);
        assertThat(firstItem).containsOnlyKeys("name", "description", "price");

        assertThatThrownBy(() -> clean(SectionType.SERVICES, Map.of("items", List.of(Map.of("price", "R1")))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("needs a name");

        List<Map<String, Object>> thirteen = java.util.stream.IntStream.range(0, 13)
                .mapToObj(i -> Map.<String, Object>of("name", "S" + i))
                .toList();
        assertThatThrownBy(() -> clean(SectionType.SERVICES, Map.of("items", thirteen)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void galleryKeepsOnlyOwnedImages() {
        Map<String, Object> out = clean(SectionType.GALLERY,
                Map.of("imageAssetIds", List.of(owned.toString())));
        assertThat(out.get("imageAssetIds")).isEqualTo(List.of(owned.toString()));
    }
}
