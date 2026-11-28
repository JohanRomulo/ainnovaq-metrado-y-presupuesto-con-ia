package com.ainnovaq.metrado.export.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.ainnovaq.metrado.budget.BudgetItemOrigin;
import com.ainnovaq.metrado.budget.BudgetFloorSummary;
import com.ainnovaq.metrado.budget.BudgetFloorSummary.Amounts;
import com.ainnovaq.metrado.budget.BudgetFloorSummary.ChapterAmounts;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.budget.BudgetView.Chapter;
import com.ainnovaq.metrado.budget.BudgetView.Item;
import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.export.domain.ExportDocuments.BudgetDocument;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Element;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Header;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Line;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Section;
import com.ainnovaq.metrado.export.domain.ExportDocuments.TakeoffDocument;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ExportWritersTests {

	static final Header HEADER = new Header("Casa SW", "Gamma Project", "20123456786", "Arquitecta", 2,
			"APROBADO EL 19/10/2026 10:00", LocalDate.of(2026, 10, 19));

	static TakeoffDocument takeoff(boolean wallRuleChanged) {
		Line concrete = new Line("OE.2.3.7.36", "CONCRETO F'C 210 COLUMNA", "Concreto · Columna", "M3",
				new BigDecimal("5.00"), new BigDecimal("0.3544"), TakeoffFormula.PLAN_AREA_X_HEIGHT, null,
				List.of(new Element("Columna 1", true, 0.5, 0.25, 2.7, 0.125, 1.5, 0, 0, 0.3375)), true);
		Line steel = new Line("OE.2.3.81.01", "ACERO FY=4200", "Acero · Columna", "KG", new BigDecimal("5.00"),
				new BigDecimal("51.3844"), TakeoffFormula.STEEL_BY_RATIO, new BigDecimal("145"),
				List.of(new Element("Columna 1", true, 0.5, 0.25, 2.7, 0.125, 1.5, 0, 0.3375, 48.9375)), true);
		Line wall = new Line("OE.3.1.1.12", "MURO KK DE SOGA", "Muro · Muro", "M2", new BigDecimal("5.00"),
				wallRuleChanged ? new BigDecimal("20.0000") : new BigDecimal("18.1755"), TakeoffFormula.WALL_AREA,
				null, List.of(new Element("Muro 2", false, 5, 0.15, 2.4, 0.75, 10.3, -1.89, 0, 10.11),
						new Element("Muro 3", false, 3, 0.15, 2.4, 0.45, 6.3, 0, 0, 7.2)),
				!wallRuleChanged);
		return new TakeoffDocument(HEADER, List.of(new Section("ESTRUCTURAS", List.of(concrete, steel)),
				new Section("ARQUITECTURA", List.of(wall))), List.of());
	}

	@Test
	void takeoffSheetShowsTheCalculationOfEachElementAsFormulas() throws IOException {
		try (Workbook wb = read(TakeoffWorkbook.write(takeoff(false)))) {
			assertThat(wb.getSheetName(0)).isEqualTo("RESUMEN");
			Sheet structures = wb.getSheet("ESTRUCTURAS");
			assertThat(text(structures, 2, 1)).isEqualTo("Casa SW");
			Row column = find(structures, "Columna 1");
			assertThat(column.getCell(TakeoffWorkbook.PARTIAL).getCellFormula())
				.isEqualTo("D" + (column.getRowNum() + 1) + "*H" + (column.getRowNum() + 1) + "*G"
						+ (column.getRowNum() + 1));
			assertThat(column.getCell(TakeoffWorkbook.PARTIAL).getNumericCellValue()).isCloseTo(0.3375, within(1e-9));
			Row concrete = find(structures, "CONCRETO F'C 210 COLUMNA (Concreto · Columna)");
			assertThat(concrete.getCell(TakeoffWorkbook.TOTAL).getCellFormula()).startsWith("ROUND(");
			assertThat(concrete.getCell(TakeoffWorkbook.TOTAL).getNumericCellValue()).isCloseTo(0.3544, within(1e-9));
			Row steel = structures.getRow(find(structures, "ACERO FY=4200 (Acero · Columna)").getRowNum() + 1);
			assertThat(steel.getCell(TakeoffWorkbook.PARTIAL).getNumericCellValue()).isCloseTo(48.9375, within(1e-9));

			Sheet architecture = wb.getSheet("ARQUITECTURA");
			Row wall = find(architecture, "Muro 2");
			assertThat(wall.getCell(TakeoffWorkbook.PARTIAL).getCellFormula()).contains("MAX(0,");
			assertThat(wall.getCell(TakeoffWorkbook.PARTIAL).getNumericCellValue()).isCloseTo(10.11, within(1e-9));
			assertThat(find(architecture, "MURO KK DE SOGA (Muro · Muro)").getCell(TakeoffWorkbook.TOTAL)
				.getNumericCellValue()).isCloseTo(18.1755, within(1e-9));

			Row summaryWall = find(wb.getSheet("RESUMEN"), "MURO KK DE SOGA");
			assertThat(summaryWall.getCell(4).getCellFormula()).startsWith("'ARQUITECTURA'!O");
			assertThat(summaryWall.getCell(4).getNumericCellValue()).isCloseTo(18.1755, within(1e-9));
		}
	}

	@Test
	void whenTheRuleChangedAfterTheApprovalTheApprovedQuantityIsKept() throws IOException {
		try (Workbook wb = read(TakeoffWorkbook.write(takeoff(true)))) {
			Row line = find(wb.getSheet("ARQUITECTURA"),
					"MURO KK DE SOGA (Muro · Muro) — cantidad aprobada: la regla de metrado cambió después de la aprobación");
			Cell total = line.getCell(TakeoffWorkbook.TOTAL);
			assertThat(total.getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.NUMERIC);
			assertThat(total.getNumericCellValue()).isEqualTo(20.0);
		}
	}

	static BudgetDocument budget() {
		Item concrete = new Item(1L, "01.01.01.01", 10L, "OE.2.3.7.36", "CONCRETO F'C 210 COLUMNA", "M3",
				new BigDecimal("0.3413"), new BigDecimal("670.40"), new BigDecimal("228.81"), BudgetItemOrigin.TAKEOFF,
				Set.of(1L), null);
		Item wall = new Item(2L, "02.01", 11L, "OE.3.1.1.12", "MURO KK DE SOGA", "M2", new BigDecimal("18.1755"),
				new BigDecimal("91.76"), new BigDecimal("1667.78"), BudgetItemOrigin.TAKEOFF, Set.of(2L), null);
		Chapter columns = new Chapter(3L, "01.01.01", "2.3.7", "COLUMNAS", 3, 0, new BigDecimal("228.81"), List.of(concrete),
				List.of());
		Chapter structures = new Chapter(1L, "01", "2", "ESTRUCTURAS", 1, 0, new BigDecimal("228.81"), List.of(),
				List.of(new Chapter(2L, "01.01", "2.3", "OBRAS DE CONCRETO ARMADO", 2, 0, new BigDecimal("228.81"), List.of(),
						List.of(columns))));
		Chapter architecture = new Chapter(4L, "02", "3", "ARQUITECTURA", 1, 1, new BigDecimal("1667.78"), List.of(wall),
				List.of());
		BudgetView view = new BudgetView(1L, 1L, 1, Instant.parse("2026-10-19T15:00:00Z"), new BigDecimal("10.00"),
				new BigDecimal("4.00"), new BigDecimal("18.00"), new BigDecimal("5.00"), new BigDecimal("1896.59"),
				new BigDecimal("189.66"), new BigDecimal("75.86"), new BigDecimal("2162.11"), new BigDecimal("389.18"),
				new BigDecimal("2551.29"), false, List.of(structures, architecture),
				List.of(new BudgetView.Exclusion(5L, 9L, null, "TARRAJEO COLUMNAS", "Columnas caravista",
						Instant.parse("2026-10-19T15:10:00Z"))),
				List.of(new BudgetView.PendingSuggestion(7L, "Limpieza del terreno", "OE.1", "M2",
						new BigDecimal("120.0000"), "NOT_IN_CATALOG")),
				List.of(new BudgetView.Alert(AlertLevel.WARNING, "PROFIT_BELOW_MINIMUM", "Profit below minimum")));
		Amounts first = new Amounts(new BigDecimal("100.00"), new BigDecimal("120.00"), new BigDecimal("8.81"),
				BigDecimal.ZERO, new BigDecimal("228.81"));
		Amounts general = new Amounts(new BigDecimal("600.00"), new BigDecimal("1000.00"), new BigDecimal("67.78"),
				BigDecimal.ZERO, new BigDecimal("1667.78"));
		BudgetFloorSummary floors = new BudgetFloorSummary(1L, new BigDecimal("1896.59"),
				List.of(new BudgetFloorSummary.Floor("1", List.of(new ChapterAmounts(1L, "01", "2", "ESTRUCTURAS", first)), first),
						new BudgetFloorSummary.Floor(null, List.of(new ChapterAmounts(4L, "02", "3", "ARQUITECTURA", general)),
								general)),
				first.plus(general));
		return new BudgetDocument(HEADER, view, floors);
	}

	@Test
	void budgetTotalsAreFormulasThatGiveTheTotalsOfTheApp() throws IOException {
		try (Workbook wb = read(BudgetWorkbook.write(budget()))) {
			Sheet sheet = wb.getSheet("PRESUPUESTO");
			Row structures = find(sheet, "ESTRUCTURAS");
			assertThat(structures.getCell(BudgetWorkbook.SUBTOTAL).getNumericCellValue()).isEqualTo(228.81);
			Row wall = find(sheet, "  MURO KK DE SOGA");
			assertThat(wall.getCell(BudgetWorkbook.PARTIAL).getCellFormula()).isEqualTo(
					"ROUND(D" + (wall.getRowNum() + 1) + "*E" + (wall.getRowNum() + 1) + ",2)");
			assertThat(wall.getCell(BudgetWorkbook.PARTIAL).getNumericCellValue()).isEqualTo(1667.78);
			assertThat(find(sheet, "COSTO DIRECTO").getCell(BudgetWorkbook.PARTIAL).getNumericCellValue())
				.isEqualTo(1896.59);
			assertThat(find(sheet, "IGV").getCell(BudgetWorkbook.PARTIAL).getNumericCellValue()).isEqualTo(389.18);
			assertThat(find(sheet, "TOTAL").getCell(BudgetWorkbook.PARTIAL).getNumericCellValue()).isEqualTo(2551.29);
			assertThat(find(sheet, "ALERTA: la utilidad (4 %) está por debajo de la mínima (5 %)")).isNotNull();

			Sheet notes = wb.getSheet("OBSERVACIONES");
			assertThat(find(notes, "TARRAJEO COLUMNAS").getCell(1).getStringCellValue()).isEqualTo("Columnas caravista");
			assertThat(find(notes, "Limpieza del terreno").getCell(1).getStringCellValue())
				.isEqualTo("La partida no está en el catálogo");
			assertThat(find(notes, "AVISO: La utilidad está por debajo de la utilidad mínima")).isNotNull();
		}
	}

	@Test
	void theSummaryByFloorAddsUpToTheDirectCost() throws IOException {
		try (Workbook wb = read(BudgetWorkbook.write(budget()))) {
			Sheet sheet = wb.getSheet("RESUMEN POR PISOS");
			assertThat(find(sheet, "PISO 1")).isNotNull();
			assertThat(find(sheet, "GENERAL (SIN PISO)")).isNotNull();
			Row first = find(sheet, "SUBTOTAL PISO 1");
			assertThat(first.getCell(2).getNumericCellValue()).isEqualTo(100.0);
			assertThat(first.getCell(5).getNumericCellValue()).isEqualTo(228.81);
			Row total = find(sheet, "TOTAL (COSTO DIRECTO)");
			assertThat(total.getCell(3).getNumericCellValue()).isEqualTo(1120.0);
			assertThat(total.getCell(5).getCellFormula()).contains("+");
			assertThat(total.getCell(5).getNumericCellValue()).isEqualTo(1896.59);
		}
	}

	@Test
	void bothDocumentsArePrintedToPdf() {
		PdfReports pdf = new PdfReports();
		byte[] takeoff = pdf.takeoff(takeoff(false));
		byte[] budget = pdf.budget(budget());
		assertThat(new String(takeoff, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
		assertThat(new String(budget, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
		assertThat(new String(takeoff, StandardCharsets.ISO_8859_1)).contains("Montserrat").contains("OpenSans");
		assertThat(new String(budget, StandardCharsets.ISO_8859_1)).contains("Montserrat").contains("OpenSans");
		String out = System.getProperty("export.out");
		if (out != null) {
			try {
				java.nio.file.Files.write(java.nio.file.Path.of(out, "budget.pdf"), budget);
				java.nio.file.Files.write(java.nio.file.Path.of(out, "takeoff.pdf"), takeoff);
				java.nio.file.Files.write(java.nio.file.Path.of(out, "budget-long.pdf"), pdf.budget(longBudget()));
			}
			catch (IOException ex) {
				throw new java.io.UncheckedIOException(ex);
			}
		}
	}

	private static BudgetDocument longBudget() {
		BudgetDocument small = budget();
		List<Chapter> chapters = new java.util.ArrayList<>();
		for (int c = 1; c <= 8; c++) {
			List<Item> items = new java.util.ArrayList<>();
			for (int i = 1; i <= 30; i++) {
				items.add(new Item((long) (c * 100 + i), String.format("%02d.01.%02d", c, i), 10L, "OE." + c + "." + i,
						"PARTIDA DE PRUEBA NÚMERO " + i + " DEL CAPÍTULO " + c + (i % 7 == 0 ? " CON UNA DESCRIPCIÓN MÁS LARGA QUE OCUPA DOS LÍNEAS EN LA HOJA" : ""),
						"M2", new BigDecimal("12.5000"), new BigDecimal("45.30"), new BigDecimal("566.25"), BudgetItemOrigin.TAKEOFF,
						Set.of(1L), null));
			}
			Chapter sub = new Chapter((long) (c * 10 + 1), String.format("%02d.01", c), "2." + c, "SUBCAPÍTULO " + c, 2, 0,
					new BigDecimal("16987.50"), items, List.of());
			chapters.add(new Chapter((long) c, String.format("%02d", c), String.valueOf(c), "CAPÍTULO " + c, 1, c,
					new BigDecimal("16987.50"), List.of(), List.of(sub)));
		}
		BudgetView v = small.budget();
		BudgetView view = new BudgetView(v.id(), v.takeoffId(), v.version(), v.generatedAt(), v.overheadPercentage(),
				v.profitPercentage(), v.vatPercentage(), v.minProfitPercentage(), v.directCost(), v.overheadAmount(),
				v.profitAmount(), v.subtotal(), v.vatAmount(), v.total(), true, chapters, List.of(), List.of(), List.of());
		return new BudgetDocument(small.header(), view, small.floors());
	}

	@Test
	void theTotalIsWrittenInWords() {
		assertThat(AmountInWords.soles(new BigDecimal("2551.29"))).isEqualTo("DOS MIL QUINIENTOS CINCUENTA Y UNO CON 29/100 SOLES");
		assertThat(AmountInWords.soles(new BigDecimal("100"))).isEqualTo("CIEN CON 00/100 SOLES");
		assertThat(AmountInWords.soles(new BigDecimal("121021.5"))).isEqualTo("CIENTO VEINTIÚN MIL VEINTIUNO CON 50/100 SOLES");
		assertThat(AmountInWords.soles(new BigDecimal("1000000"))).isEqualTo("UN MILLÓN CON 00/100 SOLES");
		assertThat(AmountInWords.soles(new BigDecimal("31516.999"))).isEqualTo("TREINTA Y UN MIL QUINIENTOS DIECISIETE CON 00/100 SOLES");
		assertThat(AmountInWords.soles(new BigDecimal("0.40"))).isEqualTo("CERO CON 40/100 SOLES");
	}

	private static Workbook read(byte[] bytes) throws IOException {
		return new XSSFWorkbook(new ByteArrayInputStream(bytes));
	}

	private static Row find(Sheet sheet, String text) {
		for (Row row : sheet) {
			for (Cell cell : row) {
				if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING
						&& cell.getStringCellValue().trim().equals(text.trim())) {
					return row;
				}
			}
		}
		throw new AssertionError("'" + text + "' is not in sheet " + sheet.getSheetName());
	}

	private static String text(Sheet sheet, int row, int column) {
		return sheet.getRow(row).getCell(column).getStringCellValue();
	}

}
