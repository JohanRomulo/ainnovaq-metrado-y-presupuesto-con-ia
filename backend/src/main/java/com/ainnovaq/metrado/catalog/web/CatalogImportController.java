package com.ainnovaq.metrado.catalog.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.catalog.domain.CatalogImport;
import com.ainnovaq.metrado.catalog.domain.CatalogImportRow;
import com.ainnovaq.metrado.catalog.domain.CatalogImportRow.Kind;
import com.ainnovaq.metrado.catalog.domain.CatalogImportRow.Values;
import com.ainnovaq.metrado.catalog.domain.CatalogImportService;
import com.ainnovaq.metrado.catalog.domain.CatalogImportService.Change;
import com.ainnovaq.metrado.catalog.domain.CatalogImportService.Issue;
import com.ainnovaq.metrado.catalog.domain.CatalogImportService.Preview;
import com.ainnovaq.metrado.catalog.domain.CatalogImportService.RowView;
import com.ainnovaq.metrado.catalog.domain.CatalogImportService.Summary;
import com.ainnovaq.metrado.shared.web.PageResponse;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/catalog/imports")
@PreAuthorize("hasRole('ADMINISTRATOR')")
class CatalogImportController {

	enum RowFilter {

		ALL, ERRORS, WARNINGS, EXCLUDED, CHANGES

	}

	record ImportResponse(Long id, String fileName, String source, LocalDate costDate, CatalogImport.Status status,
			int pageCount, Instant createdAt, Instant confirmedAt, CatalogImport.Result result) {

		static ImportResponse of(CatalogImport i) {
			return new ImportResponse(i.getId(), i.getFileName(), i.getSource(), i.getCostDate(), i.getStatus(),
					i.getPageCount(), i.getCreatedAt(), i.getConfirmedAt(), i.getResult());
		}

	}

	record PreviewResponse(ImportResponse catalogImport, Summary summary) {
	}

	record RowResponse(Long id, int rowNumber, int page, String rawCode, String code, Kind kind, String name,
			String unit, BigDecimal totalCost, BigDecimal laborCost, BigDecimal materialsCost,
			BigDecimal equipmentCost, boolean included, boolean edited, List<Issue> issues, Change change,
			String previousName, String previousUnit, String previousGroupCode, BigDecimal previousTotalCost,
			boolean costChanged, String suggestedCode) {

		static RowResponse of(RowView v) {
			CatalogImportRow r = v.row();
			return new RowResponse(r.getId(), r.getRowNumber(), r.getPage(), r.getRawCode(), r.getCode(), r.getKind(),
					r.getName(), r.getUnit(), r.getTotalCost(), r.getLaborCost(), r.getMaterialsCost(),
					r.getEquipmentCost(), r.isIncluded(), r.isEdited(), v.issues(), v.change(), v.previousName(),
					v.previousUnit(), v.previousGroupCode(), v.previousTotalCost(), v.costChanged(), v.suggestedCode());
		}

	}

	record RowRequest(@Size(max = 30) String code, @NotNull Kind kind, @Size(max = 500) String name,
			@Size(max = 20) String unit, @DecimalMin("0") BigDecimal totalCost, @DecimalMin("0") BigDecimal laborCost,
			@DecimalMin("0") BigDecimal materialsCost, @DecimalMin("0") BigDecimal equipmentCost, boolean included) {
	}

	private final CatalogImportService imports;

	CatalogImportController(CatalogImportService imports) {
		this.imports = imports;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<PreviewResponse> upload(@RequestPart("file") MultipartFile file,
			@RequestParam(required = false) String source,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate costDate,
			@RequestParam(required = false) List<String> families) {
		Set<String> familySet = families == null ? null
				: families.stream().map(f -> f.trim().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
		CatalogImport created = imports.upload(file, source, costDate, familySet);
		return ResponseEntity.created(URI.create("/api/catalog/imports/" + created.getId()))
			.body(preview(created.getId()));
	}

	@GetMapping
	List<ImportResponse> list() {
		return imports.imports().stream().map(ImportResponse::of).toList();
	}

	@GetMapping("/{id}")
	PreviewResponse preview(@PathVariable Long id) {
		Preview preview = imports.preview(id);
		return new PreviewResponse(ImportResponse.of(preview.catalogImport()), preview.summary());
	}

	@GetMapping("/{id}/rows")
	PageResponse<RowResponse> rows(@PathVariable Long id, @RequestParam(defaultValue = "ALL") RowFilter filter,
			@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "100") int size) {
		String text = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
		List<RowView> selected = imports.preview(id)
			.rows()
			.stream()
			.filter(matches(filter))
			.filter(v -> text.isEmpty() || v.row().getName().toLowerCase(Locale.ROOT).contains(text)
					|| (v.row().getCode() != null && v.row().getCode().toLowerCase(Locale.ROOT).contains(text)))
			.toList();
		PageRequest pageable = PageRequest.of(page, Math.min(size, 500));
		int from = (int) Math.min(pageable.getOffset(), selected.size());
		int to = Math.min(from + pageable.getPageSize(), selected.size());
		return PageResponse.of(new PageImpl<>(selected.subList(from, to), pageable, selected.size()),
				RowResponse::of);
	}

	@PutMapping("/{id}/rows/{rowId}")
	RowResponse editRow(@PathVariable Long id, @PathVariable Long rowId, @Valid @RequestBody RowRequest request) {
		return RowResponse.of(imports.editRow(id, rowId,
				new Values(request.code(), request.kind(), request.name(), request.unit(), request.totalCost(),
						request.laborCost(), request.materialsCost(), request.equipmentCost()),
				request.included()));
	}

	@PostMapping("/{id}/confirm")
	ImportResponse confirm(@PathVariable Long id) {
		imports.confirm(id);
		return ImportResponse.of(imports.get(id));
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable Long id) {
		imports.delete(id);
		return ResponseEntity.noContent().build();
	}

	private static Predicate<RowView> matches(RowFilter filter) {
		return switch (filter) {
			case ALL -> v -> true;
			case ERRORS -> v -> v.row().isIncluded() && v.hasErrors();
			case WARNINGS -> v -> v.row().isIncluded() && v.hasWarnings();
			case EXCLUDED -> v -> !v.row().isIncluded();
			case CHANGES -> v -> v.row().isIncluded() && (v.change() != Change.UNCHANGED || v.costChanged());
		};
	}

}
