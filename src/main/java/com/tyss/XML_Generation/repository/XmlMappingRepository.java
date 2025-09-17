package com.tyss.XML_Generation.repository;

import com.tyss.XML_Generation.entity.XmlMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface XmlMappingRepository extends JpaRepository<XmlMapping, Long> {
    Optional<XmlMapping> findByName(String name);
}
