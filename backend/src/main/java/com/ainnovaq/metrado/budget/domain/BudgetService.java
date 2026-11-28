package com.ainnovaq.metrado.budget.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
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
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.budget.BudgetFloorSummary;
import com.ainnovaq.metrado.budget.BudgetFloorSummary.Amounts;
import com.ainnovaq.metrado.budget.BudgetFloorSummary.ChapterAmounts;
import com.ainnovaq.metrado.budget.BudgetItemOrigin;
import com.ainnovaq.metrado.budget.BudgetLookup;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.budget.BudgetView.Alert;
import com.ainnovaq.metrado.budget.BudgetView.Exclusion;
import com.ainnovaq.metrado.budget.BudgetView.PendingSuggestion;
import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.BudgetSuggestionSource;
import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.catalog.CatalogLookup.BudgetParametersRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.BudgetSuggestionRuleRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.UnitCostRef;
import com.ainnovaq.metrado.catalog.CatalogLookup.WorkItemRef;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ConflictException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;
import com.ainnovaq.metrado.takeoff.TakeoffLookup;
import com.ainnovaq.metrado.takeoff.TakeoffLookup.FloorShare;
import com.ainnovaq.metrado.takeoff.TakeoffLookup.TakeoffForBudget;
import com.ainnovaq.metrado.takeoff.TakeoffLookup.TakeoffLine;
import com.ainnovaq.metrado.takeoff.TakeoffMeasures;
import com.ainnovaq.metrado.takeoff.TakeoffStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BudgetService implements BudgetLookup {

	private final BudgetRepository budgets;

	private final BudgetChapterRepository chapters;

	private final BudgetItemRepository items;

	private final BudgetExclusionRepository exclusions;

	private final TakeoffLookup takeoffs;

	private final CatalogLookup catalog;

	public BudgetService(BudgetRepository budgets, BudgetChapterRepository chapters, BudgetItemRepository items,
			BudgetExclusionRepository exclusions, TakeoffLookup takeoffs, CatalogLookup catalog) {
		this.budgets = budgets;
		this.chapters = chapters;
		this.items = items;
		this.exclusions = exclusions;
		this.takeoffs = takeoffs;
		this.catalog = catalog;
	}

	public BudgetView generate(Long takeoffId) {
		TakeoffForBudget takeoff = takeoffs.takeoffForBudget(takeoffId)
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff", takeoffId));
		if (takeoff.status() != TakeoffStatus.APPROVED) {
			throw new BusinessRuleException("TAKEOFF_NOT_APPROVED", "Approve the takeoff before making its budget");
		}
		budgets.findByTakeoffId(takeoffId).ifPresent(b -> {
			throw new BusinessRuleException("BUDGET_EXISTS",
					"The takeoff already has budget " + b.getId() + "; delete it to make it again");
		});
		BudgetParametersRef parameters = catalog.currentBudgetParameters()
			.orElseThrow(() -> new BusinessRuleException("NO_BUDGET_PARAMETERS", "There are no budget parameters"));

		Map<Long, UnitCostRef> costs = catalog
			.currentUnitCosts(takeoff.lines().stream().map(TakeoffLine::workItemId).collect(Collectors.toSet()));
		requireUnitCosts(takeoff.lines().stream().map(TakeoffLine::workItemId).toList(), costs);

		Budget budget = new Budget(takeoffId, parameters.id(), parameters.overheadPercentage(),
				parameters.profitPercentage(), parameters.vatPercentage(), parameters.minProfitPercentage());
		ChapterTree tree = new ChapterTree(budget);

		Map<String, Map<Long, List<TakeoffLine>>> grouped = new LinkedHashMap<>();
		for (TakeoffLine line : takeoff.lines()) {
			grouped.computeIfAbsent(line.chapterCode(), c -> new LinkedHashMap<>())
				.computeIfAbsent(line.workItemId(), w -> new ArrayList<>())
				.add(line);
		}
		grouped.forEach((chapterCode, byWorkItem) -> byWorkItem.forEach((workItemId, lines) -> {
			UnitCostRef cost = costs.get(workItemId);
			tree.chapter(chapterCode)
				.addItem(BudgetItem.fromTakeoff(cost.id(), cost.totalCost(),
						lines.stream().map(TakeoffLine::quantity).reduce(BigDecimal.ZERO, BigDecimal::add),
						lines.stream().map(TakeoffLine::takeoffItemId).toList()));
		}));

		for (Suggestion s : suggestions(takeoff.measures())) {
			if (s.unitCost() != null && (s.quantity().signum() > 0 || s.rule().source() == BudgetSuggestionSource.MANUAL)) {
				tree.chapter(s.rule().chapterCode())
					.addItem(BudgetItem.suggested(s.rule().id(), s.unitCost().id(), s.unitCost().totalCost(),
							s.quantity()));
			}
		}
		tree.sortByCode();
		return view(budgets.saveAndFlush(budget));
	}

	public void delete(Long budgetId) {
		budgets.delete(findBudget(budgetId));
	}

	public BudgetView changePercentages(Long budgetId, BigDecimal overheadPercentage, BigDecimal profitPercentage) {
		Budget budget = findBudget(budgetId);
		budget.changePercentages(overheadPercentage, profitPercentage);
		return saved(budget);
	}

	public BudgetView addChapter(Long budgetId, Long parentId, String code, String name) {
		Budget budget = findBudget(budgetId);
		BudgetChapter parent = parentId == null ? null : chapterOf(budget, parentId);
		budget.addChapter(parent, code, name);
		return saved(budget);
	}

	public BudgetView updateChapter(Long chapterId, String code, String name, Long parentId, Integer sortOrder) {
		BudgetChapter chapter = findChapter(chapterId);
		Budget budget = chapter.getBudget();
		BudgetChapter parent = parentId == null ? null : chapterOf(budget, parentId);
		if (parent != null && chapter.contains(parent)) {
			throw new BusinessRuleException("CHAPTER_CYCLE", "A chapter cannot go inside itself");
		}
		chapter.rename(code, name);
		BudgetChapter oldParent = chapter.getParent();
		List<BudgetChapter> oldSiblings = siblings(budget, oldParent, chapter);
		int position = oldSiblings.size();
		if (oldParent == parent) {
			position = sortOrder != null ? sortOrder : siblings(budget, parent, null).indexOf(chapter);
		}
		else if (sortOrder != null) {
			position = sortOrder;
		}
		List<BudgetChapter> newSiblings = oldParent == parent ? oldSiblings : siblings(budget, parent, chapter);
		newSiblings.add(Math.max(0, Math.min(position, newSiblings.size())), chapter);
		chapter.moveUnder(parent, newSiblings.indexOf(chapter));
		renumber(oldSiblings);
		renumber(newSiblings);
		return saved(budget);
	}

	private static List<BudgetChapter> siblings(Budget budget, BudgetChapter parent, BudgetChapter except) {
		return budget.getChapters()
			.stream()
			.filter(c -> c.getParent() == parent && c != except)
			.sorted(Comparator.comparingInt(BudgetChapter::getSortOrder).thenComparing(BudgetChapter::getId,
					Comparator.nullsLast(Comparator.naturalOrder())))
			.collect(Collectors.toCollection(ArrayList::new));
	}

	private static void renumber(List<BudgetChapter> chapters) {
		for (int i = 0; i < chapters.size(); i++) {
			chapters.get(i).setSortOrder(i);
		}
	}

	public BudgetView deleteChapter(Long chapterId) {
		BudgetChapter chapter = findChapter(chapterId);
		Budget budget = chapter.getBudget();
		boolean hasChildren = budget.getChapters().stream().anyMatch(c -> c.getParent() == chapter);
		if (!chapter.getItems().isEmpty() || hasChildren) {
			throw new BusinessRuleException("CHAPTER_NOT_EMPTY", "Move its lines and chapters before deleting it");
		}
		budget.removeChapter(chapter);
		renumber(siblings(budget, chapter.getParent(), null));
		return saved(budget);
	}

	public BudgetView moveItem(Long itemId, Long chapterId, int position) {
		BudgetItem item = findItem(itemId);
		Budget budget = item.getChapter().getBudget();
		chapterOf(budget, chapterId).place(item, position);
		return saved(budget);
	}

	public BudgetView merge(Long budgetId, List<Long> itemIds) {
		Budget budget = findBudget(budgetId);
		List<BudgetItem> selected = itemIds.stream().map(id -> itemOf(budget, id)).distinct().toList();
		if (selected.size() < 2) {
			throw new BusinessRuleException("MERGE_NEEDS_TWO", "Choose at least two lines to merge");
		}
		if (selected.stream().anyMatch(i -> i.getOrigin() != BudgetItemOrigin.TAKEOFF)) {
			throw new BusinessRuleException("MERGE_ONLY_TAKEOFF", "Only lines that come from the takeoff can be merged");
		}
		Map<Long, UnitCostRef> costs = catalog
			.unitCosts(selected.stream().map(BudgetItem::getUnitCostId).collect(Collectors.toSet()));
		if (selected.stream().map(i -> costs.get(i.getUnitCostId()).workItemId()).distinct().count() > 1) {
			throw new BusinessRuleException("MERGE_DIFFERENT_WORK_ITEMS", "Only lines of the same work item can be merged");
		}
		BudgetItem target = selected.get(0);
		for (BudgetItem other : selected.subList(1, selected.size())) {
			target.absorb(other);
			other.getChapter().getItems().remove(other);
		}
		return saved(budget);
	}

	public BudgetView split(Long itemId) {
		BudgetItem item = findItem(itemId);
		if (item.getTakeoffItemIds().size() < 2) {
			throw new BusinessRuleException("NOTHING_TO_SPLIT", "The line comes from a single takeoff item");
		}
		BudgetChapter chapter = item.getChapter();
		Budget budget = chapter.getBudget();
		Map<Long, TakeoffLine> lines = takeoffLines(budget);
		int position = chapter.getItems().indexOf(item);
		chapter.getItems().remove(item);
		for (Long takeoffItemId : item.getTakeoffItemIds()) {
			BudgetItem part = BudgetItem.fromTakeoff(item.getUnitCostId(), item.getAppliedUnitCost(),
					lines.get(takeoffItemId).quantity(), List.of(takeoffItemId));
			chapter.place(part, position++);
		}
		return saved(budget);
	}

	public BudgetView changeQuantity(Long itemId, BigDecimal quantity) {
		BudgetItem item = findItem(itemId);
		if (item.getOrigin() == BudgetItemOrigin.TAKEOFF) {
			throw new BusinessRuleException("QUANTITY_FROM_TAKEOFF",
					"The quantity of this line comes from the approved takeoff");
		}
		item.changeQuantity(quantity);
		return saved(item.getChapter().getBudget());
	}

	public BudgetView addManualItem(Long budgetId, Long chapterId, Long workItemId, BigDecimal quantity,
			Integer position) {
		Budget budget = findBudget(budgetId);
		BudgetChapter chapter = chapterOf(budget, chapterId);
		WorkItemRef workItem = catalog.workItems(List.of(workItemId)).get(workItemId);
		if (workItem == null || !workItem.active()) {
			throw new ResourceNotFoundException("Work item", workItemId);
		}
		requireNotInBudget(budget, workItem);
		Map<Long, UnitCostRef> costs = catalog.currentUnitCosts(List.of(workItemId));
		requireUnitCosts(List.of(workItemId), costs);
		UnitCostRef cost = costs.get(workItemId);
		BudgetItem item = BudgetItem.manual(cost.id(), cost.totalCost(), quantity);
		if (position == null) {
			chapter.addItem(item);
		}
		else {
			chapter.place(item, position);
		}
		return saved(budget);
	}

	private void requireNotInBudget(Budget budget, WorkItemRef workItem) {
		List<BudgetItem> items = budget.getChapters().stream().flatMap(c -> c.getItems().stream()).toList();
		Map<Long, UnitCostRef> costs = catalog
			.unitCosts(items.stream().map(BudgetItem::getUnitCostId).collect(Collectors.toSet()));
		items.stream()
			.filter(i -> costs.containsKey(i.getUnitCostId())
					&& workItem.id().equals(costs.get(i.getUnitCostId()).workItemId()))
			.findFirst()
			.ifPresent(i -> {
				throw new ConflictException("WORK_ITEM_ALREADY_IN_BUDGET",
						"Work item " + workItem.catalogCode() + " is already in the budget",
						Map.of("budgetItemId", i.getId(), "chapterId", i.getChapter().getId()));
			});
	}

	public BudgetView deleteManualItem(Long itemId) {
		BudgetItem item = findItem(itemId);
		if (item.getOrigin() != BudgetItemOrigin.MANUAL) {
			throw new BusinessRuleException("EXCLUDE_WITH_REASON",
					"Lines from the takeoff or suggested by the system are excluded with a reason, not deleted");
		}
		Budget budget = item.getChapter().getBudget();
		item.getChapter().getItems().remove(item);
		return saved(budget);
	}

	public BudgetView exclude(Long itemId, String reason) {
		BudgetItem item = findItem(itemId);
		if (reason == null || reason.isBlank()) {
			throw new BusinessRuleException("REASON_REQUIRED", "Say why the line is left out of the budget");
		}
		Budget budget = item.getChapter().getBudget();
		switch (item.getOrigin()) {
			case TAKEOFF -> item.getTakeoffItemIds().forEach(id -> budget.exclude(id, null, reason.trim()));
			case SUGGESTED -> budget.exclude(null, item.getSuggestionRuleId(), reason.trim());
			case MANUAL -> throw new BusinessRuleException("DELETE_MANUAL", "Manual lines are deleted, not excluded");
		}
		item.getChapter().getItems().remove(item);
		return saved(budget);
	}

	public BudgetView discardSuggestion(Long budgetId, Long suggestionRuleId, String reason) {
		Budget budget = findBudget(budgetId);
		if (reason == null || reason.isBlank()) {
			throw new BusinessRuleException("REASON_REQUIRED", "Say why the suggestion is left out of the budget");
		}
		boolean inBudget = budget.getChapters()
			.stream()
			.flatMap(c -> c.getItems().stream())
			.anyMatch(i -> suggestionRuleId.equals(i.getSuggestionRuleId()));
		boolean excluded = budget.getExclusions()
			.stream()
			.anyMatch(e -> suggestionRuleId.equals(e.getSuggestionRuleId()));
		boolean pending = suggestions(takeoffForBudget(budget).measures()).stream()
			.anyMatch(x -> x.rule().id().equals(suggestionRuleId) && x.unitCost() == null);
		if (inBudget || excluded || !pending) {
			throw new BusinessRuleException("SUGGESTION_NOT_PENDING", "The suggestion is not pending in this budget");
		}
		budget.exclude(null, suggestionRuleId, reason.trim());
		return saved(budget);
	}

	public BudgetView restore(Long exclusionId) {
		BudgetExclusion exclusion = exclusions.findById(exclusionId)
			.orElseThrow(() -> new ResourceNotFoundException("Budget exclusion", exclusionId));
		Budget budget = exclusion.getBudget();
		ChapterTree tree = new ChapterTree(budget);
		if (exclusion.getTakeoffItemId() != null) {
			TakeoffLine line = takeoffLines(budget).get(exclusion.getTakeoffItemId());
			UnitCostRef cost = requiredCost(line.workItemId());
			tree.chapter(line.chapterCode())
				.addItem(BudgetItem.fromTakeoff(cost.id(), cost.totalCost(), line.quantity(), List.of(line.takeoffItemId())));
		}
		else {
			Suggestion s = suggestions(takeoffForBudget(budget).measures()).stream()
				.filter(x -> x.rule().id().equals(exclusion.getSuggestionRuleId()))
				.findFirst()
				.orElseThrow(() -> new BusinessRuleException("SUGGESTION_INACTIVE", "The suggestion is no longer active"));
			if (s.unitCost() != null) {
				tree.chapter(s.rule().chapterCode())
					.addItem(BudgetItem.suggested(s.rule().id(), s.unitCost().id(), s.unitCost().totalCost(),
							s.quantity()));
			}
		}
		budget.restore(exclusion);
		return saved(budget);
	}

	@Transactional(readOnly = true)
	@Override
	public BudgetFloorSummary summaryByFloor(Long budgetId) {
		Budget budget = findBudget(budgetId);
		BudgetView view = view(budget);
		Map<Long, BigDecimal> lineQuantities = takeoffForBudget(budget).lines()
			.stream()
			.collect(Collectors.toMap(TakeoffLine::takeoffItemId, TakeoffLine::quantity));
		Map<Long, List<FloorShare>> shares = takeoffs.floorShares(budget.getTakeoffId());
		Map<Long, BudgetItem> items = budget.getChapters()
			.stream()
			.flatMap(c -> c.getItems().stream())
			.collect(Collectors.toMap(BudgetItem::getId, i -> i));
		Map<Long, UnitCostRef> costs = catalog
			.unitCosts(items.values().stream().map(BudgetItem::getUnitCostId).collect(Collectors.toSet()));

		Map<String, Map<Long, Amounts>> byFloor = new HashMap<>();
		for (BudgetView.Chapter top : view.chapters()) {
			for (BudgetView.Item line : itemsOf(top)) {
				BudgetItem item = items.get(line.id());
				Map<String, BigDecimal> parts = split(line.subtotal(), floorWeights(item, lineQuantities, shares));
				UnitCostRef cost = costs.get(item.getUnitCostId());
				parts.forEach((floor, part) -> byFloor.computeIfAbsent(floor, f -> new HashMap<>())
					.merge(top.id(), amounts(part, cost), Amounts::plus));
			}
		}
		List<BudgetFloorSummary.Floor> floors = byFloor.keySet()
			.stream()
			.sorted(FLOOR_ORDER)
			.map(floor -> {
				Map<Long, Amounts> chapterAmounts = byFloor.get(floor);
				List<ChapterAmounts> rows = view.chapters()
					.stream()
					.filter(c -> chapterAmounts.containsKey(c.id()))
					.map(c -> new ChapterAmounts(c.id(), c.number(), c.code(), c.name(), chapterAmounts.get(c.id())))
					.toList();
				Amounts total = rows.stream().map(ChapterAmounts::amounts).reduce(Amounts.ZERO, Amounts::plus);
				return new BudgetFloorSummary.Floor(GENERAL.equals(floor) ? null : floor, rows, total);
			})
			.toList();
		Amounts total = floors.stream().map(BudgetFloorSummary.Floor::total).reduce(Amounts.ZERO, Amounts::plus);
		return new BudgetFloorSummary(budget.getId(), budget.getDirectCost(), floors, total);
	}

	private static final String GENERAL = "";

	private static final Comparator<String> FLOOR_ORDER = Comparator.<String, Boolean>comparing(GENERAL::equals)
		.thenComparing(f -> f.matches("\\d+") ? 0 : 1)
		.thenComparing(f -> f.matches("\\d+") ? Integer.parseInt(f) : 0)
		.thenComparing(Comparator.naturalOrder());

	private static List<BudgetView.Item> itemsOf(BudgetView.Chapter chapter) {
		List<BudgetView.Item> all = new ArrayList<>(chapter.items());
		chapter.chapters().forEach(c -> all.addAll(itemsOf(c)));
		return all;
	}

	private static Map<String, BigDecimal> floorWeights(BudgetItem item, Map<Long, BigDecimal> lineQuantities,
			Map<Long, List<FloorShare>> shares) {
		Map<String, BigDecimal> weights = new HashMap<>();
		if (item.getOrigin() != BudgetItemOrigin.MANUAL) {
			for (Long takeoffItemId : item.getTakeoffItemIds()) {
				BigDecimal quantity = lineQuantities.get(takeoffItemId);
				if (quantity == null) {
					continue;
				}
				for (FloorShare share : shares.getOrDefault(takeoffItemId, List.of())) {
					weights.merge(share.floorLevel() == null ? GENERAL : share.floorLevel(),
							quantity.multiply(share.share()), BigDecimal::add);
				}
			}
		}
		if (weights.values().stream().allMatch(w -> w.signum() <= 0)) {
			return Map.of(GENERAL, BigDecimal.ONE);
		}
		weights.values().removeIf(w -> w.signum() <= 0);
		return weights;
	}

	static Map<String, BigDecimal> split(BigDecimal amount, Map<String, BigDecimal> weights) {
		BigDecimal sum = weights.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		Map<String, BigDecimal> parts = new HashMap<>();
		weights.forEach((key, weight) -> parts.put(key,
				amount.multiply(weight).divide(sum, 2, RoundingMode.HALF_UP)));
		BigDecimal remainder = amount.subtract(parts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
		if (remainder.signum() != 0) {
			String largest = Collections.max(weights.entrySet(), Map.Entry.comparingByValue()).getKey();
			parts.merge(largest, remainder, BigDecimal::add);
		}
		return parts;
	}

	static Amounts amounts(BigDecimal partial, UnitCostRef cost) {
		BigDecimal breakdown = cost == null ? BigDecimal.ZERO
				: cost.laborCost().add(cost.materialsCost()).add(cost.equipmentCost());
		if (breakdown.signum() == 0) {
			return new Amounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, partial, partial);
		}
		BigDecimal labor = partial.multiply(cost.laborCost()).divide(breakdown, 2, RoundingMode.HALF_UP);
		BigDecimal materials = partial.multiply(cost.materialsCost()).divide(breakdown, 2, RoundingMode.HALF_UP);
		return new Amounts(labor, materials, partial.subtract(labor).subtract(materials), BigDecimal.ZERO, partial);
	}

	@Override
	@Transactional(readOnly = true)
	public BudgetView view(Long budgetId) {
		return view(findBudget(budgetId));
	}

	@Transactional(readOnly = true)
	public BudgetView viewOfTakeoff(Long takeoffId) {
		return view(budgets.findByTakeoffId(takeoffId)
			.orElseThrow(() -> new ResourceNotFoundException("Budget of takeoff", takeoffId)));
	}

	private BudgetView view(Budget budget) {
		TakeoffForBudget takeoff = takeoffForBudget(budget);
		List<BudgetItem> allItems = budget.getChapters().stream().flatMap(c -> c.getItems().stream()).toList();
		Map<Long, UnitCostRef> costs = catalog
			.unitCosts(allItems.stream().map(BudgetItem::getUnitCostId).collect(Collectors.toSet()));
		Map<Long, WorkItemRef> workItems = catalog
			.workItems(costs.values().stream().map(UnitCostRef::workItemId).collect(Collectors.toSet()));
		BigDecimal minProfit = minProfitPercentage();

		List<Alert> alerts = new ArrayList<>();
		completenessAlerts(budget, takeoff, alerts);
		if (!budget.isWithinMargin()) {
			alerts.add(new Alert(AlertLevel.WARNING, "PROFIT_BELOW_MINIMUM", "The profit (" + budget.getProfitPercentage()
					+ " %) is below the minimum of " + minProfit + " % (UC-31)"));
		}
		allItems.stream()
			.filter(i -> i.getOrigin() != BudgetItemOrigin.TAKEOFF && i.getQuantity().signum() == 0)
			.forEach(i -> alerts.add(new Alert(AlertLevel.WARNING, "QUANTITY_REQUIRED",
					"Enter the quantity of " + workItems.get(costs.get(i.getUnitCostId()).workItemId()).name())));

		Set<Long> suggestionsInBudget = allItems.stream()
			.map(BudgetItem::getSuggestionRuleId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		Set<Long> suggestionsExcluded = budget.getExclusions()
			.stream()
			.map(BudgetExclusion::getSuggestionRuleId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		List<PendingSuggestion> pending = suggestions(takeoff.measures()).stream()
			.filter(s -> s.unitCost() == null && !suggestionsInBudget.contains(s.rule().id())
					&& !suggestionsExcluded.contains(s.rule().id()))
			.map(s -> new PendingSuggestion(s.rule().id(), s.rule().description(),
					NormaChapters.display(s.rule().chapterCode()), s.rule().unit(), s.quantity(),
					s.workItem() == null ? "NOT_IN_CATALOG" : "WITHOUT_UNIT_COST"))
			.toList();
		if (!pending.isEmpty()) {
			alerts.add(new Alert(AlertLevel.WARNING, "PENDING_SUGGESTIONS", pending.size()
					+ " suggested work items are not in the catalog or have no unit cost; add them or choose others"));
		}

		Map<Long, TakeoffLine> lines = takeoff.lines().stream().collect(Collectors.toMap(TakeoffLine::takeoffItemId, l -> l));
		Map<Long, String> suggestionNames = catalog.activeBudgetSuggestionRules()
			.stream()
			.collect(Collectors.toMap(BudgetSuggestionRuleRef::id, BudgetSuggestionRuleRef::description));
		List<Exclusion> excluded = budget.getExclusions().stream().map(e -> {
			String description;
			if (e.getTakeoffItemId() != null) {
				TakeoffLine line = lines.get(e.getTakeoffItemId());
				description = line == null ? "Takeoff item " + e.getTakeoffItemId() : line.label();
			}
			else {
				description = suggestionNames.getOrDefault(e.getSuggestionRuleId(), "Suggestion " + e.getSuggestionRuleId());
			}
			return new Exclusion(e.getId(), e.getTakeoffItemId(), e.getSuggestionRuleId(), description, e.getReason(),
					e.getExcludedAt());
		}).toList();

		return new BudgetView(budget.getId(), budget.getTakeoffId(), budget.getVersion(), budget.getGeneratedAt(),
				budget.getOverheadPercentage(), budget.getProfitPercentage(), budget.getVatPercentage(), minProfit,
				budget.getDirectCost(), budget.getOverheadAmount(), budget.getProfitAmount(), budget.getSubtotal(),
				budget.getVatAmount(), budget.getTotal(), budget.isWithinMargin(),
				chapterViews(budget, null, null, costs, workItems), excluded, pending, alerts);
	}

	private static void completenessAlerts(Budget budget, TakeoffForBudget takeoff, List<Alert> alerts) {
		Map<Long, Integer> coverage = new LinkedHashMap<>();
		budget.getChapters()
			.stream()
			.flatMap(c -> c.getItems().stream())
			.flatMap(i -> i.getTakeoffItemIds().stream())
			.forEach(id -> coverage.merge(id, 1, Integer::sum));
		budget.getExclusions()
			.stream()
			.map(BudgetExclusion::getTakeoffItemId)
			.filter(Objects::nonNull)
			.forEach(id -> coverage.merge(id, 1, Integer::sum));
		long missing = takeoff.lines().stream().filter(l -> !coverage.containsKey(l.takeoffItemId())).count();
		long repeated = coverage.values().stream().filter(n -> n > 1).count();
		if (missing > 0) {
			alerts.add(new Alert(AlertLevel.ERROR, "TAKEOFF_ITEMS_MISSING",
					missing + " takeoff items are neither in the budget nor excluded"));
		}
		if (repeated > 0) {
			alerts.add(new Alert(AlertLevel.ERROR, "TAKEOFF_ITEMS_REPEATED", repeated + " takeoff items appear twice"));
		}
	}

	private List<BudgetView.Chapter> chapterViews(Budget budget, BudgetChapter parent, String prefix,
			Map<Long, UnitCostRef> costs, Map<Long, WorkItemRef> workItems) {
		List<BudgetChapter> chapters = budget.getChapters()
			.stream()
			.filter(c -> c.getParent() == parent)
			.sorted(Comparator.comparingInt(BudgetChapter::getSortOrder).thenComparing(BudgetChapter::getId,
					Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
		List<BudgetView.Chapter> views = new ArrayList<>();
		for (int k = 0; k < chapters.size(); k++) {
			BudgetChapter c = chapters.get(k);
			String number = position(prefix, k);
			List<BudgetView.Chapter> children = chapterViews(budget, c, number, costs, workItems);
			List<BudgetView.Item> itemViews = new ArrayList<>();
			for (int i = 0; i < c.getItems().size(); i++) {
				BudgetItem item = c.getItems().get(i);
				UnitCostRef cost = costs.get(item.getUnitCostId());
				WorkItemRef workItem = cost == null ? null : workItems.get(cost.workItemId());
				itemViews.add(new BudgetView.Item(item.getId(), position(number, children.size() + i),
						workItem == null ? null : workItem.id(), workItem == null ? null : workItem.catalogCode(),
						workItem == null ? null : workItem.name(), workItem == null ? null : workItem.unit(),
						item.getQuantity(), item.getAppliedUnitCost(), item.getSubtotal(), item.getOrigin(),
						item.getTakeoffItemIds(), item.getSuggestionRuleId()));
			}
			BigDecimal subtotal = c.itemsSubtotal()
				.add(children.stream().map(BudgetView.Chapter::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add));
			views.add(new BudgetView.Chapter(c.getId(), number, c.getCode(), c.getName(), c.getLevel(),
					c.getSortOrder(), subtotal, itemViews, children));
		}
		return views;
	}

	static String position(String prefix, int index) {
		String own = String.format("%02d", index + 1);
		return prefix == null ? own : prefix + "." + own;
	}

	record Suggestion(BudgetSuggestionRuleRef rule, BigDecimal quantity, WorkItemRef workItem, UnitCostRef unitCost) {
	}

	private List<Suggestion> suggestions(TakeoffMeasures measures) {
		List<BudgetSuggestionRuleRef> rules = catalog.activeBudgetSuggestionRules();
		Map<String, WorkItemRef> workItems = catalog.activeWorkItemsByCatalogCode(
				rules.stream().map(BudgetSuggestionRuleRef::defaultCatalogCode).filter(Objects::nonNull).toList());
		Map<Long, UnitCostRef> costs = catalog
			.currentUnitCosts(workItems.values().stream().map(WorkItemRef::id).collect(Collectors.toSet()));
		Map<String, Long> takeoffRuleIds = catalog.activeTakeoffRules()
			.stream()
			.collect(Collectors.toMap(r -> r.elementClass() + "|" + r.measure(), TakeoffRuleRef::lineRuleId,
					(a, b) -> a));
		return rules.stream().map(rule -> {
			BigDecimal base = switch (rule.source()) {
				case FOOTPRINT_AREA -> measures.footprintArea();
				case BUILT_AREA -> measures.builtArea();
				case FOUNDATION_VOLUME -> measures.foundationVolume();
				case FOOTING_PLAN_AREA -> measures.footingPlanArea();
				case OPENING_PERIMETER -> measures.openingPerimeter();
				case TAKEOFF_RULE -> measures.netQuantityByRule()
					.getOrDefault(takeoffRuleIds.get(rule.sourceElementClass() + "|" + rule.sourceMeasure()),
							BigDecimal.ZERO);
				case MANUAL -> BigDecimal.ZERO;
			};
			WorkItemRef workItem = rule.defaultCatalogCode() == null ? null : workItems.get(rule.defaultCatalogCode());
			UnitCostRef cost = workItem == null ? null : costs.get(workItem.id());
			return new Suggestion(rule, base.multiply(rule.factor()).setScale(4, RoundingMode.HALF_UP), workItem, cost);
		}).toList();
	}

	private final class ChapterTree {

		private final Budget budget;

		private final Map<String, String> names;

		ChapterTree(Budget budget) {
			this.budget = budget;
			Set<String> codes = new HashSet<>();
			catalog.activeTakeoffRules().forEach(r -> codes.addAll(NormaChapters.path(r.budgetChapterCode())));
			catalog.activeBudgetSuggestionRules().forEach(r -> codes.addAll(NormaChapters.path(r.chapterCode())));
			this.names = catalog.itemGroupNames(codes);
		}

		BudgetChapter chapter(String normaCode) {
			BudgetChapter parent = null;
			for (String code : NormaChapters.path(normaCode)) {
				String display = NormaChapters.display(code);
				BudgetChapter current = parent;
				BudgetChapter found = budget.getChapters()
					.stream()
					.filter(c -> c.getParent() == current && c.getCode().equals(display))
					.findFirst()
					.orElse(null);
				parent = found != null ? found : budget.addChapter(current, display, NormaChapters.name(code, names));
			}
			return parent;
		}

		void sortByCode() {
			Map<BudgetChapter, List<BudgetChapter>> siblings = budget.getChapters()
				.stream()
				.collect(Collectors.groupingBy(c -> Optional.ofNullable(c.getParent()).orElse(ROOT),
						LinkedHashMap::new, Collectors.toList()));
			siblings.values().forEach(list -> {
				list.sort(Comparator.comparing(BudgetChapter::getCode, NormaChapters.BY_CODE));
				for (int i = 0; i < list.size(); i++) {
					list.get(i).setSortOrder(i);
				}
			});
		}

	}

	private static final BudgetChapter ROOT = new BudgetChapter();

	private BudgetView saved(Budget budget) {
		budgets.flush();
		return view(budget);
	}

	private BigDecimal minProfitPercentage() {
		return catalog.currentBudgetParameters().map(BudgetParametersRef::minProfitPercentage).orElse(BigDecimal.ZERO);
	}

	private void requireUnitCosts(Collection<Long> workItemIds, Map<Long, UnitCostRef> costs) {
		Set<Long> missing = workItemIds.stream()
			.filter(id -> !costs.containsKey(id))
			.collect(Collectors.toCollection(LinkedHashSet::new));
		if (!missing.isEmpty()) {
			String codes = catalog.workItems(missing)
				.values()
				.stream()
				.map(w -> w.catalogCode() + " " + w.name())
				.collect(Collectors.joining("; "));
			throw new BusinessRuleException("MISSING_UNIT_COSTS",
					"Load the unit cost of these work items before making the budget: " + codes);
		}
	}

	private UnitCostRef requiredCost(Long workItemId) {
		Map<Long, UnitCostRef> costs = catalog.currentUnitCosts(List.of(workItemId));
		requireUnitCosts(List.of(workItemId), costs);
		return costs.get(workItemId);
	}

	private TakeoffForBudget takeoffForBudget(Budget budget) {
		return takeoffs.takeoffForBudget(budget.getTakeoffId()).orElseThrow();
	}

	private Map<Long, TakeoffLine> takeoffLines(Budget budget) {
		return takeoffForBudget(budget).lines()
			.stream()
			.collect(Collectors.toMap(TakeoffLine::takeoffItemId, Function.identity()));
	}

	private Budget findBudget(Long id) {
		return budgets.findById(id).orElseThrow(() -> new ResourceNotFoundException("Budget", id));
	}

	private BudgetChapter findChapter(Long id) {
		return chapters.findById(id).orElseThrow(() -> new ResourceNotFoundException("Budget chapter", id));
	}

	private BudgetItem findItem(Long id) {
		return items.findById(id).orElseThrow(() -> new ResourceNotFoundException("Budget item", id));
	}

	private static BudgetChapter chapterOf(Budget budget, Long chapterId) {
		return budget.getChapters()
			.stream()
			.filter(c -> c.getId().equals(chapterId))
			.findFirst()
			.orElseThrow(() -> new ResourceNotFoundException("Budget chapter", chapterId));
	}

	private static BudgetItem itemOf(Budget budget, Long itemId) {
		return budget.getChapters()
			.stream()
			.flatMap(c -> c.getItems().stream())
			.filter(i -> i.getId().equals(itemId))
			.findFirst()
			.orElseThrow(() -> new ResourceNotFoundException("Budget item", itemId));
	}

}
