package za.co.brightway.platform.site.service;

import java.util.Map;

/** Partial section update. Null means "not supplied". Content replaces the whole section content. */
public record SectionUpdate(Map<String, Object> content, Boolean visible) {
}
