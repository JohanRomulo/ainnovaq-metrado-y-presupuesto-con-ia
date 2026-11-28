package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.CatalogCodes;
import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.catalog.CatalogLookup.ElementTypeRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.ValidationRuleRef;
import com.ainnovaq.metrado.catalog.ValidationField;
import com.ainnovaq.metrado.catalog.CatalogLookup.WorkItemRef;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.drawings.Discipline;
import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingSetFiles;
import com.ainnovaq.metrado.drawings.DrawingLookup.ViewRef;
import com.ainnovaq.metrado.projects.ProjectLookup;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;
import com.ainnovaq.metrado.takeoff.ChangeStatus;
import com.ainnovaq.metrado.takeoff.DrawingSetChanges;
import com.ainnovaq.metrado.takeoff.DrawingSetChanges.ChangedElement;
import com.ainnovaq.metrado.takeoff.DrawingSetChanges.LineChange;
import com.ainnovaq.metrado.takeoff.BatchCorrection;
import com.ainnovaq.metrado.takeoff.ElementDetails;
import com.ainnovaq.metrado.takeoff.LineElement;
import com.ainnovaq.metrado.takeoff.LineElement.Contribution;
import com.ainnovaq.metrado.takeoff.ElementDetails.Alternative;
import com.ainnovaq.metrado.takeoff.ElementDetails.ChosenWorkItem;
import com.ainnovaq.metrado.takeoff.ElementDetails.Parameters;
import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.TakeoffApproved;
import com.ainnovaq.metrado.takeoff.TakeoffExport;
import com.ainnovaq.metrado.takeoff.TakeoffExport.ElementMeasure;
import com.ainnovaq.metrado.takeoff.TakeoffExport.LineCalculation;
import com.ainnovaq.metrado.takeoff.TakeoffLookup;
import com.ainnovaq.metrado.takeoff.TakeoffLookup.FloorShare;
import com.ainnovaq.metrado.takeoff.TakeoffSheet;
import com.ainnovaq.metrado.takeoff.TakeoffSheet.Section;
import com.ainnovaq.metrado.takeoff.TakeoffSheet.SheetAlert;
import com.ainnovaq.metrado.takeoff.calculation.BuildingMeasures;
import com.ainnovaq.metrado.takeoff.calculation.ElementGeometry;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator;
import com.ainnovaq.metrado.takeoff.calculation.RuleEngine;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Alert;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Corrections;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Measurement;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.Result;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.RuleKey;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
public class TakeoffService implements TakeoffLookup {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final List<Discipline> NORMA_ORDER = List.of(Discipline.STRUCTURES, Discipline.ARCHITECTURE,
			Discipline.PLUMBING, Discipline.ELECTRICAL);

	private static final Comparator<TakeoffSheet.Line> BY_CATALOG_CODE = Comparator.comparing(
			TakeoffSheet.Line::catalogCode, Comparator.nullsLast(CatalogCodes.BY_CODE));

	private final DetectedElementRepository elements;

	private final ElementWorkItemRepository chosenWorkItems;

	private final TakeoffRepository takeoffs;

	private final TakeoffItemRepository takeoffItems;

	private final DrawingLookup drawings;

	private final CatalogLookup catalog;

	private final ProjectLookup projects;

	private final ApplicationEventPublisher events;

	private final ProcessingJobRepository jobs;

	private final ElementMeasureAdjustmentRepository adjustments;

	private final RemovedTakeoffRuleRepository removedRules;

	private final AddedTakeoffLineRepository addedLines;

	private final SupportRowRepository supportRows;

	public TakeoffService(DetectedElementRepository elements, ElementWorkItemRepository chosenWorkItems,
			TakeoffRepository takeoffs, TakeoffItemRepository takeoffItems, DrawingLookup drawings,
			CatalogLookup catalog, ProjectLookup projects, ApplicationEventPublisher events,
			ProcessingJobRepository jobs, ElementMeasureAdjustmentRepository adjustments,
			RemovedTakeoffRuleRepository removedRules, AddedTakeoffLineRepository addedLines,
			SupportRowRepository supportRows) {
		this.jobs = jobs;
		this.adjustments = adjustments;
		this.removedRules = removedRules;
		this.addedLines = addedLines;
		this.supportRows = supportRows;
		this.elements = elements;
		this.chosenWorkItems = chosenWorkItems;
		this.takeoffs = takeoffs;
		this.takeoffItems = takeoffItems;
		this.drawings = drawings;
		this.catalog = catalog;
		this.projects = projects;
		this.events = events;
	}

	public Takeoff recalculate(Long drawingSetId) {
		Takeoff takeoff = takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId)
			.orElseGet(() -> takeoffs.save(new Takeoff(drawingSetId, 1)));
		requirePending(takeoff);
		Result result = calculate(drawingSetId);
		takeoff.replaceItems(result.lines()
			.stream()
			.map(l -> new TakeoffItem(l.workItemId(), l.takeoffRuleId(), l.quantity(), l.unit(), l.wasteApplied(),
					l.elementIds(), l.calculatedQuantity(), l.removed(), l.addedLineId()))
			.toList());
		return takeoff;
	}

	Result calculate(Long drawingSetId) {
		takeoffs.lockDrawingSet(drawingSetId);
		List<Long> viewIds = drawings.viewIds(drawingSetId);
		List<ElementRow> setElements = viewIds.isEmpty() ? List.of() : elements.rowsOfViews(viewIds);
		List<TakeoffRuleRef> rules = catalog.activeTakeoffRules();
		Map<String, Long> defaults = catalog
			.activeWorkItemsByCatalogCode(rules.stream()
				.map(TakeoffRuleRef::defaultCatalogCode)
				.filter(Objects::nonNull)
				.collect(Collectors.toSet()))
			.values()
			.stream()
			.collect(Collectors.toMap(WorkItemRef::catalogCode, WorkItemRef::id));
		Map<RuleKey, Long> chosen = (viewIds.isEmpty() ? List.<ElementWorkItem>of() : chosenWorkItems.findByViews(viewIds))
			.stream()
			.collect(Collectors.toMap(w -> new RuleKey(w.getId().detectedElementId(), w.getId().takeoffRuleId()),
					ElementWorkItem::getWorkItemId));
		Map<String, Long> defaultTypes = defaultTypes();
		Map<Long, ViewFacts> disciplines = disciplinesOfSet(drawingSetId);
		List<ElementInput> inputs = setElements.stream().map(e -> input(e, defaultTypes, disciplines)).toList();
		Corrections corrections = corrections(drawingSetId);
		Result result = TakeoffCalculator.calculate(inputs, rules, chosen, defaults, catalog.currentWastePercentage(),
				corrections);
		List<Alert> alerts = new ArrayList<>(result.alerts());
		List<ValidationRuleRef> validationRules = catalog.validationRules();
		Double builtArea = validationRules.stream()
			.anyMatch(v -> v.evaluatedField() == ValidationField.BUILT_AREA_INDICATOR)
					? builtArea(setElements, defaultTypes, disciplines) : null;
		alerts.addAll(RuleEngine.evaluate(inputs, result.lines(), validationRules, projectType(drawingSetId),
				rules.stream().collect(Collectors.toMap(TakeoffRuleRef::id, TakeoffRuleRef::elementClass)),
				rules.stream().collect(Collectors.toMap(TakeoffRuleRef::id, TakeoffRuleRef::measure)), builtArea));
		alerts.addAll(otherGroupAlerts(result.lines(), rules));
		return new Result(result.lines(), alerts, result.pending());
	}

	private Double builtArea(List<ElementRow> setElements, Map<String, Long> defaults, Map<Long, ViewFacts> views) {
		Map<Long, List<ElementInput>> byView = setElements.stream()
			.filter(e -> !ElementClasses.notMeasured(e.elementClass()))
			.collect(Collectors.groupingBy(ElementRow::drawingViewId,
					Collectors.mapping(e -> input(e, defaults, views), Collectors.toList())));
		BigDecimal area = BuildingMeasures.compute(byView, Map.of()).builtArea();
		return area == null || area.signum() <= 0 ? null : area.doubleValue();
	}

	private List<Alert> otherGroupAlerts(List<TakeoffCalculator.Line> lines, List<TakeoffRuleRef> rules) {
		Map<Long, TakeoffRuleRef> byId = rules.stream()
			.collect(Collectors.toMap(TakeoffRuleRef::id, r -> r, (a, b) -> a));
		Map<Long, WorkItemRef> workItems = catalog.workItems(lines.stream()
			.filter(l -> l.takeoffRuleId() != null)
			.map(TakeoffCalculator.Line::workItemId)
			.collect(Collectors.toSet()));
		List<Alert> alerts = new ArrayList<>();
		for (TakeoffCalculator.Line l : lines) {
			TakeoffRuleRef rule = l.takeoffRuleId() == null ? null : byId.get(l.takeoffRuleId());
			WorkItemRef item = workItems.get(l.workItemId());
			if (rule != null && item != null && item.catalogCode() != null
					&& !item.catalogCode().startsWith(rule.itemGroupCode() + ".")) {
				alerts.add(new Alert(AlertLevel.WARNING, "WORK_ITEM_OTHER_GROUP", item.catalogCode() + " is not of group "
						+ rule.itemGroupCode() + " of " + rule.measure() + "; it stays in the chapter of the measure", null,
						rule.id()));
			}
		}
		return alerts;
	}

	Corrections corrections(Long drawingSetId) {
		Map<RuleKey, TakeoffCalculator.Adjustment> adjusted = new HashMap<>();
		for (ElementMeasureAdjustment a : adjustmentsOf(drawingSetId)) {
			adjusted.put(new RuleKey(a.getId().detectedElementId(), a.getId().takeoffRuleId()),
					new TakeoffCalculator.Adjustment(a.isExcluded(), a.getSides(), a.getFaces(), a.getRatio()));
		}
		Set<Long> removed = removedRules.findByDrawingSet(drawingSetId)
			.stream()
			.map(r -> r.getId().takeoffRuleId())
			.collect(Collectors.toSet());
		List<AddedTakeoffLine> added = addedLines.findByDrawingSetIdOrderById(drawingSetId);
		Map<Long, WorkItemRef> addedItems = catalog
			.workItems(added.stream().map(AddedTakeoffLine::getWorkItemId).collect(Collectors.toSet()));
		List<TakeoffCalculator.AddedLine> addedRefs = added.stream()
			.map(a -> new TakeoffCalculator.AddedLine(a.getId(), a.getWorkItemId(), a.getFormula(), a.getRatio(),
					addedItems.containsKey(a.getWorkItemId()) ? addedItems.get(a.getWorkItemId()).unit() : "",
					Set.copyOf(a.getElementIds())))
			.toList();
		List<TakeoffCalculator.SupportQuantity> rows = supportRows.findByDrawingSetIdOrderById(drawingSetId)
			.stream()
			.map(r -> new TakeoffCalculator.SupportQuantity(r.getTakeoffRuleId(), r.getAddedTakeoffLineId(),
					r.getWorkItemId(), r.quantity()))
			.toList();
		return new Corrections(adjusted, removed, addedRefs, rows);
	}

	private List<ElementMeasureAdjustment> adjustmentsOf(Long drawingSetId) {
		List<Long> viewIds = drawings.viewIds(drawingSetId);
		return viewIds.isEmpty() ? List.of() : adjustments.findByViews(viewIds);
	}

	private Map<Long, ViewFacts> disciplinesOfSet(Long drawingSetId) {
		Map<Long, ViewFacts> out = new HashMap<>();
		drawings.drawingSetFiles(drawingSetId)
			.ifPresent(set -> set.drawings().forEach(d -> d.views().forEach(v -> out.put(v.id(), ViewFacts.of(v)))));
		return out;
	}

	record ViewFacts(String discipline, int floors, String system) {

		static final ViewFacts NONE = new ViewFacts(null, 1, null);

		static ViewFacts of(ViewRef v) {
			return new ViewFacts(v.discipline(), Math.max(1, v.floors().size()), v.system());
		}

	}

	private static ElementInput input(ElementRow e, Map<String, Long> defaultTypes, Map<Long, ViewFacts> views) {
		Long type = e.elementTypeId() != null ? e.elementTypeId() : defaultTypes.get(e.elementClass());
		ViewFacts view = views.getOrDefault(e.drawingViewId(), ViewFacts.NONE);
		return new ElementInput(e.id(), e.elementClass(), type, e.reviewStatus(), e.corrected(), e.baseQuantity(),
				e.baseUnit(), points(e.outline()), e.height(), e.thickness(), view.discipline(), view.floors(),
				view.system());
	}

	private String projectType(Long drawingSetId) {
		return drawings.drawingSetFiles(drawingSetId)
			.flatMap(set -> projects.summary(set.projectId()))
			.map(p -> p.type().name())
			.orElse(null);
	}

	List<ElementInput> inputs(List<DetectedElement> list) {
		Map<String, Long> defaults = defaultTypes();
		Map<Long, ViewFacts> disciplines = viewDisciplines(list);
		return list.stream().map(e -> input(e, defaults, disciplines)).toList();
	}

	private static ElementInput input(DetectedElement e, Map<String, Long> defaultTypes, Map<Long, ViewFacts> views) {
		ElementParameter p = e.getParameter();
		ViewFacts view = views.getOrDefault(e.getDrawingViewId(), ViewFacts.NONE);
		return new ElementInput(e.getId(), e.getElementClass(), typeOf(e, defaultTypes), e.getReviewStatus(),
				e.isCorrected(), e.getBaseQuantity(), e.getBaseUnit(), points(e.getOutline()),
				p == null ? null : p.getHeight(), p == null ? null : p.getThickness(), view.discipline(),
				view.floors(), view.system());
	}

	private Map<Long, ViewFacts> viewDisciplines(Collection<DetectedElement> list) {
		Map<Long, ViewFacts> out = new HashMap<>();
		Set<Long> sets = new HashSet<>();
		for (Long viewId : list.stream().map(DetectedElement::getDrawingViewId).collect(Collectors.toSet())) {
			if (viewId == null || out.containsKey(viewId)) {
				continue;
			}
			drawings.drawingSetOfView(viewId)
				.filter(sets::add)
				.flatMap(drawings::drawingSetFiles)
				.ifPresent(set -> set.drawings().forEach(d -> d.views().forEach(v -> out.put(v.id(), ViewFacts.of(v)))));
		}
		return out;
	}

	private static Long typeOf(DetectedElement e, Map<String, Long> defaultTypes) {
		return e.getElementTypeId() != null ? e.getElementTypeId() : defaultTypes.get(e.getElementClass());
	}

	private Map<String, Long> defaultTypes() {
		return catalog.elementTypes()
			.stream()
			.filter(ElementTypeRef::isDefault)
			.collect(Collectors.toMap(ElementTypeRef::elementClass, ElementTypeRef::id, (a, b) -> a));
	}

	private List<TakeoffRuleRef> rulesWith(Collection<Long> lineRuleIds) {
		List<TakeoffRuleRef> rules = new ArrayList<>(catalog.activeTakeoffRules());
		Set<Long> known = rules.stream().map(TakeoffRuleRef::id).collect(Collectors.toSet());
		lineRuleIds.stream()
			.filter(id -> !known.contains(id))
			.distinct()
			.map(catalog::takeoffRule)
			.flatMap(Optional::stream)
			.forEach(rules::add);
		return rules;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<TakeoffForBudget> takeoffForBudget(Long takeoffId) {
		return takeoffs.findById(takeoffId).map(takeoff -> {
			Map<Long, AddedTakeoffLine> added = addedLines.findByDrawingSetIdOrderById(takeoff.getDrawingSetId())
				.stream()
				.collect(Collectors.toMap(AddedTakeoffLine::getId, a -> a));
			List<TakeoffLine> lines = takeoff.getItems()
				.stream()
				.filter(i -> !i.isRemoved())
				.map(i -> {
					TakeoffRuleRef rule = i.getTakeoffRuleId() == null ? null
							: catalog.takeoffRule(i.getTakeoffRuleId()).orElse(null);
					AddedTakeoffLine a = i.getAddedTakeoffLineId() == null ? null : added.get(i.getAddedTakeoffLineId());
					String chapter = rule != null ? rule.budgetChapterCode() : a != null ? a.getChapterCode() : null;
					String label = rule != null ? rule.measure() + " · " + rule.elementClass() : "Partida agregada";
					return new TakeoffLine(i.getId(), i.getTakeoffRuleId(), i.getWorkItemId(), i.getUnit(),
							i.getQuantity(), i.getWasteApplied(), chapter, label);
				})
				.toList();
			Map<Long, BigDecimal> netByRule = new HashMap<>();
			for (TakeoffItem item : takeoff.getItems()) {
				if (item.getTakeoffRuleId() == null || item.isRemoved()) {
					continue;
				}
				BigDecimal factor = BigDecimal.ONE.add(item.getWasteApplied().movePointLeft(2));
				netByRule.merge(item.getTakeoffRuleId(), item.getQuantity().divide(factor, 4, RoundingMode.HALF_UP),
						BigDecimal::add);
			}
			Map<String, Long> defaults = defaultTypes();
			Map<Long, ViewFacts> views = disciplinesOfSet(takeoff.getDrawingSetId());
			Map<Long, List<ElementInput>> byView = elementsOf(takeoff.getDrawingSetId()).stream()
				.filter(e -> !ElementClasses.notMeasured(e.getElementClass()))
				.collect(Collectors.groupingBy(DetectedElement::getDrawingViewId,
						Collectors.mapping(e -> input(e, defaults, views), Collectors.toList())));
			return new TakeoffForBudget(takeoff.getId(), takeoff.getDrawingSetId(), takeoff.getStatus(), lines,
					BuildingMeasures.compute(byView, netByRule));
		});
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<TakeoffSummary> takeoffOfDrawingSet(Long drawingSetId) {
		return takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId)
			.map(t -> new TakeoffSummary(t.getId(), t.getVersion(), t.getStatus(), t.getApprovedAt()));
	}

	@Transactional(readOnly = true)
	public TakeoffSheet sheet(Long takeoffId) {
		Takeoff takeoff = findTakeoff(takeoffId);
		Result result = calculate(takeoff.getDrawingSetId());
		Map<Long, TakeoffRuleRef> rules = new HashMap<>();
		takeoff.getItems()
			.stream()
			.map(TakeoffItem::getTakeoffRuleId)
			.filter(Objects::nonNull)
			.distinct()
			.forEach(id -> catalog.takeoffRule(id).ifPresent(r -> rules.put(id, r)));
		Map<Long, WorkItemRef> workItems = catalog
			.workItems(takeoff.getItems().stream().map(TakeoffItem::getWorkItemId).collect(Collectors.toSet()));
		Set<Long> adjustedRules = adjustmentsOf(takeoff.getDrawingSetId())
			.stream()
			.map(a -> a.getId().takeoffRuleId())
			.collect(Collectors.toSet());
		Set<List<Long>> rowLines = supportRows.findByDrawingSetIdOrderById(takeoff.getDrawingSetId())
			.stream()
			.filter(r -> r.getTakeoffRuleId() != null)
			.map(r -> List.of(r.getTakeoffRuleId(), r.getWorkItemId()))
			.collect(Collectors.toSet());

		Map<Discipline, List<TakeoffSheet.Line>> sections = new TreeMap<>(Comparator.comparingInt(NORMA_ORDER::indexOf));
		for (TakeoffItem item : takeoff.getItems()) {
			TakeoffRuleRef rule = rules.get(item.getTakeoffRuleId());
			WorkItemRef workItem = workItems.get(item.getWorkItemId());
			boolean corrected = item.isRemoved() || item.getAddedTakeoffLineId() != null
					|| adjustedRules.contains(item.getTakeoffRuleId())
					|| (item.getTakeoffRuleId() != null
							&& rowLines.contains(List.of(item.getTakeoffRuleId(), item.getWorkItemId())))
					|| item.getQuantity().compareTo(item.getCalculatedQuantity()) != 0;
			TakeoffSheet.Line line = new TakeoffSheet.Line(item.getId(), item.getTakeoffRuleId(),
					rule == null ? null : rule.measure(), rule == null ? null : rule.elementClass(), item.getWorkItemId(),
					workItem == null ? null : workItem.catalogCode(), workItem == null ? null : workItem.name(),
					item.getUnit(), item.getQuantity(), item.getWasteApplied(), item.getElementIds().size(),
					item.getElementIds().stream().sorted().toList(), item.getCalculatedQuantity(), item.isRemoved(),
					item.getAddedTakeoffLineId(), corrected);
			sections.computeIfAbsent(discipline(workItem), d -> new ArrayList<>()).add(line);
		}
		List<SheetAlert> alerts = takeoff.isApproved() ? List.of()
				: result.alerts()
					.stream()
					.map(a -> new SheetAlert(a.level(), a.code(), a.message(), a.elementId(), a.takeoffRuleId(),
							a.validationRuleId()))
					.toList();
		List<TakeoffSheet.PendingLine> pending = takeoff.isApproved() ? List.of()
				: result.pending()
					.stream()
					.map(p -> catalog.takeoffRule(p.takeoffRuleId())
						.map(r -> new TakeoffSheet.PendingLine(r.id(), r.measure(), r.elementClass(), r.unit(),
								r.itemGroupCode(), p.quantity(), p.elementIds()))
						.orElse(null))
					.filter(Objects::nonNull)
					.toList();
		return new TakeoffSheet(takeoff.getId(), takeoff.getDrawingSetId(), takeoff.getVersion(), takeoff.getStatus(),
				takeoff.getApprovedAt(),
				sections.entrySet()
					.stream()
					.map(s -> new Section(s.getKey(), s.getValue().stream().sorted(BY_CATALOG_CODE).toList()))
					.toList(),
				alerts, pending);
	}

	@Transactional(readOnly = true)
	public TakeoffSheet sheetOfDrawingSet(Long drawingSetId) {
		return takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId)
			.map(t -> sheet(t.getId()))
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff of drawing set", drawingSetId));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<Long> drawingSetOfTakeoff(Long takeoffId) {
		return takeoffs.findById(takeoffId).map(Takeoff::getDrawingSetId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, List<FloorShare>> floorShares(Long takeoffId) {
		Takeoff takeoff = findTakeoff(takeoffId);
		Map<Long, List<String>> floorsOfView = new HashMap<>();
		drawings.drawingSetFiles(takeoff.getDrawingSetId())
			.ifPresent(set -> set.drawings()
				.forEach(d -> d.views()
					.forEach(v -> floorsOfView.put(v.id(), v.floorLevel() == null || v.floorLevel().isBlank()
							? Collections.singletonList(null) : v.floors().isEmpty() ? List.of(v.floorLevel().strip())
									: v.floors()))));
		List<DetectedElement> setElements = elementsOf(takeoff.getDrawingSetId());
		Map<Long, DetectedElement> byId = setElements.stream()
			.collect(Collectors.toMap(DetectedElement::getId, e -> e));
		List<TakeoffRuleRef> rules = rulesWith(takeoff.getItems()
			.stream()
			.map(TakeoffItem::getTakeoffRuleId)
			.filter(Objects::nonNull)
			.toList());
		List<ElementInput> inputs = inputs(setElements);
		Corrections corrections = corrections(takeoff.getDrawingSetId());
		Map<RuleKey, Measurement> measurements = new HashMap<>();
		TakeoffCalculator.measurements(inputs, rules, corrections.adjustments())
			.forEach(m -> measurements.put(new RuleKey(m.elementId(), m.takeoffRuleId()), m));
		for (TakeoffCalculator.AddedLine a : corrections.addedLines()) {
			TakeoffCalculator.measurementsOf(inputs, a.formula(), a.ratio(), a.elementIds())
				.forEach(m -> measurements.put(new RuleKey(m.elementId(), -a.id()), m));
		}

		Map<Long, List<FloorShare>> result = new HashMap<>();
		for (TakeoffItem item : takeoff.getItems()) {
			Long key = item.getTakeoffRuleId() != null ? item.getTakeoffRuleId()
					: item.getAddedTakeoffLineId() == null ? null : -item.getAddedTakeoffLineId();
			Map<String, Double> weights = new LinkedHashMap<>();
			boolean measured = item.getElementIds()
				.stream()
				.anyMatch(id -> quantityOf(measurements.get(new RuleKey(id, key))) > 0);
			for (Long id : item.getElementIds()) {
				DetectedElement element = byId.get(id);
				if (element == null) {
					continue;
				}
				List<String> floors = floorsOfView.getOrDefault(element.getDrawingViewId(),
						Collections.singletonList(null));
				double weight = (measured ? quantityOf(measurements.get(new RuleKey(id, key))) : floors.size())
						/ floors.size();
				floors.forEach(floor -> weights.merge(floor, weight, Double::sum));
			}
			double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
			result.put(item.getId(), total <= 0 ? List.of(new FloorShare(null, BigDecimal.ONE))
					: weights.entrySet()
						.stream()
						.map(w -> new FloorShare(w.getKey(), BigDecimal.valueOf(w.getValue() / total)))
						.toList());
		}
		return result;
	}

	private static double quantityOf(Measurement m) {
		return m == null ? 0 : Math.max(0, m.quantity());
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<TakeoffExport> takeoffExport(Long takeoffId) {
		return takeoffs.findById(takeoffId).map(takeoff -> {
			List<DetectedElement> setElements = elementsOf(takeoff.getDrawingSetId());
			Map<Long, DetectedElement> byId = setElements.stream()
				.collect(Collectors.toMap(DetectedElement::getId, e -> e));
			Map<Long, TakeoffRuleRef> rules = new HashMap<>();
			takeoff.getItems()
				.stream()
				.map(TakeoffItem::getTakeoffRuleId)
				.filter(Objects::nonNull)
				.distinct()
				.forEach(id -> catalog.takeoffRule(id).ifPresent(r -> rules.put(id, r)));
			List<ElementInput> inputs = inputs(setElements);
			Corrections corrections = corrections(takeoff.getDrawingSetId());
			Map<RuleKey, Measurement> measurements = TakeoffCalculator
				.measurements(inputs, rulesWith(rules.keySet()), corrections.adjustments())
				.stream()
				.collect(Collectors.toMap(m -> new RuleKey(m.elementId(), m.takeoffRuleId()), m -> m));
			Map<Long, AddedTakeoffLine> added = addedLines.findByDrawingSetIdOrderById(takeoff.getDrawingSetId())
				.stream()
				.collect(Collectors.toMap(AddedTakeoffLine::getId, a -> a));
			List<SupportRow> rows = supportRows.findByDrawingSetIdOrderById(takeoff.getDrawingSetId());
			Map<Long, LineCalculation> lines = new HashMap<>();
			for (TakeoffItem item : takeoff.getItems()) {
				if (item.isRemoved()) {
					continue;
				}
				TakeoffRuleRef rule = item.getTakeoffRuleId() == null ? null : rules.get(item.getTakeoffRuleId());
				AddedTakeoffLine a = item.getAddedTakeoffLineId() == null ? null : added.get(item.getAddedTakeoffLineId());
				List<ElementMeasure> measures;
				if (rule != null) {
					measures = item.getElementIds()
						.stream()
						.sorted()
						.map(id -> measure(byId.get(id), measurements.get(new RuleKey(id, rule.id())),
								partial(corrections.adjustments().get(new RuleKey(id, rule.id())))))
						.filter(Objects::nonNull)
						.toList();
				}
				else if (a != null) {
					Map<Long, Measurement> own = TakeoffCalculator
						.measurementsOf(inputs, a.getFormula(), a.getRatio(), item.getElementIds())
						.stream()
						.collect(Collectors.toMap(Measurement::elementId, m -> m));
					measures = item.getElementIds()
						.stream()
						.sorted()
						.map(id -> measure(byId.get(id), own.get(id), null))
						.filter(Objects::nonNull)
						.toList();
				}
				else {
					continue;
				}
				List<TakeoffExport.SupportLine> support = rows.stream()
					.filter(r -> a != null ? a.getId().equals(r.getAddedTakeoffLineId())
							: r.getTakeoffRuleId() != null && r.getTakeoffRuleId().equals(item.getTakeoffRuleId())
									&& r.getWorkItemId().equals(item.getWorkItemId()))
					.map(r -> new TakeoffExport.SupportLine((r.isDeduction() ? "Descuento: " : "") + r.getDescription(),
							r.getTimes(), r.getLength(), r.getWidth(), r.getHeight(), r.getKgPerM(),
							r.quantity().doubleValue()))
					.toList();
				lines.put(item.getId(), new LineCalculation(rule != null ? rule.formula() : a.getFormula(),
						rule != null ? rule.ratio() : a.getRatio(), measures, support));
			}
			return new TakeoffExport(sheet(takeoffId), lines);
		});
	}

	private static ElementMeasure measure(DetectedElement e, Measurement m, String partial) {
		if (e == null || m == null) {
			return null;
		}
		ElementParameter p = e.getParameter();
		return new ElementMeasure(e.getId(), e.getElementClass(), e.getDrawingViewId(), e.getSourceLayer(),
				e.getBlockName(), p == null ? null : p.getFloorLevel(), m.length(), m.width(), m.height(), m.planArea(),
				m.perimeter(), m.openings(), m.volume(), m.quantity(), partial);
	}

	static String partial(TakeoffCalculator.Adjustment a) {
		if (a == null || a.excluded()) {
			return null;
		}
		if (a.sides() != null) {
			return a.sides().size() + (a.sides().size() == 1 ? " lado expuesto" : " lados expuestos");
		}
		if (a.faces() != null) {
			return a.faces() + (a.faces() == 1 ? " cara" : " caras");
		}
		return a.ratio() == null ? null : "cuantía " + a.ratio().stripTrailingZeros().toPlainString() + " kg/m³";
	}

	@Transactional(readOnly = true)
	public DrawingSetChanges changes(Long drawingSetId) {
		if (drawings.drawingSetFiles(drawingSetId).isEmpty()) {
			throw new ResourceNotFoundException("Drawing set", drawingSetId);
		}
		Long previousSet = drawings.previousDrawingSet(drawingSetId).orElse(null);
		if (previousSet == null) {
			return new DrawingSetChanges(drawingSetId, null, null, 0, 0, 0, 0, List.of(), List.of(), false);
		}
		List<DetectedElement> current = elementsOf(drawingSetId);
		List<DetectedElement> previous = elementsOf(previousSet);
		Set<Long> carriedOver = current.stream()
			.map(DetectedElement::getPreviousElementId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		List<ChangedElement> changed = new ArrayList<>();
		int unchanged = 0;
		int modified = 0;
		int added = 0;
		for (DetectedElement e : current) {
			ChangeStatus status = e.getChangeStatus();
			if (status == ChangeStatus.UNCHANGED) {
				unchanged++;
				continue;
			}
			if (status == ChangeStatus.MODIFIED) {
				modified++;
			}
			else {
				added++;
			}
			changed.add(new ChangedElement(e.getId(), e.getPreviousElementId(),
					status == null ? ChangeStatus.NEW.name() : status.name(), e.getElementClass(), e.getSourceLayer(),
					String.join(";", e.getHandles())));
		}
		List<DetectedElement> removed = previous.stream()
			.filter(e -> !carriedOver.contains(e.getId()) && !ElementClasses.notMeasured(e.getElementClass()))
			.toList();
		removed.forEach(e -> changed.add(new ChangedElement(e.getId(), null, "REMOVED", e.getElementClass(),
				e.getSourceLayer(), String.join(";", e.getHandles()))));
		return new DrawingSetChanges(drawingSetId, previousSet,
				drawings.drawingSetFiles(previousSet).map(DrawingSetFiles::version).orElse(null), unchanged, modified,
				added, removed.size(), changed, lineChanges(previousSet, drawingSetId),
				processedOnlyKeptViews(drawingSetId) || processedOnlyKeptViews(previousSet));
	}

	private boolean processedOnlyKeptViews(Long drawingSetId) {
		return jobs.findFirstByDrawingSetIdOrderByStartedAtDescIdDesc(drawingSetId)
			.map(ProcessingJob::isOnlyKeptViews)
			.orElse(false);
	}

	private List<LineChange> lineChanges(Long previousSet, Long drawingSetId) {
		Map<List<Long>, BigDecimal> before = quantities(previousSet);
		Map<List<Long>, BigDecimal> after = quantities(drawingSetId);
		Set<List<Long>> keys = new LinkedHashSet<>(after.keySet());
		keys.addAll(before.keySet());
		Map<Long, WorkItemRef> workItems = catalog.workItems(keys.stream().map(k -> k.get(1)).collect(Collectors.toSet()));
		List<LineChange> lines = new ArrayList<>();
		for (List<Long> key : keys) {
			BigDecimal was = before.getOrDefault(key, BigDecimal.ZERO);
			BigDecimal is = after.getOrDefault(key, BigDecimal.ZERO);
			TakeoffRuleRef rule = catalog.takeoffRule(key.get(0)).orElse(null);
			WorkItemRef workItem = workItems.get(key.get(1));
			lines.add(new LineChange(key.get(0), rule == null ? null : rule.measure(),
					rule == null ? null : rule.elementClass(), key.get(1), workItem == null ? null : workItem.catalogCode(),
					workItem == null ? null : workItem.name(), workItem == null ? null : workItem.unit(), was, is,
					is.subtract(was)));
		}
		lines.sort(Comparator.comparing(LineChange::catalogCode, Comparator.nullsLast(CatalogCodes.BY_CODE)));
		return lines;
	}

	private Map<List<Long>, BigDecimal> quantities(Long drawingSetId) {
		Map<List<Long>, BigDecimal> result = new HashMap<>();
		takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId)
			.ifPresent(t -> t.getItems()
				.forEach(i -> result.merge(List.of(i.getTakeoffRuleId(), i.getWorkItemId()), i.getQuantity(),
						BigDecimal::add)));
		return result;
	}

	@Transactional(readOnly = true)
	public List<LineElement> elementsOfLine(Long takeoffItemId) {
		TakeoffItem item = takeoffItems.findById(takeoffItemId)
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff item", takeoffItemId));
		List<DetectedElement> setElements = elementsOf(item.getTakeoff().getDrawingSetId());
		Optional<TakeoffRuleRef> rule = item.getTakeoffRuleId() == null ? Optional.empty()
				: catalog.takeoffRule(item.getTakeoffRuleId());
		Corrections corrections = corrections(item.getTakeoff().getDrawingSetId());
		Map<Long, Measurement> measurements = rule
			.map(r -> TakeoffCalculator.measurements(inputs(setElements), rulesWith(List.of(r.id())),
					corrections.adjustments())
				.stream()
				.filter(m -> r.id().equals(m.takeoffRuleId()))
				.collect(Collectors.toMap(Measurement::elementId, m -> m)))
			.orElse(Map.of());
		List<ElementDetails> lineElements = details(setElements.stream()
			.filter(e -> item.getElementIds().contains(e.getId()))
			.sorted(Comparator.comparing(DetectedElement::getId))
			.toList());
		return lineElements.stream()
			.map(e -> new LineElement(e, rule.map(r -> contribution(r, measurements.get(e.id()))).orElse(null)))
			.toList();
	}

	private static Contribution contribution(TakeoffRuleRef rule, Measurement m) {
		return m == null ? null
				: new Contribution(rule.formula(), rule.ratio(), rule.unit(), m.length(), m.width(), m.height(),
						m.planArea(), m.perimeter(), m.openings(), m.volume(), m.quantity());
	}

	@Transactional(readOnly = true)
	public List<ElementDetails> elementsOfDrawingSet(Long drawingSetId, String elementClass,
			ReviewStatus reviewStatus) {
		return details(elementsOf(drawingSetId).stream()
			.filter(e -> elementClass == null || elementClass.equals(e.getElementClass()))
			.filter(e -> reviewStatus == null || reviewStatus == e.getReviewStatus())
			.toList());
	}

	public TakeoffSheet approve(Long takeoffId) {
		Takeoff takeoff = findTakeoff(takeoffId);
		requirePending(takeoff);
		Result result = calculate(takeoff.getDrawingSetId());
		if (result.hasErrors()) {
			long errors = result.alerts().stream().filter(a -> a.level() == AlertLevel.ERROR).count();
			throw new BusinessRuleException("TAKEOFF_HAS_ERRORS",
					"Solve the " + errors + " error alerts of the takeoff before approving it");
		}
		takeoff.approve();
		drawings.drawingSetFiles(takeoff.getDrawingSetId())
			.ifPresent(set -> projects.takeoffApproved(set.projectId()));
		events.publishEvent(new TakeoffApproved(takeoffId, takeoff.getDrawingSetId()));
		return sheet(takeoffId);
	}

	public ElementDetails correct(Long elementId, String elementClass, boolean confirm) {
		DetectedElement element = editableElement(elementId);
		if (elementClass != null) {
			requireKnownClass(elementClass);
			element.correctClass(elementClass);
		}
		else if (confirm) {
			element.confirm();
		}
		recalculateFor(element);
		return details(List.of(element)).get(0);
	}

	public ElementDetails add(Long drawingViewId, String elementClass, List<List<Double>> outline,
			BigDecimal baseQuantity, String baseUnit) {
		Long drawingSetId = drawings.drawingSetOfView(drawingViewId)
			.orElseThrow(() -> new ResourceNotFoundException("Drawing view", drawingViewId));
		requireEditable(drawingSetId);
		requireKnownClass(elementClass);
		DetectedElement element = elements
			.save(DetectedElement.added(drawingViewId, elementClass, JSON.writeValueAsString(outline), baseQuantity,
					baseUnit));
		recalculate(drawingSetId);
		return details(List.of(element)).get(0);
	}

	public ElementDetails updateParameters(Long elementId, BigDecimal height, BigDecimal thickness,
			BigDecimal floorLevel) {
		DetectedElement element = editableElement(elementId);
		element.updateParameters(height, thickness, floorLevel);
		recalculateFor(element);
		return details(List.of(element)).get(0);
	}

	public ElementDetails changeOutline(Long elementId, List<List<Double>> outline) {
		DetectedElement element = editableElement(elementId);
		double[][] points = validOutline(outline, element.getBaseUnit());
		element.changeOutline(JSON.writeValueAsString(points), baseQuantity(element, points));
		recalculateFor(element);
		return details(List.of(element)).get(0);
	}

	public ElementDetails restoreOutline(Long elementId) {
		DetectedElement element = editableElement(elementId);
		if (element.getProposedOutline() == null) {
			throw new BusinessRuleException("OUTLINE_NOT_CHANGED", "The element keeps the outline the AI proposed");
		}
		element.restoreProposedOutline(baseQuantity(element, points(element.getProposedOutline())));
		recalculateFor(element);
		return details(List.of(element)).get(0);
	}

	private static double[][] validOutline(List<List<Double>> outline, String baseUnit) {
		int minimum = "m2".equals(baseUnit) ? 3 : 2;
		boolean valid = outline != null && outline.size() >= minimum && outline.stream()
			.allMatch(p -> p != null && p.size() == 2 && p.stream().allMatch(v -> v != null && Double.isFinite(v)));
		if (!valid) {
			throw new BusinessRuleException("INVALID_OUTLINE", "The outline needs at least " + minimum
					+ " points [x, y] in metres");
		}
		return outline.stream().map(p -> new double[] { p.get(0), p.get(1) }).toArray(double[][]::new);
	}

	static BigDecimal baseQuantity(DetectedElement element, double[][] points) {
		if ("m2".equals(element.getBaseUnit())) {
			return BigDecimal.valueOf(ElementGeometry.of(points).area()).setScale(4, RoundingMode.HALF_UP);
		}
		if ("m".equals(element.getBaseUnit())) {
			double length = ElementClasses.PIPES.contains(element.getElementClass()) ? polylineLength(points)
					: ElementGeometry.of(points).length();
			return BigDecimal.valueOf(length).setScale(3, RoundingMode.HALF_UP);
		}
		return element.getBaseQuantity();
	}

	private static double polylineLength(double[][] points) {
		double length = 0;
		for (int i = 1; i < points.length; i++) {
			length += Math.hypot(points[i][0] - points[i - 1][0], points[i][1] - points[i - 1][1]);
		}
		return length;
	}

	public int updateParametersOfView(Long drawingViewId, String elementClass, BigDecimal height,
			BigDecimal thickness, BigDecimal floorLevel) {
		Long drawingSetId = drawings.drawingSetOfView(drawingViewId)
			.orElseThrow(() -> new ResourceNotFoundException("Drawing view", drawingViewId));
		requireEditable(drawingSetId);
		List<DetectedElement> targets = elements.findByDrawingViewIdOrderById(drawingViewId)
			.stream()
			.filter(e -> elementClass == null || elementClass.equals(e.getElementClass()))
			.toList();
		targets.forEach(e -> e.updateParameters(height, thickness, floorLevel));
		recalculate(drawingSetId);
		return targets.size();
	}

	public ElementDetails chooseWorkItem(Long elementId, Long takeoffRuleId, Long workItemId) {
		DetectedElement element = editableElement(elementId);
		TakeoffRuleRef rule = catalog.takeoffRule(takeoffRuleId)
			.filter(r -> r.elementClass().equals(element.getElementClass()))
			.orElseThrow(() -> new BusinessRuleException("RULE_NOT_FOR_CLASS",
					"Rule " + takeoffRuleId + " does not apply to " + element.getElementClass()));
		requireFits(workItemId, rule);
		choose(List.of(elementId), rule.lineRuleId(), workItemId);
		recalculateFor(element);
		return details(List.of(element)).get(0);
	}

	public List<ElementDetails> correctBatch(Long drawingSetId, BatchCorrection batch) {
		requireEditable(drawingSetId);
		if (batch.changesNothing()) {
			throw new BusinessRuleException("NOTHING_TO_CHANGE", "Say what to change in the selected elements");
		}
		if (batch.elementClass() != null) {
			requireKnownClass(batch.elementClass());
		}
		if (batch.changesWorkItem() && (batch.takeoffRuleId() == null || batch.workItemId() == null)) {
			throw new BusinessRuleException("INCOMPLETE_WORK_ITEM", "Give both the takeoff rule and the work item");
		}
		ElementTypeRef type = batch.elementTypeId() == null ? null
				: catalog.elementTypes()
					.stream()
					.filter(t -> t.id().equals(batch.elementTypeId()))
					.findFirst()
					.orElseThrow(() -> new ResourceNotFoundException("Element type", batch.elementTypeId()));
		Set<Long> ids = new LinkedHashSet<>(batch.elementIds());
		List<DetectedElement> targets = elementsOf(drawingSetId).stream()
			.filter(e -> ids.contains(e.getId()))
			.sorted(Comparator.comparing(DetectedElement::getId))
			.toList();
		if (targets.size() != ids.size()) {
			throw new BusinessRuleException("ELEMENT_NOT_IN_DRAWING_SET",
					"Some of the elements do not belong to drawing set " + drawingSetId);
		}
		for (DetectedElement element : targets) {
			if (batch.elementClass() != null) {
				element.correctClass(batch.elementClass());
			}
			else if (Boolean.TRUE.equals(batch.confirm())) {
				element.confirm();
			}
			if (batch.changesParameters()) {
				element.updateParameters(batch.height(), batch.thickness(), batch.floorLevel());
			}
			if (type != null) {
				if (!type.elementClass().equals(element.getElementClass())) {
					throw new BusinessRuleException("TYPE_NOT_FOR_CLASS", "The type " + type.name() + " is of "
							+ type.elementClass() + ", not of " + element.getElementClass() + " (element "
							+ element.getId() + ")");
				}
				element.chooseType(type.id());
			}
			else if (Boolean.TRUE.equals(batch.confirmType())) {
				element.confirmType();
			}
		}
		if (batch.changesWorkItem()) {
			TakeoffRuleRef rule = catalog.takeoffRule(batch.takeoffRuleId())
				.orElseThrow(() -> new ResourceNotFoundException("Takeoff rule", batch.takeoffRuleId()));
			targets.stream()
				.filter(e -> !rule.elementClass().equals(e.getElementClass()))
				.findFirst()
				.ifPresent(e -> {
					throw new BusinessRuleException("RULE_NOT_FOR_CLASS",
							"Rule " + rule.id() + " does not apply to " + e.getElementClass() + " (element " + e.getId()
									+ ")");
				});
			requireFits(batch.workItemId(), rule);
			choose(ids, rule.lineRuleId(), batch.workItemId());
		}
		elements.flush();
		recalculate(drawingSetId);
		return details(targets);
	}

	public TakeoffSheet chooseWorkItemForLine(Long takeoffItemId, Long workItemId) {
		TakeoffItem item = takeoffItems.findById(takeoffItemId)
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff item", takeoffItemId));
		Takeoff takeoff = item.getTakeoff();
		requirePending(takeoff);
		if (item.getTakeoffRuleId() == null) {
			throw new BusinessRuleException("ADDED_LINE_WORK_ITEM",
					"The work item of a line you added is changed by adding it again");
		}
		TakeoffRuleRef rule = catalog.takeoffRule(item.getTakeoffRuleId())
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff rule", item.getTakeoffRuleId()));
		requireFits(workItemId, rule);
		choose(item.getElementIds(), rule.lineRuleId(), workItemId);
		recalculate(takeoff.getDrawingSetId());
		return sheet(takeoff.getId());
	}

	private void choose(Collection<Long> elementIds, Long ruleId, Long workItemId) {
		Map<Long, ElementWorkItem> existing = chosenWorkItems.findByElements(elementIds)
			.stream()
			.filter(w -> w.getId().takeoffRuleId().equals(ruleId))
			.collect(Collectors.toMap(w -> w.getId().detectedElementId(), w -> w));
		for (Long elementId : elementIds) {
			ElementWorkItem choice = existing.get(elementId);
			if (choice == null) {
				chosenWorkItems.save(new ElementWorkItem(elementId, ruleId, workItemId));
			}
			else {
				choice.choose(workItemId);
			}
		}
		chosenWorkItems.flush();
	}

	private void requireFits(Long workItemId, TakeoffRuleRef rule) {
		WorkItemRef workItem = catalog.workItems(List.of(workItemId)).get(workItemId);
		if (workItem == null) {
			throw new ResourceNotFoundException("Work item", workItemId);
		}
		if (!workItem.active() || !workItem.unit().equalsIgnoreCase(rule.unit())) {
			throw new BusinessRuleException("WORK_ITEM_NOT_IN_GROUP", "The work item must be active and be measured in "
					+ rule.unit());
		}
	}

	private static void requireKnownClass(String elementClass) {
		if (!ElementClasses.ALL.contains(elementClass)) {
			throw new BusinessRuleException("UNKNOWN_ELEMENT_CLASS", "Unknown element class " + elementClass);
		}
	}

	private DetectedElement editableElement(Long elementId) {
		DetectedElement element = elements.findById(elementId)
			.orElseThrow(() -> new ResourceNotFoundException("Detected element", elementId));
		requireEditable(drawingSetOf(element));
		return element;
	}

	void requireEditable(Long drawingSetId) {
		takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId).ifPresent(TakeoffService::requirePending);
	}

	private static void requirePending(Takeoff takeoff) {
		if (takeoff.isApproved()) {
			throw new BusinessRuleException("TAKEOFF_APPROVED", "The takeoff is approved and can no longer change");
		}
	}

	private void recalculateFor(DetectedElement element) {
		elements.flush();
		recalculate(drawingSetOf(element));
	}

	private Long drawingSetOf(DetectedElement element) {
		return drawings.drawingSetOfView(element.getDrawingViewId()).orElseThrow();
	}

	List<DetectedElement> elementsOf(Long drawingSetId) {
		List<Long> viewIds = drawings.viewIds(drawingSetId);
		return viewIds.isEmpty() ? List.of() : elements.findByViews(viewIds);
	}

	private Takeoff findTakeoff(Long takeoffId) {
		return takeoffs.findById(takeoffId).orElseThrow(() -> new ResourceNotFoundException("Takeoff", takeoffId));
	}

	private List<ElementDetails> details(List<DetectedElement> list) {
		Map<Long, List<ChosenWorkItem>> chosen = new HashMap<>();
		chosenWorkItems.findByElements(ids(list))
			.forEach(w -> chosen.computeIfAbsent(w.getId().detectedElementId(), k -> new ArrayList<>())
				.add(new ChosenWorkItem(w.getId().takeoffRuleId(), w.getWorkItemId())));
		Map<String, Long> defaults = defaultTypes();
		Map<Long, ViewFacts> disciplines = viewDisciplines(list);
		Map<Long, List<TakeoffRuleRef>> rulesByType = catalog.activeTakeoffRules()
			.stream()
			.collect(Collectors.groupingBy(TakeoffRuleRef::elementTypeId));
		return list.stream().map(e -> {
			ElementParameter p = e.getParameter();
			return new ElementDetails(e.getId(), e.getDrawingViewId(), e.getElementClass(), e.getProposedClass(),
					e.getConfidence(), e.getReviewStatus(), e.isCorrected(), e.getAiWarning(),
					List.copyOf(e.getHandles()),
					outline(e.getOutline()), outline(e.getProposedOutline()),
					e.getBaseQuantity(), e.getBaseUnit(), e.getSourceLayer(), e.getBlockName(), alternatives(e),
					p == null ? null : new Parameters(p.getHeight(), p.getThickness(), p.getFloorLevel()),
					chosen.getOrDefault(e.getId(), List.of()), e.getUnknownGroup(), typeOf(e, defaults),
					e.isTypeProposed(), e.getTypeReason(), missingData(e, defaults, disciplines, rulesByType));
		}).toList();
	}

	private static List<String> missingData(DetectedElement e, Map<String, Long> defaults,
			Map<Long, ViewFacts> disciplines, Map<Long, List<TakeoffRuleRef>> rulesByType) {
		List<String> missing = new ArrayList<>();
		if (!ElementClasses.notMeasured(e.getElementClass())) {
			ElementInput input = input(e, defaults, disciplines);
			List<TakeoffRuleRef> rules = input.typeId() == null ? List.of()
					: rulesByType.getOrDefault(input.typeId(), List.of());
			TakeoffCalculator.missingData(input, rules).forEach(m -> missing.add(m.name()));
		}
		if (e.isTypeProposed()) {
			missing.add("TYPE");
		}
		return missing;
	}

	private static Set<Long> ids(List<DetectedElement> list) {
		return list.stream().map(DetectedElement::getId).collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private static Discipline discipline(WorkItemRef workItem) {
		String code = workItem == null || workItem.catalogCode() == null ? "" : workItem.catalogCode();
		if (code.startsWith("OE.2")) {
			return Discipline.STRUCTURES;
		}
		if (code.startsWith("OE.4")) {
			return Discipline.PLUMBING;
		}
		if (code.startsWith("OE.5")) {
			return Discipline.ELECTRICAL;
		}
		return Discipline.ARCHITECTURE;
	}

	static double[][] points(String outline) {
		return outline == null ? null : JSON.readValue(outline, double[][].class);
	}

	private static List<List<Double>> outline(String outline) {
		double[][] points = points(outline);
		return points == null ? List.of()
				: Arrays.stream(points).map(p -> List.of(p[0], p[1])).toList();
	}

	private static List<Alternative> alternatives(DetectedElement e) {
		return e.getAlternatives()
			.stream()
			.map(a -> new Alternative(a.elementClass(), a.confidence()))
			.toList();
	}

}
