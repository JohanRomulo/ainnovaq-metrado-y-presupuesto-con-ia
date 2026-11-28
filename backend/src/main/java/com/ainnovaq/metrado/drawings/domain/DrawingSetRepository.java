package com.ainnovaq.metrado.drawings.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DrawingSetRepository extends JpaRepository<DrawingSet, Long> {

	@Query("select coalesce(max(s.version), 0) from DrawingSet s where s.projectId = :projectId")
	int findLastVersion(@Param("projectId") Long projectId);

	List<DrawingSet> findByProjectIdOrderByVersionDesc(Long projectId);

	long countByProjectId(Long projectId);

	@Query("select distinct s.projectId from DrawingSet s")
	List<Long> findProjectIds();

	Optional<DrawingSet> findFirstByProjectIdAndVersionLessThanOrderByVersionDesc(Long projectId, int version);

}
