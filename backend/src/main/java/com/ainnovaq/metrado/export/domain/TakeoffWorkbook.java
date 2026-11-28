package com.ainnovaq.metrado.export.domain;

import static com.ainnovaq.metrado.export.domain.ExcelSheets.cell;
import static com.ainnovaq.metrado.export.domain.ExcelSheets.formula;
import static com.ainnovaq.metrado.export.domain.ExcelSheets.number;
import static com.ainnovaq.metrado.export.domain.ExcelSheets.ref;

import java.util.ArrayList;
import java.util.List;

import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Element;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Line;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Section;
import com.ainnovaq.metrado.export.domain.ExportDocuments.TakeoffDocument;

import org.apache.poi.ss.usermodel.Sheet;

final class TakeoffWorkbook {

	static final int CODE = 0, DESCRIPTION = 1, UNIT = 2, TIMES = 3, LENGTH = 4, WIDTH = 5, HEIGHT = 6, AREA = 7,
			PERIMETER = 8, OPENINGS = 9, VOLUME = 10, RATIO = 11, PARTIAL = 12, WASTE = 13, TOTAL = 14;

	static final int FIRST_ROW = 8;

	private static final String[] TITLES = { "Código", "Descripción", "Und.", "N.º veces", "Largo (m)", "Ancho (m)",
			"Alto (m)", "Área (m²)", "Perímetro (m)", "Vanos (m²)", "Volumen (m³)", "Cuantía (kg/m³)", "Parcial",
			"Desperdicio (%)", "Total" };

	private static final int[] WIDTHS = { 14, 60, 7, 9, 10, 10, 10, 10, 11, 10, 11, 11, 12, 11, 13 };

	private record Total(Line line, String cell) {
	}

	private TakeoffWorkbook() {
	}

	static byte[] write(TakeoffDocument document) {
		ExcelSheets excel = new ExcelSheets();
		List<Total> totals = new ArrayList<>();
		for (Section section : document.sections()) {
			totals.addAll(section(excel, document, section));
		}
		summary(excel, document, totals);
		excel.workbook.setSheetOrder("RESUMEN", 0);
		excel.workbook.setActiveSheet(0);
		excel.workbook.setSelectedTab(0);
		if (!document.alerts().isEmpty()) {
			Sheet notes = excel.sheet("OBSERVACIONES", "OBSERVACIONES DEL METRADO", document.header(), new int[] { 120 });
			int row = FIRST_ROW;
			cell(notes, row++, 0, "Alertas que quedan por resolver antes de aprobar el metrado:", excel.label);
			for (String alert : document.alerts()) {
				cell(notes, row++, 0, alert, excel.text);
			}
		}
		return excel.bytes();
	}

	private static List<Total> section(ExcelSheets excel, TakeoffDocument document, Section section) {
		Sheet sheet = excel.sheet(sheetName(section.title()), "PLANILLA DE METRADOS — " + section.title(),
				document.header(), WIDTHS);
		excel.headerRow(sheet, FIRST_ROW - 1, TITLES);
		String quotedName = "'" + sheet.getSheetName() + "'!";
		List<Total> totals = new ArrayList<>();
		int row = FIRST_ROW;
		for (Line line : section.lines()) {
			int lineRow = row++;
			cell(sheet, lineRow, CODE, line.code(), excel.bold);
			String note = line.breakdownMatches() || line.elements().isEmpty() ? ""
					: " — cantidad aprobada: la regla de metrado cambió después de la aprobación";
			cell(sheet, lineRow, DESCRIPTION, line.name() + " (" + line.measure() + ")" + note, excel.bold);
			cell(sheet, lineRow, UNIT, line.unit(), excel.bold);
			number(sheet, lineRow, WASTE, line.wastePercentage(), excel.number);
			int first = row;
			for (Element element : line.elements()) {
				element(excel, sheet, row++, line, element);
			}
			if (line.elements().isEmpty()) {
				number(sheet, lineRow, PARTIAL, line.quantity(), excel.boldNumber);
			}
			else {
				formula(sheet, lineRow, PARTIAL, "SUM(" + ref(first, PARTIAL) + ":" + ref(row - 1, PARTIAL) + ")",
						excel.boldNumber);
			}
			if (line.breakdownMatches()) {
				formula(sheet, lineRow, TOTAL,
						"ROUND(" + ref(lineRow, PARTIAL) + "*(1+" + ref(lineRow, WASTE) + "/100),4)", excel.boldNumber);
			}
			else {
				number(sheet, lineRow, TOTAL, line.quantity(), excel.boldNumber);
			}
			totals.add(new Total(line, quotedName + ref(lineRow, TOTAL)));
			row++;
		}
		return totals;
	}

	private static void element(ExcelSheets excel, Sheet sheet, int row, Line line, Element e) {
		cell(sheet, row, DESCRIPTION, "   " + e.label(), excel.text);
		cell(sheet, row, UNIT, line.unit(), null);
		TakeoffFormula formula = line.formula();
		boolean twoSides = formula == TakeoffFormula.TWO_SIDES_LENGTH_X_HEIGHT
				|| formula == TakeoffFormula.WALL_TWO_FACES;
		number(sheet, row, TIMES, twoSides ? 2 : 1, excel.number);
		String times = ref(row, TIMES);
		String partial = switch (formula) {
			case PLAN_AREA_X_HEIGHT -> times + "*" + put(excel, sheet, row, AREA, e.planArea()) + "*"
					+ put(excel, sheet, row, HEIGHT, e.height());
			case PLAN_AREA -> times + "*" + put(excel, sheet, row, AREA, e.planArea());
			case PERIMETER_X_HEIGHT -> times + "*" + put(excel, sheet, row, PERIMETER, e.perimeter()) + "*"
					+ put(excel, sheet, row, HEIGHT, e.height());
			case TWO_SIDES_LENGTH_X_HEIGHT, OPENING_AREA -> times + "*" + put(excel, sheet, row, LENGTH, e.length())
					+ "*" + put(excel, sheet, row, HEIGHT, e.height());
			case LENGTH_X_WIDTH_X_HEIGHT -> times + "*" + put(excel, sheet, row, LENGTH, e.length()) + "*"
					+ put(excel, sheet, row, WIDTH, e.width()) + "*" + put(excel, sheet, row, HEIGHT, e.height());
			case BEAM_EXPOSED_SURFACE -> times + "*" + put(excel, sheet, row, LENGTH, e.length()) + "*("
					+ put(excel, sheet, row, WIDTH, e.width()) + "+2*" + put(excel, sheet, row, HEIGHT, e.height())
					+ ")";
			case WALL_AREA, WALL_TWO_FACES -> times + "*MAX(0," + put(excel, sheet, row, LENGTH, e.length()) + "*"
					+ put(excel, sheet, row, HEIGHT, e.height()) + "+" + put(excel, sheet, row, OPENINGS, e.openings())
					+ ")";
			case LENGTH -> times + "*" + put(excel, sheet, row, LENGTH, e.length());
			case COUNT -> times;
			case STEEL_BY_RATIO -> times + "*" + steelVolume(excel, sheet, row, e) + "*"
					+ put(excel, sheet, row, RATIO, line.ratio().doubleValue());
		};
		formula(sheet, row, PARTIAL, partial, excel.number);
	}

	private static String steelVolume(ExcelSheets excel, Sheet sheet, int row, Element e) {
		String volume = e.planAreaConcrete()
				? put(excel, sheet, row, AREA, e.planArea()) + "*" + put(excel, sheet, row, HEIGHT, e.height())
				: put(excel, sheet, row, LENGTH, e.length()) + "*" + put(excel, sheet, row, WIDTH, e.width()) + "*"
						+ put(excel, sheet, row, HEIGHT, e.height());
		formula(sheet, row, VOLUME, volume, excel.number);
		return ref(row, VOLUME);
	}

	private static String put(ExcelSheets excel, Sheet sheet, int row, int column, double value) {
		number(sheet, row, column, value, excel.number);
		return ref(row, column);
	}

	private static void summary(ExcelSheets excel, TakeoffDocument document, List<Total> totals) {
		Sheet sheet = excel.sheet("RESUMEN", "PLANILLA DE METRADOS — RESUMEN", document.header(),
				new int[] { 14, 60, 30, 7, 14 });
		excel.headerRow(sheet, FIRST_ROW - 1, "Código", "Partida", "Medida", "Und.", "Metrado");
		int row = FIRST_ROW;
		for (Total total : totals) {
			cell(sheet, row, 0, total.line().code(), null);
			cell(sheet, row, 1, total.line().name(), excel.text);
			cell(sheet, row, 2, total.line().measure(), excel.text);
			cell(sheet, row, 3, total.line().unit(), null);
			formula(sheet, row, 4, total.cell(), excel.number);
			row++;
		}
	}

	static String sheetName(String title) {
		String name = title.replaceAll("[\\\\/?*\\[\\]:]", "-");
		return name.length() > 31 ? name.substring(0, 31) : name;
	}

}
