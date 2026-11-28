package com.ainnovaq.metrado.takeoff.processing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.catalog.CatalogLookup.LayerBlockMappingRef;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingFile;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingSetFiles;
import com.ainnovaq.metrado.drawings.DrawingLookup.HeightSuggestionRef;
import com.ainnovaq.metrado.drawings.DrawingLookup.ViewRef;
import com.ainnovaq.metrado.shared.aiservice.AiJobCancelledException;
import com.ainnovaq.metrado.shared.aiservice.AiJobFailedException;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Analysis;
import com.ainnovaq.metrado.shared.aiservice.AiServiceUnavailableException;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.AnalyzedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Mapping;
import com.ainnovaq.metrado.shared.aiservice.AnalysisHints;
import com.ainnovaq.metrado.shared.aiservice.AnalysisHints.LayoutSheet;
import com.ainnovaq.metrado.shared.aiservice.AnalysisHints.LayoutView;
import com.ainnovaq.metrado.shared.aiservice.DrawingReader;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.takeoff.ReviewStatus;
import com.ainnovaq.metrado.takeoff.domain.ClassAlternative;
import com.ainnovaq.metrado.takeoff.domain.DetectedElement;
import com.ainnovaq.metrado.takeoff.domain.DetectedElementRepository;
import com.ainnovaq.metrado.takeoff.domain.ProcessingJob;
import com.ainnovaq.metrado.takeoff.domain.ProcessingJobRepository;
import com.ainnovaq.metrado.takeoff.domain.TakeoffService;
import com.ainnovaq.metrado.takeoff.domain.VersionComparison;
import com.ainnovaq.metrado.takeoff.domain.WallTypeSuggestions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Component
class ProcessingRunner {

	private static final Logger log = LoggerFactory.getLogger(ProcessingRunner.class);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final DrawingLookup drawings;

	private final CatalogLookup catalog;

	private final DrawingReader aiService;

	private final DetectedElementRepository elements;

	private final ProcessingJobRepository jobs;

	private final TakeoffService takeoffs;

	private final TransactionTemplate transaction;

	private final VersionComparison comparison;

	private final WallTypeSuggestions wallTypes;

	ProcessingRunner(DrawingLookup drawings, CatalogLookup catalog, DrawingReader aiService,
			DetectedElementRepository elements, ProcessingJobRepository jobs, TakeoffService takeoffs,
			TransactionTemplate transaction, VersionComparison comparison, WallTypeSuggestions wallTypes) {
		this.drawings = drawings;
		this.catalog = catalog;
		this.aiService = aiService;
		this.elements = elements;
		this.jobs = jobs;
		this.takeoffs = takeoffs;
		this.transaction = transaction;
		this.comparison = comparison;
		this.wallTypes = wallTypes;
	}

	@Async("processingExecutor")
	public void run(Long jobId) {
		ProcessingJob job = transaction.execute(tx -> jobs.findById(jobId).orElseThrow());
		Long drawingSetId = job.getDrawingSetId();
		boolean onlyKeptViews = job.isOnlyKeptViews();
		try {
			DrawingSetFiles set = drawings.drawingSetFiles(drawingSetId).orElseThrow();
			List<LayerBlockMappingRef> mappingRefs = catalog.layerBlockMappings();
			List<Mapping> mappings = mappingRefs.stream()
				.map(m -> new Mapping(m.name(), m.elementType(), m.appliesTo()))
				.toList();
			Map<String, Long> mappingIds = mappingRefs.stream()
				.collect(Collectors.toMap(m -> pattern(m.name()), LayerBlockMappingRef::id, (a, b) -> a));
			transaction.executeWithoutResult(tx -> elements.deleteByViews(drawings.viewIds(drawingSetId)));

			Set<String> disciplines = set.drawings()
				.stream()
				.flatMap(d -> d.views().stream())
				.map(ViewRef::sheetDiscipline)
				.filter(Objects::nonNull)
				.collect(Collectors.toCollection(TreeSet::new));
			if (onlyKeptViews) {
				disciplines.addAll(drawings.inspectedDisciplines(drawingSetId));
			}
			for (DrawingFile drawing : set.drawings()) {
				phase(jobId, ProcessingJob.Phase.IDENTIFYING);
				Analysis analysis = aiService.analyze(drawing.file(), drawing.unit(), mappings,
						hints(drawing, disciplines).onlyKeptViews(onlyKeptViews).cancelledWhen(() -> stopped(jobId)));
				if (stopped(jobId)) {
					return;
				}
				phase(jobId, ProcessingJob.Phase.LOCATING);
				transaction.executeWithoutResult(tx -> {
					analysis.elements()
						.stream()
						.filter(ProcessingRunner::worthKeeping)
						.forEach(e -> elements.save(element(e, viewFor(e, analysis, drawing), mappingIds)));
					jobs.findById(jobId).orElseThrow().fileProcessed(analysis.leftOutCount());
					if (!analysis.heightSuggestions().isEmpty()) {
						drawings.replaceHeightSuggestions(drawing.id(), analysis.heightSuggestions()
							.stream()
							.map(h -> new HeightSuggestionRef(drawing.id(), h.elementClass(), h.parameter(),
									java.math.BigDecimal.valueOf(h.value()), h.floorLevel(), h.sheetCode(), h.viewTitle(),
									h.evidence()))
							.toList());
					}
				});
			}
			if (stopped(jobId)) {
				return;
			}
			phase(jobId, ProcessingJob.Phase.CALCULATING);
			transaction.executeWithoutResult(tx -> {
				comparison.compareWithPrevious(drawingSetId);
				wallTypes.suggest(drawingSetId);
				takeoffs.recalculate(drawingSetId);
				jobs.findById(jobId).orElseThrow().finish();
			});
		}
		catch (AiJobCancelledException ex) {
			log.info("Processing of drawing set {} stopped", drawingSetId);
		}
		catch (RuntimeException | Error ex) {
			log.error("Processing of drawing set {} failed", drawingSetId, ex);
			transaction.executeWithoutResult(tx -> jobs.findById(jobId).orElseThrow().fail(code(ex), message(ex)));
		}
	}

	private boolean stopped(Long jobId) {
		return !transaction.execute(tx -> jobs.findById(jobId).map(ProcessingJob::isRunning).orElse(false));
	}

	private static String code(Throwable ex) {
		if (ex instanceof BusinessRuleException rule) {
			return rule.getCode();
		}
		if (ex instanceof AiJobFailedException failed) {
			return failed.getCode();
		}
		return ex instanceof AiServiceUnavailableException ? "AI_SERVICE_UNAVAILABLE" : "PROCESSING_FAILED";
	}

	private void phase(Long jobId, ProcessingJob.Phase phase) {
		transaction.executeWithoutResult(tx -> jobs.findById(jobId).orElseThrow().enter(phase));
	}

	private static boolean worthKeeping(AnalyzedElement e) {
		return !ElementClasses.OTHER.equals(e.elementClass()) || !"OK".equals(e.reviewStatus())
				|| (e.warning() != null && !e.warning().isBlank());
	}

	static AnalysisHints hints(DrawingFile drawing, Set<String> disciplines) {
		Map<Long, List<ViewRef>> bySheet = new LinkedHashMap<>();
		drawing.views().forEach(v -> bySheet.computeIfAbsent(v.sheetId(), k -> new ArrayList<>()).add(v));
		List<LayoutSheet> layout = bySheet.values()
			.stream()
			.map(views -> new LayoutSheet(views.get(0).sheetCode(), views.get(0).sheetDiscipline(), views.stream()
				.map(v -> new LayoutView(v.title(), v.role(), v.discipline(), v.outline()))
				.toList()))
			.toList();
		return new AnalysisHints(disciplines, layout);
	}

	static Long viewFor(AnalyzedElement e, Analysis analysis, DrawingFile drawing) {
		List<ViewRef> views = drawing.views();
		if (e.viewIndex() != null && e.viewIndex() >= 0 && e.viewIndex() < views.size()
				&& analysis.views().size() == views.size()) {
			return views.get(e.viewIndex()).id();
		}
		return views
			.stream()
			.filter(v -> e.viewTitle() != null && e.viewTitle().equals(v.title())
					&& (e.sheetCode() == null || e.sheetCode().equals(v.sheetCode())))
			.findFirst()
			.orElse(drawing.views().get(0))
			.id();
	}

	private static DetectedElement element(AnalyzedElement e, Long viewId, Map<String, Long> mappingIds) {
		DetectedElement element = DetectedElement.detected(viewId, e.elementClass(), BigDecimal.valueOf(e.confidence()),
				ReviewStatus.valueOf(e.reviewStatus()), e.handles(),
				JSON.writeValueAsString(e.outline()), BigDecimal.valueOf(e.baseQuantity()), e.baseUnit(),
				e.sourceLayer(), e.blockName(), e.geometryHash(), alternatives(e),
				aiWarning(e));
		if (e.mappingName() != null) {
			element.recognizedBy(mappingIds.get(pattern(e.mappingName())));
		}
		if (e.unknownGroup() != null && !e.unknownGroup().isBlank()) {
			String group = e.unknownGroup().strip();
			element.inUnknownGroup(group.length() <= 200 ? group : group.substring(0, 200));
		}
		return element;
	}

	private static List<ClassAlternative> alternatives(AnalyzedElement e) {
		return e.alternatives() == null ? List.of()
				: e.alternatives()
					.stream()
					.map(a -> new ClassAlternative(a.elementClass(),
							BigDecimal.valueOf(a.confidence()).setScale(4, RoundingMode.HALF_UP)))
					.toList();
	}

	static String aiWarning(AnalyzedElement e) {
		if (e.warning() == null || e.warning().isBlank()) {
			return null;
		}
		String warning = e.warning().strip();
		return warning.length() <= 500 ? warning : warning.substring(0, 499) + "…";
	}

	static String pattern(String name) {
		return Normalizer.normalize(name, Normalizer.Form.NFKD)
			.replaceAll("\\p{M}", "")
			.replace(".", "")
			.toUpperCase(Locale.ROOT)
			.strip();
	}

	private static String message(Throwable ex) {
		return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
	}

}
