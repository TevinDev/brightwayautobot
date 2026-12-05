package za.co.brightway.platform.branding.ai;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import za.co.brightway.platform.branding.service.PngTranscoder;
import za.co.brightway.platform.branding.storage.SvgSanitiser;

/**
 * Strict gate for model-generated SVG. Model output is untrusted: only a small set of
 * drawing elements is allowed, the size is capped, the business name must appear in the
 * text (models misspell), and the result must render to a PNG.
 */
@Component
public class AiSvgValidator {

    static final int MAX_CHARS = 20_000;
    static final int MAX_ELEMENTS = 300;
    private static final Set<String> ALLOWED_ELEMENTS = Set.of(
            "svg", "g", "defs", "path", "rect", "circle", "ellipse", "line", "polyline",
            "polygon", "text", "tspan", "lineargradient", "radialgradient", "stop", "title");

    private final PngTranscoder png;

    public AiSvgValidator(PngTranscoder png) {
        this.png = png;
    }

    /** Returns the cleaned SVG, or empty if the candidate is unacceptable. */
    public Optional<String> validate(String candidate, String businessName) {
        if (candidate == null || candidate.isBlank() || candidate.length() > MAX_CHARS) {
            return Optional.empty();
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(candidate.trim().getBytes(StandardCharsets.UTF_8)));
            Element root = doc.getDocumentElement();
            if (!"svg".equalsIgnoreCase(root.getTagName())) {
                return Optional.empty();
            }
            int[] count = {0};
            if (!elementsAndAttributesAllowed(root, count)) {
                return Optional.empty();
            }
            if (!nameAppears(doc, businessName)) {
                return Optional.empty();
            }
            // Normalise the frame so every logo has the same canvas as template logos.
            root.setAttribute("xmlns", "http://www.w3.org/2000/svg");
            root.setAttribute("viewBox", "0 0 520 160");
            root.setAttribute("width", "520");
            root.setAttribute("height", "160");
            root.setAttribute("role", "img");
            root.setAttribute("aria-label", businessName);

            String cleaned = SvgSanitiser.sanitise(serialise(doc));
            png.toPng(cleaned, 256); // must be renderable
            return Optional.of(cleaned);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private boolean elementsAndAttributesAllowed(Node node, int[] count) {
        if (node.getNodeType() == Node.ELEMENT_NODE) {
            if (++count[0] > MAX_ELEMENTS) {
                return false;
            }
            Element el = (Element) node;
            if (!ALLOWED_ELEMENTS.contains(el.getTagName().toLowerCase(Locale.ROOT))) {
                return false;
            }
            NamedNodeMap attrs = el.getAttributes();
            List<String> toRemove = new ArrayList<>();
            for (int i = 0; i < attrs.getLength(); i++) {
                String name = attrs.item(i).getNodeName().toLowerCase(Locale.ROOT);
                String value = attrs.item(i).getNodeValue().toLowerCase(Locale.ROOT);
                boolean namespaceDecl = name.equals("xmlns") || name.startsWith("xmlns:");
                if (value.contains("javascript:") || value.contains("data:")
                        || (!namespaceDecl && (value.contains("http:") || value.contains("https:")))
                        || value.matches(".*url\\(\\s*[^#\\s].*")) {
                    return false;
                }
                if (namespaceDecl && !name.equals("xmlns")) {
                    toRemove.add(attrs.item(i).getNodeName()); // e.g. xmlns:xlink is not needed
                }
                if (name.startsWith("on") || name.equals("style")
                        || name.equals("href") || name.equals("xlink:href")) {
                    toRemove.add(attrs.item(i).getNodeName());
                }
            }
            toRemove.forEach(el::removeAttribute);
        }
        for (Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c.getNodeType() == Node.CDATA_SECTION_NODE
                    || c.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE
                    || c.getNodeType() == Node.ENTITY_REFERENCE_NODE) {
                return false;
            }
            if (!elementsAndAttributesAllowed(c, count)) {
                return false;
            }
        }
        return true;
    }

    private boolean nameAppears(Document doc, String businessName) {
        StringBuilder texts = new StringBuilder();
        var nodes = doc.getElementsByTagName("text");
        for (int i = 0; i < nodes.getLength(); i++) {
            texts.append(nodes.item(i).getTextContent()).append(' ');
        }
        String haystack = normalise(texts.toString());
        String needle = normalise(businessName);
        // Names longer than 26 characters are clipped in template logos; allow the same here.
        if (needle.length() > 20) {
            needle = needle.substring(0, 20);
        }
        return !needle.isEmpty() && haystack.contains(needle);
    }

    private static String normalise(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static String serialise(Document doc) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        var transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        StringWriter out = new StringWriter();
        transformer.transform(new DOMSource(doc), new StreamResult(out));
        return out.toString();
    }
}
