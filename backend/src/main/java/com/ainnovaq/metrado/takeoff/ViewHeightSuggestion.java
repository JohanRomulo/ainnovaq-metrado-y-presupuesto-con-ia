package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;

public record ViewHeightSuggestion(Long drawingViewId, String sheetCode, String viewTitle, String floorLevel,
		String elementClass, int elements, int elementsWithoutHeight, BigDecimal height, BigDecimal thickness,
		String source) {
}
