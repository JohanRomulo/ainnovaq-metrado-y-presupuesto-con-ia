package com.ainnovaq.metrado.drawings.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.drawings.Discipline;
import com.ainnovaq.metrado.drawings.DrawingInspection;
import com.ainnovaq.metrado.drawings.DrawingLayout;
import com.ainnovaq.metrado.drawings.DrawingInspection.SheetDetails;
import com.ainnovaq.metrado.drawings.DrawingInspection.ViewDetails;
import com.ainnovaq.metrado.drawings.DrawingSetDetails;
import com.ainnovaq.metrado.drawings.DrawingSetDetails.DrawingDetails;
import com.ainnovaq.metrado.drawings.DrawingSheets;
import com.ainnovaq.metrado.drawings.FloorLevels;
import com.ainnovaq.metrado.drawings.InstallationSystem;
import com.ainnovaq.metrado.drawings.FloorRead;
import com.ainnovaq.metrado.drawings.ViewRole;
import com.ainnovaq.metrado.drawings.domain.DrawingRetention;
import com.ainnovaq.metrado.drawings.domain.DrawingService;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class DrawingController {

	private final Set<Long> inspecting = ConcurrentHashMap.newKeySet();

	record UnitsRequest(@NotBlank @Pattern(regexp = "m|cm|mm|dm|in|ft") String unit,
			@NotBlank @Pattern(regexp = "1:[1-9][0-9]{0,4}") String scale) {
	}

	record SheetRequest(@Size(max = 30) String code, @Size(max = 255) String name, Discipline discipline,
			boolean confirmed) {
	}

	record ViewRequest(@Size(max = 255) String title, @NotNull ViewRole role, Discipline discipline,
			@Pattern(regexp = FloorLevels.PATTERN) String floorLevel,
			@Pattern(regexp = FloorLevels.PATTERN) String floorLevelTo, InstallationSystem system,
			@Pattern(regexp = "1:[1-9][0-9]{0,4}") String scale, boolean confirmed) {
	}

	record NewSheetRequest(@Size(max = 30) String code, @Size(max = 255) String name, Discipline discipline,
			@NotNull @Size(min = 3, max = 1000) List<List<Double>> outline) {
	}

	record NewViewRequest(@Size(max = 255) String title, @NotNull ViewRole role, Discipline discipline,
			@Pattern(regexp = FloorLevels.PATTERN) String floorLevel, @Pattern(regexp = "1:[1-9][0-9]{0,4}") String scale,
			@NotNull @Size(min = 3, max = 1000) List<List<Double>> outline) {
	}

	record OutlineRequest(@NotNull @Size(min = 3, max = 1000) List<List<Double>> outline) {
	}

	private final DrawingService drawings;

	private final DrawingRetention retention;

	DrawingController(DrawingService drawings, DrawingRetention retention) {
		this.drawings = drawings;
		this.retention = retention;
	}

	@PostMapping(path = "/api/projects/{projectId}/drawing-sets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<DrawingSetDetails> upload(@PathVariable Long projectId,
			@RequestPart("files") List<MultipartFile> files,
			@RequestParam(required = false) String description) {
		DrawingSetDetails set = drawings.upload(projectId, description, files);
		return ResponseEntity.created(URI.create("/api/drawing-sets/" + set.id())).body(set);
	}

	@GetMapping("/api/projects/{projectId}/drawing-sets")
	List<DrawingSetDetails> list(@PathVariable Long projectId) {
		return drawings.listByProject(projectId);
	}

	@GetMapping("/api/drawing-sets/{id}")
	DrawingSetDetails get(@PathVariable Long id) {
		return drawings.get(id);
	}

	@PostMapping("/api/drawing-sets/{id}/inspect")
	List<DrawingInspection> inspect(@PathVariable Long id) {
		if (!inspecting.add(id)) {
			throw new BusinessRuleException("INSPECTION_IN_PROGRESS", "The drawing set is being inspected");
		}
		try {
			return drawings.inspect(id);
		}
		finally {
			inspecting.remove(id);
		}
	}

	@PutMapping("/api/drawings/{id}/units")
	DrawingDetails confirmUnits(@PathVariable Long id, @Valid @RequestBody UnitsRequest request) {
		return drawings.confirmUnits(id, request.unit(), request.scale());
	}

	@GetMapping("/api/drawing-sets/{id}/sheets")
	List<DrawingSheets> sheets(@PathVariable Long id) {
		return drawings.sheets(id);
	}

	@PostMapping("/api/drawing-sets/{id}/sheets/confirm")
	List<DrawingSheets> confirmSheets(@PathVariable Long id) {
		return drawings.confirmSheets(id);
	}

	@PutMapping("/api/sheets/{id}")
	SheetDetails updateSheet(@PathVariable Long id, @Valid @RequestBody SheetRequest request) {
		return drawings.updateSheet(id, request.code(), request.name(), request.discipline(), request.confirmed());
	}

	@PutMapping("/api/drawing-views/{id}")
	ViewDetails updateView(@PathVariable Long id, @Valid @RequestBody ViewRequest request) {
		return drawings.updateView(id, request.title(), request.role(), request.discipline(),
				request.floorLevel(), request.floorLevelTo(), request.system(), request.scale(), request.confirmed());
	}

	@GetMapping("/api/drawing-sets/{id}/floors-read")
	List<FloorRead> floorsRead(@PathVariable Long id) {
		return drawings.floorsRead(id);
	}

	@PostMapping("/api/drawings/{id}/sheets")
	ResponseEntity<SheetDetails> addSheet(@PathVariable Long id, @Valid @RequestBody NewSheetRequest request) {
		SheetDetails sheet = drawings.addSheet(id, request.code(), request.name(), request.discipline(),
				request.outline());
		return ResponseEntity.created(URI.create("/api/sheets/" + sheet.id())).body(sheet);
	}

	@PostMapping("/api/sheets/{id}/views")
	ResponseEntity<ViewDetails> addView(@PathVariable Long id, @Valid @RequestBody NewViewRequest request) {
		ViewDetails view = drawings.addView(id, request.title(), request.role(), request.discipline(),
				request.floorLevel(), request.scale(), request.outline());
		return ResponseEntity.created(URI.create("/api/drawing-views/" + view.id())).body(view);
	}

	@PutMapping("/api/sheets/{id}/outline")
	SheetDetails changeSheetOutline(@PathVariable Long id, @Valid @RequestBody OutlineRequest request) {
		return drawings.changeSheetOutline(id, request.outline());
	}

	@PutMapping("/api/drawing-views/{id}/outline")
	ViewDetails changeViewOutline(@PathVariable Long id, @Valid @RequestBody OutlineRequest request) {
		return drawings.changeViewOutline(id, request.outline());
	}

	@DeleteMapping("/api/sheets/{id}")
	ResponseEntity<Void> removeSheet(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean withElements) {
		drawings.removeSheet(id, withElements);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/api/drawing-views/{id}")
	ResponseEntity<Void> removeView(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean withElements) {
		drawings.removeView(id, withElements);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/admin/drawings/retention")
	@PreAuthorize("hasRole('ADMINISTRATOR')")
	DrawingRetention.Result applyRetention() {
		return retention.apply(Instant.now());
	}

	@GetMapping("/api/drawings/{id}/layouts")
	List<DrawingLayout> layouts(@PathVariable Long id) {
		return drawings.layouts(id);
	}

	@GetMapping(path = "/api/drawings/{id}/layouts/{index}/svg", produces = "image/svg+xml")
	ResponseEntity<byte[]> layoutSvg(@PathVariable Long id, @PathVariable int index) {
		return gzippedSvg(drawings.layoutSvg(id, index));
	}

	@GetMapping(path = "/api/drawings/{id}/svg", produces = "image/svg+xml")
	ResponseEntity<byte[]> svg(@PathVariable Long id) {
		return gzippedSvg(drawings.svg(id));
	}

	private static ResponseEntity<byte[]> gzippedSvg(byte[] svg) {
		return ResponseEntity.ok()
			.contentType(MediaType.valueOf("image/svg+xml"))
			.header(HttpHeaders.CONTENT_ENCODING, "gzip")
			.header(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING)
			.body(svg);
	}

}
