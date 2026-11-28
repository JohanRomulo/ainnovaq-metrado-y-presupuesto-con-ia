package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.util.List;

public record BatchCorrection(List<Long> elementIds, String elementClass, Boolean confirm, BigDecimal height,
		BigDecimal thickness, BigDecimal floorLevel, Long takeoffRuleId, Long workItemId, Long elementTypeId,
		Boolean confirmType) {

	public boolean changesType() {
		return elementTypeId != null || Boolean.TRUE.equals(confirmType);
	}

	public boolean changesParameters() {
		return height != null || thickness != null || floorLevel != null;
	}

	public boolean changesWorkItem() {
		return takeoffRuleId != null || workItemId != null;
	}

	public boolean changesNothing() {
		return elementClass == null && !Boolean.TRUE.equals(confirm) && !changesParameters() && !changesWorkItem()
				&& !changesType();
	}

}
