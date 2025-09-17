package com.tyss.XML_Generation.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MapXmlRequest {
    private String mappingName;
    private String xml1;
}
