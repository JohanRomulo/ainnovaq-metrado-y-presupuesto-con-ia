package com.ainnovaq.metrado.drawings.domain;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingSetDetails;
import com.ainnovaq.metrado.drawings.storage.DrawingStorage;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
class JpaDrawingLookup implements DrawingLookup {

	private final DrawingSetRepository drawingSets;

	private final DrawingViewRepository views;

	private final DrawingStorage storage;

	private final DrawingService drawingService;

	private final HeightSuggestionRepository heights;

	private final InspectionSnapshotRepository inspections;

	JpaDrawingLookup(DrawingSetRepository drawingSets, DrawingViewRepository views, DrawingStorage storage,
			DrawingService drawingService, HeightSuggestionRepository heights,
			InspectionSnapshotRepository inspections) {
		this.drawingSets = drawingSets;
		this.views = views;
		this.storage = storage;
		this.drawingService = drawingService;
		this.heights = heights;
		this.inspections = inspections;
	}

	@Override
	public Set<String> inspectedDisciplines(Long drawingSetId) {
		List<Long> drawingIds = drawingSets.findById(drawingSetId)
			.map(set -> set.getDrawings().stream().map(Drawing::getId).toList())
			.orElse(List.of());
		return inspections.findAllById(drawingIds)
			.stream()
			.flatMap(snapshot -> snapshot.getDisciplines().stream())
			.collect(Collectors.toSet());
	}

	@Override
	@org.springframework.transaction.annotation.Transactional
	public void replaceHeightSuggestions(Long drawingId, List<HeightSuggestionRef> found) {
		heights.deleteByDrawing(drawingId);
		for (HeightSuggestionRef h : found) {
			if (h.elementClass() == null || !("HEIGHT".equals(h.parameter()) || "THICKNESS".equals(h.parameter()))) {
				continue;
			}
			heights.save(new HeightSuggestion(drawingId, h.elementClass(), h.parameter(), h.value(), h.floorLevel(),
					h.sheetCode(), h.viewTitle(), h.evidence()));
		}
	}

	@Override
	public List<HeightSuggestionRef> heightSuggestions(Long drawingSetId) {
		List<Long> drawingIds = drawingSets.findById(drawingSetId)
			.map(set -> set.getDrawings().stream().map(Drawing::getId).toList())
			.orElse(List.of());
		return heights.findByDrawingIdInOrderById(drawingIds)
			.stream()
			.map(h -> new HeightSuggestionRef(h.getDrawingId(), h.getElementClass(), h.getParameter(), h.getValue(),
					h.getFloorLevel(), h.getSheetCode(), h.getViewTitle(), h.getEvidence()))
			.toList();
	}

	@Override
	public Optional<DrawingSetFiles> drawingSetFiles(Long drawingSetId) {
		return drawingSets.findById(drawingSetId)
			.map(set -> new DrawingSetFiles(set.getId(), set.getProjectId(), set.getVersion(),
					set.getDrawings().stream().map(this::file).toList()));
	}

	@Override
	public Optional<Long> previousDrawingSet(Long drawingSetId) {
		return drawingSets.findById(drawingSetId)
			.flatMap(set -> drawingSets.findFirstByProjectIdAndVersionLessThanOrderByVersionDesc(set.getProjectId(),
					set.getVersion()))
			.map(DrawingSet::getId);
	}

	@Override
	public List<DrawingSetDetails> drawingSetsOfProject(Long projectId) {
		return drawingService.listByProject(projectId);
	}

	@Override
	public List<Long> viewIds(Long drawingSetId) {
		return views.findIdsByDrawingSet(drawingSetId);
	}

	@Override
	public Optional<Long> drawingSetOfView(Long viewId) {
		return views.findDrawingSetId(viewId);
	}

	private DrawingFile file(Drawing drawing) {
		List<ViewRef> refs = drawing.getSheets()
			.stream()
			.flatMap(sheet -> sheet.getViews().stream().map(v -> new ViewRef(v.getId(), sheet.getCode(), v.getTitle(),
					v.getRole() == null ? null : v.getRole().name(), v.isConfirmed(), v.getFloorLevel(), sheet.getId(),
					sheet.getDiscipline() == null ? null : sheet.getDiscipline().name(),
					v.effectiveDiscipline() == null ? null : v.effectiveDiscipline().name(),
					DrawingService.points(v.getOutline()), v.getFloorLevelTo(),
					v.getSystem() == null ? null : v.getSystem().name())))
			.toList();
		return new DrawingFile(drawing.getId(), drawing.getFileName(), storage.resolve(drawing.getFilePath()),
				drawing.getUnit(), refs);
	}

}
