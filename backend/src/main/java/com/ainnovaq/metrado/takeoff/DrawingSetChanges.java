package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.util.List;

public record DrawingSetChanges(Long drawingSetId, Long previousDrawingSetId, Integer previousVersion, int unchanged,
		int modified, int added, int removed, List<ChangedElement> elements, List<LineChange> lines, boolean partial) {

	public record ChangedElement(Long id, Long previousElementId, String change, String elementClass,
			String sourceLayer, String handles) {
	}

	public record LineChange(Long takeoffRuleId, String measure, String elementClass, Long workItemId,
			String catalogCode, String workItemName, String unit, BigDecimal previousQuantity,
			BigDecimal currentQuantity, BigDecimal difference) {
	}

}
