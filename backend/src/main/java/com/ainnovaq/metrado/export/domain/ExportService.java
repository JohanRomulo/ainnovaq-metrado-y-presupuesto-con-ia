package com.ainnovaq.metrado.export.domain;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.budget.BudgetLookup;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingFile;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingSetFiles;
import com.ainnovaq.metrado.export.domain.ExportDocuments.BudgetDocument;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Element;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Header;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Line;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Section;
import com.ainnovaq.metrado.export.domain.ExportDocuments.TakeoffDocument;
import com.ainnovaq.metrado.projects.ProjectLookup;
import com.ainnovaq.metrado.projects.ProjectLookup.ProjectSummary;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;
import com.ainnovaq.metrado.takeoff.TakeoffExport;
import com.ainnovaq.metrado.takeoff.TakeoffExport.ElementMeasure;
import com.ainnovaq.metrado.takeoff.TakeoffExport.LineCalculation;
import com.ainnovaq.metrado.takeoff.TakeoffLookup;
import com.ainnovaq.metrado.takeoff.TakeoffSheet;
import com.ainnovaq.metrado.takeoff.TakeoffStatus;

import org.springframework.stereotype.Service;

@Service
public class ExportService {

	public enum Format {

		XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"), PDF("application/pdf");

		private final String contentType;

		Format(String contentType) {
			this.contentType = contentType;
		}

		public String contentType() {
			return contentType;
		}

		String extension() {
			return name().toLowerCase();
		}

	}

	public record ExportFile(String fileName, String contentType, byte[] content) {
	}

	static final ZoneId LIMA = ZoneId.of("America/Lima");

	static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	private static final double TOLERANCE = 0.01;

	private final TakeoffLookup takeoffs;

	private final BudgetLookup budgets;

	private final DrawingLookup drawings;

	private final ProjectLookup projects;

	private final PdfReports pdf;

	public ExportService(TakeoffLookup takeoffs, BudgetLookup budgets, DrawingLookup drawings, ProjectLookup projects,
			PdfReports pdf) {
		this.takeoffs = takeoffs;
		this.budgets = budgets;
		this.drawings = drawings;
		this.projects = projects;
		this.pdf = pdf;
	}

	public ExportFile takeoff(Long takeoffId, Format format) {
		TakeoffExport export = takeoffs.takeoffExport(takeoffId)
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff", takeoffId));
		TakeoffSheet sheet = export.sheet();
		DrawingSetFiles set = drawingSet(sheet.drawingSetId());
		String status = sheet.status() == TakeoffStatus.APPROVED
				? "APROBADO EL " + DATE_TIME.format(sheet.approvedAt().atZone(LIMA))
				: "BORRADOR — PENDIENTE DE APROBACIÓN";
		TakeoffDocument document = new TakeoffDocument(header(set, status), sections(export, set),
				sheet.alerts().stream().map(a -> Labels.alert(a.level(), a.code(), a.message(), a.elementId())).toList());
		byte[] content = format == Format.XLSX ? TakeoffWorkbook.write(document) : pdf.takeoff(document);
		return new ExportFile(fileName("Metrado", document.header(), format), format.contentType(), content);
	}

	public ExportFile budget(Long budgetId, Format format) {
		BudgetView budget = budgets.view(budgetId);
		DrawingSetFiles set = drawingSet(takeoffs.drawingSetOfTakeoff(budget.takeoffId())
			.orElseThrow(() -> new ResourceNotFoundException("Takeoff", budget.takeoffId())));
		String status = "VERSIÓN " + budget.version() + ", GENERADO EL "
				+ DATE_TIME.format(budget.generatedAt().atZone(LIMA));
		BudgetDocument document = new BudgetDocument(header(set, status), budget, budgets.summaryByFloor(budgetId));
		byte[] content = format == Format.XLSX ? BudgetWorkbook.write(document) : pdf.budget(document);
		return new ExportFile(fileName("Presupuesto", document.header(), format), format.contentType(), content);
	}

	private DrawingSetFiles drawingSet(Long drawingSetId) {
		return drawings.drawingSetFiles(drawingSetId)
			.orElseThrow(() -> new ResourceNotFoundException("Drawing set", drawingSetId));
	}

	private Header header(DrawingSetFiles set, String status) {
		ProjectSummary project = projects.summary(set.projectId())
			.orElseThrow(() -> new ResourceNotFoundException("Project", set.projectId()));
		return new Header(project.name(), project.clientName(), project.clientDocument(), project.architectName(),
				set.version(), status, LocalDate.now(LIMA));
	}

	private static List<Section> sections(TakeoffExport export, DrawingSetFiles set) {
		Map<Long, DrawingFile> fileOfView = set.drawings()
			.stream()
			.flatMap(d -> d.views().stream().map(v -> Map.entry(v.id(), d)))
			.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a));
		List<Section> sections = new ArrayList<>();
		for (TakeoffSheet.Section section : export.sheet().sections()) {
			List<Line> lines = new ArrayList<>();
			for (TakeoffSheet.Line line : section.lines()) {
				if (line.removed()) {
					continue;
				}
				LineCalculation calculation = export.lines().get(line.id());
				List<Element> elements = new ArrayList<>(calculation == null ? List.of()
						: calculation.elements().stream().map(e -> element(e, fileOfView)).toList());
				if (calculation != null) {
					calculation.supportRows().forEach(r -> elements.add(support(r)));
				}
				double net = elements.stream().mapToDouble(Element::quantity).sum();
				double withWaste = net * (1 + line.wasteApplied().doubleValue() / 100);
				boolean matches = calculation != null
						&& Math.abs(withWaste - line.quantity().doubleValue()) <= TOLERANCE;
				lines.add(new Line(line.catalogCode(), line.workItemName(),
						(line.measure() == null ? "" : line.measure() + " · ") + Labels.elementClass(line.elementClass()),
						line.unit(),
						line.wasteApplied(), line.quantity(), calculation == null ? null : calculation.formula(),
						calculation == null ? null : calculation.ratio(), elements, matches));
			}
			if (!lines.isEmpty()) {
				sections.add(new Section(Labels.discipline(section.discipline()), lines));
			}
		}
		return sections;
	}

	private static Element element(ElementMeasure e, Map<Long, DrawingFile> fileOfView) {
		StringBuilder label = new StringBuilder(Labels.elementClass(e.elementClass())).append(' ').append(e.elementId());
		DrawingFile file = fileOfView.get(e.drawingViewId());
		if (file != null) {
			label.append(" · ").append(file.fileName());
		}
		if (e.sourceLayer() != null) {
			label.append(" · capa ").append(e.sourceLayer());
		}
		if (e.blockName() != null) {
			label.append(" · bloque ").append(e.blockName());
		}
		if (e.floorLevel() != null) {
			label.append(" · nivel ").append(e.floorLevel().stripTrailingZeros().toPlainString());
		}
		if (e.partial() != null) {
			label.append(" · ").append(e.partial());
		}
		return new Element(label.toString(), ElementClasses.PLAN_AREA_CONCRETE.contains(e.elementClass()), e.length(),
				e.width(), e.height(), e.planArea(), e.perimeter(), e.openings(), e.volume(), e.quantity());
	}

	private static Element support(TakeoffExport.SupportLine r) {
		String label = "Sustento: " + r.description() + " · " + r.times() + (r.times() == 1 ? " vez" : " veces")
				+ (r.kgPerM() == null ? "" : " · " + r.kgPerM().stripTrailingZeros().toPlainString() + " kg/m");
		return new Element(label, false, value(r.length()), value(r.width()), value(r.height()), 0, 0, 0, 0,
				r.quantity());
	}

	private static double value(java.math.BigDecimal v) {
		return v == null ? 0 : v.doubleValue();
	}

	private static String fileName(String document, Header header, Format format) {
		String project = header.projectName().replaceAll("[\\\\/:*?\"<>|]", "-").trim();
		return document + " - " + project + " - planos v" + header.drawingSetVersion() + "." + format.extension();
	}

}
