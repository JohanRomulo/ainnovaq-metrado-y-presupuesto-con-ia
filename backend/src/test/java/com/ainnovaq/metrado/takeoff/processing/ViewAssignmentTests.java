package com.ainnovaq.metrado.takeoff.processing;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingFile;
import com.ainnovaq.metrado.drawings.DrawingLookup.ViewRef;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Analysis;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.AnalyzedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.AnalyzedView;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Measurements;
import com.ainnovaq.metrado.shared.aiservice.AnalysisHints.LayoutSheet;
import com.ainnovaq.metrado.shared.aiservice.AnalysisHints.LayoutView;

import org.junit.jupiter.api.Test;

class ViewAssignmentTests {

	static final DrawingFile DRAWING = new DrawingFile(1L, "plano.dxf", Path.of("plano.dxf.gz"), "m",
			List.of(new ViewRef(10L, "E-01", "CIMENTACION", "PLAN", true, null),
					new ViewRef(20L, "E-01", "Zapata Z-1 (corregido)", "DETAIL", true, null)));

	static final List<AnalyzedView> SAME_VIEWS = List.of(new AnalyzedView("E-01", "CIMENTACION", "PLAN"),
			new AnalyzedView("E-01", "DETALLE DE ZAPATA Z-1", "DETAIL"));

	@Test
	void theViewIndexWinsWhenTheViewsAreTheOnesTheInspectionStored() {
		Analysis analysis = analysis(SAME_VIEWS);

		assertThat(ProcessingRunner.viewFor(element("E-01", "DETALLE DE ZAPATA Z-1", 1), analysis, DRAWING))
			.isEqualTo(20L);
	}

	@Test
	void otherViewsFallBackToTheTitleAndThenToTheFirstView() {
		Analysis analysis = analysis(List.of(SAME_VIEWS.get(0), SAME_VIEWS.get(1),
				new AnalyzedView("E-01", "CUADRO DE COLUMNAS", "SCHEDULE_LEGEND")));

		assertThat(ProcessingRunner.viewFor(element("E-01", "CIMENTACION", 1), analysis, DRAWING)).isEqualTo(10L);
		assertThat(ProcessingRunner.viewFor(element("E-01", "CUADRO DE COLUMNAS", 2), analysis, DRAWING))
			.isEqualTo(10L);
		assertThat(ProcessingRunner.viewFor(element(null, null, null), analysis(SAME_VIEWS), DRAWING)).isEqualTo(10L);
	}

	@Test
	void hintsCarryTheSheetsAndViewsAsTheArchitectLeftThemInOrder() {
		List<List<Double>> plan = List.of(List.of(0.0, 0.0), List.of(10.0, 0.0), List.of(10.0, 8.0));
		List<List<Double>> legend = List.of(List.of(11.0, 0.0), List.of(14.0, 0.0), List.of(14.0, 3.0));
		DrawingFile electrical = new DrawingFile(2L, "ie.dxf", Path.of("ie.dxf.gz"), "m",
				List.of(new ViewRef(30L, "IE-01", "PLANTA", "PLAN", true, "1", 7L, "ELECTRICAL", "ELECTRICAL", plan),
						new ViewRef(31L, "IE-01", "LEYENDA", "SCHEDULE_LEGEND", false, null, 7L, "ELECTRICAL",
								"ELECTRICAL", legend),
						new ViewRef(32L, "IE-02", "PLANTA", "PLAN", false, "2", 8L, null, "ARCHITECTURE", List.of())));

		var hints = ProcessingRunner.hints(electrical, java.util.Set.of("ARCHITECTURE", "ELECTRICAL"));

		assertThat(hints.layout()).containsExactly(
				new LayoutSheet("IE-01", "ELECTRICAL",
						List.of(new LayoutView("PLANTA", "PLAN", "ELECTRICAL", plan),
								new LayoutView("LEYENDA", "SCHEDULE_LEGEND", "ELECTRICAL", legend))),
				new LayoutSheet("IE-02", null,
						List.of(new LayoutView("PLANTA", "PLAN", "ARCHITECTURE", List.of()))));
		assertThat(hints.disciplines()).containsExactlyInAnyOrder("ARCHITECTURE", "ELECTRICAL");
	}

	private static Analysis analysis(List<AnalyzedView> views) {
		return new Analysis(1.0, "CONFIRMED", 1, 1, 0.1, "test", List.of(), views);
	}

	private static AnalyzedElement element(String sheetCode, String viewTitle, Integer viewIndex) {
		return new AnalyzedElement("E1", "FOOTING", 0.95, List.of(), "OK", null, List.of("1A"),
				List.of(List.of(0.0, 0.0), List.of(1.0, 1.0)), 1, "m2", new Measurements(1, 1, 1, 4, 0), "ZAP", null,
				sheetCode, viewTitle, "hash", null, viewIndex);
	}

}
