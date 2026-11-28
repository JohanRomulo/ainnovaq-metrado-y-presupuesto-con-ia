package com.ainnovaq.metrado.catalog;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface CatalogLookup {

	record WorkItemRef(Long id, String catalogCode, String name, String unit, boolean active) {

		public boolean fits(TakeoffRuleRef rule) {
			return active && catalogCode != null && catalogCode.startsWith(rule.itemGroupCode() + ".")
					&& unit.equalsIgnoreCase(rule.unit());
		}

	}

	record TakeoffRuleRef(Long id, Long elementTypeId, Long lineRuleId, String elementClass, String measure,
			TakeoffFormula formula, String itemGroupCode, String unit, String defaultCatalogCode, BigDecimal ratio,
			String chapterCode) {

		public String budgetChapterCode() {
			return chapterCode != null ? chapterCode : itemGroupCode;
		}

	}

	record ElementTypeRef(Long id, String code, String elementClass, String name, boolean isDefault) {
	}

	record BudgetSuggestionRuleRef(Long id, String description, BudgetSuggestionSource source,
			String sourceElementClass, String sourceMeasure, BigDecimal factor, String chapterCode, String unit,
			String defaultCatalogCode) {
	}

	record UnitCostRef(Long id, Long workItemId, BigDecimal totalCost, BigDecimal laborCost, BigDecimal materialsCost,
			BigDecimal equipmentCost) {

		public UnitCostRef(Long id, Long workItemId, BigDecimal totalCost) {
			this(id, workItemId, totalCost, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
		}

	}

	record BudgetParametersRef(Long id, BigDecimal wastePercentage, BigDecimal overheadPercentage,
			BigDecimal profitPercentage, BigDecimal vatPercentage, BigDecimal minProfitPercentage) {
	}

	record LayerBlockMappingRef(Long id, String name, String elementType, String appliesTo) {
	}

	record ValidationRuleRef(Long id, String description, ValidationField evaluatedField, RuleOperator operator,
			BigDecimal minValue, BigDecimal maxValue, String expectedUnit, String applicableElement,
			String applicableProjectType, AlertLevel alertLevel, String standardReference, Long workItemId,
			String measure, String denominatorElement, String denominatorMeasure) {
	}

	List<TakeoffRuleRef> activeTakeoffRules();

	List<ElementTypeRef> elementTypes();

	Optional<TakeoffRuleRef> takeoffRule(Long id);

	Map<Long, WorkItemRef> workItems(Collection<Long> ids);

	Map<String, WorkItemRef> activeWorkItemsByCatalogCode(Collection<String> catalogCodes);

	List<LayerBlockMappingRef> layerBlockMappings();

	List<BudgetSuggestionRuleRef> activeBudgetSuggestionRules();

	List<ValidationRuleRef> validationRules();

	Map<Long, UnitCostRef> currentUnitCosts(Collection<Long> workItemIds);

	Map<Long, UnitCostRef> unitCosts(Collection<Long> unitCostIds);

	Optional<BudgetParametersRef> currentBudgetParameters();

	Map<String, String> itemGroupNames(Collection<String> codes);

	BigDecimal currentWastePercentage();

}
