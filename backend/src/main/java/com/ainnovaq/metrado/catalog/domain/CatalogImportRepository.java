package com.ainnovaq.metrado.catalog.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogImportRepository extends JpaRepository<CatalogImport, Long> {

	List<CatalogImport> findAllByOrderByCreatedAtDesc();

	List<CatalogImport> findByFileHashAndStatusAndIdNot(String fileHash, CatalogImport.Status status, Long id);

}
