package za.co.brightway.platform.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "brightway")
public record AppProperties(Security security, Mail mail, RateLimit rateLimit) {

    public record Security(String jwtSecret, int accessTokenMinutes, int refreshTokenDays) {
    }

    public record Mail(String from, String mode, String baseUrl) {
    }

    public record RateLimit(int authPerMinute) {
    }
}
