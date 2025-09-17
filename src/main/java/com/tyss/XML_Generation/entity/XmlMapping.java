package com.tyss.XML_Generation.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.Map;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "xml_mapping", uniqueConstraints = {
        @UniqueConstraint(columnNames = "name")
})
public class XmlMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    private String fromXsd;
    private int fromMaxRepsUnbound;
    private boolean fromIncludeParams;

    private String toXsd;
    private int toMaxRepsUnbound;
    private boolean toIncludeParams;

    @ElementCollection
    @CollectionTable(name = "xml_mapping_fields", joinColumns = @JoinColumn(name = "mapping_id"))
    @MapKeyColumn(name = "from_field")
    @Column(name = "to_field")
    private Map<String, String> mappings;
}
