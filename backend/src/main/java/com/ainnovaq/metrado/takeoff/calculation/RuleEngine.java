package com.ainnovaq.metrado.takeoff.calculation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.catalog.CatalogLookup.ValidationRuleRef;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.catalog.ValidationField;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Alert;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Line;

public final class RuleEngine {

	public static final String CODE = "VALIDATION_RULE";

	public static final String UNIT_CODE = "VALIDATION_RULE_UNIT";

	private RuleEngine() {
	}

	public static List<Alert> evaluate(List<ElementInput> elements, List<Line> lines, List<ValidationRuleRef> rules,
			String projectType, Map<Long, String> classOfTakeoffRule) {
		return evaluate(elements, lines, rules, projectType, classOfTakeoffRule, Map.of(), null);
	}

	public static List<Alert> evaluate(List<ElementInput> elements, List<Line> lines, List<ValidationRuleRef> rules,
			String projectType, Map<Long, String> classOfTakeoffRule, Map<Long, String> measureOfTakeoffRule,
			Double builtArea) {
		List<Alert> alerts = new ArrayList<>();
		for (ValidationRuleRef rule : rules) {
			if (rule.applicableProjectType() != null && !rule.applicableProjectType().equals(projectType)) {
				continue;
			}
			if (rule.evaluatedField().comparesMeasures()) {
				checkMeasures(rule, lines, classOfTakeoffRule, measureOfTakeoffRule, builtArea, alerts);
			}
			else if (rule.evaluatedField() == ValidationField.ITEM_QUANTITY) {
				lines.forEach(line -> checkLine(rule, line, classOfTakeoffRule.get(line.takeoffRuleId()), alerts));
			}
			else {
				elements.forEach(element -> checkElement(rule, element, alerts));
			}
		}
		return alerts;
	}

	private static void checkElement(ValidationRuleRef rule, ElementInput e, List<Alert> alerts) {
		if (ElementClasses.notMeasured(e.elementClass())
				|| (rule.applicableElement() != null && !rule.applicableElement().equals(e.elementClass()))) {
			return;
		}
		Double value = value(rule.evaluatedField(), e);
		if (value != null && !complies(rule, value)) {
			String unit = rule.evaluatedField() == ValidationField.ELEMENT_HEIGHT_TO_THICKNESS ? "" : "m";
			alerts.add(new Alert(rule.alertLevel(), CODE, message(rule, value, unit), e.id(), null, rule.id()));
		}
	}

	private static void checkLine(ValidationRuleRef rule, Line line, String elementClass, List<Alert> alerts) {
		if ((rule.workItemId() != null && !rule.workItemId().equals(line.workItemId()))
				|| (rule.applicableElement() != null && !rule.applicableElement().equals(elementClass))) {
			return;
		}
		if (rule.expectedUnit() != null && !rule.expectedUnit().equalsIgnoreCase(line.unit())) {
			alerts.add(new Alert(rule.alertLevel(), UNIT_CODE, rule.description() + ": la partida está en "
					+ line.unit() + " y se esperaba " + rule.expectedUnit() + reference(rule), null,
					line.takeoffRuleId(), rule.id()));
			return;
		}
		double value = line.quantity().doubleValue();
		if (!complies(rule, value)) {
			alerts.add(new Alert(rule.alertLevel(), CODE, message(rule, value, line.unit()), null, line.takeoffRuleId(),
					rule.id()));
		}
	}

	private static void checkMeasures(ValidationRuleRef rule, List<Line> lines, Map<Long, String> classOf,
			Map<Long, String> measureOf, Double builtArea, List<Alert> alerts) {
		double numerator = net(lines, rule.applicableElement(), rule.measure(), classOf, measureOf);
		double denominator;
		String unit;
		if (rule.evaluatedField() == ValidationField.ITEM_RATIO) {
			denominator = net(lines, rule.denominatorElement(), rule.denominatorMeasure(), classOf, measureOf);
			unit = "";
		}
		else {
			denominator = builtArea == null ? 0 : builtArea;
			unit = "por m² techado";
		}
		if (denominator <= 0 || (numerator <= 0 && rule.operator() != com.ainnovaq.metrado.catalog.RuleOperator.GREATER_OR_EQUAL)) {
			return;
		}
		double value = numerator / denominator;
		if (!complies(rule, value)) {
			Long ruleId = lines.stream()
				.filter(l -> l.takeoffRuleId() != null && rule.measure() != null
						&& rule.measure().equals(measureOf.get(l.takeoffRuleId()))
						&& (rule.applicableElement() == null || rule.applicableElement().equals(classOf.get(l.takeoffRuleId()))))
				.map(Line::takeoffRuleId)
				.findFirst()
				.orElse(null);
			alerts.add(new Alert(rule.alertLevel(), CODE, message(rule, value, unit), null, ruleId, rule.id()));
		}
	}

	private static double net(List<Line> lines, String elementClass, String measure, Map<Long, String> classOf,
			Map<Long, String> measureOf) {
		double total = 0;
		for (Line l : lines) {
			if (l.takeoffRuleId() == null || measure == null || !measure.equals(measureOf.get(l.takeoffRuleId()))
					|| (elementClass != null && !elementClass.equals(classOf.get(l.takeoffRuleId())))) {
				continue;
			}
			total += l.quantity().doubleValue() / (1 + l.wasteApplied().doubleValue() / 100);
		}
		return total;
	}

	static Double value(ValidationField field, ElementInput e) {
		ElementGeometry g = ElementGeometry.of(e.outline());
		return switch (field) {
			case ELEMENT_HEIGHT -> e.height() == null ? null : e.height().doubleValue();
			case ELEMENT_THICKNESS -> thickness(e, g);
			case ELEMENT_WIDTH -> g.width();
			case ELEMENT_LENGTH -> TakeoffCalculator.length(e, g);
			case ELEMENT_PLAN_AREA -> TakeoffCalculator.planArea(e, g);
			case ELEMENT_HEIGHT_TO_THICKNESS -> {
				double thickness = thickness(e, g);
				yield e.height() == null || thickness <= 0 ? null : e.height().doubleValue() / thickness;
			}
			case ITEM_QUANTITY, ITEM_RATIO, BUILT_AREA_INDICATOR -> null;
		};
	}

	private static double thickness(ElementInput e, ElementGeometry g) {
		return e.thickness() != null ? e.thickness().doubleValue() : g.width();
	}

	static boolean complies(ValidationRuleRef rule, double value) {
		BigDecimal v = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
		BigDecimal min = rule.minValue();
		BigDecimal max = rule.maxValue();
		return switch (rule.operator()) {
			case GREATER_OR_EQUAL -> v.compareTo(min) >= 0;
			case LESS_OR_EQUAL -> v.compareTo(max) <= 0;
			case BETWEEN -> v.compareTo(min) >= 0 && v.compareTo(max) <= 0;
			case EQUAL_TO -> v.compareTo(min.setScale(3, RoundingMode.HALF_UP)) == 0;
		};
	}

	private static String message(ValidationRuleRef rule, double value, String unit) {
		String bound = switch (rule.operator()) {
			case GREATER_OR_EQUAL -> "mínimo " + plain(rule.minValue());
			case LESS_OR_EQUAL -> "máximo " + plain(rule.maxValue());
			case BETWEEN -> "entre " + plain(rule.minValue()) + " y " + plain(rule.maxValue());
			case EQUAL_TO -> "igual a " + plain(rule.minValue());
		};
		return rule.description() + ": " + BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).toPlainString()
				+ (unit.isEmpty() ? "" : " " + unit) + "; " + bound + reference(rule);
	}

	private static String reference(ValidationRuleRef rule) {
		return rule.standardReference() == null ? "" : " (" + rule.standardReference() + ")";
	}

	private static String plain(BigDecimal value) {
		return value.stripTrailingZeros().toPlainString();
	}

}
