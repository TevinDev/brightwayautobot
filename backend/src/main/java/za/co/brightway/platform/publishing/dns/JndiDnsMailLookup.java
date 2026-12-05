package za.co.brightway.platform.publishing.dns;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.InitialDirContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Real MX lookups through the JDK's DNS provider (system resolver). */
@Component
public class JndiDnsMailLookup implements DnsMailLookup {

    private static final Logger log = LoggerFactory.getLogger(JndiDnsMailLookup.class);

    @Override
    public List<Mx> mxRecords(String domain) {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        env.put("java.naming.provider.url", "dns:");
        env.put("com.sun.jndi.dns.timeout.initial", "3000");
        env.put("com.sun.jndi.dns.timeout.retries", "1");
        List<Mx> records = new ArrayList<>();
        try {
            var ctx = new InitialDirContext(env);
            try {
                Attributes attrs = ctx.getAttributes(domain, new String[]{"MX"});
                Attribute mx = attrs.get("MX");
                if (mx != null) {
                    NamingEnumeration<?> all = mx.getAll();
                    while (all.hasMore()) {
                        parse(String.valueOf(all.next())).ifPresent(records::add);
                    }
                }
            } finally {
                ctx.close();
            }
        } catch (NamingException e) {
            log.debug("MX lookup for {} returned nothing: {}", domain, e.getMessage());
        }
        records.sort(Comparator.comparingInt(Mx::priority));
        return records;
    }

    /** Reads "10 mx.example.com." into its parts. Ignores anything that is not in that form. */
    static java.util.Optional<Mx> parse(String raw) {
        String[] parts = raw == null ? new String[0] : raw.trim().split("\\s+");
        if (parts.length != 2) {
            return java.util.Optional.empty();
        }
        try {
            String host = parts[1].toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) {
                host = host.substring(0, host.length() - 1);
            }
            return host.isEmpty() ? java.util.Optional.empty()
                    : java.util.Optional.of(new Mx(Integer.parseInt(parts[0]), host));
        } catch (NumberFormatException e) {
            return java.util.Optional.empty();
        }
    }
}
