package za.co.brightway.platform.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "brightway")
public record AppProperties(Security security, Mail mail, RateLimit rateLimit, Publishing publishing) {

    public record Security(String jwtSecret, int accessTokenMinutes, int refreshTokenDays,
                           @DefaultValue("true") boolean requireEmailVerification) {
    }

    public record Mail(String from, String mode, String baseUrl) {
    }

    public record RateLimit(int authPerMinute, @DefaultValue("60") int publicPerMinute) {
    }

    /** baseDomain: customer sites live at {address}.{baseDomain}. cnameTarget: where custom domains point. */
    public record Publishing(@DefaultValue("brightwaydigital.co.za") String baseDomain,
                             @DefaultValue("sites.brightwaydigital.co.za") String cnameTarget) {
    }
}
