package com.tyss.XML_Generation.service;

import org.springframework.stereotype.Service;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.StringReader;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@Service
public class ConversionService {
    private static final String XS_NS = "http://www.w3.org/2001/XMLSchema";
    private static final Random RANDOM = new Random();

    // ================= ENTRY =================
    public static String generateXml(String xsdString, int maxRepsUnbound, boolean includeOptionalParams) throws Exception {
        if (maxRepsUnbound <= 0) maxRepsUnbound = 1;

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        DocumentBuilder db = dbf.newDocumentBuilder();
        Document xsdDoc = db.parse(new InputSource(new StringReader(xsdString)));

        Element rootElement = findFirstGlobalElement(xsdDoc);
        if (rootElement == null) {
            throw new IllegalStateException("No global xs:element found in XSD");
        }

        Document xmlDoc = db.newDocument();
        Node generated = processElement(rootElement, xsdDoc.getDocumentElement(), xmlDoc, maxRepsUnbound, includeOptionalParams);
        xmlDoc.appendChild(xmlDoc.importNode(generated, true));

        return prettyPrint(xmlDoc);
    }

    // ================= PROCESS ELEMENT =================
    private static Node processElement(Element xsdElement,
                                       Element schemaRoot,
                                       Document xmlDoc,
                                       int maxRepsUnbound,
                                       boolean includeOptional) {

        if (xsdElement.hasAttribute("ref")) {
            String ref = localName(xsdElement.getAttribute("ref"));
            Element resolved = findGlobalElementByName(schemaRoot, ref);
            if (resolved == null) return null;
            return processElement(resolved, schemaRoot, xmlDoc, maxRepsUnbound, includeOptional);
        }

        String name = xsdElement.getAttribute("name");
        if (name == null || name.isEmpty()) return null;

        String minOccursStr = xsdElement.getAttribute("minOccurs");
        String maxOccursStr = xsdElement.getAttribute("maxOccurs");

        int minOccurs = minOccursStr.isEmpty() ? 1 : Integer.parseInt(minOccursStr);
        int maxOccurs;
        if (maxOccursStr.isEmpty()) {
            maxOccurs = 1;
        } else if ("unbounded".equals(maxOccursStr)) {
            maxOccurs = maxRepsUnbound;
        } else {
            maxOccurs = Integer.parseInt(maxOccursStr);
        }

        if (minOccurs == 0 && !includeOptional) {
            return null;
        }

        int occurrences = (minOccurs == maxOccurs) ? minOccurs :
                (minOccurs + RANDOM.nextInt(Math.max(1, maxOccurs - minOccurs + 1)));

        Element parent = null;
        for (int occ = 0; occ < occurrences; occ++) {
            Element created = xmlDoc.createElement(name);

            Element inlineSimple = firstChildElementByName(xsdElement, "simpleType");
            Element inlineComplex = firstChildElementByName(xsdElement, "complexType");

            if (inlineSimple != null) {
                Map<String, Object> restrictions = extractRestrictionsFromSimpleType(inlineSimple);
                String base = (String) restrictions.getOrDefault("base", "xs:string");
                String value = generateValueForRestrictions(base, restrictions, name);
                created.setTextContent(value);

            } else if (inlineComplex != null) {
                processComplexTypeBody(inlineComplex, schemaRoot, xmlDoc, created, maxRepsUnbound, includeOptional);

            } else if (xsdElement.hasAttribute("type")) {
                String typeName = localName(xsdElement.getAttribute("type"));

                Element simpleTypeDef = findSimpleTypeByName(schemaRoot, typeName);
                if (simpleTypeDef != null) {
                    Map<String, Object> restrictions = extractRestrictionsFromSimpleType(simpleTypeDef);
                    String base = (String) restrictions.getOrDefault("base", typeName);
                    String value = generateValueForRestrictions(base, restrictions, name);
                    created.setTextContent(value);

                } else {
                    Element complexTypeDef = findComplexTypeByName(schemaRoot, typeName);
                    if (complexTypeDef != null) {
                        processComplexTypeBody(complexTypeDef, schemaRoot, xmlDoc, created, maxRepsUnbound, includeOptional);
                    } else {
                        created.setTextContent(generateSampleForBuiltinType(typeName, name));
                    }
                }

            } else {
                // Final fallback
                created.setTextContent(generateSmartFallback(name));
            }

            if (parent == null) {
                parent = created;
            } else {
                parent.appendChild(created);
            }
        }
        return parent;
    }

    // ================= COMPLEX TYPE =================
    private static void processComplexTypeBody(Element complexType,
                                               Element schemaRoot,
                                               Document xmlDoc,
                                               Element xmlParent,
                                               int maxRepsUnbound,
                                               boolean includeOptional) {

        Element container = firstDescendantByNames(complexType, new String[]{"sequence", "choice", "all"});
        if (container != null) {
            String containerType = container.getLocalName();
            if ("sequence".equals(containerType) || "all".equals(containerType)) {
                NodeList children = container.getChildNodes();
                for (int i = 0; i < children.getLength(); i++) {
                    if (children.item(i) instanceof Element) {
                        Element child = (Element) children.item(i);
                        if ("element".equals(child.getLocalName())) {
                            Node generated = processElement(child, schemaRoot, xmlDoc, maxRepsUnbound, includeOptional);
                            if (generated != null) xmlParent.appendChild(xmlDoc.importNode(generated, true));
                        }
                    }
                }
            } else if ("choice".equals(containerType)) {
                List<Element> choices = new ArrayList<>();
                NodeList children = container.getChildNodes();
                for (int i = 0; i < children.getLength(); i++) {
                    if (children.item(i) instanceof Element) {
                        Element child = (Element) children.item(i);
                        if ("element".equals(child.getLocalName())) choices.add(child);
                    }
                }
                if (!choices.isEmpty()) {
                    Element pick = choices.get(RANDOM.nextInt(choices.size()));
                    Node generated = processElement(pick, schemaRoot, xmlDoc, maxRepsUnbound, includeOptional);
                    if (generated != null) xmlParent.appendChild(xmlDoc.importNode(generated, true));
                }
            }
        }
    }

    // ================= RESTRICTIONS =================
    private static Map<String, Object> extractRestrictionsFromSimpleType(Element simpleType) {
        Map<String, Object> out = new HashMap<>();
        Element restriction = firstDescendantByNames(simpleType, new String[]{"restriction"});
        if (restriction != null) {
            String base = restriction.getAttribute("base");
            if (base != null && !base.isEmpty()) out.put("base", localName(base));
            NodeList children = restriction.getChildNodes();
            List<String> enums = new ArrayList<>();
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i) instanceof Element) {
                    Element c = (Element) children.item(i);
                    String ln = c.getLocalName();
                    if ("enumeration".equals(ln)) enums.add(c.getAttribute("value"));
                    else out.put(ln, c.getAttribute("value"));
                }
            }
            if (!enums.isEmpty()) out.put("enumeration", enums);
        }
        return out;
    }

    // ================= VALUE GENERATION =================
    private static String generateValueForRestrictions(String baseType, Map<String, Object> restrictions, String elementName) {
        if (restrictions.containsKey("enumeration")) {
            @SuppressWarnings("unchecked")
            List<String> enums = (List<String>) restrictions.get("enumeration");
            if (!enums.isEmpty()) return enums.get(RANDOM.nextInt(enums.size()));
        }
        if (restrictions.containsKey("pattern")) {
            String pattern = (String) restrictions.get("pattern");
            String synthesized = synthesizeFromPattern(pattern);
            if (synthesized != null) return synthesized;
        }
        return generateSampleForBuiltinType(baseType, elementName);
    }

    private static String generateSampleForBuiltinType(String typeAttr, String elementName) {
        if (typeAttr == null) return generateSmartFallback(elementName);
        String base = localName(typeAttr);
        switch (base) {
            case "string": case "xs:string": return generateSmartFallback(elementName);
            case "integer": case "xs:integer": return String.valueOf(RANDOM.nextInt(1000));
            case "decimal": case "xs:decimal": return String.format(Locale.US, "%.2f", RANDOM.nextDouble() * 1000);
            case "boolean": case "xs:boolean": return RANDOM.nextBoolean() ? "true" : "false";
            case "date": case "xs:date": return LocalDate.now().toString();
            case "dateTime": case "xs:dateTime": return LocalDateTime.now().toString();
            default: return generateSmartFallback(elementName);
        }
    }

    private static String generateSmartFallback(String elementName) {
        if (elementName == null) return "Str" + RANDOM.nextInt(1000);
        elementName = elementName.toLowerCase();

        if (elementName.contains("msgid") || elementName.endsWith("id")) {
            return "ID" + RANDOM.nextInt(1000000);
        } else if (elementName.contains("date") || elementName.contains("dt") || elementName.contains("tm")) {
            return LocalDateTime.now().minusDays(RANDOM.nextInt(365))
                    .format(DateTimeFormatter.ISO_DATE_TIME);
        } else if (elementName.contains("amt") || elementName.contains("amount")) {
            return String.format(Locale.US, "%.2f", RANDOM.nextDouble() * 10000);
        } else if (elementName.contains("nb") || elementName.contains("count") || elementName.contains("txs")) {
            return String.valueOf(RANDOM.nextInt(1000));
        } else if (elementName.contains("ccy") || elementName.contains("cur")) {
            String[] currencies = {"USD", "EUR", "GBP", "JPY", "INR"};
            return currencies[RANDOM.nextInt(currencies.length)];
        } else if (elementName.contains("nm") || elementName.contains("name")) {
            return "Name" + RANDOM.nextInt(1000);
        }
        return "Str" + RANDOM.nextInt(1000);
    }

    // ================= PATTERN SYNTHESIS =================
    private static String synthesizeFromPattern(String pattern) {
        if (pattern == null || pattern.isEmpty()) return null;
        pattern = pattern.replaceAll("^\\^", "").replaceAll("\\$$", "");
        Matcher m = Pattern.compile("\\[([^\\]]+)\\]\\{(\\d+)(?:,(\\d+))?}").matcher(pattern);
        if (m.find()) {
            String pool = expandCharClass(m.group(1));
            int min = Integer.parseInt(m.group(2));
            int max = m.group(3) != null ? Integer.parseInt(m.group(3)) : min;
            int len = min + RANDOM.nextInt(max - min + 1);
            return randomFromPool(pool, len);
        }
        return "PatternVal";
    }

    private static String expandCharClass(String charClass) {
        StringBuilder pool = new StringBuilder();
        int idx = 0;
        while (idx < charClass.length()) {
            char c = charClass.charAt(idx);
            if (idx + 2 < charClass.length() && charClass.charAt(idx + 1) == '-') {
                for (char ch = c; ch <= charClass.charAt(idx + 2); ch++) pool.append(ch);
                idx += 3;
            } else {
                pool.append(c);
                idx++;
            }
        }
        return pool.toString();
    }

    private static String randomFromPool(String pool, int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) sb.append(pool.charAt(RANDOM.nextInt(pool.length())));
        return sb.toString();
    }

    // ================= DOM UTILS =================
    private static Element findFirstGlobalElement(Document xsdDoc) {
        NodeList elements = xsdDoc.getElementsByTagNameNS(XS_NS, "element");
        return elements.getLength() > 0 ? (Element) elements.item(0) : null;
    }

    private static Element findGlobalElementByName(Element schemaRoot, String name) {
        NodeList elements = schemaRoot.getElementsByTagNameNS(XS_NS, "element");
        for (int i = 0; i < elements.getLength(); i++) {
            Element el = (Element) elements.item(i);
            if (name.equals(el.getAttribute("name"))) return el;
        }
        return null;
    }

    private static Element findComplexTypeByName(Element schemaRoot, String name) {
        NodeList types = schemaRoot.getElementsByTagNameNS(XS_NS, "complexType");
        for (int i = 0; i < types.getLength(); i++) {
            Element el = (Element) types.item(i);
            if (name.equals(el.getAttribute("name"))) return el;
        }
        return null;
    }

    private static Element findSimpleTypeByName(Element schemaRoot, String name) {
        NodeList types = schemaRoot.getElementsByTagNameNS(XS_NS, "simpleType");
        for (int i = 0; i < types.getLength(); i++) {
            Element el = (Element) types.item(i);
            if (name.equals(el.getAttribute("name"))) return el;
        }
        return null;
    }

    private static Element firstChildElementByName(Element parent, String localName) {
        NodeList nl = parent.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            if (nl.item(i) instanceof Element) {
                Element e = (Element) nl.item(i);
                if (localName.equals(e.getLocalName()) && XS_NS.equals(e.getNamespaceURI())) return e;
            }
        }
        return null;
    }

    private static Element firstDescendantByNames(Element parent, String[] names) {
        for (String name : names) {
            NodeList nl = parent.getElementsByTagNameNS(XS_NS, name);
            if (nl.getLength() > 0) return (Element) nl.item(0);
        }
        return null;
    }

    private static String localName(String qNameOrUri) {
        int colon = qNameOrUri.indexOf(':');
        return colon >= 0 ? qNameOrUri.substring(colon + 1) : qNameOrUri;
    }

    private static String prettyPrint(Document doc) throws Exception {
        Transformer tf = TransformerFactory.newInstance().newTransformer();
        tf.setOutputProperty(OutputKeys.INDENT, "yes");
        tf.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        StringWriter sw = new StringWriter();
        tf.transform(new DOMSource(doc), new StreamResult(sw));
        return sw.toString();
    }
}
