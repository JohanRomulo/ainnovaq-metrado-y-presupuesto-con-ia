package com.ainnovaq.metrado.takeoff.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.CatalogLookup.ValidationRuleRef;
import com.ainnovaq.metrado.catalog.RuleOperator;
import com.ainnovaq.metrado.catalog.ValidationField;
import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Alert;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Line;

import org.junit.jupiter.api.Test;

class RuleEngineTests {

	static final ValidationRuleRef WALL_HEIGHT = rule(1, ValidationField.ELEMENT_HEIGHT, RuleOperator.GREATER_OR_EQUAL,
			"2.30", null, "WALL", null, AlertLevel.WARNING);

	static final ValidationRuleRef COLUMN_WIDTH = rule(2, ValidationField.ELEMENT_WIDTH, RuleOperator.GREATER_OR_EQUAL,
			"0.25", null, "COLUMN", null, AlertLevel.ERROR);

	@Test
	void elementsBelowTheMinimumRaiseTheLevelOfTheRule() {
		ElementInput lowWall = element(1, "WALL", rectangle(0, 0, 5, 0.15), "2.20");
		ElementInput wall = element(2, "WALL", rectangle(0, 1, 5, 1.15), "2.40");
		ElementInput thinColumn = element(3, "COLUMN", rectangle(6, 0, 6.15, 0.30), "2.40");
		ElementInput column = element(4, "COLUMN", rectangle(7, 0, 7.2499, 0.50), "2.40");

		List<Alert> alerts = RuleEngine.evaluate(List.of(lowWall, wall, thinColumn, column), List.of(),
				List.of(WALL_HEIGHT, COLUMN_WIDTH), "SINGLE_FAMILY", Map.of());

		assertThat(alerts).extracting(Alert::elementId, Alert::level, Alert::validationRuleId)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(1L, AlertLevel.WARNING, 1L),
					org.assertj.core.groups.Tuple.tuple(3L, AlertLevel.ERROR, 2L));
		assertThat(alerts.get(0).message()).isEqualTo("Regla 1: 2.200 m; mínimo 2.3 (Norma)");
		assertThat(alerts.get(0).code()).isEqualTo(RuleEngine.CODE);
	}

	@Test
	void elementsWithoutTheMeasureAreNotChecked() {
		ElementInput wall = element(1, "WALL", rectangle(0, 0, 5, 0.15), null);
		ElementInput other = element(2, "OTHER", rectangle(0, 0, 0.1, 0.1), "1.00");

		assertThat(RuleEngine.evaluate(List.of(wall, other), List.of(), List.of(WALL_HEIGHT,
				rule(3, ValidationField.ELEMENT_HEIGHT, RuleOperator.GREATER_OR_EQUAL, "2", null, null, null,
						AlertLevel.WARNING)),
				"SINGLE_FAMILY", Map.of())).isEmpty();
	}

	@Test
	void rulesOfAnotherProjectTypeDoNotApply() {
		ValidationRuleRef multiFamily = rule(4, ValidationField.ELEMENT_HEIGHT, RuleOperator.GREATER_OR_EQUAL, "2.40",
				null, "WALL", "MULTI_FAMILY", AlertLevel.WARNING);
		ElementInput wall = element(1, "WALL", rectangle(0, 0, 5, 0.15), "2.30");

		assertThat(RuleEngine.evaluate(List.of(wall), List.of(), List.of(multiFamily), "SINGLE_FAMILY", Map.of()))
			.isEmpty();
		assertThat(RuleEngine.evaluate(List.of(wall), List.of(), List.of(multiFamily), "MULTI_FAMILY", Map.of()))
			.hasSize(1);
	}

	@Test
	void thicknessIsTheEnteredOneOrTheShortSide() {
		ValidationRuleRef thickness = rule(5, ValidationField.ELEMENT_THICKNESS, RuleOperator.GREATER_OR_EQUAL, "0.15",
				null, "SHEAR_WALL", null, AlertLevel.WARNING);
		ElementInput drawnThin = element(1, "SHEAR_WALL", rectangle(0, 0, 2, 0.10), "2.40");
		ElementInput enteredThick = new ElementInput(2L, "SHEAR_WALL", null, ReviewStatus.OK, true, null, null,
				rectangle(0, 1, 2, 1.10), new BigDecimal("2.40"), new BigDecimal("0.15"));

		assertThat(RuleEngine.evaluate(List.of(drawnThin, enteredThick), List.of(), List.of(thickness), null, Map.of()))
			.extracting(Alert::elementId)
			.containsExactly(1L);
	}

	@Test
	void slendernessIsTheHeightOverTheThickness() {
		ValidationRuleRef slenderness = rule(8, ValidationField.ELEMENT_HEIGHT_TO_THICKNESS, RuleOperator.LESS_OR_EQUAL,
				null, "20", "WALL", null, AlertLevel.WARNING);
		ElementInput wall = element(1, "WALL", rectangle(0, 0, 5, 0.13), "2.60");
		ElementInput slender = element(2, "WALL", rectangle(0, 1, 5, 1.12), "2.60");
		ElementInput entered = new ElementInput(3L, "WALL", null, ReviewStatus.OK, true, null, null,
				rectangle(0, 2, 5, 2.10), new BigDecimal("2.60"), new BigDecimal("0.15"));
		ElementInput withoutHeight = element(4, "WALL", rectangle(0, 3, 5, 3.05), null);

		List<Alert> alerts = RuleEngine.evaluate(List.of(wall, slender, entered, withoutHeight), List.of(),
				List.of(slenderness), null, Map.of());

		assertThat(alerts).extracting(Alert::elementId).containsExactly(2L);
		assertThat(alerts.get(0).message()).isEqualTo("Regla 8: 21.667; máximo 20 (Norma)");
	}

	@Test
	void itemRulesCheckTheQuantityAndTheUnitOfTheLines() {
		ValidationRuleRef max = rule(6, ValidationField.ITEM_QUANTITY, RuleOperator.BETWEEN, "1", "100", "COLUMN", null,
				AlertLevel.WARNING);
		ValidationRuleRef unit = new ValidationRuleRef(7L, "Concreto en m3", ValidationField.ITEM_QUANTITY,
				RuleOperator.GREATER_OR_EQUAL, BigDecimal.ZERO, null, "M3", "COLUMN", null, AlertLevel.ERROR, null,
				null, null, null, null);
		Line concrete = new Line(10L, 100L, "M3", new BigDecimal("150"), BigDecimal.ZERO, Set.of(1L));
		Line formwork = new Line(11L, 101L, "M2", new BigDecimal("50"), BigDecimal.ZERO, Set.of(1L));
		Line wall = new Line(12L, 102L, "M2", new BigDecimal("500"), BigDecimal.ZERO, Set.of(2L));

		List<Alert> alerts = RuleEngine.evaluate(List.of(), List.of(concrete, formwork, wall), List.of(max, unit), null,
				Map.of(10L, "COLUMN", 11L, "COLUMN", 12L, "WALL"));

		assertThat(alerts).extracting(Alert::code, Alert::takeoffRuleId)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(RuleEngine.CODE, 10L),
					org.assertj.core.groups.Tuple.tuple(RuleEngine.UNIT_CODE, 11L));
		assertThat(alerts.get(1).message()).isEqualTo("Concreto en m3: la partida está en M2 y se esperaba M3");
	}

	@Test
	void ratiosAndIndicatorsCompareTheFinalNetQuantities() {
		ValidationRuleRef plaster = new ValidationRuleRef(20L, "Tarrajeo ≤ encofrado", ValidationField.ITEM_RATIO,
				RuleOperator.LESS_OR_EQUAL, null, BigDecimal.ONE, null, "COLUMN", null, AlertLevel.ERROR, null, null,
				"Tarrajeo", "COLUMN", "Encofrado");
		ValidationRuleRef formworkExists = new ValidationRuleRef(21L, "Con concreto, encofrado", ValidationField.ITEM_RATIO,
				RuleOperator.GREATER_OR_EQUAL, BigDecimal.ONE, null, null, "COLUMN", null, AlertLevel.ERROR, null, null,
				"Encofrado", "COLUMN", "Concreto");
		ValidationRuleRef concrete = new ValidationRuleRef(22L, "Concreto por m2", ValidationField.BUILT_AREA_INDICATOR,
				RuleOperator.BETWEEN, new BigDecimal("0.15"), new BigDecimal("0.35"), null, null, null, AlertLevel.WARNING,
				null, null, "Concreto", null, null);
		Map<Long, String> classes = Map.of(1L, "COLUMN", 2L, "COLUMN", 3L, "COLUMN");
		Map<Long, String> measures = Map.of(1L, "Concreto", 2L, "Encofrado", 3L, "Tarrajeo");
		Line c = new Line(1L, 100L, "M3", new BigDecimal("2.1"), new BigDecimal("5"), Set.of(1L));
		Line f = new Line(2L, 101L, "M2", new BigDecimal("25.2"), new BigDecimal("5"), Set.of(1L));
		Line p = new Line(3L, 102L, "M2", new BigDecimal("31.5"), new BigDecimal("5"), Set.of(1L));

		List<Alert> alerts = RuleEngine.evaluate(List.of(), List.of(c, f, p), List.of(plaster, formworkExists, concrete),
				null, classes, measures, 4.0);

		assertThat(alerts).extracting(Alert::validationRuleId, Alert::level)
			.containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(20L, AlertLevel.ERROR),
					org.assertj.core.groups.Tuple.tuple(22L, AlertLevel.WARNING));

		Line removed = new Line(2L, 101L, "M2", BigDecimal.ZERO, new BigDecimal("5"), Set.of(), null,
				new BigDecimal("25.2"), true, true);
		assertThat(RuleEngine.evaluate(List.of(), List.of(c, removed), List.of(formworkExists), null, classes, measures,
				null))
			.extracting(Alert::validationRuleId)
			.containsExactly(21L);
	}

	private static ValidationRuleRef rule(long id, ValidationField field, RuleOperator operator, String min,
			String max, String element, String projectType, AlertLevel level) {
		return new ValidationRuleRef(id, "Regla " + id, field, operator, min == null ? null : new BigDecimal(min),
				max == null ? null : new BigDecimal(max), null, element, projectType, level, "Norma", null, null, null,
				null);
	}

	private static ElementInput element(long id, String elementClass, double[][] outline, String height) {
		return new ElementInput(id, elementClass, null, ReviewStatus.OK, true, null, null, outline,
				height == null ? null : new BigDecimal(height), null);
	}

	private static double[][] rectangle(double x0, double y0, double x1, double y1) {
		return new double[][] { { x0, y0 }, { x1, y0 }, { x1, y1 }, { x0, y1 } };
	}

}
