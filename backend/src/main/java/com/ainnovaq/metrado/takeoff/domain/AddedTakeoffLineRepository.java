package com.ainnovaq.metrado.takeoff.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AddedTakeoffLineRepository extends JpaRepository<AddedTakeoffLine, Long> {

	List<AddedTakeoffLine> findByDrawingSetIdOrderById(Long drawingSetId);

}
