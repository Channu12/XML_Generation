package com.tyss.XML_Generation.controller;

import com.tyss.XML_Generation.dto.ApiResponse;
import com.tyss.XML_Generation.dto.MapXmlRequest;
import com.tyss.XML_Generation.dto.MappingRequest;
import com.tyss.XML_Generation.entity.XmlMapping;
import com.tyss.XML_Generation.entity.XsdFile;
import com.tyss.XML_Generation.repository.XmlMappingRepository;
import com.tyss.XML_Generation.repository.XsdRepository;
import com.tyss.XML_Generation.service.ConversionService;
import com.tyss.XML_Generation.service.XmlGenerationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/")
@CrossOrigin(origins = "*")
public class XmlGenerationController {

    @Autowired
    private XmlGenerationService xmlGenerationService;

    @Autowired
    private XsdRepository xsdRepository;

    @Autowired
    private XmlMappingRepository xmlMappingRepository;

    @Autowired
    private ConversionService conversionService;

    // 1. Get list of XSD files
    @GetMapping("/xsdList")
    public ApiResponse<List<String>> listXsds() {
        try {
            return ApiResponse.success(xmlGenerationService.listFiles());
        } catch (Exception e) {
            return ApiResponse.error(1001, "Failed to fetch XSD list: " + e.getMessage());
        }
    }

    // 2. Load one XSD content
    @GetMapping("/loadXsd/{fileName}")
    public ApiResponse<String> loadXsd(@PathVariable String fileName) {
        try {
            String content = xmlGenerationService.loadFile(fileName);
            return ApiResponse.success(content);
        } catch (NoSuchElementException e) {
            return ApiResponse.error(404, "XSD not found: " + fileName);
        } catch (Exception e) {
            return ApiResponse.error(1002, "Error loading XSD: " + e.getMessage());
        }
    }

    // Upload Xsd
    @PostMapping("/uploadXsd")
    public ApiResponse<String> uploadXsd(@RequestParam("file") MultipartFile file) {
        try {
            xmlGenerationService.save(file);
            return ApiResponse.success("File uploaded successfully: " + file.getOriginalFilename());
        } catch (IllegalArgumentException e) {
            return ApiResponse.error(409, e.getMessage()); // 409 Conflict
        } catch (Exception e) {
            return ApiResponse.error(500, "Error uploading XSD: " + e.getMessage());
        }
    }

    @PostMapping(value = "/generate-xml", consumes = "multipart/form-data")
    public ApiResponse<String> generateXml(
            @RequestParam("xsdFileName") String xsdFileName,
            @RequestParam("maxRepsUnbound") Integer maxRepsUnbound,
            @RequestParam("includeOptionalParams") Boolean includeOptionalParams
    ) {
        try {
            // Step 1: load XSD entity from DB
            XsdFile xsdFile = xsdRepository.findByFileName(xsdFileName)
                    .orElseThrow(() -> new IllegalArgumentException("XSD not found: " + xsdFileName));

            // Step 2: get its content
            String xsdContent = xsdFile.getContent();

            // Step 3: call service with XSD content string
            String xml = conversionService.generateXml(xsdContent, maxRepsUnbound, includeOptionalParams);

            return ApiResponse.success(xml);
        } catch (IllegalArgumentException e) {
            return ApiResponse.error(404, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ApiResponse.error(500, "Failed to generate XML: " + e.getMessage());
        }
    }

    @PostMapping(value = "/extract-fields", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<List<String>>> extractFields(
            @RequestParam("xsdFileName") String file,
            @RequestParam("maxRepsUnbound") int maxRepsUnbound,
            @RequestParam("includeOptionalParams") boolean includeOptionalElements) {
        try {
        String xsdContent = xsdRepository.findByFileName(file)
                .map(XsdFile::getContent)
                .orElseThrow(() -> new RuntimeException("XSD not found in DB: " + file));

        String xmlContent = xmlGenerationService.generateXml(xsdContent, maxRepsUnbound, includeOptionalElements);
        List<String> fields = xmlGenerationService.extractFields(xmlContent);
        return ResponseEntity.ok(ApiResponse.success(fields));

        } catch (Exception e) {
            return ResponseEntity
                    .internalServerError()
                    .body(ApiResponse.error(500, "Error processing XML: " + e.getMessage()));
        }
    }

    @PostMapping("/save-mapping")
    public ApiResponse<?> saveMapping(@RequestBody MappingRequest request) {
        return xmlGenerationService.saveMapping(request);
    }

    @GetMapping("/list-field-mapping")
    public ApiResponse<List<XmlMapping>> getMappingByName() {
        try {
            return ApiResponse.success(xmlGenerationService.listFieldMappings());
        } catch (Exception e) {
            return ApiResponse.error(1001, "Failed to fetch mapping list: " + e.getMessage());
        }
    }

    @PostMapping("/map-xml-data")
    public ApiResponse<?> mapXmlData(@RequestBody MapXmlRequest request) {
        try {
            // 1. Get mapping details from DB
            XmlMapping mappingEntity = xmlMappingRepository.findByName(request.getMappingName())
                    .orElseThrow(() -> new RuntimeException("Mapping not found"));

            // 2. Take xml1 directly from user
            String xml1 = request.getXml1();

            // 3. Generate xml2 based on DB values
            String xml2 = xmlGenerationService.generateXml(
                    xmlGenerationService.loadFile(mappingEntity.getToXsd()),
                    mappingEntity.getToMaxRepsUnbound(),
                    mappingEntity.isToIncludeParams()
            );

            // 4. Get field mappings from DB
            Map<String, String> fieldMappings = mappingEntity.getMappings();

            // 5. Map xml1 -> xml2
            String updatedXml = xmlGenerationService.mapXmlData(fieldMappings, xml1, xml2);

            return ApiResponse.success(updatedXml);

        } catch (Exception e) {
            return ApiResponse.error(1001, "Failed to map xml data: " + e.getMessage());
        }
    }

    // Update Mapping by name
    @PutMapping("/update-mapping/{name}")
    public ApiResponse<?> updateMapping(@PathVariable String name, @RequestBody MappingRequest request) {
        try {
            return xmlGenerationService.updateMapping(name, request);
        } catch (Exception e) {
            return ApiResponse.error(500, "Error updating mapping: " + e.getMessage());
        }
    }

    // Delete Mapping by name
    @DeleteMapping("/delete-mapping/{name}")
    public ApiResponse<?> deleteMapping(@PathVariable String name) {
        try {
            return xmlGenerationService.deleteMapping(name);
        } catch (Exception e) {
            return ApiResponse.error(500, "Error deleting mapping: " + e.getMessage());
        }
    }


}
