package za.co.brightway.platform.publishing.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Rules for domain names customers may connect or buy. */
public final class DomainNames {

    private static final Pattern VALID = Pattern.compile(
            "^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,24}$");
    private static final Set<String> TWO_PART_SUFFIXES = Set.of("co.za", "org.za", "net.za", "web.za", "gov.za");

    private DomainNames() {
    }

    /** Lowercases and strips scheme, path, port and surrounding space ("https://Shop.co.za/" becomes "shop.co.za"). */
    public static String normalise(String input) {
        if (input == null) {
            return "";
        }
        String s = input.trim().toLowerCase(Locale.ROOT);
        s = s.replaceFirst("^[a-z]+://", "");
        int cut = s.length();
        for (char c : new char[]{'/', '?', '#', ':'}) {
            int i = s.indexOf(c);
            if (i >= 0) {
                cut = Math.min(cut, i);
            }
        }
        s = s.substring(0, cut);
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    public static boolean isValid(String domain) {
        return VALID.matcher(domain).matches() && !domain.contains("--.") && !isIpLike(domain);
    }

    /** True when the name is the platform's own domain or one of its subdomains. */
    public static boolean isPlatformDomain(String domain, String baseDomain) {
        String base = baseDomain.toLowerCase(Locale.ROOT);
        return domain.equals(base) || domain.endsWith("." + base);
    }

    /** "shop.co.za" and "example.com" are apex names; "www.shop.co.za" is not. */
    public static boolean isApex(String domain) {
        String[] labels = domain.split("\\.");
        for (String suffix : TWO_PART_SUFFIXES) {
            if (domain.endsWith("." + suffix)) {
                return labels.length == 3;
            }
        }
        return labels.length == 2;
    }

    private static boolean isIpLike(String domain) {
        return domain.matches("^[0-9.]+$");
    }
}
