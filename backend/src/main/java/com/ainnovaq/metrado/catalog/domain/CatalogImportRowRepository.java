package com.ainnovaq.metrado.catalog.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogImportRowRepository extends JpaRepository<CatalogImportRow, Long> {

	List<CatalogImportRow> findByImportIdOrderByRowNumber(Long importId);

}
