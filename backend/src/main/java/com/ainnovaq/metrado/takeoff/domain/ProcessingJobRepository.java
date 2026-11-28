package com.ainnovaq.metrado.takeoff.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessingJobRepository extends JpaRepository<ProcessingJob, Long> {

	Optional<ProcessingJob> findFirstByDrawingSetIdOrderByStartedAtDescIdDesc(Long drawingSetId);

	List<ProcessingJob> findByStatus(ProcessingJob.Status status);

}
