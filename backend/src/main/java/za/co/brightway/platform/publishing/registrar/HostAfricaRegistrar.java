package za.co.brightway.platform.publishing.registrar;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * HostAfrica domain reseller adapter (live registrations). Enabled with brightway.registrar.provider=hostafrica.
 *
 * <p>Built from HostAfrica's own WHMCS and Blesta modules, which are the only description of the API we have:
 * every request is sent to {@code <api-url>/<action>} with the headers {@code username}, {@code token} and
 * {@code timestamp}. The token is base64(hex(HMAC-SHA256(key = "username:yy-MM-dd HH" in UTC, data = API key))),
 * so it changes every hour. POST bodies are form encoded in PHP style ({@code contacts[registrant][email]}).
 * Money is taken from the reseller wallet, so a registration fails when the wallet is empty.
 */
@Component
@ConditionalOnProperty(name = "brightway.registrar.provider", havingValue = "hostafrica")
public class HostAfricaRegistrar implements RegistrarPort {

    private static final Logger log = LoggerFactory.getLogger(HostAfricaRegistrar.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter TOKEN_HOUR = DateTimeFormatter.ofPattern("yy-MM-dd HH").withZone(ZoneOffset.UTC);
    private static final Duration PRICE_CACHE = Duration.ofMinutes(30);

    /** The registry needs at least two nameservers for a new domain. HostAfrica's own modules send up to five. */
    static final int MIN_NAMESERVERS = 2;
    static final int MAX_NAMESERVERS = 5;

    private final String baseUrl;
    private final String username;
    private final String apiKey;
    private final List<String> nameservers;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private volatile Map<String, Long> prices = Map.of();
    private volatile Instant pricesLoadedAt = Instant.EPOCH;

    public HostAfricaRegistrar(@Value("${brightway.registrar.hostafrica.api-url:}") String baseUrl,
                               @Value("${brightway.registrar.hostafrica.email:}") String username,
                               @Value("${brightway.registrar.hostafrica.api-key:}") String apiKey,
                               @Value("${brightway.registrar.hostafrica.nameservers:}") String nameservers) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.username = username;
        this.apiKey = apiKey;
        this.nameservers = parseNameservers(nameservers);
    }

    @PostConstruct
    void validate() {
        if (baseUrl.isBlank() || username.isBlank() || apiKey.isBlank()) {
            throw new IllegalStateException("brightway.registrar.provider=hostafrica needs HOSTAFRICA_API_URL, "
                    + "HOSTAFRICA_API_EMAIL and HOSTAFRICA_API_KEY.");
        }
        // Without nameservers HostAfrica refuses every registration ("Request validation error"), after the
        // customer has paid. Refuse to start instead.
        if (nameservers.size() < MIN_NAMESERVERS) {
            throw new IllegalStateException("brightway.registrar.provider=hostafrica needs HOSTAFRICA_NAMESERVERS: "
                    + "at least " + MIN_NAMESERVERS + " nameservers, comma separated (for example "
                    + "ns1.example.net,ns2.example.net). New domains are registered with these.");
        }
        log.info("HostAfrica registrar is active. Registrations spend your HostAfrica reseller credit.");
    }

    @Override
    public String providerName() {
        return "hostafrica";
    }

    @Override
    public boolean isTestMode() {
        return false;
    }

    @Override
    public Availability check(String domain) {
        String tld = tldOf(domain);
        Long price = priceFor(tld);
        if (price == null) {
            return new Availability(false, 0, "ZAR"); // an extension HostAfrica does not sell to us
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("searchTerm", domain);
        form.put("punyCodeSearchTerm", "");
        form.put("tldsToInclude[0]", "." + tld);
        form.put("isIdnDomain", "");
        form.put("premiumEnabled", "");
        JsonNode result = post("domains/lookup", form);
        for (JsonNode item : result) {
            if (item.has("isAvailable")) {
                return new Availability(item.path("isAvailable").asBoolean(false), price, "ZAR");
            }
            if (item.has("status")) {
                return new Availability("available".equalsIgnoreCase(item.path("status").asText()), price, "ZAR");
            }
        }
        throw new IllegalStateException("HostAfrica lookup returned no result for " + domain + ": " + result);
    }

    /** Registers the domain, or returns the existing registration if it is already ours (safe to retry). */
    @Override
    public Registration register(RegistrationRequest request) {
        Optional<Registration> existing = information(request.domain());
        if (existing.isPresent()) {
            return existing.get();
        }
        Contact c = request.registrant();
        String[] names = splitName(c.name());
        Map<String, String> form = new LinkedHashMap<>();
        form.put("domain", request.domain());
        form.put("regperiod", String.valueOf(request.years()));
        form.put("idnLanguage", "");
        form.put("domainfields", Base64.getEncoder().encodeToString("a:0:{}".getBytes(StandardCharsets.UTF_8)));
        form.put("addons[dnsmanagement]", "0");
        form.put("addons[emailforwarding]", "0");
        form.put("addons[idprotection]", "0");
        // Same shape as HostAfrica's WHMCS module: nameservers[ns1] ... nameservers[ns5], unused ones empty.
        for (int i = 0; i < MAX_NAMESERVERS; i++) {
            form.put("nameservers[ns" + (i + 1) + "]", i < nameservers.size() ? nameservers.get(i) : "");
        }
        String prefix = "contacts[registrant]";
        form.put(prefix + "[firstname]", names[0]);
        form.put(prefix + "[lastname]", names[1]);
        form.put(prefix + "[companyname]", "");
        form.put(prefix + "[email]", c.email());
        form.put(prefix + "[address1]", c.address());
        form.put(prefix + "[address2]", "");
        form.put(prefix + "[city]", c.city());
        form.put(prefix + "[state]", c.province());
        form.put(prefix + "[postcode]", c.postalCode());
        form.put(prefix + "[country]", c.country());
        form.put(prefix + "[phonenumber]", phone(c.phone(), c.country()));
        form.put(prefix + "[tax_id]", "");
        post("order/domains/register", form);
        log.info("HostAfrica accepted registration of {}", request.domain());
        // Read the real expiry date back. If that fails the registration still happened.
        return information(request.domain()).orElseGet(() -> new Registration(request.domain(),
                Instant.now().plus(365L * request.years(), ChronoUnit.DAYS)));
    }

    // ---- API calls ----

    private Optional<Registration> information(String domain) {
        try {
            JsonNode info = send("GET", "domains/" + domain + "/information", null);
            if (info.has("error") || !info.has("domain")) {
                return Optional.empty();
            }
            String expiry = info.path("expiryDate").asText("");
            Instant expires = expiry.isBlank() ? Instant.now().plus(365, ChronoUnit.DAYS)
                    : LocalDate.parse(expiry.substring(0, 10)).atStartOfDay().toInstant(ZoneOffset.UTC);
            return Optional.of(new Registration(info.path("domain").asText(domain), expires));
        } catch (RuntimeException e) {
            log.debug("HostAfrica has no information for {}: {}", domain, e.getMessage());
            return Optional.empty();
        }
    }

    private Long priceFor(String tld) {
        Instant now = Instant.now();
        if (now.isAfter(pricesLoadedAt.plus(PRICE_CACHE)) || prices.isEmpty()) {
            JsonNode list = send("GET", "tlds/pricing", null);
            if (!list.isArray()) {
                throw new IllegalStateException("HostAfrica price list was not understood: " + list);
            }
            Map<String, Long> loaded = new LinkedHashMap<>();
            for (JsonNode item : list) {
                // The list repeats every extension once per currency. Only the rand rows are used.
                if (!"ZAR".equalsIgnoreCase(item.path("currencyCode").asText(""))) {
                    continue;
                }
                String name = item.path("tld").asText("").toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
                if (!name.isEmpty() && item.has("registrationPrice")) {
                    loaded.put(name, Math.round(item.path("registrationPrice").asDouble() * 100));
                }
            }
            if (loaded.isEmpty()) {
                throw new IllegalStateException("HostAfrica's price list has no rand prices.");
            }
            prices = loaded;
            pricesLoadedAt = now;
        }
        return prices.get(tld);
    }

    private JsonNode post(String action, Map<String, String> form) {
        return send("POST", action, form);
    }

    private JsonNode send(String method, String action, Map<String, String> form) {
        long timestamp = Instant.now().getEpochSecond();
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + "/" + action))
                .timeout(Duration.ofSeconds(60))
                .header("username", username)
                .header("token", token(timestamp))
                .header("timestamp", String.valueOf(timestamp))
                .header("User-Agent", "Brightway Digital");
        if ("POST".equals(method)) {
            String body = form.entrySet().stream()
                    .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                            + URLEncoder.encode(e.getValue() == null ? "" : e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            builder.header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.GET();
        }
        try {
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json;
            try {
                json = JSON.readTree(response.body());
            } catch (Exception e) {
                throw new IllegalStateException("HostAfrica returned HTTP " + response.statusCode()
                        + " with a reply that is not JSON.");
            }
            if (response.statusCode() >= 400 || (json != null && json.isObject() && json.has("error"))) {
                String message = json != null && json.has("error") ? json.path("error").asText() : "HTTP " + response.statusCode();
                throw new IllegalStateException("HostAfrica refused " + action + ": " + message);
            }
            return json == null ? JSON.createObjectNode() : json;
        } catch (java.io.IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Could not reach HostAfrica: " + e.getMessage(), e);
        }
    }

    /** base64 of the hex HMAC-SHA256 of the API key, keyed with "username:yy-MM-dd HH" (UTC). */
    String token(long epochSeconds) {
        try {
            String hour = TOKEN_HOUR.format(Instant.ofEpochSecond(epochSeconds));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec((username + ":" + hour).getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String hex = HexFormat.of().formatHex(mac.doFinal(apiKey.getBytes(StandardCharsets.UTF_8)));
            return Base64.getEncoder().encodeToString(hex.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- helpers ----

    /** "mybusiness.co.za" gives "co.za"; "mybusiness.com" gives "com". Matches the longest extension on the list. */
    private String tldOf(String domain) {
        String d = domain.toLowerCase(Locale.ROOT);
        String best = null;
        for (String tld : knownTlds()) {
            if (d.endsWith("." + tld) && (best == null || tld.length() > best.length())) {
                best = tld;
            }
        }
        return best != null ? best : d.substring(d.indexOf('.') + 1);
    }

    private Iterable<String> knownTlds() {
        priceFor("co.za"); // make sure the list is loaded
        return prices.keySet();
    }

    /** "ns1.a.net, NS2.a.net." gives [ns1.a.net, ns2.a.net]. Blank and invalid entries are rejected loudly. */
    static List<String> parseNameservers(String raw) {
        List<String> out = new java.util.ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        for (String part : raw.split("[,\\s]+")) {
            String ns = part.trim().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
            if (ns.isEmpty()) {
                continue;
            }
            if (!ns.matches("(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")) {
                throw new IllegalStateException("HOSTAFRICA_NAMESERVERS has an invalid nameserver: " + part);
            }
            if (!out.contains(ns)) {
                out.add(ns);
            }
        }
        if (out.size() > MAX_NAMESERVERS) {
            throw new IllegalStateException("HOSTAFRICA_NAMESERVERS can list at most " + MAX_NAMESERVERS + " nameservers.");
        }
        return out;
    }

    static String[] splitName(String full) {
        String n = full == null ? "" : full.trim().replaceAll("\\s+", " ");
        int space = n.lastIndexOf(' ');
        return space < 0 ? new String[]{n, n} : new String[]{n.substring(0, space), n.substring(space + 1)};
    }

    /** South African numbers as +27.721234567, the format the registry wants. */
    static String phone(String raw, String country) {
        String digits = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        boolean international = raw != null && raw.trim().startsWith("+");
        if ("ZA".equalsIgnoreCase(country) || (international && digits.startsWith("27"))) {
            String national = digits.startsWith("27") && (international || digits.length() > 10) ? digits.substring(2)
                    : digits.replaceFirst("^0", "");
            return "+27." + national;
        }
        throw new IllegalArgumentException("Only South African phone numbers are supported for now.");
    }
}
