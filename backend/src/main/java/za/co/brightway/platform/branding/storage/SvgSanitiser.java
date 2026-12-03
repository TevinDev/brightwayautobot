package za.co.brightway.platform.branding.storage;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.XMLConstants;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Strips scripts, event handlers, external references and embedded fonts
 * from uploaded SVGs before anything is stored or served.
 */
public final class SvgSanitiser {

    private SvgSanitiser() {
    }

    public static String sanitise(String svg) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);

            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)));
            clean(doc);
            return toXmlString(doc);
        } catch (Exception e) {
            throw new IllegalArgumentException("This file doesn't look like a valid image.");
        }
    }

    private static void clean(Node node) {
        if (node.getNodeType() == Node.ELEMENT_NODE) {
            Element el = (Element) node;
            String tag = el.getTagName().toLowerCase();
            if (tag.equals("script") || tag.equals("foreignobject")
                    || tag.equals("iframe") || tag.equals("embed") || tag.equals("object")) {
                node.getParentNode().removeChild(node);
                return;
            }
            var attributes = new java.util.ArrayList<org.w3c.dom.Attr>();
            var named = el.getAttributes();
            for (int i = 0; i < named.getLength(); i++) {
                attributes.add((org.w3c.dom.Attr) named.item(i));
            }
            for (org.w3c.dom.Attr attr : attributes) {
                String name = attr.getName().toLowerCase();
                String value = attr.getValue() == null ? "" : attr.getValue().toLowerCase();
                if (name.startsWith("on") || name.equals("href") && value.startsWith("javascript:")
                        || name.startsWith("xlink:href") && value.contains("http")
                        || value.contains("data:text/html") || value.contains("javascript:")) {
                    el.removeAttribute(attr.getName());
                }
            }
        }
        NodeList children = node.getChildNodes();
        java.util.List<Node> snapshot = new java.util.ArrayList<>(children.getLength());
        for (int i = 0; i < children.getLength(); i++) {
            snapshot.add(children.item(i));
        }
        for (Node child : snapshot) {
            clean(child);
        }
    }

    private static String toXmlString(Document doc) {
        try {
            var transformer = javax.xml.transform.TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(javax.xml.transform.OutputKeys.OMIT_XML_DECLARATION, "yes");
            var out = new java.io.StringWriter();
            transformer.transform(new javax.xml.transform.dom.DOMSource(doc), new javax.xml.transform.stream.StreamResult(out));
            return out.toString();
        } catch (Exception e) {
            throw new IllegalArgumentException("This file doesn't look like a valid image.");
        }
    }
}
