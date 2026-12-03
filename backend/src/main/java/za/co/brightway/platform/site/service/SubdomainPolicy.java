package za.co.brightway.platform.site.service;

import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Rules for website addresses (the part before .brightwaydigital.co.za).
 * 3 to 31 characters, lowercase letters and digits, single hyphens between words.
 */
public final class SubdomainPolicy {

    public static final int MAX_LENGTH = 31;

    private static final Pattern VALID = Pattern.compile("^(?!.*--)[a-z0-9](?:[a-z0-9-]{1,29}[a-z0-9])$");
    private static final Set<String> RESERVED = Set.of(
            "www", "api", "app", "admin", "mail", "support", "static", "cdn", "blog",
            "help", "login", "dashboard", "brightway", "staging", "test", "status", "assets", "public");
    private static final Random RANDOM = new Random();

    private SubdomainPolicy() {
    }

    public static boolean isValid(String candidate) {
        return candidate != null && VALID.matcher(candidate).matches();
    }

    public static boolean isReserved(String candidate) {
        return RESERVED.contains(candidate);
    }

    /** Turns a business name into a candidate address, e.g. "Thandi's Salon" becomes "thandis-salon". */
    public static String slugFrom(String businessName) {
        String s = businessName == null ? "" : businessName.toLowerCase(Locale.ROOT)
                .replaceAll("['\u2019`]", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (s.isEmpty()) {
            s = "my-business";
        } else if (s.length() < 3) {
            s = s + "-business";
        }
        if (isReserved(s)) {
            s = s + "-site";
        }
        return fit(s);
    }

    /** First free address based on the base, trying base, base-2, base-3, ... then a random suffix. */
    public static String uniqueSuggestion(String base, Predicate<String> taken) {
        for (int i = 1; i < 100; i++) {
            String suffix = i == 1 ? "" : "-" + i;
            String candidate = fit(base, MAX_LENGTH - suffix.length()) + suffix;
            if (isValid(candidate) && !isReserved(candidate) && !taken.test(candidate)) {
                return candidate;
            }
        }
        return fit(base, MAX_LENGTH - 5) + "-" + String.format("%04x", RANDOM.nextInt(0x10000));
    }

    private static String fit(String s) {
        return fit(s, MAX_LENGTH);
    }

    private static String fit(String s, int max) {
        String trimmed = s.length() > max ? s.substring(0, max) : s;
        return trimmed.replaceAll("-+$", "");
    }
}
