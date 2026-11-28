package com.ainnovaq.metrado.drawings.domain;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.ainnovaq.metrado.drawings.Discipline;
import com.ainnovaq.metrado.drawings.DrawingInspection;
import com.ainnovaq.metrado.drawings.DrawingLayout;
import com.ainnovaq.metrado.drawings.InstallationSystem;
import com.ainnovaq.metrado.drawings.DrawingInspection.SheetDetails;
import com.ainnovaq.metrado.drawings.DrawingInspection.ViewDetails;
import com.ainnovaq.metrado.drawings.DrawingSetDetails;
import com.ainnovaq.metrado.drawings.DrawingSetDetails.DrawingDetails;
import com.ainnovaq.metrado.drawings.DrawingSetDetails.EarlierCopy;
import com.ainnovaq.metrado.drawings.DrawingSheets;
import com.ainnovaq.metrado.drawings.FloorLevels;
import com.ainnovaq.metrado.drawings.FloorRead;
import com.ainnovaq.metrado.drawings.ProcessedViews;
import com.ainnovaq.metrado.drawings.ViewRole;
import com.ainnovaq.metrado.drawings.storage.DrawingStorage;
import com.ainnovaq.metrado.drawings.storage.DrawingStorage.StoredFile;
import com.ainnovaq.metrado.projects.ProjectLookup;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedHeight;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedLayout;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedSheet;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedView;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Inspection;
import com.ainnovaq.metrado.shared.aiservice.DrawingReader;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
public class DrawingService {

	public static final Set<String> UNITS = Set.of("m", "cm", "mm", "dm", "in", "ft");

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final DrawingSetRepository drawingSets;

	private final DrawingRepository drawings;

	private final DrawingStorage storage;

	private final DrawingReader aiService;

	private final ProjectLookup projects;

	private final SheetRepository sheets;

	private final DrawingViewRepository views;

	private final InspectionSnapshotRepository inspections;

	private final HeightSuggestionRepository heights;

	private final ObjectProvider<ProcessedViews> processedViews;

	public DrawingService(DrawingSetRepository drawingSets, DrawingRepository drawings, DrawingStorage storage,
			DrawingReader aiService, ProjectLookup projects, SheetRepository sheets, DrawingViewRepository views,
			InspectionSnapshotRepository inspections, HeightSuggestionRepository heights,
			ObjectProvider<ProcessedViews> processedViews) {
		this.drawingSets = drawingSets;
		this.drawings = drawings;
		this.storage = storage;
		this.aiService = aiService;
		this.projects = projects;
		this.sheets = sheets;
		this.views = views;
		this.inspections = inspections;
		this.heights = heights;
		this.processedViews = processedViews;
	}

	public DrawingSetDetails upload(Long projectId, String description, List<MultipartFile> files) {
		if (!projects.exists(projectId)) {
			throw new ResourceNotFoundException("Project", projectId);
		}
		if (files == null || files.isEmpty() || files.stream().allMatch(MultipartFile::isEmpty)) {
			throw new BusinessRuleException("NO_FILES", "Upload at least one DXF file");
		}
		for (MultipartFile file : files) {
			if (!isDxfName(file.getOriginalFilename())) {
				throw new BusinessRuleException("UNSUPPORTED_FILE_TYPE",
						"Only .dxf or .dxf.gz files are accepted: " + file.getOriginalFilename());
			}
		}

		int version = drawingSets.findLastVersion(projectId) + 1;
		DrawingSet set = new DrawingSet(projectId, version, description);
		try {
			Set<String> hashes = new HashSet<>();
			for (MultipartFile file : files) {
				StoredFile stored = storeFile(file, projectId, version);
				if (!hashes.add(stored.sha256())) {
					throw new BusinessRuleException("DUPLICATE_FILE_IN_SET",
							"The same drawing was uploaded twice: " + file.getOriginalFilename());
				}
				set.addDrawing(file.getOriginalFilename(), stored.relativePath(), stored.sha256(),
						stored.originalSize(), stored.storedSize());
			}
			drawingSets.saveAndFlush(set);
			projects.drawingSetUploaded(projectId);
		}
		catch (RuntimeException ex) {
			storage.deleteSet(projectId, version);
			throw ex;
		}
		return details(set);
	}

	@Transactional(readOnly = true)
	public DrawingSetDetails get(Long drawingSetId) {
		return details(findSet(drawingSetId));
	}

	@Transactional(readOnly = true)
	public List<DrawingSetDetails> listByProject(Long projectId) {
		if (!projects.exists(projectId)) {
			throw new ResourceNotFoundException("Project", projectId);
		}
		return drawingSets.findByProjectIdOrderByVersionDesc(projectId).stream().map(this::details).toList();
	}

	public List<DrawingInspection> inspect(Long drawingSetId) {
		DrawingSet set = findSet(drawingSetId);
		set.getDrawings().forEach(drawing -> {
			boolean render = UNITS.stream().noneMatch(u -> storage.cachedSvg(drawing.getFilePath(), u).isPresent());
			if (!render && inspections.findById(drawing.getId()).filter(InspectionSnapshot::canAnswerAgain).isPresent()) {
				return;
			}
			Inspection inspection = aiService.inspect(storage.resolve(drawing.getFilePath()), render);
			requireSupportedVersion(drawing, inspection.dxfVersion());
			if (inspection.svg() != null && inspection.svgUnit() != null) {
				storage.cacheSvg(drawing.getFilePath(), inspection.svgUnit(),
						Base64.getDecoder().decode(inspection.svg()));
				storage.cacheLayouts(drawing.getFilePath(),
						inspection.layouts().stream().map(InspectedLayout::name).toList(),
						inspection.layouts().stream().map(l -> Base64.getDecoder().decode(l.svg())).toList());
			}
			saveSnapshot(drawing, inspection);
			saveHeights(drawing, inspection);
			if (drawing.getSheets().isEmpty()) {
				inspection.sheets().forEach(sheet -> addSheet(drawing, sheet));
			}
		});
		drawingSets.flush();
		return set.getDrawings().stream().map(this::inspection).toList();
	}

	public DrawingDetails confirmUnits(Long drawingId, String unit, String scale) {
		if (!UNITS.contains(unit)) {
			throw new BusinessRuleException("INVALID_UNIT", "Unit must be one of " + String.join(", ", UNITS));
		}
		Drawing drawing = findDrawing(drawingId);
		drawing.confirmUnits(unit, scale);
		InspectionSnapshot snapshot = inspections.findById(drawingId).orElse(null);
		rescaleOutlines(drawing, snapshot, unit);
		return drawingDetails(drawing, Map.of(), snapshot);
	}

	private static void rescaleOutlines(Drawing drawing, InspectionSnapshot snapshot, String unit) {
		if (snapshot == null || snapshot.getOutlineUnit() == null || snapshot.getOutlineUnit().equals(unit)) {
			return;
		}
		Double from = UnitCheck.FACTORS.get(snapshot.getOutlineUnit());
		Double to = UnitCheck.FACTORS.get(unit);
		if (from == null || to == null) {
			return;
		}
		double ratio = to / from;
		for (Sheet sheet : drawing.getSheets()) {
			sheet.outline(json(scaled(points(sheet.getOutline()), ratio)));
			sheet.getViews().forEach(v -> v.outline(json(scaled(points(v.getOutline()), ratio))));
		}
		snapshot.outlinesIn(unit);
	}

	private static List<List<Double>> scaled(List<List<Double>> points, double ratio) {
		return points.isEmpty() ? null : points.stream().map(p -> List.of(p.get(0) * ratio, p.get(1) * ratio)).toList();
	}

	@Transactional(readOnly = true)
	public List<DrawingSheets> sheets(Long drawingSetId) {
		List<Drawing> files = findSet(drawingSetId).getDrawings();
		Map<Long, Long> counts = elementCounts(files.stream().flatMap(d -> d.getSheets().stream()).toList());
		return files.stream()
			.map(d -> new DrawingSheets(d.getId(), d.getFileName(),
					d.getSheets().stream().map(sheet -> sheet(sheet, counts)).toList()))
			.toList();
	}

	@Transactional(readOnly = true)
	public List<FloorRead> floorsRead(Long drawingSetId) {
		DrawingSet set = drawingSets.findById(drawingSetId)
			.orElseThrow(() -> new ResourceNotFoundException("DrawingSet", drawingSetId));
		return heights.findByDrawingIdInOrderById(set.getDrawings().stream().map(Drawing::getId).toList())
			.stream()
			.filter(h -> h.getFloorLevel() != null && "HEIGHT".equals(h.getParameter())
					&& "COLUMN".equals(h.getElementClass()))
			.map(h -> new FloorRead(h.getSheetCode(), h.getViewTitle(), h.getFloorLevel(), h.getValue(),
					h.getEvidence()))
			.toList();
	}

	public SheetDetails updateSheet(Long sheetId, String code, String name, Discipline discipline, boolean confirmed) {
		Sheet sheet = findSheet(sheetId);
		sheet.update(blankToNull(code), blankToNull(name), discipline, confirmed);
		return sheet(sheet, elementCounts(List.of(sheet)));
	}

	public ViewDetails updateView(Long viewId, String title, ViewRole role, Discipline discipline, String floorLevel,
			String floorLevelTo, InstallationSystem system, String scale, boolean confirmed) {
		DrawingView view = findView(viewId);
		String from = role == ViewRole.PLAN ? blankToNull(floorLevel) : null;
		String to = from == null ? null : blankToNull(floorLevelTo);
		if (to != null && FloorLevels.range(from, to).isEmpty()) {
			throw new BusinessRuleException("FLOOR_RANGE_INVALID",
					"The last floor of the plan must be above its first floor");
		}
		Discipline effective = discipline != null ? discipline : view.effectiveDiscipline();
		boolean installations = role == ViewRole.PLAN
				&& (effective == Discipline.PLUMBING || effective == Discipline.ELECTRICAL);
		view.update(blankToNull(title), role, discipline, from, to, installations ? system : null, blankToNull(scale),
				confirmed);
		return view(view, elementCounts(List.of(view.getSheet())));
	}

	public SheetDetails addSheet(Long drawingId, String code, String name, Discipline discipline,
			List<List<Double>> outline) {
		Drawing drawing = findDrawing(drawingId);
		processedViews.getObject().requireChangeable(drawing.getDrawingSet().getId());
		String frame = json(requireOutline(outline));
		Sheet sheet = drawing.addSheet(blankToNull(code), blankToNull(name), discipline, frame);
		sheet.addView(blankToNull(name), ViewRole.OTHER, null, null, null, frame, null);
		drawings.flush();
		return sheet(sheet, Map.of());
	}

	public ViewDetails addView(Long sheetId, String title, ViewRole role, Discipline discipline, String floorLevel,
			String scale, List<List<Double>> outline) {
		Sheet sheet = findSheet(sheetId);
		processedViews.getObject().requireChangeable(setOf(sheet));
		DrawingView view = sheet.addView(blankToNull(title), role, discipline,
				role == ViewRole.PLAN ? blankToNull(floorLevel) : null,
				blankToNull(scale), json(requireOutline(outline)), null);
		sheets.flush();
		return view(view, Map.of());
	}

	public void removeSheet(Long sheetId, boolean withElements) {
		Sheet sheet = findSheet(sheetId);
		Drawing drawing = sheet.getDrawing();
		removeViews(drawing, sheet.getViews(), withElements);
		drawing.removeSheet(sheet);
	}

	public void removeView(Long viewId, boolean withElements) {
		DrawingView view = findView(viewId);
		removeViews(view.getSheet().getDrawing(), List.of(view), withElements);
		view.getSheet().removeView(view);
	}

	private void removeViews(Drawing drawing, List<DrawingView> removed, boolean withElements) {
		ProcessedViews processed = processedViews.getObject();
		Long drawingSetId = drawing.getDrawingSet().getId();
		processed.requireChangeable(drawingSetId);
		long left = drawing.getSheets().stream().mapToLong(s -> s.getViews().size()).sum() - removed.size();
		if (left < 1) {
			throw new BusinessRuleException("LAST_VIEW",
					"Every drawing needs at least one view: frame another one before removing this");
		}
		List<Long> ids = removed.stream().map(DrawingView::getId).toList();
		long elements = processed.elementCounts(ids).values().stream().mapToLong(Long::longValue).sum();
		if (elements > 0 && !withElements) {
			throw new BusinessRuleException("VIEW_HAS_ELEMENTS", elements
					+ " processed elements are in it; confirm to remove them and process the drawings again");
		}
		processed.removeElements(drawingSetId, ids);
	}

	public SheetDetails changeSheetOutline(Long sheetId, List<List<Double>> outline) {
		Sheet sheet = findSheet(sheetId);
		processedViews.getObject().requireChangeable(setOf(sheet));
		List<List<Double>> after = requireOutline(outline);
		double[] shift = shift(points(sheet.getOutline()), after);
		if (shift != null) {
			sheet.getViews().forEach(v -> v.outline(json(moved(points(v.getOutline()), shift))));
		}
		sheet.outline(json(after));
		return sheet(sheet, elementCounts(List.of(sheet)));
	}

	public ViewDetails changeViewOutline(Long viewId, List<List<Double>> outline) {
		DrawingView view = findView(viewId);
		processedViews.getObject().requireChangeable(setOf(view.getSheet()));
		view.outline(json(requireOutline(outline)));
		return view(view, elementCounts(List.of(view.getSheet())));
	}

	public List<DrawingSheets> confirmSheets(Long drawingSetId) {
		DrawingSet set = findSet(drawingSetId);
		if (set.getDrawings().stream().allMatch(d -> d.getSheets().isEmpty())) {
			throw new BusinessRuleException("NOT_INSPECTED", "Inspect the drawings before confirming their sheets");
		}
		set.getDrawings().stream().flatMap(d -> d.getSheets().stream()).forEach(s -> {
			s.update(s.getCode(), s.getName(), s.getDiscipline(), true);
			s.getViews().forEach(v -> v.update(v.getTitle(), v.getRole(), v.getDiscipline(), v.getFloorLevel(),
					v.getFloorLevelTo(), v.getSystem(), v.getScale(), true));
		});
		return sheets(drawingSetId);
	}

	private Map<Long, Long> elementCounts(Collection<Sheet> of) {
		List<Long> ids = of.stream().flatMap(s -> s.getViews().stream()).map(DrawingView::getId).toList();
		return ids.isEmpty() ? Map.of() : processedViews.getObject().elementCounts(ids);
	}

	private static SheetDetails sheet(Sheet s, Map<Long, Long> counts) {
		return new SheetDetails(s.getId(), s.getCode(), s.getName(), s.getDiscipline(), s.isConfirmed(),
				points(s.getOutline()), s.getViews().stream().map(v -> view(v, counts)).toList());
	}

	private static ViewDetails view(DrawingView v, Map<Long, Long> counts) {
		return new ViewDetails(v.getId(), v.getTitle(), v.getRole(), v.getDiscipline(), v.effectiveDiscipline(),
				v.getFloorLevel(), v.getFloorLevelTo(), v.getSystem(), v.getScale(),
				v.getConfidence(), v.isConfirmed(), points(v.getOutline()), counts.getOrDefault(v.getId(), 0L));
	}

	private static List<List<Double>> requireOutline(List<List<Double>> outline) {
		boolean valid = outline != null && outline.size() >= 3 && outline.stream()
			.allMatch(p -> p != null && p.size() == 2 && p.stream().allMatch(c -> c != null && Double.isFinite(c)));
		if (!valid || Math.abs(area(outline)) <= 0) {
			throw new BusinessRuleException("INVALID_OUTLINE", "A frame needs at least three points enclosing an area");
		}
		return outline;
	}

	static double area(List<List<Double>> polygon) {
		double sum = 0;
		for (int i = 0; i < polygon.size(); i++) {
			List<Double> p = polygon.get(i);
			List<Double> q = polygon.get((i + 1) % polygon.size());
			sum += p.get(0) * q.get(1) - q.get(0) * p.get(1);
		}
		return sum / 2;
	}

	private static double[] box(List<List<Double>> points) {
		double[] box = { Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
		for (List<Double> p : points) {
			box[0] = Math.min(box[0], p.get(0));
			box[1] = Math.min(box[1], p.get(1));
			box[2] = Math.max(box[2], p.get(0));
			box[3] = Math.max(box[3], p.get(1));
		}
		return box;
	}

	private static double[] shift(List<List<Double>> before, List<List<Double>> after) {
		if (before.isEmpty()) {
			return null;
		}
		double[] a = box(before);
		double[] b = box(after);
		double tolerance = 1e-6 * Math.max(a[2] - a[0], a[3] - a[1]);
		boolean sameSize = Math.abs((a[2] - a[0]) - (b[2] - b[0])) <= tolerance
				&& Math.abs((a[3] - a[1]) - (b[3] - b[1])) <= tolerance;
		boolean moved = Math.abs(b[0] - a[0]) > tolerance || Math.abs(b[1] - a[1]) > tolerance;
		return sameSize && moved ? new double[] { b[0] - a[0], b[1] - a[1] } : null;
	}

	private static List<List<Double>> moved(List<List<Double>> points, double[] shift) {
		return points.isEmpty() ? null
				: points.stream().map(p -> List.<Double>of(p.get(0) + shift[0], p.get(1) + shift[1])).toList();
	}

	private Sheet findSheet(Long id) {
		return sheets.findById(id).orElseThrow(() -> new ResourceNotFoundException("Sheet", id));
	}

	private DrawingView findView(Long id) {
		return views.findById(id).orElseThrow(() -> new ResourceNotFoundException("Drawing view", id));
	}

	private static Long setOf(Sheet sheet) {
		return sheet.getDrawing().getDrawingSet().getId();
	}

	static List<List<Double>> points(String outline) {
		if (outline == null || outline.isBlank()) {
			return List.of();
		}
		return Arrays.stream(JSON.readValue(outline, double[][].class)).map(p -> List.of(p[0], p[1])).toList();
	}

	static final Map<String, String> DXF_VERSIONS = Map.of("AC1009", "R12", "AC1012", "R13", "AC1014", "R14",
			"AC1015", "2000", "AC1018", "2004", "AC1021", "2007", "AC1024", "2010", "AC1027", "2013", "AC1032", "2018");

	private static void requireSupportedVersion(Drawing drawing, String dxfVersion) {
		if (!DXF_VERSIONS.containsKey(dxfVersion)) {
			throw new BusinessRuleException("UNSUPPORTED_DXF_VERSION", drawing.getFileName() + " is a DXF "
					+ dxfVersion + "; save it as DXF R12 to 2018 (AutoCAD: Save as → DXF 2018)");
		}
	}

	private void requireFile(Drawing drawing) {
		if (!storage.exists(drawing.getFilePath())) {
			throw new BusinessRuleException("DRAWING_FILE_REMOVED",
					drawing.getFileName() + " was removed by the retention of delivered projects");
		}
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	@Transactional(readOnly = true)
	public byte[] svg(Long drawingId) {
		Drawing drawing = findDrawing(drawingId);
		String unit = drawing.getUnit();
		Optional<byte[]> cached = storage.cachedSvg(drawing.getFilePath(), unit);
		if (cached.isPresent()) {
			return cached.get();
		}
		for (String from : UNITS) {
			Optional<byte[]> other = storage.cachedSvg(drawing.getFilePath(), from);
			if (other.isEmpty()) {
				continue;
			}
			if (unit == null) {
				return other.get();
			}
			byte[] scaled = SvgScale.scaled(other.get(), UnitCheck.FACTORS.get(unit) / UnitCheck.FACTORS.get(from));
			if (scaled != null) {
				storage.cacheSvg(drawing.getFilePath(), unit, scaled);
				return scaled;
			}
		}
		requireFile(drawing);
		byte[] svg = SvgScale.gzip(aiService.renderSvg(storage.resolve(drawing.getFilePath()), unit));
		storage.cacheSvg(drawing.getFilePath(), unit, svg);
		return svg;
	}

	@Transactional(readOnly = true)
	public List<DrawingLayout> layouts(Long drawingId) {
		List<String> names = storage.layoutNames(findDrawing(drawingId).getFilePath());
		return IntStream.range(0, names.size()).mapToObj(i -> new DrawingLayout(i, names.get(i))).toList();
	}

	@Transactional(readOnly = true)
	public byte[] layoutSvg(Long drawingId, int index) {
		return storage.cachedLayout(findDrawing(drawingId).getFilePath(), index)
			.orElseThrow(() -> new ResourceNotFoundException("Layout", (long) index));
	}

	private StoredFile storeFile(MultipartFile file, Long projectId, int version) {
		try (InputStream in = file.getInputStream()) {
			return storage.store(in, projectId, version);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private void addSheet(Drawing drawing, InspectedSheet inspected) {
		Sheet sheet = drawing.addSheet(inspected.code(), inspected.name(), parse(Discipline.class,
				inspected.discipline()), json(inspected.outline()));
		for (InspectedView view : inspected.views()) {
			ViewRole role = parse(ViewRole.class, view.role());
			ViewRole found = role == null ? ViewRole.OTHER : role;
			List<String> range = found == ViewRole.PLAN ? FloorLevels.rangeInTitle(view.title()) : List.of();
			String floor = found != ViewRole.PLAN ? null
					: range.isEmpty() ? FloorLevels.normalize(view.floorLevel()) : range.get(0);
			DrawingView added = sheet.addView(view.title(), found, parse(Discipline.class, view.discipline()), floor,
					view.scale(), json(view.outline()),
					view.confidence() == null ? null : BigDecimal.valueOf(view.confidence()));
			if (range.size() > 1) {
				added.floorRange(range.get(range.size() - 1));
			}
			Discipline own = added.effectiveDiscipline();
			if (found == ViewRole.PLAN && (own == Discipline.PLUMBING || own == Discipline.ELECTRICAL)) {
				added.system(InstallationSystem.inTitle(view.title()));
			}
		}
	}

	private void saveSnapshot(Drawing drawing, Inspection inspection) {
		InspectionSnapshot snapshot = inspections.findById(drawing.getId())
			.orElseGet(() -> new InspectionSnapshot(drawing.getId()));
		List<Double> min = inspection.extent().min();
		List<Double> max = inspection.extent().max();
		String estimated = inspection.estimatedUnit() != null ? inspection.estimatedUnit() : inspection.detectedUnit();
		snapshot.update(inspection.dxfVersion(), inspection.declaredUnit(), estimated, max.get(0) - min.get(0),
				max.get(1) - min.get(1));
		Double factor = UnitCheck.FACTORS.get(inspection.detectedUnit());
		double[] largest = largestSheet(inspection.sheets());
		if (drawing.getSheets().isEmpty()) {
			snapshot.outlinesIn(inspection.detectedUnit());
		}
		if (factor != null && largest != null) {
			snapshot.updateSheets(inspection.sheets().size(), largest[0] / factor, largest[1] / factor);
		}
		else {
			snapshot.updateSheets(inspection.sheets() == null ? 1 : inspection.sheets().size(), null, null);
		}
		snapshot.foundDisciplines(disciplinesOf(inspection.sheets()));
		snapshot.answered(inspection.entityCount(), inspection.detectedUnit(), inspection.unitSource(),
				inspection.suggestedScale(), inspection.extent().widthM(), inspection.extent().heightM());
		inspections.save(snapshot);
	}

	private static Set<String> disciplinesOf(List<InspectedSheet> sheets) {
		Set<String> found = new HashSet<>();
		for (InspectedSheet sheet : sheets == null ? List.<InspectedSheet>of() : sheets) {
			addDiscipline(found, sheet.discipline());
			for (InspectedView view : sheet.views() == null ? List.<InspectedView>of() : sheet.views()) {
				addDiscipline(found, view.discipline());
			}
		}
		return found;
	}

	private static void addDiscipline(Set<String> found, String discipline) {
		Discipline parsed = parse(Discipline.class, discipline);
		if (parsed != null) {
			found.add(parsed.name());
		}
	}

	private void saveHeights(Drawing drawing, Inspection inspection) {
		heights.deleteByDrawing(drawing.getId());
		for (InspectedHeight h : inspection.heightSuggestions()) {
			if (h.elementClass() == null || !("HEIGHT".equals(h.parameter()) || "THICKNESS".equals(h.parameter()))) {
				continue;
			}
			heights.save(new HeightSuggestion(drawing.getId(), h.elementClass(), h.parameter(),
					BigDecimal.valueOf(h.value()), h.floorLevel(), h.sheetCode(), h.viewTitle(), h.evidence()));
		}
	}

	private static double[] largestSheet(List<InspectedSheet> sheets) {
		double[] largest = null;
		for (InspectedSheet sheet : sheets == null ? List.<InspectedSheet>of() : sheets) {
			if (sheet.outline() == null || sheet.outline().isEmpty()) {
				continue;
			}
			double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
			for (List<Double> p : sheet.outline()) {
				x0 = Math.min(x0, p.get(0));
				y0 = Math.min(y0, p.get(1));
				x1 = Math.max(x1, p.get(0));
				y1 = Math.max(y1, p.get(1));
			}
			if (largest == null || (x1 - x0) * (y1 - y0) > largest[0] * largest[1]) {
				largest = new double[] { x1 - x0, y1 - y0 };
			}
		}
		return largest;
	}

	private DrawingSet findSet(Long id) {
		return drawingSets.findById(id).orElseThrow(() -> new ResourceNotFoundException("Drawing set", id));
	}

	private Drawing findDrawing(Long id) {
		return drawings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Drawing", id));
	}

	private DrawingSetDetails details(DrawingSet set) {
		Set<String> hashes = set.getDrawings().stream().map(Drawing::getFileHash).collect(Collectors.toSet());
		Map<String, List<EarlierCopy>> copies = hashes.isEmpty() ? Map.of()
				: drawings.findCopiesInOtherSets(set.getProjectId(), set.getId(), hashes)
					.stream()
					.filter(d -> d.getDrawingSet().getVersion() < set.getVersion())
					.collect(Collectors.groupingBy(Drawing::getFileHash, Collectors.mapping(
							d -> new EarlierCopy(d.getDrawingSet().getVersion(), d.getFileName()),
							Collectors.toList())));
		Map<Long, InspectionSnapshot> snapshots = inspections
			.findAllById(set.getDrawings().stream().map(Drawing::getId).toList())
			.stream()
			.collect(Collectors.toMap(InspectionSnapshot::getDrawingId, Function.identity()));
		return new DrawingSetDetails(set.getId(), set.getProjectId(), set.getVersion(), set.getUploadedAt(),
				set.getDescription(),
				set.getDrawings().stream().map(d -> drawingDetails(d, copies, snapshots.get(d.getId()))).toList());
	}

	private static DrawingDetails drawingDetails(Drawing d, Map<String, List<EarlierCopy>> copies,
			InspectionSnapshot snapshot) {
		return new DrawingDetails(d.getId(), d.getFileName(), d.getFileHash(), d.getOriginalSize(), d.getStoredSize(),
				d.getUnit(), d.getScale(), copies.getOrDefault(d.getFileHash(), List.of()),
				UnitCheck.check(snapshot, d.getUnit(), d.getScale()));
	}

	private DrawingInspection inspection(Drawing d) {
		Map<Long, Long> counts = elementCounts(d.getSheets());
		List<SheetDetails> sheets = d.getSheets().stream().map(sheet -> sheet(sheet, counts)).toList();
		InspectionSnapshot s = inspections.findById(d.getId()).orElseThrow();
		return new DrawingInspection(d.getId(), d.getFileName(), s.getDxfVersion(), s.getEntityCount(),
				s.getDeclaredUnit(), s.getDetectedUnit(), s.getUnitSource(), s.getSuggestedScale(), s.getWidthM(),
				s.getHeightM(), d.getUnit(), d.getScale(), UnitCheck.check(s, d.getUnit(), d.getScale()), sheets);
	}

	private static boolean isDxfName(String name) {
		String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".dxf") || lower.endsWith(".dxf.gz");
	}

	private static <E extends Enum<E>> E parse(Class<E> type, String value) {
		if (value == null) {
			return null;
		}
		try {
			return Enum.valueOf(type, value);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static String json(List<List<Double>> points) {
		if (points == null) {
			return null;
		}
		Function<List<Double>, String> point = p -> "[" + p.get(0) + "," + p.get(1) + "]";
		return points.stream().map(point).collect(Collectors.joining(",", "[", "]"));
	}

}
