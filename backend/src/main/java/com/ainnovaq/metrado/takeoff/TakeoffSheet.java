package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.drawings.Discipline;

public record TakeoffSheet(Long id, Long drawingSetId, int version, TakeoffStatus status, Instant approvedAt,
		List<Section> sections, List<SheetAlert> alerts, List<PendingLine> pendingLines) {

	public TakeoffSheet(Long id, Long drawingSetId, int version, TakeoffStatus status, Instant approvedAt,
			List<Section> sections, List<SheetAlert> alerts) {
		this(id, drawingSetId, version, status, approvedAt, sections, alerts, List.of());
	}

	public record PendingLine(Long takeoffRuleId, String measure, String elementClass, String unit,
			String itemGroupCode, BigDecimal quantity, List<Long> elementIds) {
	}

	public record Section(Discipline discipline, List<Line> lines) {
	}

	public record Line(Long id, Long takeoffRuleId, String measure, String elementClass, Long workItemId,
			String catalogCode, String workItemName, String unit, BigDecimal quantity, BigDecimal wasteApplied,
			int elementCount, List<Long> elementIds, BigDecimal calculatedQuantity, boolean removed,
			Long addedTakeoffLineId, boolean corrected) {
	}

	public record SheetAlert(AlertLevel level, String code, String message, Long elementId, Long takeoffRuleId,
			Long validationRuleId) {
	}

	public boolean canBeApproved() {
		return status == TakeoffStatus.PENDING && alerts.stream().noneMatch(a -> a.level() == AlertLevel.ERROR);
	}

}
