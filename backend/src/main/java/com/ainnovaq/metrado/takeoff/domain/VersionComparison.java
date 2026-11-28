package com.ainnovaq.metrado.takeoff.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ComparedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ComparedPair;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Comparison;
import com.ainnovaq.metrado.shared.aiservice.DrawingReader;
import com.ainnovaq.metrado.takeoff.ChangeStatus;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class VersionComparison {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final DrawingLookup drawings;

	private final DetectedElementRepository elements;

	private final ElementWorkItemRepository chosenWorkItems;

	private final DrawingReader aiService;

	private final ElementMeasureAdjustmentRepository adjustments;

	private final RemovedTakeoffRuleRepository removedRules;

	private final AddedTakeoffLineRepository addedLines;

	private final SupportRowRepository supportRows;

	VersionComparison(DrawingLookup drawings, DetectedElementRepository elements,
			ElementWorkItemRepository chosenWorkItems, DrawingReader aiService,
			ElementMeasureAdjustmentRepository adjustments, RemovedTakeoffRuleRepository removedRules,
			AddedTakeoffLineRepository addedLines, SupportRowRepository supportRows) {
		this.adjustments = adjustments;
		this.removedRules = removedRules;
		this.addedLines = addedLines;
		this.supportRows = supportRows;
		this.drawings = drawings;
		this.elements = elements;
		this.chosenWorkItems = chosenWorkItems;
		this.aiService = aiService;
	}

	public void compareWithPrevious(Long drawingSetId) {
		Long previousSet = drawings.previousDrawingSet(drawingSetId).orElse(null);
		if (previousSet == null) {
			return;
		}
		List<DetectedElement> previous = elements.findByViews(drawings.viewIds(previousSet));
		List<DetectedElement> current = elements.findByViews(drawings.viewIds(drawingSetId));
		if (previous.isEmpty() || current.isEmpty()) {
			current.forEach(e -> e.linkToPrevious(null, ChangeStatus.NEW));
			return;
		}
		Comparison comparison = aiService.compare(previous.stream().map(VersionComparison::compared).toList(),
				current.stream().map(VersionComparison::compared).toList());
		Map<Long, DetectedElement> previousById = byId(previous);
		Map<Long, DetectedElement> currentById = byId(current);
		Map<Long, List<ElementWorkItem>> chosen = chosenWorkItems
			.findByElements(previousById.keySet())
			.stream()
			.collect(Collectors.groupingBy(w -> w.getId().detectedElementId()));
		Map<Long, List<ElementMeasureAdjustment>> adjusted = adjustments.findByElements(previousById.keySet())
			.stream()
			.collect(Collectors.groupingBy(a -> a.getId().detectedElementId()));
		Map<Long, Long> currentOf = new java.util.HashMap<>();
		for (ComparedPair pair : comparison.pairs()) {
			DetectedElement element = currentById.get(Long.valueOf(pair.currentId()));
			DetectedElement before = pair.previousId() == null ? null : previousById.get(Long.valueOf(pair.previousId()));
			ChangeStatus status = ChangeStatus.valueOf(pair.changeStatus());
			element.linkToPrevious(before == null ? null : before.getId(), status);
			if (before != null) {
				carryOver(before, element, status, chosen.getOrDefault(before.getId(), List.of()));
				currentOf.put(before.getId(), element.getId());
				if (status == ChangeStatus.UNCHANGED) {
					adjusted.getOrDefault(before.getId(), List.of()).forEach(a -> {
						ElementMeasureAdjustment copy = new ElementMeasureAdjustment(element.getId(),
								a.getId().takeoffRuleId());
						copy.exclude(a.isExcluded(), a.getChangedBy());
						copy.partial(a.getSides(), a.getFaces(), a.getRatio(), a.getChangedBy());
						adjustments.save(copy);
					});
				}
			}
		}
		carryOverCorrections(previousSet, drawingSetId, currentOf);
	}

	private void carryOverCorrections(Long previousSet, Long drawingSetId, Map<Long, Long> currentOf) {
		removedRules.findByDrawingSet(previousSet)
			.forEach(r -> removedRules.save(new RemovedTakeoffRule(drawingSetId, r.getId().takeoffRuleId(),
					r.getChangedBy())));
		Map<Long, Long> addedOf = new java.util.HashMap<>();
		for (AddedTakeoffLine a : addedLines.findByDrawingSetIdOrderById(previousSet)) {
			java.util.Set<Long> ids = a.getElementIds()
				.stream()
				.map(currentOf::get)
				.filter(java.util.Objects::nonNull)
				.collect(Collectors.toCollection(java.util.LinkedHashSet::new));
			AddedTakeoffLine copy = addedLines.save(new AddedTakeoffLine(drawingSetId, a.getWorkItemId(), a.getFormula(),
					a.getRatio(), a.getChapterCode(), ids, a.getChangedBy()));
			addedOf.put(a.getId(), copy.getId());
		}
		for (SupportRow r : supportRows.findByDrawingSetIdOrderById(previousSet)) {
			Long added = r.getAddedTakeoffLineId() == null ? null : addedOf.get(r.getAddedTakeoffLineId());
			if (r.getAddedTakeoffLineId() != null && added == null) {
				continue;
			}
			supportRows.save(new SupportRow(drawingSetId, r.getTakeoffRuleId(), added, r.getWorkItemId(),
					r.getDescription(), r.getTimes(), r.getLength(), r.getWidth(), r.getHeight(), r.getKgPerM(),
					r.isDeduction(), r.getChangedBy()));
		}
	}

	private void carryOver(DetectedElement before, DetectedElement element, ChangeStatus status,
			List<ElementWorkItem> chosen) {
		if (before.isCorrected()) {
			element.inheritReview(before.getElementClass(), status == ChangeStatus.UNCHANGED);
		}
		ElementParameter p = before.getParameter();
		if (p != null) {
			element.updateParameters(p.getHeight(), p.getThickness(), p.getFloorLevel());
		}
		if (before.getElementTypeId() != null && before.getElementClass().equals(element.getElementClass())) {
			element.inheritType(before.getElementTypeId(), before.isTypeProposed(), before.getTypeReason());
		}
		chosen.forEach(w -> chosenWorkItems
			.save(new ElementWorkItem(element.getId(), w.getId().takeoffRuleId(), w.getWorkItemId())));
	}

	private static ComparedElement compared(DetectedElement e) {
		List<String> handles = List.copyOf(e.getHandles());
		List<List<Double>> outline = e.getOutline() == null ? List.of()
				: Arrays.stream(JSON.readValue(e.getOutline(), double[][].class))
					.map(p -> List.of(p[0], p[1]))
					.toList();
		return new ComparedElement(String.valueOf(e.getId()), e.getElementClass(), handles, e.getGeometryHash(),
				outline);
	}

	private static Map<Long, DetectedElement> byId(List<DetectedElement> list) {
		return list.stream().collect(Collectors.toMap(DetectedElement::getId, Function.identity()));
	}

}
