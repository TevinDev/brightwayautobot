package za.co.brightway.platform.shared.payment.payfast;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * PayFast (https://developers.payfast.co.za) custom integration helpers: signing a checkout form and
 * reading a payment notification (ITN). Pure functions, no network.
 */
public final class PayfastSupport {

    private PayfastSupport() {
    }

    /** Who gets paid. The passphrase is required: without it a notification can't be trusted. */
    public record Credentials(String merchantId, String merchantKey, String passphrase, boolean sandbox) {

        public String host() {
            return sandbox ? "sandbox.payfast.co.za" : "www.payfast.co.za";
        }

        public boolean complete() {
            return notBlank(merchantId) && notBlank(merchantKey) && notBlank(passphrase);
        }
    }

    /** A signed form the browser posts to PayFast. {@code fields} keep the order they were signed in. */
    public record Form(String action, Map<String, String> fields) {
    }

    /** A notification whose signature checked out. Still to be verified: amount, and PayFast's own confirmation. */
    public record Itn(String paymentId, String status, long amountGrossCents, String payfastPaymentId,
                      String paramString) {
    }

    public static Form checkout(Credentials c, String returnUrl, String cancelUrl, String notifyUrl,
                                String nameFirst, String email, String paymentId, long amountCents,
                                String itemName, String itemDescription) {
        // Order matters: PayFast signs the fields in this order.
        Map<String, String> f = new LinkedHashMap<>();
        put(f, "merchant_id", c.merchantId());
        put(f, "merchant_key", c.merchantKey());
        put(f, "return_url", returnUrl);
        put(f, "cancel_url", cancelUrl);
        put(f, "notify_url", notifyUrl);
        put(f, "name_first", cut(nameFirst, 100));
        put(f, "email_address", email);
        put(f, "m_payment_id", paymentId);
        put(f, "amount", amount(amountCents));
        put(f, "item_name", cut(itemName, 100));
        put(f, "item_description", cut(itemDescription, 255));
        f.put("signature", md5(paramString(f, false) + passphraseSuffix(c.passphrase())));
        return new Form("https://" + c.host() + "/eng/process", f);
    }

    /**
     * Reads a notification body and checks its signature against the given credentials. Empty when the
     * signature is missing or wrong. Fields are signed in the order PayFast sent them.
     */
    public static Optional<Itn> verifyItn(String rawBody, Credentials c) {
        Map<String, String> fields = parseBody(rawBody);
        String signature = fields.remove("signature");
        if (signature == null || !c.complete()) {
            return Optional.empty();
        }
        String params = paramString(fields, true);
        String expected = md5(params + passphraseSuffix(c.passphrase()));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        try {
            long gross = new BigDecimal(fields.getOrDefault("amount_gross", "")).movePointRight(2).longValueExact();
            return Optional.of(new Itn(fields.getOrDefault("m_payment_id", ""), fields.getOrDefault("payment_status", ""),
                    gross, fields.get("pf_payment_id"), params));
        } catch (ArithmeticException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** The unverified {@code m_payment_id}, used only to find which merchant's credentials to verify with. */
    public static String claimedPaymentId(String rawBody) {
        return parseBody(rawBody).getOrDefault("m_payment_id", "");
    }

    // ---- encoding and signing ----

    /** Same as PHP urlencode, which PayFast's signature uses: upper-case hex, space as plus. */
    static String encode(String value) {
        StringBuilder out = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            char ch = (char) (b & 0xff);
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                    || ch == '-' || ch == '_' || ch == '.') {
                out.append(ch);
            } else if (ch == ' ') {
                out.append('+');
            } else {
                out.append('%').append(String.format("%02X", b & 0xff));
            }
        }
        return out.toString();
    }

    static String paramString(Map<String, String> fields, boolean keepEmpty) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            String v = e.getValue() == null ? "" : e.getValue().trim();
            if (v.isEmpty() && !keepEmpty) {
                continue;
            }
            if (e.getKey().equals("signature")) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(e.getKey()).append('=').append(encode(v));
        }
        return sb.toString();
    }

    static String md5(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String passphraseSuffix(String passphrase) {
        return passphrase == null || passphrase.isBlank() ? "" : "&passphrase=" + encode(passphrase.trim());
    }

    static Map<String, String> parseBody(String rawBody) {
        Map<String, String> out = new LinkedHashMap<>();
        if (rawBody == null || rawBody.isBlank()) {
            return out;
        }
        for (String pair : rawBody.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            out.put(key, value);
        }
        return out;
    }

    /** 12345 cents becomes "123.45". */
    public static String amount(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }

    private static void put(Map<String, String> f, String key, String value) {
        if (notBlank(value)) {
            f.put(key, value);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String cut(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }
}
