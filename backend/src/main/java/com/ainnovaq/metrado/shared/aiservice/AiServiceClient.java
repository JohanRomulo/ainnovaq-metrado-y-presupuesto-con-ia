package com.ainnovaq.metrado.shared.aiservice;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AiServiceClient implements DrawingReader {

	private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final Duration UNREACHABLE_AFTER = Duration.ofSeconds(60);

	private final RestClient http;

	private final Duration pollInterval;

	private final Duration maxDuration;

	public AiServiceClient(@Qualifier("aiServiceRestClient") RestClient http,
			@Value("${ainnovaq.ai-service.job-poll-interval}") Duration pollInterval,
			@Value("${ainnovaq.ai-service.job-max-duration}") Duration maxDuration) {
		this.http = http;
		this.pollInterval = pollInterval;
		this.maxDuration = maxDuration;
	}

	@Override
	public Inspection inspect(Path drawing, boolean render) {
		MultiValueMap<String, Object> form = form(drawing, null);
		form.add("render", String.valueOf(render));
		return job("inspect", form, Inspection.class, () -> false);
	}

	@Override
	public String renderSvg(Path drawing, String unit) {
		return call(() -> http.post()
			.uri("/v1/drawings/render-svg")
			.contentType(MediaType.MULTIPART_FORM_DATA)
			.body(form(drawing, unit))
			.retrieve()
			.body(String.class));
	}

	@Override
	public Analysis analyze(Path drawing, String unit, List<Mapping> mappings, AnalysisHints hints) {
		MultiValueMap<String, Object> form = form(drawing, unit);
		form.add("mappings", JSON.writeValueAsString(mappings));
		if (hints.layout() != null && !hints.layout().isEmpty()) {
			form.add("layout", JSON.writeValueAsString(hints.layout()));
		}
		if (hints.disciplines() != null && !hints.disciplines().isEmpty()) {
			form.add("disciplines", JSON.writeValueAsString(hints.disciplines()));
		}
		if (hints.onlyKeptViews()) {
			form.add("onlyKeptViews", "true");
		}
		return job("analyze", form, Analysis.class, hints.cancelled());
	}

	private <T> T job(String kind, MultiValueMap<String, Object> form, Class<T> type, BooleanSupplier cancelled) {
		Instant deadline = Instant.now().plus(maxDuration);
		String id = startJob(kind, form, cancelled, deadline);
		try {
			waitForJob(id, cancelled, deadline);
			return call(() -> http.get().uri("/v1/jobs/{id}/result", id).retrieve().body(type));
		}
		catch (RuntimeException ex) {
			stopJob(id);
			throw ex;
		}
	}

	private String startJob(String kind, MultiValueMap<String, Object> form, BooleanSupplier cancelled,
			Instant deadline) {
		while (true) {
			if (cancelled.getAsBoolean()) {
				throw new AiJobCancelledException();
			}
			if (Instant.now().isAfter(deadline)) {
				throw timedOut();
			}
			try {
				JobStarted started = call(() -> http.post()
					.uri("/v1/jobs/{kind}", kind)
					.contentType(MediaType.MULTIPART_FORM_DATA)
					.body(form)
					.retrieve()
					.onStatus(status -> status.value() == 409, (request, response) -> {
						throw new JobsBusyException();
					})
					.body(JobStarted.class));
				return started.jobId();
			}
			catch (JobsBusyException ex) {
				pause(pollInterval.multipliedBy(3));
			}
		}
	}

	private void waitForJob(String id, BooleanSupplier cancelled, Instant deadline) {
		Instant lastAnswer = Instant.now();
		while (true) {
			if (cancelled.getAsBoolean()) {
				throw new AiJobCancelledException();
			}
			if (Instant.now().isAfter(deadline)) {
				throw timedOut();
			}
			try {
				JobState state = http.get().uri("/v1/jobs/{id}", id).retrieve().body(JobState.class);
				lastAnswer = Instant.now();
				if ("DONE".equals(state.status())) {
					return;
				}
				if ("FAILED".equals(state.status())) {
					throw failure(state.error());
				}
			}
			catch (ResourceAccessException ex) {
				if (Instant.now().isAfter(lastAnswer.plus(UNREACHABLE_AFTER))) {
					throw new AiServiceUnavailableException("ai-service is not reachable", ex);
				}
			}
			pause(pollInterval);
		}
	}

	private void stopJob(String id) {
		try {
			http.delete().uri("/v1/jobs/{id}", id).retrieve().toBodilessEntity();
		}
		catch (RuntimeException ex) {
			log.debug("Job {} could not be stopped; the ai-service ends it when nobody asks for it", id, ex);
		}
	}

	private AiJobFailedException timedOut() {
		return new AiJobFailedException("AI_TIMEOUT", "The drawing took longer than " + maxDuration);
	}

	private static RuntimeException failure(JobError error) {
		String code = error == null ? null : error.code();
		if ("INVALID_DXF".equals(code)) {
			return new BusinessRuleException("INVALID_DXF", "The file is not a readable DXF drawing");
		}
		String detail = error == null ? "The job failed" : error.detail();
		return new AiJobFailedException("JOB_KILLED".equals(code) ? "AI_JOB_KILLED" : "AI_JOB_FAILED", detail);
	}

	private static void pause(Duration time) {
		try {
			Thread.sleep(time.toMillis());
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new AiJobCancelledException();
		}
	}

	private static final class JobsBusyException extends RuntimeException {

	}

	private record JobStarted(String jobId) {
	}

	private record JobState(String status, JobError error) {
	}

	private record JobError(String code, String detail) {
	}

	public CatalogExtraction extractCatalog(Path pdf) {
		MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
		form.add("file", new FileSystemResource(pdf));
		return call(() -> http.post()
			.uri("/v1/catalog/extract")
			.contentType(MediaType.MULTIPART_FORM_DATA)
			.body(form)
			.retrieve()
			.body(CatalogExtraction.class));
	}

	@Override
	public FeedbackResult feedback(Path drawing, String unit, List<Mapping> mappings, List<Correction> corrections,
			String source) {
		MultiValueMap<String, Object> form = form(drawing, unit);
		form.add("mappings", JSON.writeValueAsString(mappings));
		form.add("corrections", JSON.writeValueAsString(corrections));
		form.add("source", source);
		return call(() -> http.post()
			.uri("/v1/drawings/feedback")
			.contentType(MediaType.MULTIPART_FORM_DATA)
			.body(form)
			.retrieve()
			.body(FeedbackResult.class));
	}

	@Override
	public Comparison compare(List<ComparedElement> previous, List<ComparedElement> current) {
		return call(() -> http.post()
			.uri("/v1/drawings/compare")
			.contentType(MediaType.APPLICATION_JSON)
			.body(new CompareRequest(previous, current))
			.retrieve()
			.body(Comparison.class));
	}

	private static MultiValueMap<String, Object> form(Path drawing, String unit) {
		MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
		form.add("file", new FileSystemResource(drawing));
		if (unit != null) {
			form.add("unit", unit);
		}
		return form;
	}

	private static <T> T call(java.util.function.Supplier<T> request) {
		try {
			return request.get();
		}
		catch (ResourceAccessException ex) {
			throw new AiServiceUnavailableException("ai-service is not reachable", ex);
		}
	}

	public record Mapping(String name, String elementType, String appliesTo) {
	}

	public record Analysis(double unitFactor, String unitSource, int entityCount, int candidateCount, double seconds,
			String modelVersion, List<AnalyzedElement> elements, List<AnalyzedView> views, Integer leftOutCount,
			List<InspectedHeight> heightSuggestions) {

		public Analysis(double unitFactor, String unitSource, int entityCount, int candidateCount, double seconds,
				String modelVersion, List<AnalyzedElement> elements, List<AnalyzedView> views, Integer leftOutCount) {
			this(unitFactor, unitSource, entityCount, candidateCount, seconds, modelVersion, elements, views,
					leftOutCount, List.of());
		}

		public Analysis(double unitFactor, String unitSource, int entityCount, int candidateCount, double seconds,
				String modelVersion, List<AnalyzedElement> elements) {
			this(unitFactor, unitSource, entityCount, candidateCount, seconds, modelVersion, elements, List.of());
		}

		public Analysis(double unitFactor, String unitSource, int entityCount, int candidateCount, double seconds,
				String modelVersion, List<AnalyzedElement> elements, List<AnalyzedView> views) {
			this(unitFactor, unitSource, entityCount, candidateCount, seconds, modelVersion, elements, views, 0);
		}

		public Analysis {
			views = views == null ? List.of() : views;
			leftOutCount = leftOutCount == null ? 0 : leftOutCount;
			heightSuggestions = heightSuggestions == null ? List.of() : heightSuggestions;
		}

	}

	public record AnalyzedView(String sheetCode, String title, String role) {
	}

	public record AnalyzedElement(String id, String elementClass, double confidence, List<Alternative> alternatives,
			String reviewStatus, String warning, List<String> handles, List<List<Double>> outline, double baseQuantity,
			String baseUnit, Measurements measurements, String sourceLayer, String blockName, String sheetCode,
			String viewTitle, String geometryHash, String mappingName, Integer viewIndex, String unknownGroup) {

		public AnalyzedElement(String id, String elementClass, double confidence, List<Alternative> alternatives,
				String reviewStatus, String warning, List<String> handles, List<List<Double>> outline,
				double baseQuantity, String baseUnit, Measurements measurements, String sourceLayer, String blockName,
				String sheetCode, String viewTitle, String geometryHash, String mappingName, Integer viewIndex) {
			this(id, elementClass, confidence, alternatives, reviewStatus, warning, handles, outline, baseQuantity,
					baseUnit, measurements, sourceLayer, blockName, sheetCode, viewTitle, geometryHash, mappingName,
					viewIndex, null);
		}

		public AnalyzedElement(String id, String elementClass, double confidence, List<Alternative> alternatives,
				String reviewStatus, String warning, List<String> handles, List<List<Double>> outline,
				double baseQuantity, String baseUnit, Measurements measurements, String sourceLayer, String blockName,
				String sheetCode, String viewTitle, String geometryHash, String mappingName) {
			this(id, elementClass, confidence, alternatives, reviewStatus, warning, handles, outline, baseQuantity,
					baseUnit, measurements, sourceLayer, blockName, sheetCode, viewTitle, geometryHash, mappingName,
					null, null);
		}

	}

	public record Alternative(String elementClass, double confidence) {
	}

	public record Correction(List<String> handles, String elementClass, String proposedClass,
			List<List<Double>> outline, List<List<Double>> proposedOutline) {

		public Correction(List<String> handles, String elementClass, String proposedClass) {
			this(handles, elementClass, proposedClass, null, null);
		}

	}

	public record FeedbackResult(int recorded, List<List<String>> skipped, Integer shapesRecorded) {

		public FeedbackResult {
			shapesRecorded = shapesRecorded == null ? 0 : shapesRecorded;
		}

		public FeedbackResult(int recorded, List<List<String>> skipped) {
			this(recorded, skipped, 0);
		}

	}

	public record ComparedElement(String id, String elementClass, List<String> handles, String geometryHash,
			List<List<Double>> outline) {

		public ComparedElement(String id, String elementClass, List<String> handles, String geometryHash) {
			this(id, elementClass, handles, geometryHash, List.of());
		}

	}

	record CompareRequest(List<ComparedElement> previous, List<ComparedElement> current) {
	}

	public record Comparison(List<ComparedPair> pairs, List<String> removed, List<Double> offset) {

		public Comparison(List<ComparedPair> pairs, List<String> removed) {
			this(pairs, removed, List.of(0.0, 0.0));
		}

	}

	public record ComparedPair(String previousId, String currentId, String changeStatus, String matchedBy) {
	}

	public record Measurements(double length, double width, double area, double perimeter, double wallThickness) {
	}

	public record Inspection(String dxfVersion, int entityCount, String declaredUnit, String detectedUnit,
			String estimatedUnit, String unitSource, Extent extent, String suggestedScale, List<InspectedSheet> sheets,
			List<InspectedHeight> heightSuggestions, String svg, String svgUnit, List<InspectedLayout> layouts) {

		public Inspection(String dxfVersion, int entityCount, String declaredUnit, String detectedUnit,
				String estimatedUnit, String unitSource, Extent extent, String suggestedScale,
				List<InspectedSheet> sheets, List<InspectedHeight> heightSuggestions, String svg, String svgUnit) {
			this(dxfVersion, entityCount, declaredUnit, detectedUnit, estimatedUnit, unitSource, extent,
					suggestedScale, sheets, heightSuggestions, svg, svgUnit, List.of());
		}

		public Inspection(String dxfVersion, int entityCount, String declaredUnit, String detectedUnit,
				String estimatedUnit, String unitSource, Extent extent, String suggestedScale,
				List<InspectedSheet> sheets) {
			this(dxfVersion, entityCount, declaredUnit, detectedUnit, estimatedUnit, unitSource, extent,
					suggestedScale, sheets, List.of());
		}

		public Inspection(String dxfVersion, int entityCount, String declaredUnit, String detectedUnit,
				String estimatedUnit, String unitSource, Extent extent, String suggestedScale,
				List<InspectedSheet> sheets, List<InspectedHeight> heightSuggestions) {
			this(dxfVersion, entityCount, declaredUnit, detectedUnit, estimatedUnit, unitSource, extent,
					suggestedScale, sheets, heightSuggestions, null, null);
		}

		public Inspection {
			heightSuggestions = heightSuggestions == null ? List.of() : heightSuggestions;
			layouts = layouts == null ? List.of() : layouts;
		}

	}

	public record InspectedLayout(String name, String svg) {
	}

	public record InspectedHeight(String elementClass, String parameter, double value, String floorLevel,
			String sheetCode, String viewTitle, String evidence) {
	}

	public record Extent(List<Double> min, List<Double> max, double widthM, double heightM) {
	}

	public record InspectedSheet(String code, String name, String discipline, List<List<Double>> outline,
			List<InspectedView> views) {
	}

	public record CatalogExtraction(int pageCount, List<Integer> sectionPages, int rowCount, int errorCount,
			List<ExtractedRow> rows) {
	}

	public record ExtractedRow(int rowNumber, int page, String rawCode, String code, String kind, String family,
			String name, String unit, BigDecimal totalCost, BigDecimal laborCost, BigDecimal materialsCost,
			BigDecimal equipmentCost, List<RowIssue> issues) {
	}

	public record RowIssue(String level, String code, String message) {
	}

	public record InspectedView(String title, String role, String discipline, String floorLevel, String scale,
			List<List<Double>> outline, Double confidence) {
	}

}
