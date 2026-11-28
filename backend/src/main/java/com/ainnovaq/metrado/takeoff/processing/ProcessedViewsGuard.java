package com.ainnovaq.metrado.takeoff.processing;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.drawings.ProcessedViews;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.takeoff.domain.DetectedElementRepository;
import com.ainnovaq.metrado.takeoff.domain.ProcessingJob;
import com.ainnovaq.metrado.takeoff.domain.ProcessingJobRepository;
import com.ainnovaq.metrado.takeoff.domain.Takeoff;
import com.ainnovaq.metrado.takeoff.domain.TakeoffRepository;
import com.ainnovaq.metrado.takeoff.domain.TakeoffService;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
class ProcessedViewsGuard implements ProcessedViews {

	private final DetectedElementRepository elements;

	private final ProcessingJobRepository jobs;

	private final TakeoffRepository takeoffs;

	private final TakeoffService takeoffService;

	ProcessedViewsGuard(DetectedElementRepository elements, ProcessingJobRepository jobs, TakeoffRepository takeoffs,
			TakeoffService takeoffService) {
		this.elements = elements;
		this.jobs = jobs;
		this.takeoffs = takeoffs;
		this.takeoffService = takeoffService;
	}

	@Override
	public void requireChangeable(Long drawingSetId) {
		takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId).filter(Takeoff::isApproved).ifPresent(t -> {
			throw new BusinessRuleException("TAKEOFF_APPROVED",
					"The takeoff of this drawing set is approved; upload a new version to change its sheets");
		});
		jobs.findFirstByDrawingSetIdOrderByStartedAtDescIdDesc(drawingSetId)
			.filter(ProcessingJob::isRunning)
			.ifPresent(j -> {
				throw new BusinessRuleException("PROCESSING_IN_PROGRESS", "The drawing set is being processed");
			});
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, Long> elementCounts(Collection<Long> viewIds) {
		if (viewIds.isEmpty()) {
			return Map.of();
		}
		return elements.countByViews(viewIds)
			.stream()
			.collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
	}

	@Override
	public void removeElements(Long drawingSetId, Collection<Long> viewIds) {
		if (elementCounts(viewIds).isEmpty()) {
			return;
		}
		elements.deleteByViews(viewIds);
		elements.flush();
		takeoffService.recalculate(drawingSetId);
	}

}
