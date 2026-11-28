package com.ainnovaq.metrado.budget.web;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.budget.BudgetFloorSummary;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.budget.domain.BudgetService;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BudgetController {

	record PercentagesRequest(@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal overheadPercentage,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal profitPercentage) {
	}

	record ChapterRequest(Long parentId, @NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 255) String name,
			@PositiveOrZero Integer sortOrder) {
	}

	record MoveRequest(@NotNull Long chapterId, @NotNull @PositiveOrZero Integer position) {
	}

	record MergeRequest(@NotEmpty @Size(min = 2) List<Long> itemIds) {
	}

	record QuantityRequest(@NotNull @DecimalMin("0") BigDecimal quantity) {
	}

	record ManualItemRequest(@NotNull Long chapterId, @NotNull Long workItemId,
			@NotNull @DecimalMin("0") BigDecimal quantity, @PositiveOrZero Integer position) {
	}

	record ExclusionRequest(@NotBlank @Size(max = 500) String reason) {
	}

	private final BudgetService budgets;

	BudgetController(BudgetService budgets) {
		this.budgets = budgets;
	}

	@PostMapping("/api/takeoffs/{id}/budget")
	ResponseEntity<BudgetView> generate(@PathVariable Long id) {
		return ResponseEntity.status(HttpStatus.CREATED).body(budgets.generate(id));
	}

	@GetMapping("/api/takeoffs/{id}/budget")
	BudgetView ofTakeoff(@PathVariable Long id) {
		return budgets.viewOfTakeoff(id);
	}

	@GetMapping("/api/budgets/{id}")
	BudgetView get(@PathVariable Long id) {
		return budgets.view(id);
	}

	@GetMapping("/api/budgets/{id}/summary")
	BudgetFloorSummary summary(@PathVariable Long id, @RequestParam(defaultValue = "floor") String by) {
		if (!"floor".equals(by)) {
			throw new BusinessRuleException("UNKNOWN_SUMMARY", "The budget can be summarized by floor");
		}
		return budgets.summaryByFloor(id);
	}

	@DeleteMapping("/api/budgets/{id}")
	ResponseEntity<Void> delete(@PathVariable Long id) {
		budgets.delete(id);
		return ResponseEntity.noContent().build();
	}

	@PutMapping("/api/budgets/{id}/percentages")
	BudgetView percentages(@PathVariable Long id, @Valid @RequestBody PercentagesRequest request) {
		return budgets.changePercentages(id, request.overheadPercentage(), request.profitPercentage());
	}

	@PostMapping("/api/budgets/{id}/chapters")
	BudgetView addChapter(@PathVariable Long id, @Valid @RequestBody ChapterRequest request) {
		return budgets.addChapter(id, request.parentId(), request.code(), request.name());
	}

	@PutMapping("/api/budget-chapters/{id}")
	BudgetView updateChapter(@PathVariable Long id, @Valid @RequestBody ChapterRequest request) {
		return budgets.updateChapter(id, request.code(), request.name(), request.parentId(), request.sortOrder());
	}

	@DeleteMapping("/api/budget-chapters/{id}")
	BudgetView deleteChapter(@PathVariable Long id) {
		return budgets.deleteChapter(id);
	}

	@PutMapping("/api/budget-items/{id}/position")
	BudgetView move(@PathVariable Long id, @Valid @RequestBody MoveRequest request) {
		return budgets.moveItem(id, request.chapterId(), request.position());
	}

	@PostMapping("/api/budgets/{id}/merge")
	BudgetView merge(@PathVariable Long id, @Valid @RequestBody MergeRequest request) {
		return budgets.merge(id, request.itemIds());
	}

	@PostMapping("/api/budget-items/{id}/split")
	BudgetView split(@PathVariable Long id) {
		return budgets.split(id);
	}

	@PutMapping("/api/budget-items/{id}/quantity")
	BudgetView quantity(@PathVariable Long id, @Valid @RequestBody QuantityRequest request) {
		return budgets.changeQuantity(id, request.quantity());
	}

	@PostMapping("/api/budgets/{id}/items")
	BudgetView addManual(@PathVariable Long id, @Valid @RequestBody ManualItemRequest request) {
		return budgets.addManualItem(id, request.chapterId(), request.workItemId(), request.quantity(),
				request.position());
	}

	@DeleteMapping("/api/budget-items/{id}")
	BudgetView deleteManual(@PathVariable Long id) {
		return budgets.deleteManualItem(id);
	}

	@PostMapping("/api/budget-items/{id}/exclude")
	BudgetView exclude(@PathVariable Long id, @Valid @RequestBody ExclusionRequest request) {
		return budgets.exclude(id, request.reason());
	}

	@PostMapping("/api/budgets/{id}/pending-suggestions/{ruleId}/discard")
	BudgetView discard(@PathVariable Long id, @PathVariable Long ruleId, @Valid @RequestBody ExclusionRequest request) {
		return budgets.discardSuggestion(id, ruleId, request.reason());
	}

	@DeleteMapping("/api/budget-exclusions/{id}")
	BudgetView restore(@PathVariable Long id) {
		return budgets.restore(id);
	}

}
