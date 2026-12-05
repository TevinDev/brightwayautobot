package za.co.brightway.platform.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "brightway")
public record AppProperties(Security security, Mail mail, RateLimit rateLimit, Publishing publishing,
                            @DefaultValue Billing billing) {

    /**
     * unsubscribedPlan: plan code whose features apply to a business with no live subscription
     * (NONE by default: build and preview are free, publishing needs a trial or a plan). Use NONE to give unsubscribed businesses no features.
     */
    /**
     * maxWebsitesPerAccount: a safety ceiling, not a product limit. Every website after the first needs
     * a paid plan on the account, and each website needs its own plan to go online.
     */
    public record Billing(@DefaultValue("NONE") String unsubscribedPlan, @DefaultValue("7") int trialDays,
                          @DefaultValue("50") int maxWebsitesPerAccount,
                          @DefaultValue("3") int trialAiDrafts) {
    }

    public record Security(String jwtSecret, int accessTokenMinutes, int refreshTokenDays,
                           @DefaultValue("true") boolean requireEmailVerification,
                           @DefaultValue("") String totpKey,
                           @DefaultValue("") String dataKey,
                           @DefaultValue("false") boolean cookieSecure,
                           @DefaultValue("false") boolean trustProxyHeaders,
                           @DefaultValue("true") boolean staffTwoFactor) {
    }

    /** supportWhatsapp: digits only, with country code (for example 27821234567). Empty hides the WhatsApp link. */
    public record Mail(String from, String mode, String baseUrl,
                       @DefaultValue("") String supportEmail, @DefaultValue("") String supportWhatsapp) {
    }

    public record RateLimit(int authPerMinute, @DefaultValue("60") int publicPerMinute) {
    }

    /** baseDomain: customer sites live at {address}.{baseDomain}. cnameTarget: where custom domains point. */
    public record Publishing(@DefaultValue("brightwaydigital.co.za") String baseDomain,
                             @DefaultValue("sites.brightwaydigital.co.za") String cnameTarget) {
    }
}
