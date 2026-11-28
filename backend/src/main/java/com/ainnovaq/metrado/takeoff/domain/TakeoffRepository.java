package com.ainnovaq.metrado.takeoff.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TakeoffRepository extends JpaRepository<Takeoff, Long> {

	Optional<Takeoff> findFirstByDrawingSetIdOrderByVersionDesc(Long drawingSetId);

	@Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(4242, CAST(:drawingSetId AS int))) AS locked",
			nativeQuery = true)
	Integer lockDrawingSet(@Param("drawingSetId") Long drawingSetId);

}
