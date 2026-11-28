package com.ainnovaq.metrado.takeoff.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Result;

import org.junit.jupiter.api.Test;

class InstallationSystemsTests {

	static final long TOILET_TYPE = 50;

	static final long OUTLET_TYPE = 51;

	static final TakeoffRuleRef APPLIANCE = rule(1, TOILET_TYPE, "TOILET", "Aparato sanitario", "OE.4.1.1", "PZA");

	static final TakeoffRuleRef WATER_OUTLET = rule(2, TOILET_TYPE, "TOILET", "Salida de agua fría", "OE.4.2.1", "PTO");

	static final TakeoffRuleRef DRAIN_OUTLET = rule(3, TOILET_TYPE, "TOILET", "Salida de desagüe", "OE.4.6.1", "PTO");

	static final TakeoffRuleRef OUTLET = rule(4, OUTLET_TYPE, "OUTLET", "Salida de tomacorriente", "OE.5.2.1", "PTO");

	static final List<TakeoffRuleRef> RULES = List.of(APPLIANCE, WATER_OUTLET, DRAIN_OUTLET, OUTLET);

	@Test
	void aToiletOnTheWaterAndTheDrainagePlansOfAFloorCountsOnce() {
		Result result = calculate(toilet(1, "WATER"), toilet(2, "DRAINAGE"));

		assertThat(quantity(result, APPLIANCE)).isEqualByComparingTo("1");
		assertThat(quantity(result, WATER_OUTLET)).isEqualByComparingTo("1");
		assertThat(quantity(result, DRAIN_OUTLET)).isEqualByComparingTo("1");
	}

	@Test
	void aPlanWithoutASystemTakesEveryMeasure() {
		Result result = calculate(toilet(1, null));

		assertThat(quantity(result, APPLIANCE)).isEqualByComparingTo("1");
		assertThat(quantity(result, WATER_OUTLET)).isEqualByComparingTo("1");
		assertThat(quantity(result, DRAIN_OUTLET)).isEqualByComparingTo("1");
	}

	@Test
	void anOutletOnTheLightingPlanIsMeasuredInTheOutletsPlanAndSaysSo() {
		ElementInput outlet = new ElementInput(3L, "OUTLET", OUTLET_TYPE, ReviewStatus.OK, false, BigDecimal.ONE, "und",
				square(5), null, null, "ELECTRICAL", 1, "LIGHTING");

		Result result = calculate(outlet);

		assertThat(result.lines()).noneMatch(l -> OUTLET.id().equals(l.takeoffRuleId()));
		assertThat(result.alerts()).anyMatch(a -> a.code().equals("OTHER_SYSTEM") && a.elementId() == 3L);
	}

	private static ElementInput toilet(long id, String system) {
		return new ElementInput(id, "TOILET", TOILET_TYPE, ReviewStatus.OK, false, BigDecimal.ONE, "und", square(id),
				null, null, "PLUMBING", 1, system);
	}

	private static Result calculate(ElementInput... elements) {
		return TakeoffCalculator.calculate(List.of(elements), RULES, Map.of(),
				Map.of("OE.4.1.1.01", 1L, "OE.4.2.1.11", 2L, "OE.4.6.1.11", 3L, "OE.5.2.1.51", 4L), BigDecimal.ZERO);
	}

	private static BigDecimal quantity(Result result, TakeoffRuleRef rule) {
		return result.lines()
			.stream()
			.filter(l -> rule.id().equals(l.takeoffRuleId()))
			.map(TakeoffCalculator.Line::quantity)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static TakeoffRuleRef rule(long id, long type, String elementClass, String measure, String group,
			String unit) {
		String code = group + (group.startsWith("OE.4.1") ? ".01" : group.startsWith("OE.5") ? ".51" : ".11");
		return new TakeoffRuleRef(id, type, id, elementClass, measure, TakeoffFormula.COUNT, group, unit, code, null,
				null);
	}

	private static double[][] square(double x) {
		return new double[][] { { x, 0 }, { x + 0.4, 0 }, { x + 0.4, 0.4 }, { x, 0.4 } };
	}

}
