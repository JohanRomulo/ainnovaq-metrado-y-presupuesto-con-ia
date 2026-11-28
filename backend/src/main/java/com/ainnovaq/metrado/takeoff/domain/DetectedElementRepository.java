package com.ainnovaq.metrado.takeoff.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DetectedElementRepository extends JpaRepository<DetectedElement, Long> {

	@Query("select e from DetectedElement e left join fetch e.parameter where e.drawingViewId in :viewIds order by e.id")
	List<DetectedElement> findByViews(@Param("viewIds") Collection<Long> viewIds);

	@Query("""
			select new com.ainnovaq.metrado.takeoff.domain.ElementRow(e.id, e.drawingViewId, e.elementClass,
			e.elementTypeId, e.reviewStatus, e.corrected, e.baseQuantity, e.baseUnit, e.outline, p.height, p.thickness)
			from DetectedElement e left join e.parameter p where e.drawingViewId in :viewIds order by e.id""")
	List<ElementRow> rowsOfViews(@Param("viewIds") Collection<Long> viewIds);

	List<DetectedElement> findByDrawingViewIdOrderById(Long drawingViewId);

	@Query("""
			select e.drawingViewId, count(e) from DetectedElement e where e.drawingViewId in :viewIds
			group by e.drawingViewId""")
	List<Object[]> countByViews(@Param("viewIds") Collection<Long> viewIds);

	@Modifying
	@Query("delete from DetectedElement e where e.drawingViewId in :viewIds")
	void deleteByViews(@Param("viewIds") Collection<Long> viewIds);

}
