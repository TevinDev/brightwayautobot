package za.co.brightway.platform.shared.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only, hash-chained record of staff actions (table audit_logs; the database refuses updates and deletes).
 * Each row stores the hash of the row before it, so removing or editing a row breaks the chain and {@link #verify()}
 * reports where. Writers take a database lock so two staff actions cannot fork the chain.
 */
@Service
public class AuditLog {

    static final String GENESIS = "0".repeat(64);
    private static final long LOCK_KEY = 727_001L;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public AuditLog(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public record Verification(boolean intact, long rowsChecked, Long firstBrokenSeq) {
    }

    /** Joins the caller's transaction, so an action and its audit row are saved together or not at all. */
    @Transactional
    public void record(UUID actorUserId, String actorRole, String action, String targetType, String targetId,
                       Map<String, Object> detail, String ip) {
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, LOCK_KEY);
        List<String> last = jdbc.queryForList("SELECT hash FROM audit_logs ORDER BY seq DESC LIMIT 1", String.class);
        String prev = last.isEmpty() ? GENESIS : last.get(0).trim();

        UUID id = UUID.randomUUID();
        // Postgres keeps timestamps to the microsecond, and jsonb rewrites key order and spacing. Hash the values
        // exactly as the database will give them back, so verification recomputes the same bytes.
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String detailText = jdbc.queryForObject("SELECT ?::jsonb::text", String.class, toJson(detail));
        String hash = hash(prev, id, actorUserId, actorRole, action, targetType, targetId, detailText, ip, createdAt);

        jdbc.update("""
                INSERT INTO audit_logs (id, actor_user_id, actor_role, action, target_type, target_id, detail, ip,
                                        created_at, prev_hash, hash)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)""",
                id, actorUserId, actorRole, action, targetType, targetId, detailText, ip,
                Timestamp.from(createdAt), prev, hash);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> recent(int limit) {
        int n = Math.max(1, Math.min(limit, 200));
        return jdbc.query("""
                SELECT a.seq, a.actor_user_id, u.email AS actor_email, a.actor_role, a.action, a.target_type,
                       a.target_id, a.detail::text AS detail, a.created_at
                FROM audit_logs a LEFT JOIN users u ON u.id = a.actor_user_id
                ORDER BY a.seq DESC LIMIT ?""", (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("seq", rs.getLong("seq"));
            m.put("actorEmail", rs.getString("actor_email"));
            m.put("actorRole", rs.getString("actor_role"));
            m.put("action", rs.getString("action"));
            m.put("targetType", rs.getString("target_type"));
            m.put("targetId", rs.getString("target_id"));
            m.put("detail", rs.getString("detail"));
            m.put("createdAt", rs.getTimestamp("created_at").toInstant());
            return m;
        }, n);
    }

    /** Walks the whole chain. Fine for the volumes staff actions produce. */
    @Transactional(readOnly = true)
    public Verification verify() {
        long[] count = {0};
        Long[] broken = {null};
        String[] expectedPrev = {GENESIS};
        jdbc.query("""
                SELECT seq, id, actor_user_id, actor_role, action, target_type, target_id, detail::text AS detail, ip,
                       created_at, prev_hash, hash
                FROM audit_logs ORDER BY seq""", rs -> {
            if (broken[0] != null) {
                return;
            }
            count[0]++;
            UUID actor = rs.getObject("actor_user_id", UUID.class);
            String computed = hash(rs.getString("prev_hash").trim(), rs.getObject("id", UUID.class), actor,
                    rs.getString("actor_role"), rs.getString("action"), rs.getString("target_type"),
                    rs.getString("target_id"), rs.getString("detail"), rs.getString("ip"),
                    rs.getTimestamp("created_at").toInstant());
            if (!rs.getString("prev_hash").trim().equals(expectedPrev[0]) || !computed.equals(rs.getString("hash").trim())) {
                broken[0] = rs.getLong("seq");
            }
            expectedPrev[0] = rs.getString("hash").trim();
        });
        return new Verification(broken[0] == null, count[0], broken[0]);
    }

    static String hash(String prev, UUID id, UUID actor, String role, String action, String targetType, String targetId,
                       String detail, String ip, Instant createdAt) {
        // Fields are length-prefixed so one value can never be read as part of the next.
        StringBuilder sb = new StringBuilder();
        for (String part : new String[] {prev, String.valueOf(id), String.valueOf(actor), String.valueOf(role),
                String.valueOf(action), String.valueOf(targetType), String.valueOf(targetId), String.valueOf(detail),
                String.valueOf(ip), String.valueOf(createdAt.truncatedTo(ChronoUnit.MICROS))}) {
            sb.append(part.length()).append(':').append(part).append('|');
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String toJson(Map<String, Object> detail) {
        try {
            return json.writeValueAsString(detail == null ? Map.of() : detail);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
