package com.tyss.XML_Generation.dto;

import lombok.Builder;
import lombok.Data;
import java.util.Map;

@Data
@Builder
public class MappingRequest {
    private String name;
    private String fromXsd;
    private int fromMaxRepsUnbound;
    private boolean fromIncludeParams;

    private String toXsd;
    private int toMaxRepsUnbound;
    private boolean toIncludeParams;

    private Map<String, String> mappings;
}
