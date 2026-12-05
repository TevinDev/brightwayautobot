package za.co.brightway.platform.identity.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import za.co.brightway.platform.identity.domain.User;
import za.co.brightway.platform.identity.repo.UserRepository;
import za.co.brightway.platform.shared.web.CurrentUser;

/**
 * Authenticates a request from its bearer token, then reloads the user so that a suspended account
 * or a changed role takes effect immediately instead of when the token expires.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository users;

    public JwtAuthFilter(JwtService jwtService, UserRepository users) {
        this.jwtService = jwtService;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                var userId = jwtService.parseUserId(header.substring(7));
                User user = users.findById(userId).orElse(null);
                if (user != null && user.getStatus() == User.Status.ACTIVE) {
                    var auth = new UsernamePasswordAuthenticationToken(userId, null,
                            AuthorityUtils.createAuthorityList("ROLE_USER", "ROLE_" + user.getRole().name()));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    CurrentUser.set(userId);
                }
            } catch (Exception ignored) {
                // invalid or expired token: proceed unauthenticated; protected routes answer 401
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            CurrentUser.clear();
        }
    }
}
