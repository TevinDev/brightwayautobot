package za.co.brightway.platform.shared.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class CorsConfig {

    @Value("${brightway.cors.allowed-origins:http://localhost:3000}")
    private List<String> allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true); // refresh cookie
        // Customer websites (their own domains and every address under the platform domain) call the public
        // API from the visitor's browser, for example to place a shop order. Their origins cannot be listed in
        // advance, so any origin may read these routes. This is safe because they need no sign-in and no
        // cookies: credentials are never allowed here, so a visitor's session can't be used from another site.
        CorsConfiguration open = new CorsConfiguration();
        open.setAllowedOriginPatterns(List.of("*"));
        open.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        open.setAllowedHeaders(List.of("*"));
        open.setAllowCredentials(false);
        open.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // The first matching pattern wins, so the open public routes must be registered before "/api/**".
        source.registerCorsConfiguration("/api/v1/public/**", open);
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
