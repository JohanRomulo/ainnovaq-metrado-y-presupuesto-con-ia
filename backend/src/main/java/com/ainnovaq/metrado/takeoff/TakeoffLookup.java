package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface TakeoffLookup {

	record TakeoffLine(Long takeoffItemId, Long takeoffRuleId, Long workItemId, String unit, BigDecimal quantity,
			BigDecimal wasteApplied, String chapterCode, String label) {
	}

	record TakeoffForBudget(Long id, Long drawingSetId, TakeoffStatus status, List<TakeoffLine> lines,
			TakeoffMeasures measures) {
	}

	Optional<TakeoffForBudget> takeoffForBudget(Long takeoffId);

	record TakeoffSummary(Long id, int version, TakeoffStatus status, Instant approvedAt) {
	}

	Optional<TakeoffSummary> takeoffOfDrawingSet(Long drawingSetId);

	Optional<Long> drawingSetOfTakeoff(Long takeoffId);

	record FloorShare(String floorLevel, BigDecimal share) {
	}

	Map<Long, List<FloorShare>> floorShares(Long takeoffId);

	Optional<TakeoffExport> takeoffExport(Long takeoffId);

}
