package com.ainnovaq.metrado.takeoff.web;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService.Adjust;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService.CorrectionResult;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService.Corrections;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService.FrequentCorrection;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService.NewLine;
import com.ainnovaq.metrado.takeoff.domain.TakeoffCorrectionService.NewSupportRow;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TakeoffCorrectionController {

	record AdjustRequest(@NotNull @Size(min = 1, max = 5000) List<@NotNull Long> elementIds,
			@NotNull Long takeoffRuleId, Boolean excluded, @Size(max = 50) List<@NotNull Integer> sides, Integer faces,
			@DecimalMin(value = "0", inclusive = false) BigDecimal ratio, Boolean reset) {
	}

	record RemoveRequest(@NotNull Boolean removed) {
	}

	record SupportRowRequest(Long takeoffRuleId, Long addedTakeoffLineId, Long workItemId,
			@NotBlank @Size(max = 200) String description, @NotNull @Min(1) @Max(999) Integer times,
			@DecimalMin(value = "0", inclusive = false) BigDecimal length,
			@DecimalMin(value = "0", inclusive = false) BigDecimal width,
			@DecimalMin(value = "0", inclusive = false) BigDecimal height,
			@DecimalMin(value = "0", inclusive = false) BigDecimal kgPerM, Boolean deduction) {
	}

	record AddedLineRequest(@NotNull Long workItemId, @NotNull TakeoffFormula formula,
			@DecimalMin(value = "0", inclusive = false) BigDecimal ratio, @Size(max = 30) String chapterCode,
			@Size(max = 5000) List<@NotNull Long> elementIds) {
	}

	private final TakeoffCorrectionService corrections;

	TakeoffCorrectionController(TakeoffCorrectionService corrections) {
		this.corrections = corrections;
	}

	@GetMapping("/api/drawing-sets/{id}/corrections")
	Corrections corrections(@PathVariable Long id) {
		return corrections.corrections(id);
	}

	@PostMapping("/api/drawing-sets/{id}/corrections/adjust")
	CorrectionResult adjust(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean preview,
			@Valid @RequestBody AdjustRequest r) {
		return corrections.adjust(id,
				new Adjust(r.elementIds(), r.takeoffRuleId(), r.excluded(), r.sides(), r.faces(), r.ratio(), r.reset()),
				preview);
	}

	@PutMapping("/api/drawing-sets/{id}/corrections/removed-rules/{ruleId}")
	CorrectionResult remove(@PathVariable Long id, @PathVariable Long ruleId,
			@RequestParam(defaultValue = "false") boolean preview, @Valid @RequestBody RemoveRequest r) {
		return corrections.remove(id, ruleId, r.removed(), preview);
	}

	@PostMapping("/api/drawing-sets/{id}/corrections/support-rows")
	CorrectionResult addSupportRow(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean preview,
			@Valid @RequestBody SupportRowRequest r) {
		return corrections.addSupportRow(id, new NewSupportRow(r.takeoffRuleId(), r.addedTakeoffLineId(),
				r.workItemId(), r.description(), r.times(), r.length(), r.width(), r.height(), r.kgPerM(),
				Boolean.TRUE.equals(r.deduction())), preview);
	}

	@DeleteMapping("/api/drawing-sets/{id}/corrections/support-rows/{rowId}")
	CorrectionResult deleteSupportRow(@PathVariable Long id, @PathVariable Long rowId,
			@RequestParam(defaultValue = "false") boolean preview) {
		return corrections.deleteSupportRow(id, rowId, preview);
	}

	@PostMapping("/api/drawing-sets/{id}/corrections/added-lines")
	CorrectionResult addLine(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean preview,
			@Valid @RequestBody AddedLineRequest r) {
		return corrections.addLine(id,
				new NewLine(r.workItemId(), r.formula(), r.ratio(), r.chapterCode(),
						r.elementIds() == null ? List.of() : r.elementIds()),
				preview);
	}

	@DeleteMapping("/api/drawing-sets/{id}/corrections/added-lines/{lineId}")
	CorrectionResult deleteLine(@PathVariable Long id, @PathVariable Long lineId,
			@RequestParam(defaultValue = "false") boolean preview) {
		return corrections.deleteLine(id, lineId, preview);
	}

	@GetMapping("/api/takeoff-corrections/frequent")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	List<FrequentCorrection> frequent() {
		return corrections.frequent();
	}

}
