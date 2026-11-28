package com.ainnovaq.metrado.takeoff.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SupportRowRepository extends JpaRepository<SupportRow, Long> {

	List<SupportRow> findByDrawingSetIdOrderById(Long drawingSetId);

}
