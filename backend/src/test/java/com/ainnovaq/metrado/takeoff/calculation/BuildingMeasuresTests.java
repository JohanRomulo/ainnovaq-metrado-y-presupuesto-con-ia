package com.ainnovaq.metrado.takeoff.calculation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.TakeoffMeasures;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;

import org.junit.jupiter.api.Test;

class BuildingMeasuresTests {

	@Test
	void aRoomWithItsDoorGapIsOneFilledFloorPlan() {
		List<ElementInput> room = room(0);

		assertThat(BuildingMeasures.floorPlanAreas(room)).singleElement()
			.satisfies(area -> assertThat(area).isCloseTo(20.0, within(0.05)));
	}

	@Test
	void footprintIsTheLargestPlanAndBuiltAreaTheSumOfFloors() {
		TakeoffMeasures measures = BuildingMeasures.compute(Map.of(1L, room(0), 2L, room(100)), Map.of());

		assertThat(measures.footprintArea().doubleValue()).isCloseTo(20.0, within(0.05));
		assertThat(measures.builtArea().doubleValue()).isCloseTo(40.0, within(0.1));
	}

	@Test
	void separateDrawingsInOneViewAreSeparatePlansAndSmallShapesAreIgnored() {
		List<ElementInput> elements = new ArrayList<>(room(0));
		elements.addAll(shift(room(0), 30, 0));
		elements.add(element(99, "COLUMN", rectangle(80, 80, 80.3, 80.3), null));

		assertThat(BuildingMeasures.floorPlanAreas(elements)).hasSize(2);
	}

	@Test
	void foundationsAndOpeningsAreMeasuredWithTheirHeights() {
		List<ElementInput> elements = List.of(
				new ElementInput(1L, "FOOTING", null, ReviewStatus.OK, true, new BigDecimal("1.2"), "m2",
						rectangle(0, 0, 1, 1.2), new BigDecimal("0.60"), null),
				element(2, "DOOR", rectangle(3, 0, 3.9, 0.9), "2.10", "0.9"),
				element(3, "WINDOW", rectangle(6, 0, 7.5, 0.15), "1.20", "1.5"));

		TakeoffMeasures measures = BuildingMeasures.compute(Map.of(1L, elements), Map.of());

		assertThat(measures.foundationVolume()).isEqualByComparingTo("0.7200");
		assertThat(measures.footingPlanArea()).isEqualByComparingTo("1.2000");
		assertThat(measures.openingPerimeter()).isEqualByComparingTo("10.5000");
	}

	private static List<ElementInput> room(long idOffset) {
		double t = 0.15;
		return List.of(element(idOffset + 1, "WALL", rectangle(0, 0, 2, t), "2.4"),
				element(idOffset + 2, "WALL", rectangle(2.9, 0, 5, t), "2.4"),
				element(idOffset + 3, "WALL", rectangle(0, 4 - t, 5, 4), "2.4"),
				element(idOffset + 4, "WALL", rectangle(0, 0, t, 4), "2.4"),
				element(idOffset + 5, "WALL", rectangle(5 - t, 0, 5, 4), "2.4"));
	}

	private static List<ElementInput> shift(List<ElementInput> elements, double dx, double dy) {
		return elements.stream().map(e -> {
			double[][] moved = new double[e.outline().length][];
			for (int i = 0; i < moved.length; i++) {
				moved[i] = new double[] { e.outline()[i][0] + dx, e.outline()[i][1] + dy };
			}
			return new ElementInput(e.id() + 1000, e.elementClass(), null, e.reviewStatus(), e.reviewed(), e.baseQuantity(),
					e.baseUnit(), moved, e.height(), e.thickness());
		}).toList();
	}

	private static ElementInput element(long id, String elementClass, double[][] outline, String height) {
		return element(id, elementClass, outline, height, null);
	}

	private static ElementInput element(long id, String elementClass, double[][] outline, String height,
			String length) {
		return new ElementInput(id, elementClass, null, ReviewStatus.OK, true, length == null ? null : new BigDecimal(length),
				length == null ? null : "m", outline, height == null ? null : new BigDecimal(height), null);
	}

	private static double[][] rectangle(double x0, double y0, double x1, double y1) {
		return new double[][] { { x0, y0 }, { x1, y0 }, { x1, y1 }, { x0, y1 } };
	}

}
