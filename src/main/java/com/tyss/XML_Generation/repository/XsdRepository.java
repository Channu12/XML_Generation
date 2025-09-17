package com.tyss.XML_Generation.repository;

import com.tyss.XML_Generation.entity.XsdFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface XsdRepository extends JpaRepository<XsdFile, Long> {
    Optional<XsdFile> findByFileName(String fileName);
}
