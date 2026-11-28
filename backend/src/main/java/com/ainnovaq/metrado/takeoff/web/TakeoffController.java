package com.ainnovaq.metrado.takeoff.web;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.takeoff.BatchCorrection;
import com.ainnovaq.metrado.takeoff.DrawingSetChanges;
import com.ainnovaq.metrado.takeoff.ElementDetails;
import com.ainnovaq.metrado.takeoff.LineElement;
import com.ainnovaq.metrado.takeoff.ProcessingStatus;
import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.TakeoffSheet;
import com.ainnovaq.metrado.takeoff.ViewHeightSuggestion;
import com.ainnovaq.metrado.takeoff.domain.HeightSuggestions;
import com.ainnovaq.metrado.takeoff.domain.TakeoffService;
import com.ainnovaq.metrado.takeoff.processing.ProcessingService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TakeoffController {

	record ProcessRequest(Boolean onlyKeptViews) {
	}

	record CorrectionRequest(String elementClass, Boolean confirm) {
	}

	record NewElementRequest(@NotBlank String elementClass, @NotEmpty @Size(min = 2) List<List<Double>> outline,
			@DecimalMin("0") BigDecimal baseQuantity, String baseUnit) {
	}

	record ParametersRequest(@DecimalMin("0") BigDecimal height, @DecimalMin("0") BigDecimal thickness,
			BigDecimal floorLevel) {
	}

	record ViewParametersRequest(String elementClass, @DecimalMin("0") BigDecimal height,
			@DecimalMin("0") BigDecimal thickness, BigDecimal floorLevel) {
	}

	record ElementWorkItemRequest(@NotNull Long takeoffRuleId, @NotNull Long workItemId) {
	}

	record LineWorkItemRequest(@NotNull Long workItemId) {
	}

	record OutlineRequest(@NotEmpty @Size(min = 2, max = 10000) List<List<Double>> outline) {
	}

	record BatchRequest(@NotEmpty @Size(max = 5000) List<@NotNull Long> elementIds, String elementClass,
			Boolean confirm, @DecimalMin("0") BigDecimal height, @DecimalMin("0") BigDecimal thickness,
			BigDecimal floorLevel, Long takeoffRuleId, Long workItemId, Long elementTypeId, Boolean confirmType) {
	}

	record UpdatedCount(int updated) {
	}

	private final ProcessingService processing;

	private final TakeoffService takeoffs;

	private final HeightSuggestions heights;

	TakeoffController(ProcessingService processing, TakeoffService takeoffs, HeightSuggestions heights) {
		this.processing = processing;
		this.takeoffs = takeoffs;
		this.heights = heights;
	}

	@PostMapping("/api/drawing-sets/{id}/process")
	ResponseEntity<ProcessingStatus> process(@PathVariable Long id,
			@RequestBody(required = false) ProcessRequest request) {
		boolean onlyKeptViews = request != null && Boolean.TRUE.equals(request.onlyKeptViews());
		return ResponseEntity.status(HttpStatus.ACCEPTED).body(processing.start(id, onlyKeptViews));
	}

	@PostMapping("/api/drawing-sets/{id}/process/cancel")
	ProcessingStatus cancelProcessing(@PathVariable Long id) {
		return processing.cancel(id);
	}

	@GetMapping("/api/drawing-sets/{id}/process/status")
	ProcessingStatus processingStatus(@PathVariable Long id) {
		return processing.status(id);
	}

	@GetMapping("/api/drawing-sets/{id}/elements")
	List<ElementDetails> elements(@PathVariable Long id, @RequestParam(required = false) String elementClass,
			@RequestParam(required = false) ReviewStatus reviewStatus) {
		return takeoffs.elementsOfDrawingSet(id, elementClass, reviewStatus);
	}

	@GetMapping("/api/drawing-sets/{id}/height-suggestions")
	List<ViewHeightSuggestion> heightSuggestions(@PathVariable Long id) {
		return heights.ofDrawingSet(id);
	}

	@GetMapping("/api/drawing-sets/{id}/takeoff")
	TakeoffSheet takeoffOfDrawingSet(@PathVariable Long id) {
		return takeoffs.sheetOfDrawingSet(id);
	}

	@PatchMapping("/api/detected-elements/{id}")
	ElementDetails correct(@PathVariable Long id, @RequestBody CorrectionRequest request) {
		return takeoffs.correct(id, request.elementClass(), Boolean.TRUE.equals(request.confirm()));
	}

	@PostMapping("/api/drawing-sets/{id}/elements/batch")
	List<ElementDetails> correctBatch(@PathVariable Long id, @Valid @RequestBody BatchRequest request) {
		return takeoffs.correctBatch(id, new BatchCorrection(request.elementIds(), request.elementClass(),
				request.confirm(), request.height(), request.thickness(), request.floorLevel(),
				request.takeoffRuleId(), request.workItemId(), request.elementTypeId(), request.confirmType()));
	}

	@PostMapping("/api/drawing-views/{id}/elements")
	ResponseEntity<ElementDetails> add(@PathVariable Long id, @Valid @RequestBody NewElementRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(takeoffs.add(id, request.elementClass(), request.outline(), request.baseQuantity(),
					request.baseUnit()));
	}

	@PutMapping("/api/detected-elements/{id}/outline")
	ElementDetails changeOutline(@PathVariable Long id, @Valid @RequestBody OutlineRequest request) {
		return takeoffs.changeOutline(id, request.outline());
	}

	@DeleteMapping("/api/detected-elements/{id}/outline")
	ElementDetails restoreOutline(@PathVariable Long id) {
		return takeoffs.restoreOutline(id);
	}

	@PutMapping("/api/detected-elements/{id}/parameters")
	ElementDetails parameters(@PathVariable Long id, @Valid @RequestBody ParametersRequest request) {
		return takeoffs.updateParameters(id, request.height(), request.thickness(), request.floorLevel());
	}

	@PutMapping("/api/drawing-views/{id}/parameters")
	UpdatedCount viewParameters(@PathVariable Long id, @Valid @RequestBody ViewParametersRequest request) {
		return new UpdatedCount(takeoffs.updateParametersOfView(id, request.elementClass(), request.height(),
				request.thickness(), request.floorLevel()));
	}

	@PutMapping("/api/detected-elements/{id}/work-item")
	ElementDetails chooseWorkItem(@PathVariable Long id, @Valid @RequestBody ElementWorkItemRequest request) {
		return takeoffs.chooseWorkItem(id, request.takeoffRuleId(), request.workItemId());
	}

	@PutMapping("/api/takeoff-items/{id}/work-item")
	TakeoffSheet chooseWorkItemForLine(@PathVariable Long id, @Valid @RequestBody LineWorkItemRequest request) {
		return takeoffs.chooseWorkItemForLine(id, request.workItemId());
	}

	@GetMapping("/api/takeoffs/{id}")
	TakeoffSheet sheet(@PathVariable Long id) {
		return takeoffs.sheet(id);
	}

	@GetMapping("/api/takeoff-items/{id}/elements")
	List<LineElement> lineElements(@PathVariable Long id) {
		return takeoffs.elementsOfLine(id);
	}

	@GetMapping("/api/drawing-sets/{id}/changes")
	DrawingSetChanges changes(@PathVariable Long id) {
		return takeoffs.changes(id);
	}

	@PostMapping("/api/takeoffs/{id}/approve")
	TakeoffSheet approve(@PathVariable Long id) {
		return takeoffs.approve(id);
	}

}
