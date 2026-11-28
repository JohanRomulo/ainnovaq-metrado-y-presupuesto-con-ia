package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;

import com.ainnovaq.metrado.takeoff.ReviewStatus;

public record ElementRow(Long id, Long drawingViewId, String elementClass, Long elementTypeId,
		ReviewStatus reviewStatus, boolean corrected, BigDecimal baseQuantity, String baseUnit, String outline,
		BigDecimal height, BigDecimal thickness) {
}
