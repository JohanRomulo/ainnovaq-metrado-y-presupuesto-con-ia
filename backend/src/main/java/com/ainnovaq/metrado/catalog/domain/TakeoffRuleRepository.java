package com.ainnovaq.metrado.catalog.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TakeoffRuleRepository extends JpaRepository<TakeoffRule, Long> {

	List<TakeoffRule> findAllByOrderBySortOrderAscIdAsc();

	boolean existsByElementTypeElementClassAndMeasure(String elementClass, String measure);

	boolean existsByMeasure(String measure);

}
