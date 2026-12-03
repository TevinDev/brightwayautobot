package za.co.brightway.platform.site.service;

import java.util.LinkedHashMap;
import java.util.Map;

/** Builds ordered maps that tolerate null values (Map.of does not). */
public final class SiteMaps {

    private SiteMaps() {
    }

    public static Map<String, Object> of(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }
}
