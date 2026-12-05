package za.co.brightway.platform.site.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.domain.SectionType;

/**
 * Whitelists the fields each section type accepts, limits lengths and counts,
 * and drops everything else. Text is stored as plain text; the renderer escapes it.
 */
@Component
public class SectionContentValidator {

    static final int MAX_ITEMS = 12;

    public Map<String, Object> clean(SectionType type, Map<String, Object> raw, Predicate<UUID> ownsAsset) {
        Map<?, ?> in = raw == null ? Map.of() : raw;
        Map<String, Object> out = new LinkedHashMap<>();
        switch (type) {
            case HERO -> {
                put(out, "headline", text(in, "headline", "Main heading", 120, true));
                put(out, "subheadline", text(in, "subheadline", "Short description", 240, false));
                put(out, "ctaLabel", text(in, "ctaLabel", "Button text", 40, false));
                put(out, "imageAssetId", image(in.get("imageAssetId"), ownsAsset));
            }
            case ABOUT -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                put(out, "body", text(in, "body", "Text", 2000, false));
            }
            case SERVICES -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                out.put("items", services(in.get("items")));
            }
            case GALLERY -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                out.put("imageAssetIds", images(in.get("imageAssetIds"), ownsAsset));
            }
            case TESTIMONIALS -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                out.put("items", testimonials(in.get("items")));
            }
            case FAQ -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                out.put("items", questions(in.get("items")));
            }
            case STATS -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                out.put("items", stats(in.get("items")));
            }
            case PROCESS, WHY_US -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                put(out, "intro", text(in, "intro", "Introduction", 240, false));
                out.put("items", titledItems(in.get("items"), type == SectionType.PROCESS ? "steps" : "reasons"));
            }
            default -> {
                put(out, "title", text(in, "title", "Heading", 80, false));
                put(out, "note", text(in, "note", "Note", 160, false));
            }
        }
        return out;
    }

    static final int MAX_STATS = 4;
    static final int MAX_TITLED = 6;

    private List<Map<String, Object>> stats(Object raw) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<?, ?> item : listOfMaps(raw, MAX_STATS, "figures")) {
            String value = text(item, "value", "Figure", 12, false);
            String label = text(item, "label", "Figure label", 40, false);
            if (value == null || label == null) {
                throw bad("Each figure needs a number and a label.");
            }
            Map<String, Object> cleaned = new LinkedHashMap<>();
            cleaned.put("value", value);
            cleaned.put("label", label);
            items.add(cleaned);
        }
        return items;
    }

    private List<Map<String, Object>> titledItems(Object raw, String what) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<?, ?> item : listOfMaps(raw, MAX_TITLED, what)) {
            String title = text(item, "title", "Title", 60, false);
            if (title == null) {
                throw bad("Each of your " + what + " needs a title.");
            }
            Map<String, Object> cleaned = new LinkedHashMap<>();
            cleaned.put("title", title);
            put(cleaned, "description", text(item, "description", "Description", 240, false));
            items.add(cleaned);
        }
        return items;
    }

    private List<Map<String, Object>> services(Object raw) {
        List<Map<String, Object>> items = new ArrayList<>();
        if (raw == null) {
            return items;
        }
        if (!(raw instanceof List<?> list)) {
            throw bad("Please check your services list.");
        }
        if (list.size() > MAX_ITEMS) {
            throw bad("You can add up to " + MAX_ITEMS + " services.");
        }
        for (Object element : list) {
            if (!(element instanceof Map<?, ?> item)) {
                throw bad("Please check your services list.");
            }
            String name = text(item, "name", "Service name", 80, false);
            if (name == null) {
                throw bad("Each service needs a name.");
            }
            Map<String, Object> cleaned = new LinkedHashMap<>();
            cleaned.put("name", name);
            put(cleaned, "description", text(item, "description", "Service description", 240, false));
            put(cleaned, "price", text(item, "price", "Price", 40, false));
            items.add(cleaned);
        }
        return items;
    }

    private List<Map<String, Object>> testimonials(Object raw) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<?, ?> item : listOfMaps(raw, 6, "reviews")) {
            String quote = text(item, "quote", "Review", 300, false);
            if (quote == null) {
                throw bad("Each review needs some text.");
            }
            Map<String, Object> cleaned = new LinkedHashMap<>();
            cleaned.put("quote", quote);
            put(cleaned, "name", text(item, "name", "Customer name", 80, false));
            items.add(cleaned);
        }
        return items;
    }

    private List<Map<String, Object>> questions(Object raw) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<?, ?> item : listOfMaps(raw, MAX_ITEMS, "questions")) {
            String question = text(item, "question", "Question", 120, false);
            String answer = text(item, "answer", "Answer", 500, false);
            if (question == null || answer == null) {
                throw bad("Each question needs an answer.");
            }
            Map<String, Object> cleaned = new LinkedHashMap<>();
            cleaned.put("question", question);
            cleaned.put("answer", answer);
            items.add(cleaned);
        }
        return items;
    }

    private List<Map<?, ?>> listOfMaps(Object raw, int max, String what) {
        List<Map<?, ?>> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        if (!(raw instanceof List<?> list)) {
            throw bad("Please check your " + what + ".");
        }
        if (list.size() > max) {
            throw bad("You can add up to " + max + " " + what + ".");
        }
        for (Object element : list) {
            if (!(element instanceof Map<?, ?> m)) {
                throw bad("Please check your " + what + ".");
            }
            out.add(m);
        }
        return out;
    }

    private List<String> images(Object raw, Predicate<UUID> ownsAsset) {
        List<String> ids = new ArrayList<>();
        if (raw == null) {
            return ids;
        }
        if (!(raw instanceof List<?> list)) {
            throw bad("Please check your pictures list.");
        }
        if (list.size() > MAX_ITEMS) {
            throw bad("You can add up to " + MAX_ITEMS + " pictures to one gallery.");
        }
        for (Object element : list) {
            String id = image(element, ownsAsset);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private String image(Object raw, Predicate<UUID> ownsAsset) {
        if (raw == null || (raw instanceof String s && s.isBlank())) {
            return null;
        }
        if (!(raw instanceof String s)) {
            throw bad("That picture isn't available. Please upload it again.");
        }
        UUID id;
        try {
            id = UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            throw bad("That picture isn't available. Please upload it again.");
        }
        if (!ownsAsset.test(id)) {
            throw bad("That picture isn't available. Please upload it again.");
        }
        return id.toString();
    }

    /** Returns cleaned text, or null when the field is absent or blank. */
    private String text(Map<?, ?> in, String key, String label, int max, boolean required) {
        Object value = in.get(key);
        if (value == null) {
            if (required) {
                throw bad("Please fill in the " + label.toLowerCase() + ".");
            }
            return null;
        }
        if (!(value instanceof String s)) {
            throw bad("Please check the " + label.toLowerCase() + ".");
        }
        String cleaned = s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "").replace("\r\n", "\n").trim();
        if (cleaned.isEmpty()) {
            if (required) {
                throw bad("Please fill in the " + label.toLowerCase() + ".");
            }
            return null;
        }
        if (cleaned.length() > max) {
            throw bad("The " + label.toLowerCase() + " can be up to " + max + " characters.");
        }
        return cleaned;
    }

    private static void put(Map<String, Object> out, String key, Object value) {
        if (value != null) {
            out.put(key, value);
        }
    }

    private static ApiException bad(String message) {
        return ApiException.badRequest("INVALID_CONTENT", message);
    }
}
