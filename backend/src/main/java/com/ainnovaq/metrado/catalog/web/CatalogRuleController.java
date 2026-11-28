package com.ainnovaq.metrado.catalog.web;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.BudgetSuggestionSource;
import com.ainnovaq.metrado.catalog.RuleOperator;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.catalog.ValidationField;
import com.ainnovaq.metrado.catalog.domain.BudgetSuggestionRule;
import com.ainnovaq.metrado.catalog.domain.CatalogRuleService;
import com.ainnovaq.metrado.catalog.domain.CatalogRuleService.SuggestionRuleSpec;
import com.ainnovaq.metrado.catalog.domain.ElementType;
import com.ainnovaq.metrado.catalog.domain.TakeoffRule;
import com.ainnovaq.metrado.catalog.domain.ValidationRule;
import com.ainnovaq.metrado.catalog.domain.WorkItem;
import com.ainnovaq.metrado.projects.ProjectType;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalog")
class CatalogRuleController {

	record DefaultWorkItem(Long id, String name, String unit) {

		static DefaultWorkItem of(WorkItem w) {
			return w == null ? null : new DefaultWorkItem(w.getId(), w.getName(), w.getUnit());
		}

	}

	record TakeoffRuleRequest(@NotBlank @Size(max = 30) String defaultCatalogCode) {
	}

	record ElementTypeResponse(Long id, String code, String elementClass, String name, boolean isDefault,
			int sortOrder) {

		static ElementTypeResponse of(ElementType t) {
			return new ElementTypeResponse(t.getId(), t.getCode(), t.getElementClass(), t.getName(), t.isDefault(),
					t.getSortOrder());
		}

	}

	record TakeoffRuleResponse(Long id, Long elementTypeId, String elementClass, String measure,
			TakeoffFormula formula, String itemGroupCode, String unit, String defaultCatalogCode,
			DefaultWorkItem defaultWorkItem, BigDecimal ratio, String chapterCode, int sortOrder, boolean active) {

		static TakeoffRuleResponse of(TakeoffRule r, Map<String, WorkItem> items) {
			return new TakeoffRuleResponse(r.getId(), r.getElementType().getId(), r.getElementClass(), r.getMeasure(),
					r.getFormula(),
					r.getItemGroupCode(), r.getUnit(), r.getDefaultCatalogCode(),
					DefaultWorkItem.of(items.get(r.getDefaultCatalogCode())), r.getRatio(), r.getChapterCode(),
					r.getSortOrder(), r.isActive());
		}

	}

	record SuggestionRuleRequest(@NotBlank @Size(max = 150) String description,
			@NotNull BudgetSuggestionSource source, String sourceElementClass, @Size(max = 100) String sourceMeasure,
			@NotNull BigDecimal factor, @NotBlank @Size(max = 30) String chapterCode,
			@NotBlank @Size(max = 20) String unit, @Size(max = 30) String defaultCatalogCode, int sortOrder) {

		SuggestionRuleSpec spec() {
			return new SuggestionRuleSpec(description, source, sourceElementClass, sourceMeasure, factor, chapterCode,
					unit, defaultCatalogCode, sortOrder);
		}

	}

	record SuggestionRuleResponse(Long id, String description, BudgetSuggestionSource source,
			String sourceElementClass, String sourceMeasure, BigDecimal factor, String chapterCode, String unit,
			String defaultCatalogCode, DefaultWorkItem defaultWorkItem, int sortOrder, boolean active) {

		static SuggestionRuleResponse of(BudgetSuggestionRule r, Map<String, WorkItem> items) {
			return new SuggestionRuleResponse(r.getId(), r.getDescription(), r.getSource(), r.getSourceElementClass(),
					r.getSourceMeasure(), r.getFactor(), r.getChapterCode(), r.getUnit(), r.getDefaultCatalogCode(),
					DefaultWorkItem.of(items.get(r.getDefaultCatalogCode())), r.getSortOrder(), r.isActive());
		}

	}

	record ValidationRuleRequest(@NotBlank String description, @NotNull ValidationField evaluatedField,
			@NotNull RuleOperator operator, BigDecimal minValue, BigDecimal maxValue,
			@Size(max = 20) String expectedUnit, String applicableElement, ProjectType applicableProjectType,
			@NotNull AlertLevel alertLevel, @Size(max = 150) String standardReference, Long workItemId,
			@Size(max = 100) String measure, String denominatorElement, @Size(max = 100) String denominatorMeasure) {

		ValidationRule.Spec spec() {
			return new ValidationRule.Spec(description, evaluatedField, operator, minValue, maxValue, expectedUnit,
					applicableElement, applicableProjectType, alertLevel, standardReference, workItemId, measure,
					denominatorElement, denominatorMeasure);
		}

	}

	record ValidationRuleResponse(Long id, String description, ValidationField evaluatedField, RuleOperator operator,
			BigDecimal minValue, BigDecimal maxValue, String expectedUnit, String applicableElement,
			ProjectType applicableProjectType, AlertLevel alertLevel, String standardReference, Long workItemId,
			String measure, String denominatorElement, String denominatorMeasure) {

		static ValidationRuleResponse of(ValidationRule r) {
			return new ValidationRuleResponse(r.getId(), r.getDescription(), r.getEvaluatedField(), r.getOperator(),
					r.getMinValue(), r.getMaxValue(), r.getExpectedUnit(), r.getApplicableElement(),
					r.getApplicableProjectType(), r.getAlertLevel(), r.getStandardReference(), r.getWorkItemId(),
					r.getMeasure(), r.getDenominatorElement(), r.getDenominatorMeasure());
		}

	}

	private final CatalogRuleService rules;

	CatalogRuleController(CatalogRuleService rules) {
		this.rules = rules;
	}

	@GetMapping("/takeoff-rules")
	List<TakeoffRuleResponse> takeoffRules() {
		List<TakeoffRule> list = rules.takeoffRules();
		Map<String, WorkItem> items = rules.activeItemsByCode(list.stream().map(TakeoffRule::getDefaultCatalogCode)
			.toList());
		return list.stream().map(r -> TakeoffRuleResponse.of(r, items)).toList();
	}

	@GetMapping("/takeoff-rules/{id}")
	TakeoffRuleResponse takeoffRule(@PathVariable Long id) {
		return takeoffResponse(rules.takeoffRule(id));
	}

	@PutMapping("/takeoff-rules/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	TakeoffRuleResponse updateTakeoffRule(@PathVariable Long id, @Valid @RequestBody TakeoffRuleRequest request) {
		return takeoffResponse(rules.chooseDefaultItem(id, request.defaultCatalogCode()));
	}

	@GetMapping("/element-types")
	List<ElementTypeResponse> elementTypes() {
		return rules.elementTypes().stream().map(ElementTypeResponse::of).toList();
	}

	private TakeoffRuleResponse takeoffResponse(TakeoffRule rule) {
		return TakeoffRuleResponse.of(rule, rules.activeItemsByCode(Stream.of(rule.getDefaultCatalogCode()).toList()));
	}

	@GetMapping("/budget-suggestion-rules")
	List<SuggestionRuleResponse> suggestionRules() {
		List<BudgetSuggestionRule> list = rules.suggestionRules();
		Map<String, WorkItem> items = rules
			.activeItemsByCode(list.stream().map(BudgetSuggestionRule::getDefaultCatalogCode).toList());
		return list.stream().map(r -> SuggestionRuleResponse.of(r, items)).toList();
	}

	@GetMapping("/budget-suggestion-rules/{id}")
	SuggestionRuleResponse suggestionRule(@PathVariable Long id) {
		return suggestionResponse(rules.suggestionRule(id));
	}

	@PostMapping("/budget-suggestion-rules")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<SuggestionRuleResponse> createSuggestionRule(@Valid @RequestBody SuggestionRuleRequest request) {
		BudgetSuggestionRule rule = rules.createSuggestionRule(request.spec());
		return ResponseEntity.created(URI.create("/api/catalog/budget-suggestion-rules/" + rule.getId()))
			.body(suggestionResponse(rule));
	}

	@PutMapping("/budget-suggestion-rules/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	SuggestionRuleResponse updateSuggestionRule(@PathVariable Long id,
			@Valid @RequestBody SuggestionRuleRequest request) {
		return suggestionResponse(rules.updateSuggestionRule(id, request.spec()));
	}

	@PostMapping("/budget-suggestion-rules/{id}/deactivate")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	SuggestionRuleResponse deactivateSuggestionRule(@PathVariable Long id) {
		return suggestionResponse(rules.setSuggestionRuleActive(id, false));
	}

	@PostMapping("/budget-suggestion-rules/{id}/activate")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	SuggestionRuleResponse activateSuggestionRule(@PathVariable Long id) {
		return suggestionResponse(rules.setSuggestionRuleActive(id, true));
	}

	private SuggestionRuleResponse suggestionResponse(BudgetSuggestionRule rule) {
		return SuggestionRuleResponse.of(rule,
				rules.activeItemsByCode(Stream.of(rule.getDefaultCatalogCode()).toList()));
	}

	@GetMapping("/validation-rules")
	List<ValidationRuleResponse> validationRules() {
		return rules.validationRules().stream().map(ValidationRuleResponse::of).toList();
	}

	@GetMapping("/validation-rules/{id}")
	ValidationRuleResponse validationRule(@PathVariable Long id) {
		return ValidationRuleResponse.of(rules.validationRule(id));
	}

	@PostMapping("/validation-rules")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<ValidationRuleResponse> createValidationRule(@Valid @RequestBody ValidationRuleRequest request) {
		ValidationRule rule = rules.createValidationRule(request.spec());
		return ResponseEntity.created(URI.create("/api/catalog/validation-rules/" + rule.getId()))
			.body(ValidationRuleResponse.of(rule));
	}

	@PutMapping("/validation-rules/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ValidationRuleResponse updateValidationRule(@PathVariable Long id,
			@Valid @RequestBody ValidationRuleRequest request) {
		return ValidationRuleResponse.of(rules.updateValidationRule(id, request.spec()));
	}

	@DeleteMapping("/validation-rules/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<Void> deleteValidationRule(@PathVariable Long id) {
		rules.deleteValidationRule(id);
		return ResponseEntity.noContent().build();
	}

}
