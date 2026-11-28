package com.ainnovaq.metrado.takeoff.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RemovedTakeoffRuleRepository extends JpaRepository<RemovedTakeoffRule, RemovedTakeoffRule.Key> {

	@Query("select r from RemovedTakeoffRule r where r.id.drawingSetId = :drawingSetId")
	List<RemovedTakeoffRule> findByDrawingSet(@Param("drawingSetId") Long drawingSetId);

}
