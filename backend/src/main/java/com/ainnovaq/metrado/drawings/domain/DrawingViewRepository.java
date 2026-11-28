package com.ainnovaq.metrado.drawings.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DrawingViewRepository extends JpaRepository<DrawingView, Long> {

	@Query("""
			select v.id from DrawingView v join v.sheet s join s.drawing d
			where d.drawingSet.id = :drawingSetId order by v.id""")
	List<Long> findIdsByDrawingSet(@Param("drawingSetId") Long drawingSetId);

	@Query("select d.drawingSet.id from DrawingView v join v.sheet s join s.drawing d where v.id = :viewId")
	Optional<Long> findDrawingSetId(@Param("viewId") Long viewId);

}
