package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.CatalogCodes;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WorkItemService {

	static final BigDecimal BREAKDOWN_TOLERANCE = new BigDecimal("0.05");

	public record WorkItemSummary(WorkItem item, UnitCost currentCost) {
	}

	private final ItemGroupRepository groups;

	private final WorkItemRepository items;

	private final UnitCostRepository costs;

	public WorkItemService(ItemGroupRepository groups, WorkItemRepository items, UnitCostRepository costs) {
		this.groups = groups;
		this.items = items;
		this.costs = costs;
	}

	@Transactional(readOnly = true)
	public List<ItemGroup> groups() {
		return groups.findAll()
			.stream()
			.sorted(Comparator.comparing(ItemGroup::getCode, CatalogCodes.BY_CODE))
			.toList();
	}

	@Transactional(readOnly = true)
	public ItemGroup group(Long id) {
		return groups.findById(id).orElseThrow(() -> new ResourceNotFoundException("Item group", id));
	}

	public ItemGroup createGroup(String code, String name) {
		requireValidCode(code);
		if (groups.existsByCode(code)) {
			throw new BusinessRuleException("GROUP_CODE_IN_USE", "Another group has the code " + code);
		}
		ItemGroup parent = CatalogCodes.parent(code)
			.map(p -> groups.findByCode(p)
				.orElseThrow(() -> new BusinessRuleException("PARENT_GROUP_NOT_FOUND",
						"Create the group " + p + " first")))
			.orElse(null);
		return groups.save(new ItemGroup(code, name, parent));
	}

	public ItemGroup renameGroup(Long id, String name) {
		ItemGroup group = group(id);
		group.rename(name);
		return group;
	}

	public void deleteGroup(Long id) {
		ItemGroup group = group(id);
		if (groups.existsByParentGroupId(id) || items.existsByGroupId(id)) {
			throw new BusinessRuleException("GROUP_NOT_EMPTY", "The group has groups or work items");
		}
		groups.delete(group);
	}

	@Transactional(readOnly = true)
	public Page<WorkItemSummary> search(String text, String groupCode, Boolean active, Pageable pageable) {
		Page<WorkItem> page = items.search(text == null ? "" : text.trim(), groupCode == null ? "" : groupCode.trim(),
				active, pageable);
		Map<Long, UnitCost> current = currentCosts(page.getContent());
		return page.map(w -> new WorkItemSummary(w, current.get(w.getId())));
	}

	@Transactional(readOnly = true)
	public WorkItemSummary summary(Long id) {
		WorkItem item = item(id);
		return new WorkItemSummary(item, currentCosts(List.of(item)).get(id));
	}

	@Transactional(readOnly = true)
	public WorkItem item(Long id) {
		return items.findWithGroupById(id).orElseThrow(() -> new ResourceNotFoundException("Work item", id));
	}

	public WorkItem create(Long groupId, String internalCode, String catalogCode, String name, String unit) {
		ItemGroup group = group(groupId);
		String catalog = blankToNull(catalogCode);
		String internal = blankToNull(internalCode) != null ? internalCode.trim() : catalog;
		if (internal == null) {
			throw new BusinessRuleException("CODE_REQUIRED", "Enter the internal code or the catalog code");
		}
		requireCatalogCode(catalog, group, null);
		if (items.existsByInternalCode(internal)) {
			throw internalCodeInUse(internal);
		}
		return items.save(new WorkItem(group, internal, catalog, name, unit));
	}

	@Transactional(readOnly = true)
	public List<WorkItem> similar(String name, String unit, Long exceptId) {
		if (name == null || name.isBlank() || unit == null || unit.isBlank()) {
			return List.of();
		}
		String key = comparableName(name);
		return items.findByUnitIgnoreCaseOrderByIdAsc(unit.trim())
			.stream()
			.filter(w -> !w.getId().equals(exceptId) && comparableName(w.getName()).equals(key))
			.toList();
	}

	static String comparableName(String name) {
		return Normalizer.normalize(name, Normalizer.Form.NFKD)
			.replaceAll("\\p{M}", "")
			.replaceAll("[^\\p{Alnum}]+", " ")
			.toUpperCase(Locale.ROOT)
			.strip();
	}

	public WorkItem update(Long id, Long groupId, String internalCode, String catalogCode, String name, String unit) {
		WorkItem item = item(id);
		ItemGroup group = group(groupId);
		String catalog = blankToNull(catalogCode);
		requireCatalogCode(catalog, group, id);
		String internal = blankToNull(internalCode);
		if (internal != null && !internal.equals(item.getInternalCode())) {
			if (items.existsByInternalCodeAndIdNot(internal, id)) {
				throw internalCodeInUse(internal);
			}
			item.changeInternalCode(internal);
		}
		item.update(group, catalog, name, unit);
		return item;
	}

	public WorkItem activate(Long id) {
		WorkItem item = item(id);
		if (item.getCatalogCode() != null && items.existsByCatalogCodeAndActiveTrueAndIdNot(item.getCatalogCode(), id)) {
			throw catalogCodeInUse(item.getCatalogCode());
		}
		item.activate();
		return item;
	}

	public WorkItem deactivate(Long id) {
		WorkItem item = item(id);
		item.deactivate();
		return item;
	}

	@Transactional(readOnly = true)
	public List<UnitCost> costs(Long workItemId) {
		item(workItemId);
		return costs.findByWorkItemIdOrderByDateDescIdDesc(workItemId);
	}

	public UnitCost addCost(Long workItemId, LocalDate date, String source, BigDecimal laborCost,
			BigDecimal materialsCost, BigDecimal equipmentCost, BigDecimal totalCost) {
		WorkItem item = item(workItemId);
		BigDecimal sum = laborCost.add(materialsCost).add(equipmentCost);
		if (totalCost != null && totalCost.subtract(sum).abs().compareTo(BREAKDOWN_TOLERANCE) > 0) {
			throw new BusinessRuleException("COST_BREAKDOWN_MISMATCH",
					"Labor + materials + equipment (" + sum + ") does not match the unit cost (" + totalCost + ")");
		}
		return costs.save(new UnitCost(item.getId(), item.getCatalogCode(), date, blankToNull(source), laborCost,
				materialsCost, equipmentCost, totalCost != null ? totalCost : sum));
	}

	private Map<Long, UnitCost> currentCosts(List<WorkItem> list) {
		if (list.isEmpty()) {
			return Map.of();
		}
		return costs.findCurrent(list.stream().map(WorkItem::getId).toList())
			.stream()
			.collect(Collectors.toMap(UnitCost::getWorkItemId, Function.identity()));
	}

	private void requireCatalogCode(String catalogCode, ItemGroup group, Long itemId) {
		if (catalogCode == null) {
			return;
		}
		requireValidCode(catalogCode);
		if (!catalogCode.startsWith(group.getCode() + ".")) {
			throw new BusinessRuleException("CATALOG_CODE_OUTSIDE_GROUP",
					"The catalog code " + catalogCode + " is not under the group " + group.getCode());
		}
		if (items.existsByCatalogCodeAndActiveTrueAndIdNot(catalogCode, itemId == null ? -1L : itemId)) {
			throw catalogCodeInUse(catalogCode);
		}
	}

	static void requireValidCode(String code) {
		if (!CatalogCodes.isValid(code)) {
			throw new BusinessRuleException("INVALID_CATALOG_CODE",
					"'" + code + "' is not a catalog code like OE.2.3.7 (family and numbers)");
		}
	}

	private static BusinessRuleException internalCodeInUse(String code) {
		return new BusinessRuleException("INTERNAL_CODE_IN_USE", "Another work item has the internal code " + code);
	}

	private static BusinessRuleException catalogCodeInUse(String code) {
		return new BusinessRuleException("CATALOG_CODE_IN_USE", "Another active work item has the catalog code " + code);
	}

	static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

}
