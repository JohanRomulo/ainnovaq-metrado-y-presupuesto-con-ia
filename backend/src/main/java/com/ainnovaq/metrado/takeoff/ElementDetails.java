package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.util.List;

public record ElementDetails(Long id, Long drawingViewId, String elementClass, String proposedClass,
		BigDecimal confidence, ReviewStatus reviewStatus, boolean reviewed, String warning, List<String> handles,
		List<List<Double>> outline, List<List<Double>> proposedOutline, BigDecimal baseQuantity, String baseUnit, String sourceLayer, String blockName,
		List<Alternative> alternatives, Parameters parameters, List<ChosenWorkItem> chosenWorkItems,
		String unknownGroup, Long elementTypeId, boolean typeProposed, String typeReason, List<String> missingData) {

	public record Alternative(String elementClass, BigDecimal confidence) {
	}

	public record Parameters(BigDecimal height, BigDecimal thickness, BigDecimal floorLevel) {
	}

	public record ChosenWorkItem(Long takeoffRuleId, Long workItemId) {
	}

}
