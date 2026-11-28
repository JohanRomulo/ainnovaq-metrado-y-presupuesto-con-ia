package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.BudgetSuggestionSource;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.catalog.RuleOperator;
import com.ainnovaq.metrado.catalog.ValidationField;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CatalogRuleService {

	public record SuggestionRuleSpec(String description, BudgetSuggestionSource source, String sourceElementClass,
			String sourceMeasure, BigDecimal factor, String chapterCode, String unit, String defaultCatalogCode,
			int sortOrder) {
	}

	private final TakeoffRuleRepository takeoffRules;

	private final BudgetSuggestionRuleRepository suggestionRules;

	private final ValidationRuleRepository validationRules;

	private final WorkItemRepository items;

	private final ElementTypeRepository elementTypes;

	public CatalogRuleService(TakeoffRuleRepository takeoffRules, BudgetSuggestionRuleRepository suggestionRules,
			ValidationRuleRepository validationRules, WorkItemRepository items, ElementTypeRepository elementTypes) {
		this.elementTypes = elementTypes;
		this.takeoffRules = takeoffRules;
		this.suggestionRules = suggestionRules;
		this.validationRules = validationRules;
		this.items = items;
	}

	@Transactional(readOnly = true)
	public Map<String, WorkItem> activeItemsByCode(Collection<String> codes) {
		return codes.stream()
			.filter(Objects::nonNull)
			.distinct()
			.map(items::findFirstByCatalogCodeAndActiveTrueOrderByIdAsc)
			.flatMap(Optional::stream)
			.collect(Collectors.toMap(WorkItem::getCatalogCode, Function.identity()));
	}

	@Transactional(readOnly = true)
	public List<TakeoffRule> takeoffRules() {
		return takeoffRules.findAllByOrderBySortOrderAscIdAsc();
	}

	@Transactional(readOnly = true)
	public TakeoffRule takeoffRule(Long id) {
		return takeoffRules.findById(id).orElseThrow(() -> new ResourceNotFoundException("Takeoff rule", id));
	}

	public TakeoffRule chooseDefaultItem(Long id, String defaultCatalogCode) {
		TakeoffRule rule = takeoffRule(id);
		String code = WorkItemService.blankToNull(defaultCatalogCode);
		if (code == null) {
			throw new BusinessRuleException("DEFAULT_ITEM_REQUIRED", "Choose the work item of the measure");
		}
		requireDefaultItem(code, rule.getItemGroupCode(), rule.getUnit(), "DEFAULT_ITEM_OUTSIDE_GROUP");
		if (items.findFirstByCatalogCodeAndActiveTrueOrderByIdAsc(code).isEmpty()) {
			throw new BusinessRuleException("DEFAULT_ITEM_NOT_IN_CATALOG", "The work item " + code
					+ " is not in the catalog");
		}
		rule.chooseDefaultItem(code);
		return rule;
	}

	@Transactional(readOnly = true)
	public List<ElementType> elementTypes() {
		return elementTypes.findAllByOrderByElementClassAscSortOrderAscIdAsc();
	}

	@Transactional(readOnly = true)
	public List<BudgetSuggestionRule> suggestionRules() {
		return suggestionRules.findAllByOrderBySortOrderAscIdAsc();
	}

	@Transactional(readOnly = true)
	public BudgetSuggestionRule suggestionRule(Long id) {
		return suggestionRules.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("Budget suggestion rule", id));
	}

	public BudgetSuggestionRule createSuggestionRule(SuggestionRuleSpec spec) {
		SuggestionRuleSpec s = validate(spec);
		return suggestionRules.save(new BudgetSuggestionRule(s.description(), s.source(), s.sourceElementClass(),
				s.sourceMeasure(), s.factor(), s.chapterCode(), s.unit(), s.defaultCatalogCode(), s.sortOrder()));
	}

	public BudgetSuggestionRule updateSuggestionRule(Long id, SuggestionRuleSpec spec) {
		BudgetSuggestionRule rule = suggestionRule(id);
		SuggestionRuleSpec s = validate(spec);
		rule.update(s.description(), s.source(), s.sourceElementClass(), s.sourceMeasure(), s.factor(),
				s.chapterCode(), s.unit(), s.defaultCatalogCode(), s.sortOrder());
		return rule;
	}

	public BudgetSuggestionRule setSuggestionRuleActive(Long id, boolean active) {
		BudgetSuggestionRule rule = suggestionRule(id);
		rule.setActive(active);
		return rule;
	}

	private SuggestionRuleSpec validate(SuggestionRuleSpec spec) {
		String sourceClass = null;
		String sourceMeasure = null;
		if (spec.source() == BudgetSuggestionSource.TAKEOFF_RULE) {
			sourceClass = WorkItemService.blankToNull(spec.sourceElementClass());
			sourceMeasure = WorkItemService.blankToNull(spec.sourceMeasure());
			if (sourceClass == null || sourceMeasure == null
					|| !takeoffRules.existsByElementTypeElementClassAndMeasure(sourceClass, sourceMeasure)) {
				throw new BusinessRuleException("SOURCE_RULE_NOT_FOUND",
						"Choose the takeoff rule (element class and measure) the quantity comes from");
			}
		}
		if (spec.factor().signum() <= 0) {
			throw new BusinessRuleException("INVALID_FACTOR", "The factor must be greater than zero");
		}
		WorkItemService.requireValidCode(spec.chapterCode());
		String unit = unit(spec.unit());
		String defaultCode = WorkItemService.blankToNull(spec.defaultCatalogCode());
		requireDefaultItem(defaultCode, spec.chapterCode(), unit, "DEFAULT_ITEM_OUTSIDE_CHAPTER");
		return new SuggestionRuleSpec(spec.description().trim(), spec.source(), sourceClass, sourceMeasure,
				spec.factor(), spec.chapterCode(), unit, defaultCode, spec.sortOrder());
	}

	@Transactional(readOnly = true)
	public List<ValidationRule> validationRules() {
		return validationRules.findAllByOrderByIdAsc();
	}

	@Transactional(readOnly = true)
	public ValidationRule validationRule(Long id) {
		return validationRules.findById(id).orElseThrow(() -> new ResourceNotFoundException("Validation rule", id));
	}

	public ValidationRule createValidationRule(ValidationRule.Spec spec) {
		return validationRules.save(new ValidationRule(validate(spec)));
	}

	public ValidationRule updateValidationRule(Long id, ValidationRule.Spec spec) {
		ValidationRule rule = validationRule(id);
		rule.update(validate(spec));
		return rule;
	}

	public void deleteValidationRule(Long id) {
		validationRules.delete(validationRule(id));
	}

	private ValidationRule.Spec validate(ValidationRule.Spec spec) {
		BigDecimal min = spec.minValue();
		BigDecimal max = spec.maxValue();
		boolean bounds = switch (spec.operator()) {
			case GREATER_OR_EQUAL, EQUAL_TO -> min != null;
			case LESS_OR_EQUAL -> max != null;
			case BETWEEN -> min != null && max != null && min.compareTo(max) <= 0;
		};
		if (!bounds) {
			throw new BusinessRuleException("INVALID_RULE_BOUNDS", boundsMessage(spec.operator()));
		}
		if (spec.operator() == RuleOperator.LESS_OR_EQUAL) {
			min = null;
		}
		else if (spec.operator() != RuleOperator.BETWEEN) {
			max = null;
		}
		String element = WorkItemService.blankToNull(spec.applicableElement());
		if (element != null && !ElementClasses.ALL.contains(element)) {
			throw LayerBlockMappingService.invalidElementClass(element);
		}
		if (spec.workItemId() != null && !items.existsById(spec.workItemId())) {
			throw new BusinessRuleException("WORK_ITEM_NOT_FOUND", "Work item " + spec.workItemId() + " not found");
		}
		String unit = WorkItemService.blankToNull(spec.expectedUnit());
		String measure = null;
		String denominatorElement = null;
		String denominatorMeasure = null;
		if (spec.evaluatedField().comparesMeasures()) {
			measure = WorkItemService.blankToNull(spec.measure());
			requireMeasure(element, measure);
			if (spec.evaluatedField() == ValidationField.ITEM_RATIO) {
				denominatorElement = WorkItemService.blankToNull(spec.denominatorElement());
				denominatorMeasure = WorkItemService.blankToNull(spec.denominatorMeasure());
				requireMeasure(denominatorElement, denominatorMeasure);
			}
		}
		return new ValidationRule.Spec(spec.description().trim(), spec.evaluatedField(), spec.operator(), min, max,
				unit == null ? null : unit.toUpperCase(Locale.ROOT), element, spec.applicableProjectType(),
				spec.alertLevel(), WorkItemService.blankToNull(spec.standardReference()), spec.workItemId(), measure,
				denominatorElement, denominatorMeasure);
	}

	private void requireMeasure(String elementClass, String measure) {
		boolean exists = measure != null && (elementClass == null ? takeoffRules.existsByMeasure(measure)
				: takeoffRules.existsByElementTypeElementClassAndMeasure(elementClass, measure));
		if (!exists) {
			throw new BusinessRuleException("MEASURE_NOT_FOUND", "Choose a measure of the takeoff ("
					+ (elementClass == null ? "any class" : elementClass) + ")");
		}
	}

	private static String boundsMessage(RuleOperator operator) {
		return switch (operator) {
			case GREATER_OR_EQUAL, EQUAL_TO -> "Enter the minimum value";
			case LESS_OR_EQUAL -> "Enter the maximum value";
			case BETWEEN -> "Enter the minimum and maximum values, the minimum not above the maximum";
		};
	}

	private void requireDefaultItem(String code, String groupCode, String unit, String outsideCode) {
		if (code == null) {
			return;
		}
		WorkItemService.requireValidCode(code);
		if (!code.startsWith(groupCode + ".")) {
			throw new BusinessRuleException(outsideCode, "The default item " + code + " is not under " + groupCode);
		}
		items.findFirstByCatalogCodeAndActiveTrueOrderByIdAsc(code)
			.filter(w -> !w.getUnit().equalsIgnoreCase(unit))
			.ifPresent(w -> {
				throw new BusinessRuleException("DEFAULT_ITEM_UNIT_MISMATCH",
						"The default item " + code + " is measured in " + w.getUnit() + ", not in " + unit);
			});
	}

	private static String unit(String unit) {
		return unit.trim().toUpperCase(Locale.ROOT);
	}

}
