package com.ainnovaq.metrado.drawings;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface DrawingLookup {

	record ViewRef(Long id, String sheetCode, String title, String role, boolean confirmed, String floorLevel,
			Long sheetId, String sheetDiscipline, String discipline, List<List<Double>> outline, String floorLevelTo,
			String system) {

		public ViewRef(Long id, String sheetCode, String title, String role, boolean confirmed, String floorLevel) {
			this(id, sheetCode, title, role, confirmed, floorLevel, null, null, null, List.of(), null, null);
		}

		public ViewRef(Long id, String sheetCode, String title, String role, boolean confirmed, String floorLevel,
				Long sheetId, String sheetDiscipline, String discipline, List<List<Double>> outline) {
			this(id, sheetCode, title, role, confirmed, floorLevel, sheetId, sheetDiscipline, discipline, outline,
					null, null);
		}

		public List<String> floors() {
			return FloorLevels.range(floorLevel, floorLevelTo);
		}

		public boolean isPlan() {
			return "PLAN".equals(role);
		}

	}

	record HeightSuggestionRef(Long drawingId, String elementClass, String parameter, BigDecimal value,
			String floorLevel, String sheetCode, String viewTitle, String evidence) {
	}

	record DrawingFile(Long id, String fileName, Path file, String unit, List<ViewRef> views) {
	}

	record DrawingSetFiles(Long id, Long projectId, int version, List<DrawingFile> drawings) {
	}

	Optional<DrawingSetFiles> drawingSetFiles(Long drawingSetId);

	Set<String> inspectedDisciplines(Long drawingSetId);

	List<DrawingSetDetails> drawingSetsOfProject(Long projectId);

	List<Long> viewIds(Long drawingSetId);

	List<HeightSuggestionRef> heightSuggestions(Long drawingSetId);

	void replaceHeightSuggestions(Long drawingId, List<HeightSuggestionRef> heights);

	Optional<Long> drawingSetOfView(Long viewId);

	Optional<Long> previousDrawingSet(Long drawingSetId);

}
