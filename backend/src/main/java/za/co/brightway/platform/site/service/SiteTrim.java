package za.co.brightway.platform.site.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shortens model output to the limits the section validator enforces, so a slightly long sentence doesn't
 * throw away a whole section. Text is cut at a word boundary. Lists are capped, never padded.
 */
final class SiteTrim {

    private static final Map<String, Integer> CAPS = Map.ofEntries(
            Map.entry("headline", 120), Map.entry("subheadline", 240), Map.entry("ctaLabel", 40),
            Map.entry("title", 60), Map.entry("body", 2000), Map.entry("name", 80),
            Map.entry("description", 240), Map.entry("intro", 240), Map.entry("question", 120),
            Map.entry("answer", 500), Map.entry("note", 160));

    private SiteTrim() {
    }

    static Object fit(Object value) {
        return fit(null, value);
    }

    private static Object fit(String key, Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String k = String.valueOf(e.getKey());
                out.put(k, fit(k, e.getValue()));
            }
            return out;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object item : list) {
                if (out.size() >= AiSiteDraftService.MAX_LIST) {
                    break;
                }
                out.add(fit(key, item));
            }
            return out;
        }
        if (value instanceof String s && key != null && CAPS.containsKey(key)) {
            return cut(s.trim(), CAPS.get(key));
        }
        return value;
    }

    private static String cut(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        String head = s.substring(0, max);
        int space = head.lastIndexOf(' ');
        return (space > max / 2 ? head.substring(0, space) : head).trim();
    }
}
