package com.ainnovaq.metrado.takeoff.calculation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Alert;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Line;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Measurement;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Result;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.RuleKey;

import org.junit.jupiter.api.Test;

class TakeoffCalculatorTests {

	static final TakeoffRuleRef COLUMN_CONCRETE = rule(1, "COLUMN", "Concreto", TakeoffFormula.PLAN_AREA_X_HEIGHT,
			"OE.2.3.7", "M3", "OE.2.3.7.36");

	static final TakeoffRuleRef COLUMN_FORMWORK = rule(2, "COLUMN", "Encofrado", TakeoffFormula.PERIMETER_X_HEIGHT,
			"OE.2.3.7", "M2", "OE.2.3.7.81");

	static final TakeoffRuleRef WALL = rule(3, "WALL", "Muro", TakeoffFormula.WALL_AREA, "OE.3.1", "M2",
			"OE.3.1.1.12");

	static final TakeoffRuleRef WALL_PLASTER = rule(4, "WALL", "Tarrajeo", TakeoffFormula.WALL_TWO_FACES, "OE.3.2.2",
			"M2", "OE.3.2.2.11");

	static final TakeoffRuleRef DOOR = rule(5, "DOOR", "Puerta", TakeoffFormula.OPENING_AREA, "OE.3.7.1", "M2",
			"OE.3.7.1.11");

	static final TakeoffRuleRef OUTLET = rule(6, "OUTLET", "Salida", TakeoffFormula.COUNT, "OE.5.2.1", "PTO",
			"OE.5.2.1.51");

	static final TakeoffRuleRef COLUMN_STEEL = new TakeoffRuleRef(7L, typeOf("COLUMN"), 7L, "COLUMN", "Acero",
			TakeoffFormula.STEEL_BY_RATIO, "OE.2.3.81", "KG", "OE.2.3.81.01", new BigDecimal("145"), "OE.2.3.7");

	static final TakeoffRuleRef FLOOR = rule(8, "FLOOR", "Piso terminado", TakeoffFormula.PLAN_AREA, "OE.3.4.2", "M2",
			"OE.3.4.2.54");

	static final List<TakeoffRuleRef> RULES = List.of(COLUMN_CONCRETE, COLUMN_FORMWORK, WALL, WALL_PLASTER, DOOR,
			OUTLET, COLUMN_STEEL, FLOOR);

	static final Map<String, Long> DEFAULTS = Map.of("OE.2.3.7.36", 101L, "OE.2.3.7.81", 102L, "OE.3.1.1.12", 103L,
			"OE.3.2.2.11", 104L, "OE.3.7.1.11", 105L, "OE.5.2.1.51", 106L, "OE.2.3.81.01", 107L, "OE.3.4.2.54", 108L);

	static final BigDecimal NO_WASTE = BigDecimal.ZERO;

	@Test
	void columnConcreteIsPlanAreaTimesHeightAndFormworkPerimeterTimesHeight() {
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60");

		Result result = calculate(List.of(column), NO_WASTE);

		assertThat(quantity(result, COLUMN_CONCRETE)).isEqualByComparingTo("0.3250");
		assertThat(quantity(result, COLUMN_FORMWORK)).isEqualByComparingTo("3.9000");
		assertThat(result.alerts()).isEmpty();
	}

	@Test
	void aMeasureWithoutWorkItemIsPendingWithItsElementsAndQuantity() {
		ElementInput a = element(1, "OUTLET", "1", "und", rectangle(0, 0, 0.1, 0.1), null);
		ElementInput b = element(2, "OUTLET", "1", "und", rectangle(1, 0, 1.1, 0.1), null);
		Map<String, Long> withoutOutlet = new java.util.HashMap<>(DEFAULTS);
		withoutOutlet.remove("OE.5.2.1.51");

		Result result = TakeoffCalculator.calculate(List.of(a, b), RULES, Map.of(), withoutOutlet, NO_WASTE);

		assertThat(result.lines()).noneMatch(l -> OUTLET.id().equals(l.takeoffRuleId()));
		assertThat(result.pending()).singleElement().satisfies(p -> {
			assertThat(p.takeoffRuleId()).isEqualTo(OUTLET.id());
			assertThat(p.elementIds()).containsExactly(1L, 2L);
			assertThat(p.quantity()).isEqualByComparingTo("2");
		});
		assertThat(result.alerts()).anyMatch(x -> x.code().equals("MISSING_WORK_ITEM"));
	}

	@Test
	void aTypicalFloorPlanIsMeasuredOncePerFloor() {
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60");
		ElementInput typical = new ElementInput(1L, "COLUMN", column.typeId(), ReviewStatus.OK, false,
				column.baseQuantity(), "m2", column.outline(), column.height(), null, null, 3);
		ElementInput wall = element(2, "WALL", "5", "m", rectangle(0, 2, 5, 2.15), "2.40");
		ElementInput door = element(3, "DOOR", "0.9", "m", rectangle(2, 2, 2.9, 2.15), "2.10");
		ElementInput typicalWall = new ElementInput(2L, "WALL", wall.typeId(), ReviewStatus.OK, false,
				wall.baseQuantity(), "m", wall.outline(), wall.height(), null, null, 3);
		ElementInput typicalDoor = new ElementInput(3L, "DOOR", door.typeId(), ReviewStatus.OK, false,
				door.baseQuantity(), "m", door.outline(), door.height(), null, null, 3);

		Result result = calculate(List.of(typical, typicalWall, typicalDoor), NO_WASTE);

		assertThat(quantity(result, COLUMN_CONCRETE)).isEqualByComparingTo("0.9750");
		assertThat(quantity(result, WALL)).isEqualByComparingTo("30.3300");
		assertThat(quantity(result, DOOR)).isEqualByComparingTo("5.6700");
		assertThat(TakeoffCalculator.measurements(List.of(typical), RULES)
			.stream()
			.filter(m -> m.takeoffRuleId().equals(COLUMN_CONCRETE.id()))
			.findFirst()
			.orElseThrow()
			.quantity()).isEqualTo(0.975, within(1e-9));
	}

	@Test
	void wasteIsAppliedToMaterialsButNotToCountedUnits() {
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60");
		ElementInput outlet = element(2, "OUTLET", "1", "und", rectangle(1, 0, 1.1, 0.1), null);
		ElementInput wall = element(3, "WALL", "5", "m", rectangle(0, 2, 5, 2.15), "2.40");
		ElementInput door = element(4, "DOOR", "0.9", "m", rectangle(2, 2, 2.9, 2.15), "2.10");

		Result result = calculate(List.of(column, outlet, wall, door), new BigDecimal("5"));

		assertThat(quantity(result, COLUMN_CONCRETE)).isEqualByComparingTo("0.3413");
		assertThat(quantity(result, OUTLET)).isEqualByComparingTo("1");
		assertThat(quantity(result, DOOR)).isEqualByComparingTo("1.8900");
		assertThat(result.lines()).filteredOn(l -> l.takeoffRuleId().equals(OUTLET.id()))
			.singleElement()
			.satisfies(l -> assertThat(l.wasteApplied()).isZero());
	}

	@Test
	void openingInsideAContinuousWallIsDeducted() {
		ElementInput wall = element(1, "WALL", "5", "m", rectangle(0, 0, 5, 0.15), "2.40");
		ElementInput door = element(2, "DOOR", "0.9", "m", rectangle(2, 0, 2.9, 0.15), "2.10");

		Result result = calculate(List.of(wall, door), NO_WASTE);

		assertThat(quantity(result, WALL)).isEqualByComparingTo("10.1100");
		assertThat(quantity(result, WALL_PLASTER)).isEqualByComparingTo("20.2200");
		assertThat(quantity(result, DOOR)).isEqualByComparingTo("1.8900");
	}

	@Test
	void measurementsShowWhatEachElementAddsToEachRule() {
		ElementInput wall = element(1, "WALL", "5", "m", rectangle(0, 0, 5, 0.15), "2.40");
		ElementInput door = element(2, "DOOR", "0.9", "m", rectangle(2, 0, 2.9, 0.15), "2.10");
		ElementInput column = element(3, "COLUMN", "0.125", "m2", rectangle(6, 0, 6.25, 0.5), "2.60");

		List<Measurement> measurements = TakeoffCalculator.measurements(List.of(wall, door, column), RULES);

		Measurement masonry = measurements.stream()
			.filter(m -> m.elementId() == 1L && m.takeoffRuleId().equals(WALL.id()))
			.findFirst()
			.orElseThrow();
		assertThat(masonry.length()).isEqualTo(5.0);
		assertThat(masonry.height()).isEqualTo(2.4);
		assertThat(masonry.openings()).isCloseTo(-1.89, within(1e-9));
		assertThat(masonry.quantity()).isCloseTo(10.11, within(1e-9));
		Measurement steel = measurements.stream()
			.filter(m -> m.elementId() == 3L && m.takeoffRuleId().equals(COLUMN_STEEL.id()))
			.findFirst()
			.orElseThrow();
		assertThat(steel.volume()).isCloseTo(0.325, within(1e-9));
		Result result = calculate(List.of(wall, door, column), NO_WASTE);
		for (TakeoffRuleRef rule : RULES) {
			double sum = measurements.stream()
				.filter(m -> m.takeoffRuleId().equals(rule.id()))
				.mapToDouble(Measurement::quantity)
				.sum();
			assertThat(quantity(result, rule).doubleValue()).as(rule.measure()).isCloseTo(sum, within(1e-4));
		}
	}

	@Test
	void openingInAWallGapAddsTheMasonryAboveIt() {
		ElementInput left = element(1, "WALL", "2", "m", rectangle(0, 0, 2, 0.15), "2.40");
		ElementInput right = element(2, "WALL", "2", "m", rectangle(2.9, 0, 4.9, 0.15), "2.40");
		ElementInput door = element(3, "DOOR", "0.9", "m", rectangle(2, 0.15, 2.9, 1.05), "2.10");

		Result result = calculate(List.of(left, right, door), NO_WASTE);

		assertThat(quantity(result, WALL)).isEqualByComparingTo("9.8700");
	}

	@Test
	void missingHeightLeavesZeroAndBlocksApproval() {
		ElementInput wall = element(1, "WALL", "5", "m", rectangle(0, 0, 5, 0.15), null);

		Result result = calculate(List.of(wall), NO_WASTE);

		assertThat(quantity(result, WALL)).isEqualByComparingTo("0");
		assertThat(result.alerts()).singleElement()
			.satisfies(a -> assertThat(a.code()).isEqualTo("MISSING_PARAMETER"))
			.satisfies(a -> assertThat(a.elementId()).isEqualTo(1L));
		assertThat(result.hasErrors()).isTrue();
	}

	@Test
	void steelIsTheConcreteVolumeTimesTheRatio() {
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60");

		Result result = calculate(List.of(column), NO_WASTE);

		assertThat(quantity(result, COLUMN_STEEL)).isEqualByComparingTo("47.1250");
	}

	@Test
	void finishedFloorIsTheHatchedAreaWithWasteAndNeedsNoHeight() {
		ElementInput floor = element(1, "FLOOR", "12", "m2", rectangle(0, 0, 3, 4), null);

		Result result = calculate(List.of(floor), new BigDecimal("5"));

		assertThat(quantity(result, FLOOR)).isEqualByComparingTo("12.6000");
		assertThat(result.alerts()).isEmpty();
	}

	@Test
	void countsNeedNoParameters() {
		Result result = calculate(List.of(element(1, "OUTLET", "1", "und", rectangle(0, 0, 0.1, 0.1), null),
				element(2, "OUTLET", "1", "und", rectangle(1, 0, 1.1, 0.1), null)), NO_WASTE);

		assertThat(quantity(result, OUTLET)).isEqualByComparingTo("2");
		assertThat(result.alerts()).isEmpty();
	}

	@Test
	void doubtfulElementsMustBeReviewedAndReviewOnesOnlyWarn() {
		ElementInput doubtful = new ElementInput(1L, "OUTLET", typeOf("OUTLET"), ReviewStatus.DOUBTFUL, false,
				BigDecimal.ONE, "und", rectangle(0, 0, 0.1, 0.1), null, null);
		ElementInput toReview = new ElementInput(2L, "OUTLET", typeOf("OUTLET"), ReviewStatus.REVIEW, false,
				BigDecimal.ONE, "und", rectangle(1, 0, 1.1, 0.1), null, null);
		ElementInput reviewed = new ElementInput(3L, "OUTLET", typeOf("OUTLET"), ReviewStatus.DOUBTFUL, true,
				BigDecimal.ONE, "und", rectangle(2, 0, 2.1, 0.1), null, null);

		List<Alert> alerts = calculate(List.of(doubtful, toReview, reviewed), NO_WASTE).alerts();

		assertThat(alerts).extracting(Alert::elementId, Alert::level, Alert::code)
			.containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(1L, AlertLevel.ERROR, "DOUBTFUL_NOT_REVIEWED"),
					org.assertj.core.groups.Tuple.tuple(2L, AlertLevel.WARNING, "REVIEW_PENDING"));
	}

	@Test
	void chosenWorkItemSplitsTheLine() {
		ElementInput kingKong = element(1, "WALL", "5", "m", rectangle(0, 0, 5, 0.15), "2.40");
		ElementInput hollowBrick = element(2, "WALL", "3", "m", rectangle(0, 5, 3, 5.15), "2.40");

		Result result = TakeoffCalculator.calculate(List.of(kingKong, hollowBrick), RULES,
				Map.of(new RuleKey(2L, WALL.id()), 999L), DEFAULTS, NO_WASTE);

		assertThat(result.lines()).filteredOn(l -> l.takeoffRuleId().equals(WALL.id()))
			.extracting(Line::workItemId, l -> l.quantity().stripTrailingZeros())
			.containsExactly(org.assertj.core.groups.Tuple.tuple(103L, new BigDecimal("12")),
					org.assertj.core.groups.Tuple.tuple(999L, new BigDecimal("7.2")));
	}

	@Test
	void eachTypeMeasuresWithItsOwnRulesAndAMeasureMakesOneLinePerWorkItem() {
		long partition = 2000L;
		TakeoffRuleRef partitionWall = new TakeoffRuleRef(30L, partition, WALL.id(), "WALL", "Muro",
				TakeoffFormula.WALL_AREA, "OE.3.1", "M2", "OE.3.1.3.12", null, null);
		TakeoffRuleRef partitionPlaster = new TakeoffRuleRef(40L, partition, WALL_PLASTER.id(), "WALL", "Tarrajeo",
				TakeoffFormula.WALL_TWO_FACES, "OE.3.2.2", "M2", "OE.3.2.2.11", null, null);
		List<TakeoffRuleRef> rules = new java.util.ArrayList<>(RULES);
		rules.add(partitionWall);
		rules.add(partitionPlaster);
		Map<String, Long> defaults = new java.util.HashMap<>(DEFAULTS);
		defaults.put("OE.3.1.3.12", 130L);
		ElementInput bearing = element(1, "WALL", "5", "m", rectangle(0, 0, 5, 0.15), "2.40");
		ElementInput hollowBrick = new ElementInput(2L, "WALL", partition, ReviewStatus.OK, false, new BigDecimal("3"),
				"m", rectangle(0, 5, 3, 5.15), new BigDecimal("2.40"), null);

		Result result = TakeoffCalculator.calculate(List.of(bearing, hollowBrick), rules, Map.of(), defaults, NO_WASTE);

		assertThat(result.lines()).filteredOn(l -> l.takeoffRuleId().equals(WALL.id()))
			.extracting(Line::workItemId, l -> l.quantity().stripTrailingZeros(), Line::elementIds)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(103L, new BigDecimal("12"), java.util.Set.of(1L)),
					org.assertj.core.groups.Tuple.tuple(130L, new BigDecimal("7.2"), java.util.Set.of(2L)));
		assertThat(result.lines()).filteredOn(l -> l.takeoffRuleId().equals(WALL_PLASTER.id()))
			.singleElement()
			.satisfies(l -> {
				assertThat(l.quantity()).isEqualByComparingTo("38.4");
				assertThat(l.elementIds()).containsExactly(1L, 2L);
			});
		assertThat(result.lines()).extracting(Line::takeoffRuleId).doesNotContain(30L, 40L);
		assertThat(TakeoffCalculator.measurements(List.of(bearing, hollowBrick), rules))
			.filteredOn(m -> m.elementId() == 2L)
			.extracting(Measurement::takeoffRuleId)
			.containsExactlyInAnyOrder(WALL.id(), WALL_PLASTER.id());
	}

	@Test
	void missingDataIsAskedOncePerElementWhateverItsMeasures() {
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), null);
		assertThat(TakeoffCalculator.missingData(column, List.of(COLUMN_CONCRETE, COLUMN_FORMWORK)))
			.containsExactly(TakeoffCalculator.MissingData.HEIGHT);

		TakeoffRuleRef beam = rule(9, "BEAM", "Concreto", TakeoffFormula.LENGTH_X_WIDTH_X_HEIGHT, "OE.2.3.8", "M3",
				"OE.2.3.8.36");
		double[][] line = { { 0, 0 }, { 4, 0 } };
		ElementInput asLine = element(2, "BEAM", "4", "m", line, "0.40");
		ElementInput withWidth = new ElementInput(3L, "BEAM", typeOf("BEAM"), ReviewStatus.OK, false,
				new BigDecimal("4"), "m", line, new BigDecimal("0.40"), new BigDecimal("0.25"));
		ElementInput drawnWide = element(4, "BEAM", "4", "m", rectangle(0, 1, 4, 1.25), "0.40");
		assertThat(TakeoffCalculator.missingData(asLine, List.of(beam))).containsExactly(TakeoffCalculator.MissingData.THICKNESS);
		assertThat(TakeoffCalculator.missingData(withWidth, List.of(beam))).isEmpty();
		assertThat(TakeoffCalculator.missingData(drawnWide, List.of(beam))).isEmpty();

		List<TakeoffRuleRef> rules = new java.util.ArrayList<>(RULES);
		rules.add(beam);
		Map<String, Long> defaults = new java.util.HashMap<>(DEFAULTS);
		defaults.put("OE.2.3.8.36", 109L);
		Result result = TakeoffCalculator.calculate(List.of(asLine, withWidth), rules, Map.of(), defaults, NO_WASTE);
		assertThat(result.alerts()).extracting(Alert::elementId, Alert::code)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(2L, "MISSING_THICKNESS"));
	}

	@Test
	void correctionsAreMeasuredAndTheCalculationIsKept() {
		TakeoffRuleRef plaster = rule(10, "COLUMN", "Tarrajeo", TakeoffFormula.PERIMETER_X_HEIGHT, "OE.3.2.5", "M2",
				"OE.3.2.5.11");
		List<TakeoffRuleRef> rules = new java.util.ArrayList<>(RULES);
		rules.add(plaster);
		Map<String, Long> defaults = new java.util.HashMap<>(DEFAULTS);
		defaults.put("OE.3.2.5.11", 110L);
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60");
		ElementInput other = element(2, "COLUMN", "0.125", "m2", rectangle(2, 0, 2.25, 0.5), "2.60");
		ElementInput wall = element(3, "WALL", "5", "m", rectangle(0, 5, 5, 5.15), "2.40");
		TakeoffCalculator.Corrections corrections = new TakeoffCalculator.Corrections(
				Map.of(new RuleKey(1L, plaster.id()), new TakeoffCalculator.Adjustment(false, List.of(0, 1), null, null),
						new RuleKey(2L, plaster.id()), new TakeoffCalculator.Adjustment(true, null, null, null),
						new RuleKey(3L, WALL_PLASTER.id()), new TakeoffCalculator.Adjustment(false, null, 1, null),
						new RuleKey(1L, COLUMN_STEEL.id()),
						new TakeoffCalculator.Adjustment(false, null, null, new BigDecimal("100"))),
				Set.of(COLUMN_FORMWORK.id()),
				List.of(new TakeoffCalculator.AddedLine(50L, 500L, TakeoffFormula.PERIMETER_X_HEIGHT, null, "M2",
						Set.of(1L, 2L))),
				List.of(new TakeoffCalculator.SupportQuantity(WALL.id(), null, 103L, new BigDecimal("6")),
						new TakeoffCalculator.SupportQuantity(WALL.id(), null, 103L, new BigDecimal("-2")),
						new TakeoffCalculator.SupportQuantity(null, 50L, 500L, new BigDecimal("1.5"))));

		Result result = TakeoffCalculator.calculate(List.of(column, other, wall), rules, Map.of(), defaults, NO_WASTE,
				corrections);
		java.util.function.Function<Long, Line> lineOf = id -> result.lines()
			.stream()
			.filter(l -> id.equals(l.takeoffRuleId()))
			.findFirst()
			.orElseThrow();

		Line p = lineOf.apply(plaster.id());
		assertThat(p.quantity()).isEqualByComparingTo("1.95");
		assertThat(p.calculatedQuantity()).isEqualByComparingTo("7.8");
		assertThat(p.elementIds()).containsExactly(1L);
		assertThat(p.corrected()).isTrue();
		assertThat(lineOf.apply(WALL_PLASTER.id()).quantity()).isEqualByComparingTo("12");
		assertThat(lineOf.apply(COLUMN_STEEL.id()).quantity()).isEqualByComparingTo("79.625");
		Line f = lineOf.apply(COLUMN_FORMWORK.id());
		assertThat(f.removed()).isTrue();
		assertThat(f.quantity()).isZero();
		assertThat(f.calculatedQuantity()).isEqualByComparingTo("7.8");
		assertThat(lineOf.apply(WALL.id()).quantity()).isEqualByComparingTo("16");
		Line added = result.lines().stream().filter(l -> Long.valueOf(50L).equals(l.addedLineId())).findFirst().orElseThrow();
		assertThat(added.takeoffRuleId()).isNull();
		assertThat(added.quantity()).isEqualByComparingTo("9.3");
		assertThat(added.calculatedQuantity()).isZero();
	}

	@Test
	void aDeductionLargerThanTheLineStopsTheApproval() {
		ElementInput outlet = element(1, "OUTLET", "1", "und", rectangle(0, 0, 0.1, 0.1), null);
		TakeoffCalculator.Corrections corrections = new TakeoffCalculator.Corrections(Map.of(), Set.of(), List.of(),
				List.of(new TakeoffCalculator.SupportQuantity(OUTLET.id(), null, 106L, new BigDecimal("-3"))));

		Result result = TakeoffCalculator.calculate(List.of(outlet), RULES, Map.of(), DEFAULTS, NO_WASTE, corrections);

		assertThat(result.lines()).singleElement().satisfies(l -> assertThat(l.quantity()).isZero());
		assertThat(result.alerts()).extracting(Alert::code).containsExactly("DEDUCTION_TOO_LARGE");
	}

	@Test
	void anElementWithoutATypeIsNotMeasured() {
		ElementInput untyped = new ElementInput(1L, "OUTLET", null, ReviewStatus.OK, false, BigDecimal.ONE, "und",
				rectangle(0, 0, 0.1, 0.1), null, null);

		Result result = calculate(List.of(untyped), NO_WASTE);

		assertThat(result.lines()).isEmpty();
		assertThat(result.alerts()).extracting(Alert::code).containsExactly("NO_TAKEOFF_RULE");
	}

	@Test
	void defaultMissingFromTheCatalogIsAnError() {
		ElementInput outlet = element(1, "OUTLET", "1", "und", rectangle(0, 0, 0.1, 0.1), null);

		Result result = TakeoffCalculator.calculate(List.of(outlet), RULES, Map.of(), Map.of(), NO_WASTE);

		assertThat(result.lines()).isEmpty();
		assertThat(result.alerts()).singleElement().satisfies(a -> {
			assertThat(a.code()).isEqualTo("MISSING_WORK_ITEM");
			assertThat(a.takeoffRuleId()).isEqualTo(OUTLET.id());
		});
	}

	@Test
	void otherElementsAreNotMeasuredAndClassesWithoutRulesWarn() {
		Result result = calculate(List.of(element(1, "OTHER", "0", null, rectangle(0, 0, 1, 1), null),
				element(2, "SHOWER", "1", "und", rectangle(0, 0, 1, 1), null)), NO_WASTE);

		assertThat(result.lines()).isEmpty();
		assertThat(result.alerts()).extracting(Alert::code).containsExactly("NO_TAKEOFF_RULE");
	}

	@Test
	void everyLineKeepsItsElementsForTraceability() {
		Result result = calculate(List.of(element(7, "OUTLET", "1", "und", rectangle(0, 0, 0.1, 0.1), null),
				element(8, "OUTLET", "1", "und", rectangle(1, 0, 1.1, 0.1), null)), NO_WASTE);

		assertThat(result.lines()).singleElement().satisfies(l -> assertThat(l.elementIds()).containsExactly(7L, 8L));
	}

	@Test
	void aDoubtAboutSomethingThatIsNotMeasuredStopsNothing() {
		ElementInput other = new ElementInput(1L, "OTHER", null, ReviewStatus.DOUBTFUL, false, BigDecimal.ZERO, null,
				rectangle(0, 0, 0.1, 0.1), null, null);
		ElementInput reviewOther = new ElementInput(2L, "OTHER", null, ReviewStatus.REVIEW, false, BigDecimal.ZERO,
				null, rectangle(1, 0, 1.1, 0.1), null, null);

		Result result = calculate(List.of(other, reviewOther), NO_WASTE);

		assertThat(result.alerts()).isEmpty();
		assertThat(result.hasErrors()).isFalse();
	}

	static final TakeoffRuleRef COLUMN_PLASTER = rule(9, "COLUMN", "Tarrajeo", TakeoffFormula.PERIMETER_X_HEIGHT,
			"OE.3.2.5", "M2", "OE.3.2.5.11");

	static final TakeoffRuleRef FOOTING = rule(10, "FOOTING", "Concreto", TakeoffFormula.PLAN_AREA_X_HEIGHT, "OE.2.3.2",
			"M3", "OE.2.3.2.36");

	static final List<TakeoffRuleRef> BY_SPECIALTY = List.of(COLUMN_CONCRETE, COLUMN_FORMWORK, COLUMN_PLASTER, FOOTING,
			WALL, WALL_PLASTER, OUTLET);

	static final Map<String, Long> BY_SPECIALTY_DEFAULTS = Map.of("OE.2.3.7.36", 101L, "OE.2.3.7.81", 102L,
			"OE.3.2.5.11", 109L, "OE.2.3.2.36", 110L, "OE.3.1.1.12", 103L, "OE.3.2.2.11", 104L, "OE.5.2.1.51", 106L);

	@Test
	void ruleDisciplineComesFromTheChapter() {
		assertThat(TakeoffCalculator.ruleDiscipline(COLUMN_CONCRETE)).isEqualTo("STRUCTURES");
		assertThat(TakeoffCalculator.ruleDiscipline(COLUMN_PLASTER)).isEqualTo("ARCHITECTURE");
		assertThat(TakeoffCalculator.ruleDiscipline(OUTLET)).isEqualTo("ELECTRICAL");
		assertThat(TakeoffCalculator.ruleDiscipline(rule(11, "SINK", "Aparato", TakeoffFormula.COUNT, "OE.4.1.1", "PZA",
				"OE.4.1.1.32"))).isEqualTo("PLUMBING");
		assertThat(TakeoffCalculator.ruleDiscipline(rule(12, "WALL", "Otro", TakeoffFormula.COUNT, "OE.1.2", "GLB",
				"OE.1.2.1"))).isNull();
	}

	@Test
	void anArchitecturePlanGivesThePlasterOfAColumnButNotItsConcreteNorAnyFooting() {
		ElementInput column = inView(element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60"),
				"ARCHITECTURE");
		ElementInput footing = inView(element(2, "FOOTING", "1.5", "m2", rectangle(2, 0, 3, 1.5), "0.60"),
				"ARCHITECTURE");
		ElementInput wall = inView(element(3, "WALL", "5", "m", rectangle(0, 2, 5, 2.15), "2.40"), "ARCHITECTURE");

		Result result = TakeoffCalculator.calculate(List.of(column, footing, wall), BY_SPECIALTY, Map.of(),
				BY_SPECIALTY_DEFAULTS, NO_WASTE);

		assertThat(quantity(result, COLUMN_PLASTER)).isEqualByComparingTo("3.9000");
		assertThat(quantity(result, COLUMN_CONCRETE)).isZero();
		assertThat(quantity(result, COLUMN_FORMWORK)).isZero();
		assertThat(quantity(result, FOOTING)).isZero();
		assertThat(quantity(result, WALL)).isPositive();
		assertThat(result.lines()).noneMatch(l -> l.takeoffRuleId().equals(FOOTING.id()));
		assertThat(result.alerts()).anyMatch(a -> a.code().equals("OTHER_SPECIALTY") && a.elementId().equals(2L));
	}

	@Test
	void aStructuresPlanGivesConcreteAndFormworkButNotThePlasterNorTheWalls() {
		ElementInput column = inView(element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60"),
				"STRUCTURES");
		ElementInput wall = inView(element(3, "WALL", "5", "m", rectangle(0, 2, 5, 2.15), "2.40"), "STRUCTURES");

		Result result = TakeoffCalculator.calculate(List.of(column, wall), BY_SPECIALTY, Map.of(), BY_SPECIALTY_DEFAULTS,
				NO_WASTE);

		assertThat(quantity(result, COLUMN_CONCRETE)).isEqualByComparingTo("0.3250");
		assertThat(quantity(result, COLUMN_FORMWORK)).isEqualByComparingTo("3.9000");
		assertThat(quantity(result, COLUMN_PLASTER)).isZero();
		assertThat(quantity(result, WALL)).isZero();
		assertThat(quantity(result, WALL_PLASTER)).isZero();
	}

	@Test
	void anElementWithoutSpecialtyIsMeasuredByEveryRuleOfItsType() {
		ElementInput column = element(1, "COLUMN", "0.125", "m2", rectangle(0, 0, 0.25, 0.5), "2.60");

		Result result = TakeoffCalculator.calculate(List.of(column), BY_SPECIALTY, Map.of(), BY_SPECIALTY_DEFAULTS,
				NO_WASTE);

		assertThat(quantity(result, COLUMN_CONCRETE)).isEqualByComparingTo("0.3250");
		assertThat(quantity(result, COLUMN_PLASTER)).isEqualByComparingTo("3.9000");
	}

	@Test
	void aFootingInAnArchitecturePlanAsksForNoHeight() {
		ElementInput footing = inView(element(2, "FOOTING", "1.5", "m2", rectangle(2, 0, 3, 1.5), null),
				"ARCHITECTURE");

		assertThat(TakeoffCalculator.missingData(footing, List.of(FOOTING))).isEmpty();
		assertThat(TakeoffCalculator.missingData(inView(footing, "STRUCTURES"), List.of(FOOTING)))
			.containsExactly(TakeoffCalculator.MissingData.HEIGHT);
	}

	private static ElementInput inView(ElementInput e, String discipline) {
		return new ElementInput(e.id(), e.elementClass(), e.typeId(), e.reviewStatus(), e.reviewed(), e.baseQuantity(),
				e.baseUnit(), e.outline(), e.height(), e.thickness(), discipline);
	}

	private static Result calculate(List<ElementInput> elements, BigDecimal waste) {
		return TakeoffCalculator.calculate(elements, RULES, Map.of(), DEFAULTS, waste);
	}

	private static BigDecimal quantity(Result result, TakeoffRuleRef rule) {
		return result.lines()
			.stream()
			.filter(l -> l.takeoffRuleId().equals(rule.id()))
			.map(Line::quantity)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static ElementInput element(long id, String elementClass, String baseQuantity, String baseUnit,
			double[][] outline, String height) {
		return new ElementInput(id, elementClass, typeOf(elementClass), ReviewStatus.OK, false,
				new BigDecimal(baseQuantity), baseUnit, outline, height == null ? null : new BigDecimal(height), null);
	}

	private static double[][] rectangle(double x0, double y0, double x1, double y1) {
		return new double[][] { { x0, y0 }, { x1, y0 }, { x1, y1 }, { x0, y1 } };
	}

	private static TakeoffRuleRef rule(long id, String elementClass, String measure, TakeoffFormula formula,
			String group, String unit, String defaultCode) {
		return new TakeoffRuleRef(id, typeOf(elementClass), id, elementClass, measure, formula, group, unit, defaultCode,
				null, null);
	}

	static Long typeOf(String elementClass) {
		return (long) Math.abs(elementClass.hashCode());
	}

}
