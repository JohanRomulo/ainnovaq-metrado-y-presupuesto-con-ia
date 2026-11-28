package com.ainnovaq.metrado.catalog.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.catalog.CatalogCodes;
import com.ainnovaq.metrado.catalog.domain.ItemGroup;
import com.ainnovaq.metrado.catalog.domain.UnitCost;
import com.ainnovaq.metrado.catalog.domain.WorkItem;
import com.ainnovaq.metrado.catalog.domain.WorkItemService;
import com.ainnovaq.metrado.catalog.domain.WorkItemService.WorkItemSummary;
import com.ainnovaq.metrado.shared.web.PageResponse;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalog")
class WorkItemController {

	record GroupRequest(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 255) String name) {
	}

	record RenameGroupRequest(@NotBlank @Size(max = 255) String name) {
	}

	record GroupResponse(Long id, String code, String name, int level, String parentCode) {

		static GroupResponse of(ItemGroup g) {
			return new GroupResponse(g.getId(), g.getCode(), g.getName(), g.getLevel(),
					CatalogCodes.parent(g.getCode()).orElse(null));
		}

	}

	record WorkItemRequest(@NotNull Long groupId, @Size(max = 30) String internalCode,
			@Size(max = 30) String catalogCode, @NotBlank @Size(max = 255) String name,
			@NotBlank @Size(max = 20) String unit) {
	}

	record CurrentCost(Long id, LocalDate date, BigDecimal totalCost) {
	}

	record WorkItemResponse(Long id, Long groupId, String groupCode, String internalCode, String catalogCode,
			String name, String unit, boolean active, CurrentCost currentCost) {

		static WorkItemResponse of(WorkItemSummary s) {
			WorkItem w = s.item();
			UnitCost c = s.currentCost();
			return new WorkItemResponse(w.getId(), w.getGroup().getId(), w.getGroup().getCode(), w.getInternalCode(),
					w.getCatalogCode(), w.getName(), w.getUnit(), w.isActive(),
					c == null ? null : new CurrentCost(c.getId(), c.getDate(), c.getTotalCost()));
		}

	}

	record CreatedWorkItem(@JsonUnwrapped WorkItemResponse item, List<SimilarWorkItem> similar) {
	}

	record SimilarWorkItem(Long id, String internalCode, String catalogCode, String name, String unit,
			boolean active) {

		static SimilarWorkItem of(WorkItem w) {
			return new SimilarWorkItem(w.getId(), w.getInternalCode(), w.getCatalogCode(), w.getName(), w.getUnit(),
					w.isActive());
		}

	}

	record UnitCostRequest(@NotNull LocalDate date, @Size(max = 150) String source,
			@NotNull @DecimalMin("0") BigDecimal laborCost, @NotNull @DecimalMin("0") BigDecimal materialsCost,
			@NotNull @DecimalMin("0") BigDecimal equipmentCost, @DecimalMin("0") BigDecimal totalCost) {
	}

	record UnitCostResponse(Long id, String catalogCode, LocalDate date, String source, BigDecimal laborCost,
			BigDecimal materialsCost, BigDecimal equipmentCost, BigDecimal totalCost) {

		static UnitCostResponse of(UnitCost c) {
			return new UnitCostResponse(c.getId(), c.getCatalogCode(), c.getDate(), c.getSource(), c.getLaborCost(),
					c.getMaterialsCost(), c.getEquipmentCost(), c.getTotalCost());
		}

	}

	private final WorkItemService catalog;

	WorkItemController(WorkItemService catalog) {
		this.catalog = catalog;
	}

	@GetMapping("/groups")
	List<GroupResponse> groups() {
		return catalog.groups().stream().map(GroupResponse::of).toList();
	}

	@GetMapping("/groups/{id}")
	GroupResponse group(@PathVariable Long id) {
		return GroupResponse.of(catalog.group(id));
	}

	@PostMapping("/groups")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<GroupResponse> createGroup(@Valid @RequestBody GroupRequest request) {
		ItemGroup group = catalog.createGroup(request.code().trim(), request.name());
		return ResponseEntity.created(URI.create("/api/catalog/groups/" + group.getId())).body(GroupResponse.of(group));
	}

	@PutMapping("/groups/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	GroupResponse renameGroup(@PathVariable Long id, @Valid @RequestBody RenameGroupRequest request) {
		return GroupResponse.of(catalog.renameGroup(id, request.name()));
	}

	@DeleteMapping("/groups/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<Void> deleteGroup(@PathVariable Long id) {
		catalog.deleteGroup(id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/work-items")
	PageResponse<WorkItemResponse> search(@RequestParam(required = false) String q,
			@RequestParam(required = false) String groupCode, @RequestParam(required = false) Boolean active,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
		PageRequest pageable = PageRequest.of(page, Math.min(size, 200), Sort.by("catalogCode", "internalCode"));
		return PageResponse.of(catalog.search(q, groupCode, active, pageable), WorkItemResponse::of);
	}

	@GetMapping("/work-items/{id}")
	WorkItemResponse item(@PathVariable Long id) {
		return WorkItemResponse.of(catalog.summary(id));
	}

	@PostMapping("/work-items")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<CreatedWorkItem> create(@Valid @RequestBody WorkItemRequest request) {
		WorkItem item = catalog.create(request.groupId(), request.internalCode(), request.catalogCode(),
				request.name(), request.unit());
		return ResponseEntity.created(URI.create("/api/catalog/work-items/" + item.getId()))
			.body(new CreatedWorkItem(WorkItemResponse.of(catalog.summary(item.getId())),
					similar(request.name(), request.unit(), item.getId())));
	}

	@GetMapping("/work-items/similar")
	List<SimilarWorkItem> similarItems(@RequestParam String name, @RequestParam String unit,
			@RequestParam(required = false) Long exceptId) {
		return similar(name, unit, exceptId);
	}

	private List<SimilarWorkItem> similar(String name, String unit, Long exceptId) {
		return catalog.similar(name, unit, exceptId).stream().map(SimilarWorkItem::of).toList();
	}

	@PutMapping("/work-items/{id}")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	WorkItemResponse update(@PathVariable Long id, @Valid @RequestBody WorkItemRequest request) {
		catalog.update(id, request.groupId(), request.internalCode(), request.catalogCode(), request.name(),
				request.unit());
		return WorkItemResponse.of(catalog.summary(id));
	}

	@PostMapping("/work-items/{id}/deactivate")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	WorkItemResponse deactivate(@PathVariable Long id) {
		catalog.deactivate(id);
		return WorkItemResponse.of(catalog.summary(id));
	}

	@PostMapping("/work-items/{id}/activate")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	WorkItemResponse activate(@PathVariable Long id) {
		catalog.activate(id);
		return WorkItemResponse.of(catalog.summary(id));
	}

	@GetMapping("/work-items/{id}/unit-costs")
	List<UnitCostResponse> costs(@PathVariable Long id) {
		return catalog.costs(id).stream().map(UnitCostResponse::of).toList();
	}

	@PostMapping("/work-items/{id}/unit-costs")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	ResponseEntity<UnitCostResponse> addCost(@PathVariable Long id, @Valid @RequestBody UnitCostRequest request) {
		UnitCost cost = catalog.addCost(id, request.date(), request.source(), request.laborCost(),
				request.materialsCost(), request.equipmentCost(), request.totalCost());
		return ResponseEntity.created(URI.create("/api/catalog/work-items/" + id + "/unit-costs"))
			.body(UnitCostResponse.of(cost));
	}

}
