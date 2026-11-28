package com.ainnovaq.metrado.drawings.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HeightSuggestionRepository extends JpaRepository<HeightSuggestion, Long> {

	List<HeightSuggestion> findByDrawingIdInOrderById(Collection<Long> drawingIds);

	@Modifying
	@Query("delete from HeightSuggestion h where h.drawingId = :drawingId")
	void deleteByDrawing(@Param("drawingId") Long drawingId);

}
