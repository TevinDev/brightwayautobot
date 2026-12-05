package za.co.brightway.platform.shared.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import za.co.brightway.platform.shared.config.AppProperties;

/**
 * In-memory fixed-window limiter, per client address and path.
 * Covers sign-in and account endpoints, and public write endpoints (visit beacon, enquiries).
 * A shared (Redis) implementation is needed once more than one backend instance runs.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000;
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final int authLimit;
    private final int publicLimit;
    private final boolean trustProxyHeaders;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties props) {
        this.authLimit = props.rateLimit() != null ? props.rateLimit().authPerMinute() : 10;
        this.publicLimit = props.rateLimit() != null ? props.rateLimit().publicPerMinute() : 60;
        this.trustProxyHeaders = props.security() != null && props.security().trustProxyHeaders();
    }

    record Window(long windowStart, int count) {
    }

    /** Requests per minute for this request, or -1 when it is not limited. */
    private int limitFor(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri.startsWith("/api/v1/auth/")) {
            return authLimit;
        }
        boolean publicWrite = "POST".equals(request.getMethod()) && uri.startsWith("/api/v1/public/");
        return publicWrite ? publicLimit : -1;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return limitFor(request) < 0;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        int limit = limitFor(request);
        long now = System.currentTimeMillis();
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.entrySet().removeIf(e -> now - e.getValue().windowStart >= WINDOW_MS);
        }
        Window w = windows.compute(clientKey(request), (k, existing) -> {
            if (existing == null || now - existing.windowStart >= WINDOW_MS) {
                return new Window(now, 1);
            }
            return new Window(existing.windowStart, existing.count + 1);
        });
        if (w.count > limit) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"code\":\"RATE_LIMITED\",\"message\":\"Too many attempts. Please wait a minute and try again.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private String clientKey(HttpServletRequest request) {
        // X-Forwarded-For is client-controlled unless a trusted proxy (Caddy) overwrites it. Only believe it
        // when TRUST_PROXY_HEADERS=true, which is correct only when the backend is reachable through that proxy alone.
        String ip = trustProxyHeaders ? request.getHeader("X-Forwarded-For") : null;
        if (ip == null || ip.isBlank()) {
            ip = request.getRemoteAddr();
        } else {
            ip = ip.split(",")[0].trim();
        }
        return request.getRequestURI() + "|" + (ip == null ? "unknown" : ip);
    }
}
