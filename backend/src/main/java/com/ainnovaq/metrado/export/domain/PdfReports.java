package com.ainnovaq.metrado.export.domain;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import com.ainnovaq.metrado.budget.BudgetFloorSummary;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.budget.BudgetView.Chapter;
import com.ainnovaq.metrado.budget.BudgetView.Item;
import com.ainnovaq.metrado.export.domain.ExportDocuments.BudgetDocument;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Element;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Header;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Line;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Section;
import com.ainnovaq.metrado.export.domain.ExportDocuments.TakeoffDocument;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class PdfReports {

	static final Locale PERU = Locale.forLanguageTag("es-PE");

	static final String COMPANY = "AINNOVAQ Grupo Corporativo S.A.C.";

	private static final BufferedImage LOGO = logo();

	private final Map<String, JasperReport> compiled = new ConcurrentHashMap<>();

	private static BufferedImage logo() {
		try (InputStream in = new ClassPathResource("reports/logo-ainnovaq.png").getInputStream()) {
			return ImageIO.read(in);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	byte[] takeoff(TakeoffDocument document) {
		List<Map<String, ?>> rows = new ArrayList<>();
		for (Section section : document.sections()) {
			rows.add(row("SECTION", null, section.title(), null, null, null, null, null));
			for (Line line : section.lines()) {
				rows.add(row("LINE", line.code(), line.name() + " (" + line.measure() + ")",
						line.wastePercentage().signum() > 0 ? "Desperdicio " + BudgetWorkbook.plain(line.wastePercentage()) + " %"
								: null,
						line.unit(), null, null, line.quantity()));
				boolean shade = false;
				for (Element e : line.elements()) {
					@SuppressWarnings("unchecked")
					Map<String, Object> element = (Map<String, Object>) row("ELEMENT", null, e.label(),
							Calculations.text(line, e), line.unit(), null, null, BigDecimal.valueOf(e.quantity()));
					element.put("shade", shade);
					shade = !shade;
					rows.add(element);
				}
			}
		}
		rows.add(row("SIGNATURE", null, document.header().architectName(), null, null, null, null, null));
		notes(rows, "Alertas por resolver antes de aprobar el metrado", document.alerts());
		return export("takeoff", document.header(), "PLANILLA DE METRADOS", rows);
	}

	byte[] budget(BudgetDocument document) {
		BudgetView budget = document.budget();
		List<Map<String, ?>> rows = new ArrayList<>();
		budget.chapters().forEach(c -> chapter(rows, c));
		rows.add(row("SPACER", null, null, null, null, null, null, null));
		rows.add(row("TOTAL", null, "COSTO DIRECTO", null, null, null, null, budget.directCost()));
		rows.add(row("TOTAL", null, "GASTOS GENERALES", percent(budget.overheadPercentage()), null, null, null,
				budget.overheadAmount()));
		rows.add(row("TOTAL", null, "UTILIDAD", percent(budget.profitPercentage()), null, null, null,
				budget.profitAmount()));
		rows.add(row("TOTAL", null, "SUBTOTAL", null, null, null, null, budget.subtotal()));
		rows.add(row("TOTAL", null, "IGV", percent(budget.vatPercentage()), null, null, null, budget.vatAmount()));
		rows.add(row("GRAND_TOTAL", null, "TOTAL", null, null, null, null, budget.total()));
		rows.add(row("IN_WORDS", null, AmountInWords.soles(budget.total()), null, null, null, null, null));
		rows.add(row("SIGNATURE", null, document.header().architectName(), null, null, null, null, null));
		floors(rows, document.floors());
		return export("budget", document.header(), "PRESUPUESTO", rows);
	}

	private static void floors(List<Map<String, ?>> rows, BudgetFloorSummary summary) {
		rows.add(row("PAGE_BREAK", null, null, null, null, null, null, null));
		rows.add(row("NOTE_TITLE", null, "RESUMEN DEL COSTO DIRECTO POR PISOS", null, null, null, null, null));
		for (BudgetFloorSummary.Floor floor : summary.floors()) {
			rows.add(row("FLOOR", null, Labels.floor(floor.floorLevel()), null, null, null, null, null));
			boolean shade = false;
			for (BudgetFloorSummary.ChapterAmounts c : floor.chapters()) {
				@SuppressWarnings("unchecked")
				Map<String, Object> line = (Map<String, Object>) amounts("FLOOR_CHAPTER", c.number(), c.name(), c.amounts());
				line.put("shade", shade);
				shade = !shade;
				rows.add(line);
			}
			rows.add(amounts("FLOOR_TOTAL", null, "SUBTOTAL " + Labels.floor(floor.floorLevel()), floor.total()));
		}
		rows.add(amounts("FLOOR_TOTAL", null, "TOTAL (COSTO DIRECTO)", summary.total()));
		if (summary.total().withoutBreakdown().signum() != 0) {
			rows.add(row("NOTE", null, "Parte de los costos unitarios no dice su mano de obra, materiales y equipo (S/ "
					+ BudgetWorkbook.plain(summary.total().withoutBreakdown()) + "): está en el parcial.", null, null,
					null, null, null));
		}
	}

	private static Map<String, ?> amounts(String kind, String number, String description, BudgetFloorSummary.Amounts a) {
		@SuppressWarnings("unchecked")
		Map<String, Object> row = (Map<String, Object>) row(kind, number, description, null, null, a.labor(), a.materials(),
				a.partial());
		row.put("equipment", a.equipment());
		return row;
	}

	private static void chapter(List<Map<String, ?>> rows, Chapter chapter) {
		String kind = chapter.number() != null && chapter.number().contains(".") ? "SUBCHAPTER" : "CHAPTER";
		rows.add(row(kind, chapter.number(), chapter.name(), null, null, null, null, chapter.subtotal()));
		chapter.chapters().forEach(c -> chapter(rows, c));
		boolean shade = false;
		for (Item item : chapter.items()) {
			@SuppressWarnings("unchecked")
			Map<String, Object> line = (Map<String, Object>) row("ITEM", item.number(), item.name(), null, item.unit(),
					item.quantity(), item.unitCost(), item.subtotal());
			line.put("shade", shade);
			shade = !shade;
			rows.add(line);
		}
	}

	private static void notes(List<Map<String, ?>> rows, String title, List<String> notes) {
		if (notes.isEmpty()) {
			return;
		}
		rows.add(row("NOTE_TITLE", null, title, null, null, null, null, null));
		notes.forEach(n -> rows.add(row("NOTE", null, n, null, null, null, null, null)));
	}

	private static Map<String, ?> row(String kind, String number, String description, String detail, String unit,
			BigDecimal quantity, BigDecimal price, BigDecimal amount) {
		Map<String, Object> row = new HashMap<>();
		row.put("kind", kind);
		row.put("number", number);
		row.put("description", description);
		row.put("detail", detail);
		row.put("unit", unit);
		row.put("quantity", quantity);
		row.put("price", price);
		row.put("amount", amount);
		return row;
	}

	private static String percent(BigDecimal value) {
		return BudgetWorkbook.plain(value) + " %";
	}

	private byte[] export(String template, Header header, String title, List<Map<String, ?>> rows) {
		Map<String, Object> parameters = new HashMap<>();
		parameters.put(JRParameter.REPORT_LOCALE, PERU);
		parameters.put("TITLE", title);
		parameters.put("PROJECT", header.projectName());
		parameters.put("CLIENT", header.client());
		parameters.put("ARCHITECT", header.architectName());
		parameters.put("DRAWINGS", "Versión " + header.drawingSetVersion());
		parameters.put("STATUS", header.status());
		parameters.put("DATE", ExportService.DATE.format(header.date()));
		parameters.put("COMPANY", COMPANY);
		parameters.put("LOGO", LOGO);
		try {
			return JasperExportManager.exportReportToPdf(
					JasperFillManager.fillReport(report(template), parameters, new JRMapCollectionDataSource(rows)));
		}
		catch (JRException ex) {
			throw new IllegalStateException("Could not print the " + template + " report", ex);
		}
	}

	private JasperReport report(String template) {
		return compiled.computeIfAbsent(template, name -> {
			try (InputStream in = new ClassPathResource("reports/" + name + ".jrxml").getInputStream()) {
				return JasperCompileManager.compileReport(in);
			}
			catch (IOException ex) {
				throw new UncheckedIOException(ex);
			}
			catch (JRException ex) {
				throw new IllegalStateException("The report template " + name + " does not compile", ex);
			}
		});
	}

}
