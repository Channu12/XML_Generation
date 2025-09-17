package com.tyss.XML_Generation.service;

import com.tyss.XML_Generation.dto.ApiResponse;
import com.tyss.XML_Generation.dto.MappingRequest;
import com.tyss.XML_Generation.entity.XmlMapping;
import com.tyss.XML_Generation.entity.XsdFile;
import com.tyss.XML_Generation.repository.XmlMappingRepository;
import com.tyss.XML_Generation.repository.XsdRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;

import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.io.StringWriter;

@Service
public class XmlGenerationService {

    @Autowired
    private XsdRepository xsdRepository;

    @Autowired
    private XmlMappingRepository xmlMappingRepository;

    public XsdFile save(MultipartFile file) throws IOException {
        String fileName = file.getOriginalFilename();

        // Check if file already exists
        if (xsdRepository.findByFileName(fileName).isPresent()) {
            throw new IllegalArgumentException("File with name '" + fileName + "' already exists.");
        }

        XsdFile entity = new XsdFile();
        entity.setFileName(fileName);
        entity.setContent(new String(file.getBytes(), StandardCharsets.UTF_8));
        return xsdRepository.save(entity);
    }

    public List<String> listFiles() {
        return xsdRepository.findAll().stream()
                .map(XsdFile::getFileName)
                .toList();
    }

    public String loadFile(String fileName) {
        return xsdRepository.findByFileName(fileName)
                .map(XsdFile::getContent)
                .orElse(null);
    }

    public String generateXml(String fileContent, int maxRepetitionOfUnboundElements, boolean includeOptionalParams) {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n" +
                "<Document>\n" +
                "    <FIToFICstmrCdtTrf>\n" +
                "        <GrpHdr>\n" +
                "            <MsgId>w8CNnAUHszNai0JL58zzSOVFhKEoBSvzte1</MsgId>\n" +
                "            <CreDtTm>2023-07-15T18:20:34</CreDtTm>\n" +
                "            <NbOfTxs>4602268</NbOfTxs>\n" +
                "            <SttlmInf>\n" +
                "                <SttlmMtd>INGA</SttlmMtd>\n" +
                "            </SttlmInf>\n" +
                "        </GrpHdr>\n" +
                "        <CdtTrfTxInf>\n" +
                "            <PmtId>\n" +
                "                <EndToEndId>2Jm0XbMFKdURNU4Lcs6e0pNQ3Yoo6feFi4y</EndToEndId>\n" +
                "            </PmtId>\n" +
                "            <IntrBkSttlmAmt Ccy=\"USD\"/>\n" +
                "            <ChrgBr>SLEV</ChrgBr>\n" +
                "            <Dbtr/>\n" +
                "            <DbtrAgt>\n" +
                "                <FinInstnId/>\n" +
                "            </DbtrAgt>\n" +
                "            <CdtrAgt>\n" +
                "                <FinInstnId/>\n" +
                "            </CdtrAgt>\n" +
                "            <Cdtr/>\n" +
                "        </CdtTrfTxInf>\n" +
                "    </FIToFICstmrCdtTrf>\n" +
                "</Document>\n";

        return xml;
    }

    public List<String> extractFields(String xmlContent) throws Exception {

        List<String> fields = new ArrayList<>();
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setIgnoringElementContentWhitespace(true);
        DocumentBuilder builder = factory.newDocumentBuilder();

        // Parse XML string directly
        Document doc = builder.parse(new InputSource(new StringReader(xmlContent)));
        doc.getDocumentElement().normalize();

        traverse(doc.getDocumentElement(), "", fields);
        return fields;
    }

    private static void traverse(Element element, String path, List<String> fields) {
        String currentPath = path.isEmpty()
                ? element.getTagName()
                : path + "/" + element.getTagName();
        fields.add(currentPath);

        // Attributes also as fields
        NamedNodeMap attrs = element.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            fields.add(currentPath + "/@" + attrs.item(i).getNodeName());
        }

        // Child elements
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element) {
                traverse((Element) child, currentPath, fields);
            }
        }
    }

    public ApiResponse<?> saveMapping(MappingRequest request) {
        // check if name already exists
        if (xmlMappingRepository.findByName(request.getName()).isPresent()) {
            return ApiResponse.error(400, "Mapping name already exists");
        }

        XmlMapping mapping = XmlMapping.builder()
                .name(request.getName())
                .fromXsd(request.getFromXsd())
                .fromMaxRepsUnbound(request.getFromMaxRepsUnbound())
                .fromIncludeParams(request.isFromIncludeParams())
                .toXsd(request.getToXsd())
                .toMaxRepsUnbound(request.getToMaxRepsUnbound())
                .toIncludeParams(request.isToIncludeParams())
                .mappings(request.getMappings())
                .build();

        xmlMappingRepository.save(mapping);
        return ApiResponse.success("Mapping saved successfully with name: " + request.getName());
    }

    public Map<String, String> getMappingByName(String name) {
        return xmlMappingRepository.findByName(name)
                .map(XmlMapping::getMappings)
                .orElseThrow(() -> new RuntimeException("Mapping not found: " + name));
    }

    public String mapXmlData(Map<String, String> fieldMapping, String xml1, String xml2) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();

        // Parse both XMLs from string
        Document doc1 = builder.parse(new InputSource(new StringReader(xml1)));
        Document doc2 = builder.parse(new InputSource(new StringReader(xml2)));

        XPath xPath = XPathFactory.newInstance().newXPath();

        for (Map.Entry<String, String> entry : fieldMapping.entrySet()) {
            String sourcePath = entry.getKey();
            String targetPath = entry.getValue();

            // Get value from xml1
            Node sourceNode = (Node) xPath.evaluate("/" + sourcePath, doc1, XPathConstants.NODE);
            if (sourceNode != null && sourceNode.getTextContent() != null) {
                String value = sourceNode.getTextContent();

                // Set value in xml2
                Node targetNode = (Node) xPath.evaluate("/" + targetPath, doc2, XPathConstants.NODE);
                if (targetNode != null) {
                    targetNode.setTextContent(value);
                }
            }
        }

        // Convert updated doc2 back to String
        TransformerFactory tf = TransformerFactory.newInstance();
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");

        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(doc2), new StreamResult(writer));

        return writer.toString();
    }

    public List<XmlMapping> listFieldMappings() {
        return xmlMappingRepository.findAll();
    }

    public ApiResponse<?> updateMapping(String name, MappingRequest request) {
        Optional<XmlMapping> existing = xmlMappingRepository.findByName(name);
        if (existing.isEmpty()) {
            return ApiResponse.error(404, "Mapping with name '" + name + "' not found");
        }

        XmlMapping mapping = existing.get();
        mapping.setFromXsd(request.getFromXsd());
        mapping.setFromMaxRepsUnbound(request.getFromMaxRepsUnbound());
        mapping.setFromIncludeParams(request.isFromIncludeParams());
        mapping.setToXsd(request.getToXsd());
        mapping.setToMaxRepsUnbound(request.getToMaxRepsUnbound());
        mapping.setToIncludeParams(request.isToIncludeParams());
        mapping.setMappings(request.getMappings());

        xmlMappingRepository.save(mapping);
        return ApiResponse.success("Mapping updated successfully");
    }

    public ApiResponse<?> deleteMapping(String name) {
        Optional<XmlMapping> existing = xmlMappingRepository.findByName(name);
        if (existing.isEmpty()) {
            return ApiResponse.error(404, "Mapping with name '" + name + "' not found");
        }
        xmlMappingRepository.delete(existing.get());
        return ApiResponse.success("Mapping deleted successfully");
    }


}
