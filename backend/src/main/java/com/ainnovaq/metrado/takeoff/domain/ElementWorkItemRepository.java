package com.ainnovaq.metrado.takeoff.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ElementWorkItemRepository extends JpaRepository<ElementWorkItem, ElementWorkItem.Key> {

	@Query("select w from ElementWorkItem w where w.id.detectedElementId in :elementIds")
	List<ElementWorkItem> findByElements(@Param("elementIds") Collection<Long> elementIds);

	@Query("""
			select w from ElementWorkItem w where w.id.detectedElementId in
			(select e.id from DetectedElement e where e.drawingViewId in :viewIds)""")
	List<ElementWorkItem> findByViews(@Param("viewIds") Collection<Long> viewIds);

}
