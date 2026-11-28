package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.UnitCostRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.WorkItemRef;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.ViewRef;
import com.ainnovaq.metrado.projects.ProjectLookup;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Alert;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Line;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Result;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
@Transactional
public class TakeoffCorrectionService {

	public record CorrectedLine(Long takeoffRuleId, Long addedTakeoffLineId, Long workItemId, String catalogCode,
			String workItemName, String unit, BigDecimal before, BigDecimal after, BigDecimal costDelta,
			boolean removed) {
	}

	public record AlertChange(AlertLevel level, String code, String message, Long elementId) {
	}

	public record CorrectionResult(boolean saved, List<CorrectedLine> lines, BigDecimal costDelta, boolean costKnown,
			List<AlertChange> newAlerts, List<AlertChange> solvedAlerts, int errorsAfter) {
	}

	public record Adjust(List<Long> elementIds, Long takeoffRuleId, Boolean excluded, List<Integer> sides,
			Integer faces, BigDecimal ratio, Boolean reset) {
	}

	public record NewSupportRow(Long takeoffRuleId, Long addedTakeoffLineId, Long workItemId, String description,
			int times, BigDecimal length, BigDecimal width, BigDecimal height, BigDecimal kgPerM, boolean deduction) {
	}

	public record NewLine(Long workItemId, TakeoffFormula formula, BigDecimal ratio, String chapterCode,
			List<Long> elementIds) {
	}

	public record Corrections(List<AdjustmentView> adjustments, List<RemovedView> removed,
			List<AddedLineView> addedLines, List<SupportRowView> supportRows) {
	}

	public record AdjustmentView(Long elementId, Long takeoffRuleId, boolean excluded, List<Integer> sides,
			Integer faces, BigDecimal ratio, String changedBy, Instant changedAt) {
	}

	public record RemovedView(Long takeoffRuleId, String changedBy, Instant changedAt) {
	}

	public record AddedLineView(Long id, Long workItemId, String catalogCode, String workItemName, String unit,
			TakeoffFormula formula, BigDecimal ratio, String chapterCode, List<Long> elementIds, String changedBy,
			Instant changedAt) {
	}

	public record SupportRowView(Long id, Long takeoffRuleId, Long addedTakeoffLineId, Long workItemId,
			String description, int times, BigDecimal length, BigDecimal width, BigDecimal height, BigDecimal kgPerM,
			boolean deduction, BigDecimal quantity, String changedBy, Instant changedAt) {
	}

	public record FrequentCorrection(Long takeoffRuleId, String elementClass, String measure, String kind,
			int elements, int drawingSets) {
	}

	static final BigDecimal FLOOR_HEIGHT = new BigDecimal("4.0");

	static final BigDecimal RATIO_MIN = new BigDecimal("0.5");

	static final BigDecimal RATIO_MAX = new BigDecimal("2");

	private static final Set<String> COUNTS = Set.of("UND", "PTO", "PZA", "GLB", "JGO", "U");

	private final TakeoffService takeoffs;

	private final ElementMeasureAdjustmentRepository adjustments;

	private final RemovedTakeoffRuleRepository removedRules;

	private final AddedTakeoffLineRepository addedLines;

	private final SupportRowRepository supportRows;

	private final CatalogLookup catalog;

	private final DrawingLookup drawings;

	private final ProjectLookup projects;

	private final EntityManager entityManager;

	private final NamedParameterJdbcTemplate jdbc;

	TakeoffCorrectionService(TakeoffService takeoffs, ElementMeasureAdjustmentRepository adjustments,
			RemovedTakeoffRuleRepository removedRules, AddedTakeoffLineRepository addedLines,
			SupportRowRepository supportRows, CatalogLookup catalog, DrawingLookup drawings, ProjectLookup projects,
			EntityManager entityManager, NamedParameterJdbcTemplate jdbc) {
		this.takeoffs = takeoffs;
		this.adjustments = adjustments;
		this.removedRules = removedRules;
		this.addedLines = addedLines;
		this.supportRows = supportRows;
		this.catalog = catalog;
		this.drawings = drawings;
		this.projects = projects;
		this.entityManager = entityManager;
		this.jdbc = jdbc;
	}

	public CorrectionResult adjust(Long drawingSetId, Adjust a, boolean preview) {
		return apply(drawingSetId, preview, () -> {
			if (a.elementIds() == null || a.elementIds().isEmpty()) {
				throw new BusinessRuleException("NOTHING_TO_CHANGE", "Choose the elements");
			}
			TakeoffRuleRef lineRule = rule(a.takeoffRuleId());
			Map<Long, ElementInput> inputs = inputsOf(drawingSetId, a.elementIds());
			Map<Long, List<TakeoffRuleRef>> rulesByType = catalog.activeTakeoffRules()
				.stream()
				.collect(Collectors.groupingBy(TakeoffRuleRef::elementTypeId));
			for (Long id : new LinkedHashSet<>(a.elementIds())) {
				ElementInput e = inputs.get(id);
				TakeoffRuleRef rule = (e.typeId() == null ? List.<TakeoffRuleRef>of()
						: rulesByType.getOrDefault(e.typeId(), List.of()))
					.stream()
					.filter(r -> r.lineRuleId().equals(lineRule.lineRuleId()))
					.findFirst()
					.orElseThrow(() -> new BusinessRuleException("RULE_NOT_FOR_ELEMENT",
							lineRule.measure() + " is not a measure of element " + id));
				ElementMeasureAdjustment.Key key = new ElementMeasureAdjustment.Key(id, lineRule.lineRuleId());
				if (Boolean.TRUE.equals(a.reset())) {
					adjustments.findById(key).ifPresent(adjustments::delete);
					continue;
				}
				ElementMeasureAdjustment adjustment = adjustments.findById(key)
					.orElseGet(() -> new ElementMeasureAdjustment(id, lineRule.lineRuleId()));
				if (a.excluded() != null) {
					adjustment.exclude(a.excluded(), changedBy());
				}
				if (a.sides() != null || a.faces() != null || a.ratio() != null) {
					checkPartial(a, rule, e, a.elementIds().size());
					adjustment.partial(a.sides() == null ? null : List.copyOf(new LinkedHashSet<>(a.sides())),
							a.faces(), a.ratio(), changedBy());
				}
				if (adjustment.isEmpty()) {
					adjustments.findById(key).ifPresent(adjustments::delete);
				}
				else {
					adjustments.save(adjustment);
				}
			}
		});
	}

	private static void checkPartial(Adjust a, TakeoffRuleRef rule, ElementInput e, int count) {
		TakeoffFormula formula = rule.formula();
		if (a.sides() != null) {
			if (formula == TakeoffFormula.PERIMETER_X_HEIGHT) {
				int sides = TakeoffCalculator.sides(e.outline()).length;
				if (count > 1) {
					throw new BusinessRuleException("SIDES_ONE_ELEMENT", "The exposed sides are marked one element at a time");
				}
				if (a.sides().isEmpty() || a.sides().stream().anyMatch(i -> i == null || i < 0 || i >= sides)) {
					throw new BusinessRuleException("SIDES_INVALID",
							"Mark at least one side; element " + e.id() + " has " + sides + " sides");
				}
			}
			else if (formula == TakeoffFormula.BEAM_EXPOSED_SURFACE) {
				if (a.sides().isEmpty() || a.sides().stream().anyMatch(i -> i == null || i < 0 || i > 2)) {
					throw new BusinessRuleException("SIDES_INVALID", "Choose the bottom (0) and the sides (1, 2) that count");
				}
			}
			else {
				throw new BusinessRuleException("PARTIAL_NOT_FOR_MEASURE", "Sides do not apply to " + rule.measure());
			}
		}
		if (a.faces() != null) {
			if (formula != TakeoffFormula.WALL_TWO_FACES && formula != TakeoffFormula.TWO_SIDES_LENGTH_X_HEIGHT) {
				throw new BusinessRuleException("PARTIAL_NOT_FOR_MEASURE", "Faces do not apply to " + rule.measure());
			}
			if (a.faces() != 1 && a.faces() != 2) {
				throw new BusinessRuleException("FACES_INVALID", "A wall has one or two faces");
			}
		}
		if (a.ratio() != null) {
			if (formula != TakeoffFormula.STEEL_BY_RATIO) {
				throw new BusinessRuleException("PARTIAL_NOT_FOR_MEASURE", "A steel ratio does not apply to " + rule.measure());
			}
			BigDecimal min = rule.ratio().multiply(RATIO_MIN);
			BigDecimal max = rule.ratio().multiply(RATIO_MAX);
			if (a.ratio().compareTo(min) < 0 || a.ratio().compareTo(max) > 0) {
				throw new BusinessRuleException("RATIO_OUT_OF_RANGE", "The steel ratio must be between "
						+ min.stripTrailingZeros().toPlainString() + " and " + max.stripTrailingZeros().toPlainString()
						+ " kg/m3 (" + rule.ratio().stripTrailingZeros().toPlainString() + " by default)");
			}
		}
	}

	public CorrectionResult remove(Long drawingSetId, Long takeoffRuleId, boolean removed, boolean preview) {
		return apply(drawingSetId, preview, () -> {
			Long lineRule = rule(takeoffRuleId).lineRuleId();
			RemovedTakeoffRule.Key key = new RemovedTakeoffRule.Key(drawingSetId, lineRule);
			if (removed && !removedRules.existsById(key)) {
				removedRules.save(new RemovedTakeoffRule(drawingSetId, lineRule, changedBy()));
			}
			else if (!removed) {
				removedRules.findById(key).ifPresent(removedRules::delete);
			}
		});
	}

	public CorrectionResult addSupportRow(Long drawingSetId, NewSupportRow r, boolean preview) {
		return apply(drawingSetId, preview, () -> {
			if ((r.takeoffRuleId() == null) == (r.addedTakeoffLineId() == null)) {
				throw new BusinessRuleException("SUPPORT_LINE_REQUIRED", "Choose the line of the row");
			}
			if (r.description() == null || r.description().isBlank()) {
				throw new BusinessRuleException("SUPPORT_DESCRIPTION_REQUIRED", "Say what the row measures");
			}
			if (r.times() < 1 || r.times() > 999) {
				throw new BusinessRuleException("SUPPORT_OUT_OF_RANGE", "The times go from 1 to 999");
			}
			Long ruleId = null;
			Long addedId = null;
			Long workItemId;
			String unit;
			if (r.takeoffRuleId() != null) {
				TakeoffRuleRef rule = rule(r.takeoffRuleId());
				ruleId = rule.lineRuleId();
				WorkItemRef item = workItem(r.workItemId());
				if (!item.unit().equalsIgnoreCase(rule.unit())) {
					throw new BusinessRuleException("WORK_ITEM_NOT_IN_GROUP",
							"The work item must be measured in " + rule.unit());
				}
				workItemId = item.id();
				unit = rule.unit();
			}
			else {
				AddedTakeoffLine line = addedLine(drawingSetId, r.addedTakeoffLineId());
				addedId = line.getId();
				workItemId = line.getWorkItemId();
				unit = workItem(workItemId).unit();
			}
			String missing = SupportRow.missingMeasures(unit, r.length(), r.width(), r.height(), r.kgPerM());
			if (missing != null) {
				throw new BusinessRuleException("SUPPORT_MEASURES", "A row in " + unit + " needs " + missing);
			}
			BigDecimal planSize = largestPlanSide(drawingSetId);
			for (BigDecimal side : new BigDecimal[] { r.length(), r.width() }) {
				if (side != null && planSize != null && side.compareTo(planSize) > 0) {
					throw new BusinessRuleException("SUPPORT_OUT_OF_RANGE", "No side may be longer than the plans ("
							+ planSize.setScale(2, RoundingMode.HALF_UP).toPlainString() + " m)");
				}
			}
			BigDecimal tallest = buildingHeight(drawingSetId);
			if (r.height() != null && r.height().compareTo(tallest) > 0) {
				throw new BusinessRuleException("SUPPORT_OUT_OF_RANGE",
						"The height may not exceed the building (" + tallest.toPlainString() + " m)");
			}
			supportRows.save(new SupportRow(drawingSetId, ruleId, addedId, workItemId, r.description().strip(),
					r.times(), r.length(), r.width(), r.height(), r.kgPerM(), r.deduction(), changedBy()));
		});
	}

	public CorrectionResult deleteSupportRow(Long drawingSetId, Long rowId, boolean preview) {
		return apply(drawingSetId, preview, () -> {
			SupportRow row = supportRows.findById(rowId)
				.filter(x -> x.getDrawingSetId().equals(drawingSetId))
				.orElseThrow(() -> new ResourceNotFoundException("Support row", rowId));
			supportRows.delete(row);
		});
	}

	public CorrectionResult addLine(Long drawingSetId, NewLine n, boolean preview) {
		return apply(drawingSetId, preview, () -> {
			if (n.formula() == null) {
				throw new BusinessRuleException("FORMULA_REQUIRED", "Choose how the line is measured");
			}
			WorkItemRef item = workItem(n.workItemId());
			if (!fitsUnit(n.formula(), item.unit())) {
				throw new BusinessRuleException("FORMULA_UNIT_MISMATCH",
						"The work item is measured in " + item.unit() + ": that formula does not give it");
			}
			BigDecimal ratio = null;
			if (n.formula() == TakeoffFormula.STEEL_BY_RATIO) {
				if (n.ratio() == null || n.ratio().signum() <= 0) {
					throw new BusinessRuleException("RATIO_REQUIRED", "Steel by ratio needs the kg of steel per m3");
				}
				ratio = n.ratio();
			}
			List<Long> ids = n.elementIds() == null ? List.of() : n.elementIds();
			Map<Long, ElementInput> inputs = inputsOf(drawingSetId, ids);
			inputs.values()
				.stream()
				.filter(e -> ElementClasses.notMeasured(e.elementClass()) || ElementClasses.UNKNOWN.equals(e.elementClass()))
				.findFirst()
				.ifPresent(e -> {
					throw new BusinessRuleException("ELEMENT_NOT_MEASURED", "Element " + e.id() + " is not measured");
				});
			if (addedLines.findByDrawingSetIdOrderById(drawingSetId)
				.stream()
				.anyMatch(l -> l.getWorkItemId().equals(item.id()))) {
				throw new BusinessRuleException("ADDED_LINE_EXISTS", "That work item was already added");
			}
			String chapter = n.chapterCode() == null || n.chapterCode().isBlank() ? groupOf(item.catalogCode())
					: n.chapterCode().strip();
			if (chapter == null) {
				throw new BusinessRuleException("CHAPTER_REQUIRED", "Choose the chapter of the budget");
			}
			addedLines.save(new AddedTakeoffLine(drawingSetId, item.id(), n.formula(), ratio, chapter,
					new LinkedHashSet<>(ids), changedBy()));
		});
	}

	public CorrectionResult deleteLine(Long drawingSetId, Long addedLineId, boolean preview) {
		return apply(drawingSetId, preview, () -> {
			AddedTakeoffLine line = addedLine(drawingSetId, addedLineId);
			supportRows.findByDrawingSetIdOrderById(drawingSetId)
				.stream()
				.filter(r -> line.getId().equals(r.getAddedTakeoffLineId()))
				.forEach(supportRows::delete);
			addedLines.delete(line);
		});
	}

	static boolean fitsUnit(TakeoffFormula formula, String unit) {
		String u = unit.toUpperCase(Locale.ROOT);
		return switch (formula) {
			case PLAN_AREA_X_HEIGHT, LENGTH_X_WIDTH_X_HEIGHT -> u.equals("M3");
			case PLAN_AREA, PERIMETER_X_HEIGHT, TWO_SIDES_LENGTH_X_HEIGHT, BEAM_EXPOSED_SURFACE, WALL_AREA,
					WALL_TWO_FACES, OPENING_AREA ->
				u.equals("M2");
			case LENGTH -> u.equals("M") || u.equals("ML");
			case STEEL_BY_RATIO -> u.equals("KG");
			case COUNT -> COUNTS.contains(u);
		};
	}

	static String groupOf(String catalogCode) {
		if (catalogCode == null || catalogCode.lastIndexOf('.') <= 0) {
			return null;
		}
		return catalogCode.substring(0, catalogCode.lastIndexOf('.'));
	}

	@Transactional(readOnly = true)
	public Corrections corrections(Long drawingSetId) {
		List<DetectedElement> setElements = takeoffs.elementsOf(drawingSetId);
		List<AdjustmentView> adjusted = adjustments
			.findByElements(setElements.stream().map(DetectedElement::getId).toList())
			.stream()
			.map(a -> new AdjustmentView(a.getId().detectedElementId(), a.getId().takeoffRuleId(), a.isExcluded(),
					a.getSides(), a.getFaces(), a.getRatio(), a.getChangedBy(), a.getChangedAt()))
			.toList();
		List<RemovedView> removed = removedRules.findByDrawingSet(drawingSetId)
			.stream()
			.map(r -> new RemovedView(r.getId().takeoffRuleId(), r.getChangedBy(), r.getChangedAt()))
			.toList();
		List<AddedTakeoffLine> added = addedLines.findByDrawingSetIdOrderById(drawingSetId);
		Map<Long, WorkItemRef> items = catalog
			.workItems(added.stream().map(AddedTakeoffLine::getWorkItemId).collect(Collectors.toSet()));
		List<AddedLineView> addedViews = added.stream().map(l -> {
			WorkItemRef w = items.get(l.getWorkItemId());
			return new AddedLineView(l.getId(), l.getWorkItemId(), w == null ? null : w.catalogCode(),
					w == null ? null : w.name(), w == null ? null : w.unit(), l.getFormula(), l.getRatio(),
					l.getChapterCode(), List.copyOf(l.getElementIds()), l.getChangedBy(), l.getChangedAt());
		}).toList();
		List<SupportRowView> rows = supportRows.findByDrawingSetIdOrderById(drawingSetId)
			.stream()
			.map(r -> new SupportRowView(r.getId(), r.getTakeoffRuleId(), r.getAddedTakeoffLineId(), r.getWorkItemId(),
					r.getDescription(), r.getTimes(), r.getLength(), r.getWidth(), r.getHeight(), r.getKgPerM(),
					r.isDeduction(), r.quantity(), r.getChangedBy(), r.getChangedAt()))
			.toList();
		return new Corrections(adjusted, removed, addedViews, rows);
	}

	@Transactional(readOnly = true)
	public List<FrequentCorrection> frequent() {
		List<Map<String, Object>> rows = jdbc.queryForList("""
				SELECT a.takeoff_rule_id,
				       CASE WHEN a.excluded THEN 'EXCLUDED' WHEN a.sides IS NOT NULL THEN 'SIDES'
				            WHEN a.faces IS NOT NULL THEN 'FACES' ELSE 'RATIO' END AS kind,
				       count(*) AS elements, count(DISTINCT d.drawing_set_id) AS sets
				FROM element_measure_adjustments a
				JOIN detected_elements e ON e.id = a.detected_element_id
				JOIN drawing_views v ON v.id = e.drawing_view_id
				JOIN sheets s ON s.id = v.sheet_id
				JOIN drawings d ON d.id = s.drawing_id
				GROUP BY a.takeoff_rule_id, kind
				HAVING count(DISTINCT d.drawing_set_id) >= 2
				ORDER BY sets DESC, elements DESC
				""", Map.of());
		List<FrequentCorrection> result = new ArrayList<>();
		for (Map<String, Object> row : rows) {
			Long ruleId = ((Number) row.get("takeoff_rule_id")).longValue();
			TakeoffRuleRef rule = catalog.takeoffRule(ruleId).orElse(null);
			result.add(new FrequentCorrection(ruleId, rule == null ? null : rule.elementClass(),
					rule == null ? null : rule.measure(), (String) row.get("kind"),
					((Number) row.get("elements")).intValue(), ((Number) row.get("sets")).intValue()));
		}
		return result;
	}

	private CorrectionResult apply(Long drawingSetId, boolean preview, Runnable change) {
		if (drawings.drawingSetFiles(drawingSetId).isEmpty()) {
			throw new ResourceNotFoundException("Drawing set", drawingSetId);
		}
		takeoffs.requireEditable(drawingSetId);
		Result before = takeoffs.calculate(drawingSetId);
		change.run();
		entityManager.flush();
		Result after = takeoffs.calculate(drawingSetId);
		if (count(after, "DEDUCTION_TOO_LARGE") > count(before, "DEDUCTION_TOO_LARGE")) {
			throw new BusinessRuleException("DEDUCTION_TOO_LARGE",
					"The deductions would leave the line below zero: they cannot exceed what there is");
		}
		CorrectionResult result = compare(before, after, !preview);
		if (preview) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
		}
		else {
			takeoffs.recalculate(drawingSetId);
		}
		return result;
	}

	private static long count(Result result, String code) {
		return result.alerts().stream().filter(a -> code.equals(a.code())).count();
	}

	private CorrectionResult compare(Result before, Result after, boolean saved) {
		Map<List<Object>, Line> was = byKey(before.lines());
		Map<List<Object>, Line> is = byKey(after.lines());
		Set<List<Object>> keys = new LinkedHashSet<>(is.keySet());
		keys.addAll(was.keySet());
		Set<Long> workItemIds = new HashSet<>();
		keys.forEach(k -> workItemIds.add((Long) k.get(2)));
		Map<Long, WorkItemRef> items = catalog.workItems(workItemIds);
		Map<Long, UnitCostRef> costs = catalog.currentUnitCosts(workItemIds);
		List<CorrectedLine> lines = new ArrayList<>();
		BigDecimal costDelta = BigDecimal.ZERO;
		boolean costKnown = true;
		for (List<Object> key : keys) {
			Line b = was.get(key);
			Line a = is.get(key);
			BigDecimal q0 = b == null ? BigDecimal.ZERO : b.quantity();
			BigDecimal q1 = a == null ? BigDecimal.ZERO : a.quantity();
			boolean removedChanged = (b != null && b.removed()) != (a != null && a.removed());
			if (q0.compareTo(q1) == 0 && !removedChanged) {
				continue;
			}
			Long workItemId = (Long) key.get(2);
			UnitCostRef cost = costs.get(workItemId);
			BigDecimal delta = null;
			if (cost == null) {
				costKnown = false;
			}
			else {
				delta = q1.subtract(q0).multiply(cost.totalCost()).setScale(2, RoundingMode.HALF_UP);
				costDelta = costDelta.add(delta);
			}
			WorkItemRef item = items.get(workItemId);
			Line any = a != null ? a : b;
			lines.add(new CorrectedLine(any.takeoffRuleId(), any.addedLineId(), workItemId,
					item == null ? null : item.catalogCode(), item == null ? null : item.name(), any.unit(), q0, q1,
					delta, a != null && a.removed()));
		}
		Set<List<Object>> alertsBefore = before.alerts().stream().map(TakeoffCorrectionService::alertKey)
			.collect(Collectors.toSet());
		Set<List<Object>> alertsAfter = after.alerts().stream().map(TakeoffCorrectionService::alertKey)
			.collect(Collectors.toSet());
		List<AlertChange> added = after.alerts().stream()
			.filter(x -> !alertsBefore.contains(alertKey(x)))
			.map(TakeoffCorrectionService::change)
			.distinct()
			.limit(30)
			.toList();
		List<AlertChange> solved = before.alerts().stream()
			.filter(x -> !alertsAfter.contains(alertKey(x)))
			.map(TakeoffCorrectionService::change)
			.distinct()
			.limit(30)
			.toList();
		int errors = (int) after.alerts().stream().filter(x -> x.level() == AlertLevel.ERROR).count();
		return new CorrectionResult(saved, lines, costDelta, costKnown, added, solved, errors);
	}

	private static Map<List<Object>, Line> byKey(List<Line> lines) {
		Map<List<Object>, Line> map = new LinkedHashMap<>();
		lines.forEach(l -> map.put(java.util.Arrays.asList(l.takeoffRuleId(), l.addedLineId(), l.workItemId()), l));
		return map;
	}

	private static List<Object> alertKey(Alert a) {
		return java.util.Arrays.asList(a.level(), a.code(), a.message(), a.elementId(), a.takeoffRuleId());
	}

	private static AlertChange change(Alert a) {
		return new AlertChange(a.level(), a.code(), a.message(), a.elementId());
	}

	private TakeoffRuleRef rule(Long takeoffRuleId) {
		if (takeoffRuleId == null) {
			throw new BusinessRuleException("RULE_REQUIRED", "Choose the measure");
		}
		return catalog.takeoffRule(takeoffRuleId)
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff rule", takeoffRuleId));
	}

	private WorkItemRef workItem(Long workItemId) {
		WorkItemRef item = workItemId == null ? null : catalog.workItems(List.of(workItemId)).get(workItemId);
		if (item == null || !item.active()) {
			throw new ResourceNotFoundException("Work item", workItemId);
		}
		return item;
	}

	private AddedTakeoffLine addedLine(Long drawingSetId, Long id) {
		return addedLines.findById(id)
			.filter(l -> l.getDrawingSetId().equals(drawingSetId))
			.orElseThrow(() -> new ResourceNotFoundException("Added takeoff line", id));
	}

	private Map<Long, ElementInput> inputsOf(Long drawingSetId, Collection<Long> ids) {
		Set<Long> wanted = new HashSet<>(ids);
		List<DetectedElement> found = takeoffs.elementsOf(drawingSetId)
			.stream()
			.filter(e -> wanted.contains(e.getId()))
			.toList();
		if (found.size() != wanted.size()) {
			throw new BusinessRuleException("ELEMENT_NOT_IN_DRAWING_SET",
					"Some of the elements do not belong to drawing set " + drawingSetId);
		}
		return takeoffs.inputs(found).stream().collect(Collectors.toMap(ElementInput::id, Function.identity()));
	}

	private BigDecimal largestPlanSide(Long drawingSetId) {
		Map<Long, double[]> boxes = new HashMap<>();
		for (DetectedElement e : takeoffs.elementsOf(drawingSetId)) {
			double[][] points = TakeoffService.points(e.getOutline());
			if (points == null) {
				continue;
			}
			double[] box = boxes.computeIfAbsent(e.getDrawingViewId(),
					v -> new double[] { Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE });
			for (double[] p : points) {
				box[0] = Math.min(box[0], p[0]);
				box[1] = Math.min(box[1], p[1]);
				box[2] = Math.max(box[2], p[0]);
				box[3] = Math.max(box[3], p[1]);
			}
		}
		return boxes.values()
			.stream()
			.map(b -> Math.max(b[2] - b[0], b[3] - b[1]))
			.filter(Objects::nonNull)
			.max(Double::compare)
			.map(BigDecimal::valueOf)
			.orElse(null);
	}

	private BigDecimal buildingHeight(Long drawingSetId) {
		int ofProject = drawings.drawingSetFiles(drawingSetId)
			.flatMap(set -> projects.summary(set.projectId()))
			.map(ProjectLookup.ProjectSummary::floorCount)
			.orElse(1);
		int ofPlans = drawings.drawingSetFiles(drawingSetId)
			.map(set -> (int) set.drawings()
				.stream()
				.flatMap(d -> d.views().stream())
				.filter(ViewRef::isPlan)
				.flatMap(v -> v.floors().stream())
				.filter(f -> !"AZ".equals(f))
				.distinct()
				.count())
			.orElse(0);
		int floors = Math.max(ofProject, ofPlans);
		return FLOOR_HEIGHT.multiply(BigDecimal.valueOf(Math.max(1, floors)));
	}

	private static String changedBy() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		return auth == null ? null : auth.getName();
	}

}
