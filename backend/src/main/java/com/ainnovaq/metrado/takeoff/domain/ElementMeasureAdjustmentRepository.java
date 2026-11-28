package com.ainnovaq.metrado.takeoff.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ElementMeasureAdjustmentRepository
		extends JpaRepository<ElementMeasureAdjustment, ElementMeasureAdjustment.Key> {

	@Query("select a from ElementMeasureAdjustment a where a.id.detectedElementId in :elementIds")
	List<ElementMeasureAdjustment> findByElements(@Param("elementIds") Collection<Long> elementIds);

	@Query("""
			select a from ElementMeasureAdjustment a where a.id.detectedElementId in
			(select e.id from DetectedElement e where e.drawingViewId in :viewIds)""")
	List<ElementMeasureAdjustment> findByViews(@Param("viewIds") Collection<Long> viewIds);

}
