package za.co.brightway.platform.publishing.dns;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.InitialDirContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Real TXT lookups through the JDK's DNS provider (system resolver). */
@Component
public class JndiDnsTxtVerifier implements DnsTxtVerifier {

    private static final Logger log = LoggerFactory.getLogger(JndiDnsTxtVerifier.class);

    @Override
    public List<String> txtRecords(String name) {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        env.put("java.naming.provider.url", "dns:");
        env.put("com.sun.jndi.dns.timeout.initial", "3000");
        env.put("com.sun.jndi.dns.timeout.retries", "1");
        List<String> values = new ArrayList<>();
        try {
            var ctx = new InitialDirContext(env);
            try {
                Attributes attrs = ctx.getAttributes(name, new String[]{"TXT"});
                Attribute txt = attrs.get("TXT");
                if (txt != null) {
                    NamingEnumeration<?> all = txt.getAll();
                    while (all.hasMore()) {
                        values.add(String.valueOf(all.next()).replace("\"", "").trim());
                    }
                }
            } finally {
                ctx.close();
            }
        } catch (NamingException e) {
            log.debug("TXT lookup for {} returned nothing: {}", name, e.getMessage());
        }
        return values;
    }
}
