package za.co.brightway.platform.shared.flags;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import za.co.brightway.platform.shared.error.ApiException;

/** Staff-controlled switches stored in the database (see the feature_flags table). */
@Service
public class FeatureFlags {

    public static final String SIGNUPS_OPEN = "signups_open";
    public static final String ECOMMERCE = "ecommerce";
    /** The Email page. On hold while there is no email provider to offer. */
    public static final String BUSINESS_EMAIL = "business_email";

    private final JdbcTemplate jdbc;

    public FeatureFlags(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Unknown flags are off. */
    public boolean isEnabled(String key) {
        List<Boolean> rows = jdbc.queryForList("SELECT enabled FROM feature_flags WHERE flag_key = ?", Boolean.class, key);
        return !rows.isEmpty() && Boolean.TRUE.equals(rows.get(0));
    }

    public List<Map<String, Object>> all() {
        return jdbc.query("SELECT flag_key, enabled, description FROM feature_flags ORDER BY flag_key", (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", rs.getString("flag_key"));
            m.put("enabled", rs.getBoolean("enabled"));
            m.put("description", rs.getString("description"));
            return m;
        });
    }

    /** Returns the previous value. */
    public boolean set(String key, boolean enabled) {
        List<Boolean> before = jdbc.queryForList("SELECT enabled FROM feature_flags WHERE flag_key = ?", Boolean.class, key);
        if (before.isEmpty()) {
            throw ApiException.notFound("That setting doesn't exist.");
        }
        jdbc.update("UPDATE feature_flags SET enabled = ?, updated_at = now() WHERE flag_key = ?", enabled, key);
        return Boolean.TRUE.equals(before.get(0));
    }
}
