package com.ainnovaq.metrado.catalog.web;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.catalog.LayerBlockScope;
import com.ainnovaq.metrado.catalog.domain.BudgetParameter;
import com.ainnovaq.metrado.catalog.domain.BudgetParameterService;
import com.ainnovaq.metrado.catalog.domain.LayerBlockMapping;
import com.ainnovaq.metrado.catalog.domain.LayerBlockMappingService;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
class CatalogSettingsController {

	record BudgetParameterRequest(@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal wastePercentage,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal overheadPercentage,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal profitPercentage,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal vatPercentage,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal minProfitPercentage, LocalDate effectiveFrom) {
	}

	record BudgetParameterResponse(Long id, BigDecimal wastePercentage, BigDecimal overheadPercentage,
			BigDecimal profitPercentage, BigDecimal vatPercentage, BigDecimal minProfitPercentage,
			LocalDate effectiveFrom) {

		static BudgetParameterResponse of(BudgetParameter p) {
			return new BudgetParameterResponse(p.getId(), p.getWastePercentage(), p.getOverheadPercentage(),
					p.getProfitPercentage(), p.getVatPercentage(), p.getMinProfitPercentage(), p.getEffectiveFrom());
		}

	}

	record MappingRequest(@NotBlank @Size(max = 100) String name, @NotBlank String elementType,
			@NotNull LayerBlockScope appliesTo, Long workItemId) {
	}

	record MappingResponse(Long id, String name, String elementType, LayerBlockScope appliesTo, Long workItemId) {

		static MappingResponse of(LayerBlockMapping m) {
			return new MappingResponse(m.getId(), m.getName(), m.getElementType(), m.getAppliesTo(), m.getWorkItemId());
		}

	}

	private final BudgetParameterService parameters;

	private final LayerBlockMappingService mappings;

	CatalogSettingsController(BudgetParameterService parameters, LayerBlockMappingService mappings) {
		this.parameters = parameters;
		this.mappings = mappings;
	}

	@GetMapping("/budget-parameters")
	List<BudgetParameterResponse> parameters() {
		return parameters.history().stream().map(BudgetParameterResponse::of).toList();
	}

	@GetMapping("/budget-parameters/current")
	BudgetParameterResponse currentParameters() {
		return BudgetParameterResponse.of(parameters.current());
	}

	@PostMapping("/budget-parameters")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<BudgetParameterResponse> createParameters(@Valid @RequestBody BudgetParameterRequest request) {
		BudgetParameter created = parameters.create(request.wastePercentage(), request.overheadPercentage(),
				request.profitPercentage(), request.vatPercentage(), request.minProfitPercentage(),
				request.effectiveFrom());
		return ResponseEntity.created(URI.create("/api/catalog/budget-parameters"))
			.body(BudgetParameterResponse.of(created));
	}

	@GetMapping("/layer-block-mappings")
	List<MappingResponse> mappings() {
		return mappings.list().stream().map(MappingResponse::of).toList();
	}

	@GetMapping(value = "/layer-block-mappings/export", produces = "text/csv")
	ResponseEntity<byte[]> exportMappings() {
		return ResponseEntity.ok()
			.contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename("layer_block_mappings.csv").build().toString())
			.body(mappings.exportCsv().getBytes(StandardCharsets.UTF_8));
	}

	@GetMapping("/layer-block-mappings/{id}")
	MappingResponse mapping(@PathVariable Long id) {
		return MappingResponse.of(mappings.get(id));
	}

	@PostMapping("/layer-block-mappings")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<MappingResponse> createMapping(@Valid @RequestBody MappingRequest request) {
		LayerBlockMapping mapping = mappings.create(request.name(), request.elementType(), request.appliesTo(),
				request.workItemId());
		return ResponseEntity.created(URI.create("/api/catalog/layer-block-mappings/" + mapping.getId()))
			.body(MappingResponse.of(mapping));
	}

	@PutMapping("/layer-block-mappings/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	MappingResponse updateMapping(@PathVariable Long id, @Valid @RequestBody MappingRequest request) {
		return MappingResponse.of(mappings.update(id, request.name(), request.elementType(), request.appliesTo(),
				request.workItemId()));
	}

	@DeleteMapping("/layer-block-mappings/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<Void> deleteMapping(@PathVariable Long id) {
		mappings.delete(id);
		return ResponseEntity.noContent().build();
	}

}
