package com.ainnovaq.metrado.catalog.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ElementTypeRepository extends JpaRepository<ElementType, Long> {

	List<ElementType> findAllByOrderByElementClassAscSortOrderAscIdAsc();

}
