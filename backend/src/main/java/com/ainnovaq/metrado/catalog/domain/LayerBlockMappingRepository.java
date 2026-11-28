package com.ainnovaq.metrado.catalog.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LayerBlockMappingRepository extends JpaRepository<LayerBlockMapping, Long> {

	List<LayerBlockMapping> findAllByOrderByNameAsc();

	boolean existsByNameAndIdNot(String name, Long id);

	@Query(value = "SELECT EXISTS (SELECT 1 FROM detected_elements WHERE layer_block_mapping_id = :id)",
			nativeQuery = true)
	boolean isUsedByDetectedElements(@Param("id") Long id);

}
