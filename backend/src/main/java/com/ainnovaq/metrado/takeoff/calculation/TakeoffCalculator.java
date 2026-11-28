package com.ainnovaq.metrado.takeoff.calculation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.takeoff.ReviewStatus;

public final class TakeoffCalculator {

	static final double INSIDE_WALL_RATIO = 0.5;

	static final double TOUCH_TOLERANCE = 0.05;

	public record ElementInput(Long id, String elementClass, Long typeId, ReviewStatus reviewStatus, boolean reviewed,
			BigDecimal baseQuantity, String baseUnit, double[][] outline, BigDecimal height, BigDecimal thickness,
			String discipline, int floors, String system) {

		public ElementInput {
			floors = Math.max(1, floors);
		}

		public ElementInput(Long id, String elementClass, Long typeId, ReviewStatus reviewStatus, boolean reviewed,
				BigDecimal baseQuantity, String baseUnit, double[][] outline, BigDecimal height, BigDecimal thickness,
				String discipline, int floors) {
			this(id, elementClass, typeId, reviewStatus, reviewed, baseQuantity, baseUnit, outline, height, thickness,
					discipline, floors, null);
		}

		public ElementInput(Long id, String elementClass, Long typeId, ReviewStatus reviewStatus, boolean reviewed,
				BigDecimal baseQuantity, String baseUnit, double[][] outline, BigDecimal height, BigDecimal thickness,
				String discipline) {
			this(id, elementClass, typeId, reviewStatus, reviewed, baseQuantity, baseUnit, outline, height, thickness,
					discipline, 1, null);
		}

		public ElementInput(Long id, String elementClass, Long typeId, ReviewStatus reviewStatus, boolean reviewed,
				BigDecimal baseQuantity, String baseUnit, double[][] outline, BigDecimal height, BigDecimal thickness) {
			this(id, elementClass, typeId, reviewStatus, reviewed, baseQuantity, baseUnit, outline, height, thickness,
					null, 1, null);
		}

	}

	private static final Map<String, String> CHAPTER_DISCIPLINE = Map.of("OE.2", "STRUCTURES", "OE.3", "ARCHITECTURE",
			"OE.4", "PLUMBING", "OE.5", "ELECTRICAL");

	public static String ruleDiscipline(TakeoffRuleRef rule) {
		String code = rule.itemGroupCode();
		if (code == null) {
			return null;
		}
		String[] parts = code.split("\\.");
		return parts.length < 2 ? null : CHAPTER_DISCIPLINE.get(parts[0] + "." + parts[1]);
	}

	public static List<TakeoffRuleRef> rulesInView(ElementInput e, List<TakeoffRuleRef> rulesOfType) {
		return rulesOfSpecialty(e, rulesOfType).stream()
			.filter(r -> InstallationSystems.measures(e.system(), e.elementClass(), r))
			.toList();
	}

	private static List<TakeoffRuleRef> rulesOfSpecialty(ElementInput e, List<TakeoffRuleRef> rulesOfType) {
		if (e.discipline() == null) {
			return rulesOfType;
		}
		return rulesOfType.stream().filter(r -> {
			String d = ruleDiscipline(r);
			return d == null || d.equals(e.discipline());
		}).toList();
	}

	public record RuleKey(Long elementId, Long takeoffRuleId) {
	}

	public record Line(Long takeoffRuleId, Long workItemId, String unit, BigDecimal quantity, BigDecimal wasteApplied,
			Set<Long> elementIds, Long addedLineId, BigDecimal calculatedQuantity, boolean removed, boolean corrected) {

		public Line(Long takeoffRuleId, Long workItemId, String unit, BigDecimal quantity, BigDecimal wasteApplied,
				Set<Long> elementIds) {
			this(takeoffRuleId, workItemId, unit, quantity, wasteApplied, elementIds, null, quantity, false, false);
		}

	}

	public record Adjustment(boolean excluded, List<Integer> sides, Integer faces, BigDecimal ratio) {
	}

	public record AddedLine(Long id, Long workItemId, TakeoffFormula formula, BigDecimal ratio, String unit,
			Set<Long> elementIds) {
	}

	public record SupportQuantity(Long lineRuleId, Long addedLineId, Long workItemId, BigDecimal quantity) {
	}

	public record Corrections(Map<RuleKey, Adjustment> adjustments, Set<Long> removedRules, List<AddedLine> addedLines,
			List<SupportQuantity> supportRows) {

		public static final Corrections NONE = new Corrections(Map.of(), Set.of(), List.of(), List.of());

	}

	public record Alert(AlertLevel level, String code, String message, Long elementId, Long takeoffRuleId,
			Long validationRuleId) {

		public Alert(AlertLevel level, String code, String message, Long elementId, Long takeoffRuleId) {
			this(level, code, message, elementId, takeoffRuleId, null);
		}

	}

	public record Measurement(Long elementId, Long takeoffRuleId, double length, double width, double height,
			double planArea, double perimeter, double openings, double volume, double quantity) {
	}

	public record Result(List<Line> lines, List<Alert> alerts, List<PendingLine> pending) {

		public Result(List<Line> lines, List<Alert> alerts) {
			this(lines, alerts, List.of());
		}

		public boolean hasErrors() {
			return alerts.stream().anyMatch(a -> a.level() == AlertLevel.ERROR);
		}

	}

	public record PendingLine(Long takeoffRuleId, BigDecimal quantity, List<Long> elementIds) {
	}

	private TakeoffCalculator() {
	}

	public static Result calculate(List<ElementInput> elements, List<TakeoffRuleRef> rules,
			Map<RuleKey, Long> chosenWorkItems, Map<String, Long> defaultWorkItemIds, BigDecimal wastePercentage) {
		return calculate(elements, rules, chosenWorkItems, defaultWorkItemIds, wastePercentage, Corrections.NONE);
	}

	public static Result calculate(List<ElementInput> elements, List<TakeoffRuleRef> rules,
			Map<RuleKey, Long> chosenWorkItems, Map<String, Long> defaultWorkItemIds, BigDecimal wastePercentage,
			Corrections corrections) {
		List<Alert> alerts = new ArrayList<>();
		Map<Long, ElementGeometry> geometry = elements.stream()
			.collect(Collectors.toMap(ElementInput::id, e -> ElementGeometry.of(e.outline())));
		Map<Long, List<TakeoffRuleRef>> rulesByType = byType(rules);

		reviewAlerts(elements, alerts);
		Map<Long, Double> wallAdjustment = openingAdjustments(elements, geometry, alerts);

		Map<RuleKey, BigDecimal> quantities = new LinkedHashMap<>();
		Map<RuleKey, BigDecimal> calculated = new LinkedHashMap<>();
		Map<RuleKey, TakeoffRuleRef> ruleOfKey = new HashMap<>();
		Set<String> classesWithoutRules = new LinkedHashSet<>();
		for (ElementInput element : elements) {
			if (ElementClasses.notMeasured(element.elementClass())) {
				continue;
			}
			List<TakeoffRuleRef> typeRules = element.typeId() == null ? List.of()
					: rulesByType.getOrDefault(element.typeId(), List.of());
			if (typeRules.isEmpty()) {
				classesWithoutRules.add(element.elementClass());
				continue;
			}
			List<TakeoffRuleRef> classRules = rulesInView(element, typeRules);
			if (classRules.isEmpty()) {
				boolean ofSpecialty = !rulesOfSpecialty(element, typeRules).isEmpty();
				alerts.add(ofSpecialty
						? new Alert(AlertLevel.WARNING, "OTHER_SYSTEM", "This " + element.elementClass()
								+ " is in a plan of " + element.system() + ": it is measured in the plan of its system",
								element.id(), null)
						: new Alert(AlertLevel.WARNING, "OTHER_SPECIALTY", "This " + element.elementClass()
								+ " is in a view of " + element.discipline()
								+ ": it is measured in the views of its specialty", element.id(), null));
				continue;
			}
			Set<MissingData> missing = missingData(element, geometry.get(element.id()), classRules);
			for (TakeoffRuleRef rule : classRules) {
				ElementGeometry g = geometry.get(element.id());
				double wall = wallAdjustment.getOrDefault(element.id(), 0.0);
				RuleKey key = new RuleKey(element.id(), rule.lineRuleId());
				Adjustment adjustment = corrections.adjustments().get(key);
				calculated.put(key, BigDecimal.valueOf(quantity(rule, element, g, wall)));
				ruleOfKey.put(key, rule);
				if (adjustment == null || !adjustment.excluded()) {
					quantities.put(key, BigDecimal.valueOf(adjusted(rule, element, g, wall, adjustment)));
				}
			}
			if (missing.contains(MissingData.HEIGHT)) {
				alerts.add(new Alert(AlertLevel.ERROR, "MISSING_PARAMETER",
						"Enter the height of this " + element.elementClass() + " to measure it", element.id(), null));
			}
			if (missing.contains(MissingData.THICKNESS)) {
				alerts.add(new Alert(AlertLevel.ERROR, "MISSING_THICKNESS",
						"Enter the width of this " + element.elementClass() + " to measure it", element.id(), null));
			}
		}
		classesWithoutRules.forEach(c -> alerts.add(new Alert(AlertLevel.WARNING, "NO_TAKEOFF_RULE",
				"There is no takeoff rule for " + c + "; its elements are not measured", null, null)));

		List<PendingLine> pending = new ArrayList<>();
		List<Line> lines = lines(quantities, calculated, ruleOfKey, rules, chosenWorkItems, defaultWorkItemIds,
				corrections, elements, geometry, wallAdjustment, alerts, pending);
		return new Result(withWaste(lines, wastePercentage, rules, corrections), alerts, pending);
	}

	static double adjusted(TakeoffRuleRef rule, ElementInput e, ElementGeometry g, double wallAdjustment,
			Adjustment adjustment) {
		return e.floors() * adjustedOnce(rule, e, g, wallAdjustment, adjustment);
	}

	private static double adjustedOnce(TakeoffRuleRef rule, ElementInput e, ElementGeometry g, double wallAdjustment,
			Adjustment adjustment) {
		double quantity = quantityOnce(rule, e, g, wallAdjustment);
		if (adjustment == null || (rule.formula().needsHeight() && e.height() == null)) {
			return quantity;
		}
		double h = e.height() == null ? 0 : e.height().doubleValue();
		double width = e.thickness() != null ? e.thickness().doubleValue() : g.width();
		List<Integer> sides = adjustment.sides();
		return switch (rule.formula()) {
			case PERIMETER_X_HEIGHT -> sides == null ? quantity : sidesLength(e.outline(), sides) * h;
			case BEAM_EXPOSED_SURFACE -> sides == null ? quantity
					: length(e, g) * ((sides.contains(0) ? width : 0) + (sides.contains(1) ? h : 0)
							+ (sides.contains(2) ? h : 0));
			case WALL_TWO_FACES -> adjustment.faces() == null ? quantity
					: adjustment.faces() * Math.max(0, length(e, g) * h + wallAdjustment);
			case TWO_SIDES_LENGTH_X_HEIGHT -> adjustment.faces() == null ? quantity : adjustment.faces() * length(e, g) * h;
			case STEEL_BY_RATIO -> adjustment.ratio() == null ? quantity
					: concreteVolume(e, g) * adjustment.ratio().doubleValue();
			default -> quantity;
		};
	}

	public static double[][] sides(double[][] outline) {
		if (outline == null || outline.length < 3) {
			return new double[0][];
		}
		int n = outline.length;
		if (outline[0][0] == outline[n - 1][0] && outline[0][1] == outline[n - 1][1]) {
			n--;
		}
		double[][] sides = new double[n][];
		for (int i = 0; i < n; i++) {
			double[] a = outline[i];
			double[] b = outline[(i + 1) % n];
			sides[i] = new double[] { a[0], a[1], b[0], b[1] };
		}
		return sides;
	}

	static double sidesLength(double[][] outline, List<Integer> indices) {
		double[][] sides = sides(outline);
		double length = 0;
		for (int i : new LinkedHashSet<>(indices)) {
			if (i >= 0 && i < sides.length) {
				length += Math.hypot(sides[i][2] - sides[i][0], sides[i][3] - sides[i][1]);
			}
		}
		return length;
	}

	public enum MissingData {
		HEIGHT, THICKNESS
	}

	static final double NO_WIDTH = 0.005;

	public static Set<MissingData> missingData(ElementInput e, List<TakeoffRuleRef> rulesOfType) {
		return missingData(e, ElementGeometry.of(e.outline()), rulesOfType);
	}

	private static Set<MissingData> missingData(ElementInput e, ElementGeometry g, List<TakeoffRuleRef> rulesOfType) {
		Set<MissingData> missing = java.util.EnumSet.noneOf(MissingData.class);
		for (TakeoffRuleRef rule : rulesInView(e, rulesOfType)) {
			if (rule.formula().needsHeight() && e.height() == null) {
				missing.add(MissingData.HEIGHT);
			}
			if (usesWidth(rule.formula(), e.elementClass()) && e.thickness() == null && g.width() < NO_WIDTH) {
				missing.add(MissingData.THICKNESS);
			}
		}
		return missing;
	}

	private static boolean usesWidth(TakeoffFormula formula, String elementClass) {
		return switch (formula) {
			case LENGTH_X_WIDTH_X_HEIGHT, BEAM_EXPOSED_SURFACE -> true;
			case STEEL_BY_RATIO -> !ElementClasses.PLAN_AREA_CONCRETE.contains(elementClass);
			default -> false;
		};
	}

	public static List<Measurement> measurements(List<ElementInput> elements, List<TakeoffRuleRef> rules) {
		return measurements(elements, rules, Map.of());
	}

	public static List<Measurement> measurements(List<ElementInput> elements, List<TakeoffRuleRef> rules,
			Map<RuleKey, Adjustment> adjustments) {
		Map<Long, ElementGeometry> geometry = elements.stream()
			.collect(Collectors.toMap(ElementInput::id, e -> ElementGeometry.of(e.outline())));
		Map<Long, Double> wallAdjustment = openingAdjustments(elements, geometry, new ArrayList<>());
		Map<Long, List<TakeoffRuleRef>> rulesByType = byType(rules);
		List<Measurement> result = new ArrayList<>();
		for (ElementInput e : elements) {
			for (TakeoffRuleRef rule : e.typeId() == null ? List.<TakeoffRuleRef>of()
					: rulesInView(e, rulesByType.getOrDefault(e.typeId(), List.of()))) {
				ElementGeometry g = geometry.get(e.id());
				double adjustment = wallAdjustment.getOrDefault(e.id(), 0.0);
				result.add(new Measurement(e.id(), rule.lineRuleId(), length(e, g),
						e.thickness() != null ? e.thickness().doubleValue() : g.width(),
						e.height() == null ? 0 : e.height().doubleValue(), planArea(e, g), g.perimeter(), adjustment,
						rule.formula() == TakeoffFormula.STEEL_BY_RATIO ? concreteVolume(e, g) : 0,
						adjusted(rule, e, g, adjustment, adjustments.get(new RuleKey(e.id(), rule.lineRuleId())))));
			}
		}
		return result;
	}

	public static List<Measurement> measurementsOf(List<ElementInput> elements, TakeoffFormula formula,
			BigDecimal ratio, Set<Long> elementIds) {
		Map<Long, ElementGeometry> geometry = elements.stream()
			.collect(Collectors.toMap(ElementInput::id, e -> ElementGeometry.of(e.outline())));
		Map<Long, Double> wallAdjustment = openingAdjustments(elements, geometry, new ArrayList<>());
		TakeoffRuleRef rule = new TakeoffRuleRef(null, null, null, null, null, formula, null, null, null, ratio, null);
		List<Measurement> result = new ArrayList<>();
		for (ElementInput e : elements) {
			if (!elementIds.contains(e.id()) || ElementClasses.notMeasured(e.elementClass())) {
				continue;
			}
			ElementGeometry g = geometry.get(e.id());
			double adjustment = wallAdjustment.getOrDefault(e.id(), 0.0);
			result.add(new Measurement(e.id(), null, length(e, g),
					e.thickness() != null ? e.thickness().doubleValue() : g.width(),
					e.height() == null ? 0 : e.height().doubleValue(), planArea(e, g), g.perimeter(), adjustment,
					formula == TakeoffFormula.STEEL_BY_RATIO ? concreteVolume(e, g) : 0, quantity(rule, e, g, adjustment)));
		}
		return result;
	}

	private static void reviewAlerts(List<ElementInput> elements, List<Alert> alerts) {
		for (ElementInput e : elements) {
			if (ElementClasses.UNKNOWN.equals(e.elementClass())) {
				alerts.add(new Alert(AlertLevel.ERROR, "UNKNOWN_NOT_CLASSIFIED",
						"The AI does not recognize this element; give it a class", e.id(), null));
				continue;
			}
			if (e.reviewed() || ElementClasses.OTHER.equals(e.elementClass())) {
				continue;
			}
			if (e.reviewStatus() == ReviewStatus.DOUBTFUL) {
				alerts.add(new Alert(AlertLevel.ERROR, "DOUBTFUL_NOT_REVIEWED",
						"The AI is not sure about this element; confirm or correct it", e.id(), null));
			}
			else if (e.reviewStatus() == ReviewStatus.REVIEW) {
				alerts.add(new Alert(AlertLevel.WARNING, "REVIEW_PENDING", "Check the class proposed by the AI",
						e.id(), null));
			}
		}
	}

	private static Map<Long, Double> openingAdjustments(List<ElementInput> elements,
			Map<Long, ElementGeometry> geometry, List<Alert> alerts) {
		List<ElementInput> walls = elements.stream()
			.filter(e -> ElementClasses.WALL.equals(e.elementClass()) && geometry.get(e.id()).isArea())
			.toList();
		Map<Long, Double> adjustment = new HashMap<>();
		for (ElementInput opening : elements) {
			if (!ElementClasses.OPENINGS.contains(opening.elementClass()) || opening.height() == null) {
				continue;
			}
			ElementGeometry shape = geometry.get(opening.id());
			double width = length(opening, shape);
			double height = opening.height().doubleValue();

			ElementInput host = walls.stream()
				.max(Comparator.comparingDouble(w -> shape.overlapRatio(geometry.get(w.id()))))
				.filter(w -> shape.overlapRatio(geometry.get(w.id())) >= INSIDE_WALL_RATIO)
				.orElse(null);
			if (host != null) {
				adjustment.merge(host.id(), -width * height, Double::sum);
				continue;
			}
			ElementInput neighbour = walls.stream()
				.min(Comparator.comparingDouble(w -> shape.distance(geometry.get(w.id()))))
				.filter(w -> shape.distance(geometry.get(w.id())) <= TOUCH_TOLERANCE)
				.orElse(null);
			if (neighbour == null) {
				alerts.add(new Alert(AlertLevel.WARNING, "OPENING_WITHOUT_WALL",
						"This " + opening.elementClass() + " does not touch any wall", opening.id(), null));
			}
			else if (neighbour.height() != null) {
				double above = Math.max(0, neighbour.height().doubleValue() - height);
				adjustment.merge(neighbour.id(), width * above, Double::sum);
			}
		}
		return adjustment;
	}

	static double quantity(TakeoffRuleRef rule, ElementInput e, ElementGeometry g, double wallAdjustment) {
		return e.floors() * quantityOnce(rule, e, g, wallAdjustment);
	}

	private static double quantityOnce(TakeoffRuleRef rule, ElementInput e, ElementGeometry g, double wallAdjustment) {
		TakeoffFormula formula = rule.formula();
		if (formula.needsHeight() && e.height() == null) {
			return 0;
		}
		double h = e.height() == null ? 0 : e.height().doubleValue();
		double length = length(e, g);
		double width = e.thickness() != null ? e.thickness().doubleValue() : g.width();
		double area = planArea(e, g);
		return switch (formula) {
			case STEEL_BY_RATIO -> concreteVolume(e, g) * rule.ratio().doubleValue();
			case PLAN_AREA_X_HEIGHT -> area * h;
			case PLAN_AREA -> area;
			case PERIMETER_X_HEIGHT -> g.perimeter() * h;
			case TWO_SIDES_LENGTH_X_HEIGHT -> 2 * length * h;
			case LENGTH_X_WIDTH_X_HEIGHT -> length * width * h;
			case BEAM_EXPOSED_SURFACE -> length * (width + 2 * h);
			case WALL_AREA -> Math.max(0, length * h + wallAdjustment);
			case WALL_TWO_FACES -> 2 * Math.max(0, length * h + wallAdjustment);
			case OPENING_AREA -> length * h;
			case LENGTH -> length;
			case COUNT -> 1;
		};
	}

	public static double concreteVolume(ElementInput e, ElementGeometry g) {
		if (e.height() == null) {
			return 0;
		}
		double h = e.height().doubleValue();
		if (ElementClasses.PLAN_AREA_CONCRETE.contains(e.elementClass())) {
			return planArea(e, g) * h;
		}
		double width = e.thickness() != null ? e.thickness().doubleValue() : g.width();
		return length(e, g) * width * h;
	}

	static double planArea(ElementInput e, ElementGeometry g) {
		return "m2".equals(e.baseUnit()) && e.baseQuantity() != null ? e.baseQuantity().doubleValue() : g.area();
	}

	static double length(ElementInput e, ElementGeometry g) {
		if ("m".equals(e.baseUnit()) && e.baseQuantity() != null && e.baseQuantity().signum() > 0) {
			return e.baseQuantity().doubleValue();
		}
		return g.length();
	}

	private static Map<Long, List<TakeoffRuleRef>> byType(List<TakeoffRuleRef> rules) {
		return rules.stream()
			.collect(Collectors.groupingBy(TakeoffRuleRef::elementTypeId, LinkedHashMap::new, Collectors.toList()));
	}

	private static final class Building {

		final Long ruleId;

		final Long addedLineId;

		final Long workItemId;

		final String unit;

		BigDecimal quantity = BigDecimal.ZERO;

		BigDecimal calculated = BigDecimal.ZERO;

		final Set<Long> elementIds = new LinkedHashSet<>();

		boolean corrected;

		Building(Long ruleId, Long addedLineId, Long workItemId, String unit) {
			this.ruleId = ruleId;
			this.addedLineId = addedLineId;
			this.workItemId = workItemId;
			this.unit = unit;
		}

	}

	private static List<Line> lines(Map<RuleKey, BigDecimal> quantities, Map<RuleKey, BigDecimal> calculated,
			Map<RuleKey, TakeoffRuleRef> ruleOfKey, List<TakeoffRuleRef> rules, Map<RuleKey, Long> chosenWorkItems,
			Map<String, Long> defaultWorkItemIds, Corrections corrections, List<ElementInput> elements,
			Map<Long, ElementGeometry> geometry, Map<Long, Double> wallAdjustment, List<Alert> alerts,
			List<PendingLine> pending) {
		Map<Long, TakeoffRuleRef> rulesById = rules.stream()
			.collect(Collectors.toMap(TakeoffRuleRef::id, r -> r, (a, b) -> a, LinkedHashMap::new));

		Map<Long, Map<Long, Building>> grouped = new LinkedHashMap<>();
		rules.forEach(r -> grouped.putIfAbsent(r.lineRuleId(), new LinkedHashMap<>()));
		Map<Long, List<Long>> withoutWorkItem = new LinkedHashMap<>();
		Map<Long, BigDecimal> pendingQuantity = new HashMap<>();
		calculated.forEach((key, base) -> {
			TakeoffRuleRef rule = ruleOfKey.get(key);
			Long workItemId = chosenWorkItems.getOrDefault(key, defaultWorkItemIds.get(rule.defaultCatalogCode()));
			if (workItemId == null) {
				withoutWorkItem.computeIfAbsent(rule.id(), k -> new ArrayList<>()).add(key.elementId());
				BigDecimal quantity = quantities.get(key);
				if (quantity != null) {
					pendingQuantity.merge(rule.id(), quantity, BigDecimal::add);
				}
				return;
			}
			Building line = grouped.computeIfAbsent(key.takeoffRuleId(), k -> new LinkedHashMap<>())
				.computeIfAbsent(workItemId, w -> new Building(key.takeoffRuleId(), null, w, rule.unit()));
			line.calculated = line.calculated.add(base);
			BigDecimal quantity = quantities.get(key);
			if (quantity != null) {
				line.quantity = line.quantity.add(quantity);
				line.elementIds.add(key.elementId());
			}
			if (corrections.adjustments().containsKey(key)) {
				line.corrected = true;
			}
		});
		withoutWorkItem.forEach((ruleId, ids) -> {
			TakeoffRuleRef rule = rulesById.get(ruleId);
			alerts.add(new Alert(AlertLevel.ERROR, "MISSING_WORK_ITEM", "Choose the work item for " + rule.measure()
					+ " of " + rule.elementClass() + " (" + ids.size() + " elements); the default is not in the catalog",
					null, ruleId));
			pending.add(new PendingLine(ruleId,
					pendingQuantity.getOrDefault(ruleId, BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP),
					List.copyOf(ids)));
		});

		Map<Long, ElementInput> byId = elements.stream().collect(Collectors.toMap(ElementInput::id, e -> e));
		Map<Long, Building> added = new LinkedHashMap<>();
		for (AddedLine a : corrections.addedLines()) {
			TakeoffRuleRef formula = new TakeoffRuleRef(null, null, null, null, null, a.formula(), null, a.unit(), null,
					a.ratio(), null);
			Building line = new Building(null, a.id(), a.workItemId(), a.unit());
			line.corrected = true;
			for (Long id : a.elementIds()) {
				ElementInput e = byId.get(id);
				if (e == null || ElementClasses.notMeasured(e.elementClass())) {
					continue;
				}
				line.quantity = line.quantity
					.add(BigDecimal.valueOf(quantity(formula, e, geometry.get(id), wallAdjustment.getOrDefault(id, 0.0))));
				line.elementIds.add(id);
			}
			added.put(a.id(), line);
		}

		for (SupportQuantity row : corrections.supportRows()) {
			Building line;
			if (row.addedLineId() != null) {
				line = added.get(row.addedLineId());
			}
			else {
				TakeoffRuleRef rule = rulesById.get(row.lineRuleId());
				line = rule == null ? null
						: grouped.computeIfAbsent(row.lineRuleId(), k -> new LinkedHashMap<>())
							.computeIfAbsent(row.workItemId(), w -> new Building(row.lineRuleId(), null, w, rule.unit()));
			}
			if (line != null) {
				line.quantity = line.quantity.add(row.quantity());
				line.corrected = true;
			}
		}

		List<Line> result = new ArrayList<>();
		java.util.stream.Stream.concat(grouped.values().stream().flatMap(m -> m.values().stream()), added.values().stream())
			.forEach(b -> {
				BigDecimal quantity = b.quantity;
				if (quantity.signum() < 0) {
					alerts.add(new Alert(AlertLevel.ERROR, "DEDUCTION_TOO_LARGE",
							"The deductions of this line exceed its quantity", null, b.ruleId));
					quantity = BigDecimal.ZERO;
				}
				boolean removed = b.ruleId != null && corrections.removedRules().contains(b.ruleId);
				result.add(new Line(b.ruleId, b.workItemId, b.unit, removed ? BigDecimal.ZERO : quantity, BigDecimal.ZERO,
						b.elementIds, b.addedLineId, b.calculated, removed, b.corrected || removed));
			});
		return result;
	}

	private static List<Line> withWaste(List<Line> lines, BigDecimal wastePercentage, List<TakeoffRuleRef> rules,
			Corrections corrections) {
		Map<Long, TakeoffFormula> formulaOfRule = rules.stream()
			.collect(Collectors.toMap(TakeoffRuleRef::id, TakeoffRuleRef::formula, (a, b) -> a));
		Map<Long, TakeoffFormula> formulaOfAdded = corrections.addedLines()
			.stream()
			.collect(Collectors.toMap(AddedLine::id, AddedLine::formula, (a, b) -> a));
		return lines.stream().map(l -> {
			TakeoffFormula formula = l.addedLineId() != null ? formulaOfAdded.get(l.addedLineId())
					: formulaOfRule.get(l.takeoffRuleId());
			BigDecimal waste = formula != null && formula.takesWaste() ? wastePercentage : BigDecimal.ZERO;
			BigDecimal factor = BigDecimal.ONE.add(waste.movePointLeft(2));
			return new Line(l.takeoffRuleId(), l.workItemId(), l.unit(),
					l.quantity().multiply(factor).setScale(4, RoundingMode.HALF_UP), waste, l.elementIds(),
					l.addedLineId(), l.calculatedQuantity().multiply(factor).setScale(4, RoundingMode.HALF_UP),
					l.removed(), l.corrected());
		}).toList();
	}

}
