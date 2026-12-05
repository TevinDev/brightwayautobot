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
    @SuppressWarnings("unchecked")
    void reviewsAndQuestionsKeepOnlyTheirOwnFields() {
        Map<String, Object> reviews = clean(SectionType.TESTIMONIALS, Map.of("title", "Kind words", "items", List.of(
                Map.of("quote", "  Great service!  ", "name", "Thandi", "onclick", "alert(1)"))));
        Map<String, Object> first = ((List<Map<String, Object>>) reviews.get("items")).get(0);
        assertThat(first).containsOnlyKeys("quote", "name");
        assertThat(first.get("quote")).isEqualTo("Great service!");

        Map<String, Object> faq = clean(SectionType.FAQ, Map.of("items", List.of(
                Map.of("question", "Do you deliver?", "answer", "Yes, in Soweto."))));
        assertThat(((List<Map<String, Object>>) faq.get("items")).get(0))
                .containsEntry("question", "Do you deliver?").containsEntry("answer", "Yes, in Soweto.");
    }

    @Test
    void reviewsAndQuestionsAreChecked() {
        assertThatThrownBy(() -> clean(SectionType.TESTIMONIALS, Map.of("items", List.of(Map.of("name", "No text")))))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> clean(SectionType.FAQ, Map.of("items", List.of(Map.of("question", "No answer?")))))
                .isInstanceOf(ApiException.class);
        List<Map<String, Object>> seven = java.util.stream.IntStream.range(0, 7)
                .mapToObj(i -> Map.<String, Object>of("quote", "Review " + i)).toList();
        assertThatThrownBy(() -> clean(SectionType.TESTIMONIALS, Map.of("items", seven)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void galleryKeepsOnlyOwnedImages() {
        Map<String, Object> out = clean(SectionType.GALLERY,
                Map.of("imageAssetIds", List.of(owned.toString())));
        assertThat(out.get("imageAssetIds")).isEqualTo(List.of(owned.toString()));
    }
}
