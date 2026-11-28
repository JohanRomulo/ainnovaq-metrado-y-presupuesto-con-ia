package com.ainnovaq.metrado.export.domain;

import static com.ainnovaq.metrado.export.domain.ExcelSheets.cell;
import static com.ainnovaq.metrado.export.domain.ExcelSheets.formula;
import static com.ainnovaq.metrado.export.domain.ExcelSheets.number;
import static com.ainnovaq.metrado.export.domain.ExcelSheets.ref;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.ainnovaq.metrado.budget.BudgetFloorSummary;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.budget.BudgetView.Chapter;
import com.ainnovaq.metrado.budget.BudgetView.Item;
import com.ainnovaq.metrado.export.domain.ExportDocuments.BudgetDocument;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Sheet;

final class BudgetWorkbook {

	static final int NUMBER = 0, DESCRIPTION = 1, UNIT = 2, QUANTITY = 3, PRICE = 4, PARTIAL = 5, SUBTOTAL = 6;

	static final int FIRST_ROW = 8;

	private BudgetWorkbook() {
	}

	static byte[] write(BudgetDocument document) {
		ExcelSheets excel = new ExcelSheets();
		BudgetView budget = document.budget();
		Sheet sheet = excel.sheet("PRESUPUESTO", "PRESUPUESTO", document.header(), new int[] { 12, 64, 7, 12, 12, 14, 15 });
		excel.headerRow(sheet, FIRST_ROW - 1, "Ítem", "Descripción", "Und.", "Metrado", "P.U. (S/)", "Parcial (S/)",
				"Subtotal (S/)");
		int row = FIRST_ROW;
		for (Chapter chapter : budget.chapters()) {
			row = chapter(excel, sheet, chapter, row);
		}
		int lastItem = row - 1;
		row++;
		String direct = summaryRow(excel, sheet, row++, "COSTO DIRECTO", null,
				"ROUND(SUM(" + ref(FIRST_ROW, PARTIAL) + ":" + ref(lastItem, PARTIAL) + "),2)");
		String overhead = summaryRow(excel, sheet, row, "GASTOS GENERALES", budget.overheadPercentage(),
				"ROUND(" + direct + "*" + ref(row, PRICE) + ",2)");
		row++;
		String profit = summaryRow(excel, sheet, row, "UTILIDAD", budget.profitPercentage(),
				"ROUND(" + direct + "*" + ref(row, PRICE) + ",2)");
		row++;
		String subtotal = summaryRow(excel, sheet, row++, "SUBTOTAL", null,
				"ROUND(" + direct + "+" + overhead + "+" + profit + ",2)");
		String vat = summaryRow(excel, sheet, row, "IGV", budget.vatPercentage(),
				"ROUND(" + subtotal + "*" + ref(row, PRICE) + ",2)");
		row++;
		summaryRow(excel, sheet, row++, "TOTAL", null, "ROUND(" + subtotal + "+" + vat + ",2)");
		if (!budget.withinMargin()) {
			cell(sheet, ++row, DESCRIPTION, "ALERTA: la utilidad (" + plain(budget.profitPercentage())
					+ " %) está por debajo de la mínima (" + plain(budget.minProfitPercentage()) + " %)", excel.warning);
		}
		floors(excel, document);
		observations(excel, document);
		return excel.bytes();
	}

	private static int chapter(ExcelSheets excel, Sheet sheet, Chapter chapter, int row) {
		int chapterRow = row++;
		cell(sheet, chapterRow, NUMBER, chapter.number(), excel.bold);
		cell(sheet, chapterRow, DESCRIPTION, chapter.name(), excel.bold);
		for (Chapter child : chapter.chapters()) {
			row = chapter(excel, sheet, child, row);
		}
		for (Item item : chapter.items()) {
			cell(sheet, row, NUMBER, item.number(), null);
			cell(sheet, row, DESCRIPTION, item.name(), excel.text);
			cell(sheet, row, UNIT, item.unit(), null);
			number(sheet, row, QUANTITY, item.quantity(), excel.quantity);
			number(sheet, row, PRICE, item.unitCost(), excel.money);
			formula(sheet, row, PARTIAL, "ROUND(" + ref(row, QUANTITY) + "*" + ref(row, PRICE) + ",2)", excel.money);
			row++;
		}
		String range = ref(chapterRow + 1, PARTIAL) + ":" + ref(Math.max(chapterRow + 1, row - 1), PARTIAL);
		formula(sheet, chapterRow, SUBTOTAL, "ROUND(SUM(" + range + "),2)", excel.boldMoney);
		return row;
	}

	private static String summaryRow(ExcelSheets excel, Sheet sheet, int row, String label, BigDecimal percentage,
			String amount) {
		cell(sheet, row, DESCRIPTION, label, excel.bold);
		if (percentage != null) {
			number(sheet, row, PRICE, percentage.movePointLeft(2), excel.percent);
		}
		formula(sheet, row, PARTIAL, amount, excel.boldMoney);
		return ref(row, PARTIAL);
	}

	private static void floors(ExcelSheets excel, BudgetDocument document) {
		BudgetFloorSummary summary = document.floors();
		boolean withoutBreakdown = summary.total().withoutBreakdown().signum() != 0;
		Sheet sheet = excel.sheet("RESUMEN POR PISOS", "RESUMEN DEL COSTO DIRECTO POR PISOS", document.header(),
				new int[] { 12, 52, 15, 15, 15, 15, 16 });
		List<String> labels = new ArrayList<>(List.of("Ítem", "Capítulo", "M.O. (S/)", "MAT. (S/)", "EQU. (S/)"));
		if (withoutBreakdown) {
			labels.add("Sin desglose (S/)");
		}
		labels.add("Parcial (S/)");
		excel.headerRow(sheet, FIRST_ROW - 1, labels.toArray(String[]::new));
		int amounts = withoutBreakdown ? 4 : 3;
		int partial = 2 + amounts;
		int row = FIRST_ROW;
		List<Integer> subtotals = new ArrayList<>();
		for (BudgetFloorSummary.Floor floor : summary.floors()) {
			cell(sheet, row++, DESCRIPTION, Labels.floor(floor.floorLevel()), excel.title);
			int first = row;
			for (BudgetFloorSummary.ChapterAmounts c : floor.chapters()) {
				cell(sheet, row, NUMBER, c.number(), null);
				cell(sheet, row, DESCRIPTION, c.name(), excel.text);
				amounts(sheet, row, c.amounts(), withoutBreakdown, excel.money);
				formula(sheet, row, partial, "ROUND(SUM(" + ref(row, 2) + ":" + ref(row, partial - 1) + "),2)", excel.money);
				row++;
			}
			cell(sheet, row, DESCRIPTION, "SUBTOTAL " + Labels.floor(floor.floorLevel()), excel.bold);
			for (int column = 2; column <= partial; column++) {
				formula(sheet, row, column, "ROUND(SUM(" + ref(first, column) + ":" + ref(Math.max(first, row - 1), column) + "),2)",
						excel.boldMoney);
			}
			subtotals.add(row);
			row += 2;
		}
		cell(sheet, row, DESCRIPTION, "TOTAL (COSTO DIRECTO)", excel.bold);
		for (int column = 2; column <= partial; column++) {
			int c = column;
			formula(sheet, row, column,
					"ROUND(" + String.join("+", subtotals.stream().map(r -> ref(r, c)).toList()) + ",2)", excel.boldMoney);
		}
		if (subtotals.isEmpty()) {
			number(sheet, row, partial, BigDecimal.ZERO, excel.boldMoney);
		}
	}

	private static void amounts(Sheet sheet, int row, BudgetFloorSummary.Amounts a, boolean withoutBreakdown,
			CellStyle style) {
		number(sheet, row, 2, a.labor(), style);
		number(sheet, row, 3, a.materials(), style);
		number(sheet, row, 4, a.equipment(), style);
		if (withoutBreakdown) {
			number(sheet, row, 5, a.withoutBreakdown(), style);
		}
	}

	private static void observations(ExcelSheets excel, BudgetDocument document) {
		BudgetView budget = document.budget();
		Sheet sheet = excel.sheet("OBSERVACIONES", "OBSERVACIONES DEL PRESUPUESTO", document.header(),
				new int[] { 60, 50, 16, 7, 12 });
		int row = FIRST_ROW;
		cell(sheet, row++, 0, "Partidas excluidas a propósito", excel.title);
		if (budget.exclusions().isEmpty()) {
			cell(sheet, row++, 0, "Ninguna: todo el metrado está en el presupuesto.", excel.text);
		}
		else {
			cell(sheet, row, 0, "Partida", excel.header);
			cell(sheet, row, 1, "Motivo", excel.header);
			cell(sheet, row++, 2, "Fecha", excel.header);
			for (BudgetView.Exclusion e : budget.exclusions()) {
				cell(sheet, row, 0, e.description(), excel.text);
				cell(sheet, row, 1, e.reason(), excel.text);
				cell(sheet, row, 2, ExportService.DATE.format(e.excludedAt().atZone(ExportService.LIMA)), null);
				row++;
			}
		}
		row++;
		cell(sheet, row++, 0, "Partidas sugeridas pendientes", excel.title);
		if (budget.pendingSuggestions().isEmpty()) {
			cell(sheet, row++, 0, "Ninguna.", excel.text);
		}
		else {
			cell(sheet, row, 0, "Partida", excel.header);
			cell(sheet, row, 1, "Motivo", excel.header);
			cell(sheet, row, 2, "Capítulo", excel.header);
			cell(sheet, row, 3, "Und.", excel.header);
			cell(sheet, row++, 4, "Cantidad", excel.header);
			for (BudgetView.PendingSuggestion p : budget.pendingSuggestions()) {
				cell(sheet, row, 0, p.description(), excel.text);
				cell(sheet, row, 1, Labels.pendingReason(p.reason()), excel.text);
				cell(sheet, row, 2, p.chapterCode(), null);
				cell(sheet, row, 3, p.unit(), null);
				number(sheet, row, 4, p.quantity(), excel.quantity);
				row++;
			}
		}
		if (!budget.alerts().isEmpty()) {
			row++;
			cell(sheet, row++, 0, "Alertas", excel.title);
			for (BudgetView.Alert a : budget.alerts()) {
				cell(sheet, row++, 0, Labels.alert(a.level(), a.code(), a.message(), null), excel.text);
			}
		}
	}

	static String plain(BigDecimal value) {
		return value == null ? "" : value.stripTrailingZeros().toPlainString();
	}

}
