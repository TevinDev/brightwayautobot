package za.co.brightway.platform.shop.service;

import java.util.Locale;
import java.util.regex.Pattern;
import za.co.brightway.platform.shared.error.ApiException;

/** Input cleaning shared by the owner and shopper APIs. Text is stored plain; renderers escape it. */
final class ShopInput {

    static final long MAX_PRICE_CENTS = 100_000_000L; // R1,000,000
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private ShopInput() {
    }

    /** Trimmed text without control characters, or null when blank. */
    static String text(String value, String label, int max, boolean required) {
        String cleaned = value == null ? "" : value.replaceAll("[\\p{Cntrl}&&[^\\n]]", "").replace("\r\n", "\n").trim();
        if (cleaned.isEmpty()) {
            if (required) {
                throw bad("INVALID_INPUT", "Please fill in the " + label + ".");
            }
            return null;
        }
        if (cleaned.length() > max) {
            throw bad("INVALID_INPUT", "The " + label + " can be up to " + max + " characters.");
        }
        return cleaned;
    }

    static long cents(Long value, String label, long max) {
        if (value == null) {
            return 0;
        }
        if (value < 0 || value > max) {
            throw bad("INVALID_INPUT", "Please check the " + label + ".");
        }
        return value;
    }

    /** South African phone number in E.164 (+27 and 9 digits). */
    static String phone(String input) {
        String digits = input == null ? "" : input.replaceAll("[^0-9+]", "");
        if (digits.startsWith("0") && digits.length() == 10) {
            digits = "+27" + digits.substring(1);
        } else if (digits.startsWith("27") && digits.length() == 11) {
            digits = "+" + digits;
        }
        if (!digits.matches("\\+27\\d{9}")) {
            throw bad("INVALID_PHONE", "Please enter a South African phone number, for example 072 123 4567.");
        }
        return digits;
    }

    static String email(String input, boolean required) {
        String e = text(input, "email address", 255, required);
        if (e != null && !EMAIL.matcher(e).matches()) {
            throw bad("INVALID_EMAIL", "Please enter a valid email address.");
        }
        return e == null ? null : e.toLowerCase(Locale.ROOT);
    }

    static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    static String rands(long cents) {
        return String.format(Locale.ROOT, "R%,.2f", cents / 100.0).replace(',', ' ');
    }

    static ApiException bad(String code, String message) {
        return ApiException.badRequest(code, message);
    }
}
