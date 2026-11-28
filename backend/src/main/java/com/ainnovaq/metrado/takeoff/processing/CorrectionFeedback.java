package com.ainnovaq.metrado.takeoff.processing;

import java.util.Arrays;
import java.util.List;

import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingFile;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingSetFiles;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Correction;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.FeedbackResult;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Mapping;
import com.ainnovaq.metrado.shared.aiservice.DrawingReader;
import com.ainnovaq.metrado.takeoff.TakeoffApproved;
import com.ainnovaq.metrado.takeoff.domain.DetectedElement;
import com.ainnovaq.metrado.takeoff.domain.DetectedElementRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

@Component
class CorrectionFeedback {

	private static final Logger log = LoggerFactory.getLogger(CorrectionFeedback.class);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final DrawingLookup drawings;

	private final CatalogLookup catalog;

	private final DetectedElementRepository elements;

	private final DrawingReader aiService;

	CorrectionFeedback(DrawingLookup drawings, CatalogLookup catalog, DetectedElementRepository elements,
			DrawingReader aiService) {
		this.drawings = drawings;
		this.catalog = catalog;
		this.elements = elements;
		this.aiService = aiService;
	}

	@ApplicationModuleListener
	void on(TakeoffApproved event) {
		DrawingSetFiles set = drawings.drawingSetFiles(event.drawingSetId()).orElse(null);
		if (set == null) {
			return;
		}
		List<Mapping> mappings = catalog.layerBlockMappings()
			.stream()
			.map(m -> new Mapping(m.name(), m.elementType(), m.appliesTo()))
			.toList();
		for (DrawingFile drawing : set.drawings()) {
			List<Long> viewIds = drawing.views().stream().map(DrawingLookup.ViewRef::id).toList();
			List<Correction> corrections = elements.findByViews(viewIds)
				.stream()
				.filter(e -> e.isCorrected() && !e.getHandles().isEmpty())
				.map(CorrectionFeedback::correction)
				.toList();
			if (corrections.isEmpty()) {
				continue;
			}
			String source = "project " + set.projectId() + ", drawing set " + set.version() + ", " + drawing.fileName();
			FeedbackResult result = aiService.feedback(drawing.file(), drawing.unit(), mappings, corrections, source);
			log.info("Takeoff {}: {} corrections and {} shapes of {} sent to the AI, {} not found in the drawing",
					event.takeoffId(), result.recorded(), result.shapesRecorded(), drawing.fileName(),
					result.skipped().size());
		}
	}

	private static Correction correction(DetectedElement e) {
		List<String> handles = List.copyOf(e.getHandles());
		if (e.getProposedOutline() == null) {
			return new Correction(handles, e.getElementClass(), e.getProposedClass());
		}
		return new Correction(handles, e.getElementClass(), e.getProposedClass(), points(e.getOutline()),
				points(e.getProposedOutline()));
	}

	private static List<List<Double>> points(String outline) {
		return Arrays.stream(JSON.readValue(outline, double[][].class)).map(p -> List.of(p[0], p[1])).toList();
	}

}
