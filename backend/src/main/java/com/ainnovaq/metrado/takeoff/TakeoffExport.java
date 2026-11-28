package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.catalog.TakeoffFormula;

public record TakeoffExport(TakeoffSheet sheet, Map<Long, LineCalculation> lines) {

	public record LineCalculation(TakeoffFormula formula, BigDecimal ratio, List<ElementMeasure> elements,
			List<SupportLine> supportRows) {

		public LineCalculation(TakeoffFormula formula, BigDecimal ratio, List<ElementMeasure> elements) {
			this(formula, ratio, elements, List.of());
		}

	}

	public record SupportLine(String description, int times, BigDecimal length, BigDecimal width, BigDecimal height,
			BigDecimal kgPerM, double quantity) {
	}

	public record ElementMeasure(Long elementId, String elementClass, Long drawingViewId, String sourceLayer,
			String blockName, BigDecimal floorLevel, double length, double width, double height, double planArea,
			double perimeter, double openings, double volume, double quantity, String partial) {

		public ElementMeasure(Long elementId, String elementClass, Long drawingViewId, String sourceLayer,
				String blockName, BigDecimal floorLevel, double length, double width, double height, double planArea,
				double perimeter, double openings, double volume, double quantity) {
			this(elementId, elementClass, drawingViewId, sourceLayer, blockName, floorLevel, length, width, height,
					planArea, perimeter, openings, volume, quantity, null);
		}

	}

}
