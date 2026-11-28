package com.ainnovaq.metrado.drawings.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DrawingRepository extends JpaRepository<Drawing, Long> {

	@Query("""
			select d from Drawing d join fetch d.drawingSet s
			where s.projectId = :projectId and s.id <> :drawingSetId and d.fileHash in :hashes
			order by s.version""")
	List<Drawing> findCopiesInOtherSets(@Param("projectId") Long projectId,
			@Param("drawingSetId") Long drawingSetId, @Param("hashes") Collection<String> hashes);

}
