package com.ainnovaq.metrado.export.domain;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;

import com.ainnovaq.metrado.export.domain.ExportDocuments.Header;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

final class ExcelSheets {

	final Workbook workbook = new XSSFWorkbook();

	final CellStyle title;

	final CellStyle label;

	final CellStyle header;

	final CellStyle bold;

	final CellStyle boldNumber;

	final CellStyle number;

	final CellStyle quantity;

	final CellStyle money;

	final CellStyle boldMoney;

	final CellStyle percent;

	final CellStyle text;

	final CellStyle warning;

	ExcelSheets() {
		Font titleFont = workbook.createFont();
		titleFont.setBold(true);
		titleFont.setFontHeightInPoints((short) 14);
		Font boldFont = workbook.createFont();
		boldFont.setBold(true);
		Font redFont = workbook.createFont();
		redFont.setBold(true);
		redFont.setColor(IndexedColors.DARK_RED.getIndex());

		title = workbook.createCellStyle();
		title.setFont(titleFont);
		label = workbook.createCellStyle();
		label.setFont(boldFont);
		header = workbook.createCellStyle();
		header.setFont(boldFont);
		header.setWrapText(true);
		header.setAlignment(HorizontalAlignment.CENTER);
		header.setVerticalAlignment(VerticalAlignment.CENTER);
		header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
		header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
		header.setBorderBottom(BorderStyle.THIN);
		header.setBorderTop(BorderStyle.THIN);
		bold = workbook.createCellStyle();
		bold.setFont(boldFont);
		bold.setWrapText(true);
		text = workbook.createCellStyle();
		text.setWrapText(true);
		number = numeric("#,##0.00", null);
		quantity = numeric("#,##0.00", null);
		boldNumber = numeric("#,##0.00", boldFont);
		money = numeric("#,##0.00", null);
		boldMoney = numeric("#,##0.00", boldFont);
		boldMoney.setBorderTop(BorderStyle.THIN);
		percent = numeric("0.00%", null);
		warning = workbook.createCellStyle();
		warning.setFont(redFont);
	}

	private CellStyle numeric(String format, Font font) {
		CellStyle style = workbook.createCellStyle();
		style.setDataFormat(workbook.createDataFormat().getFormat(format));
		if (font != null) {
			style.setFont(font);
		}
		return style;
	}

	Sheet sheet(String name, String titleText, Header h, int[] columnWidths) {
		Sheet sheet = workbook.createSheet(name);
		for (int i = 0; i < columnWidths.length; i++) {
			sheet.setColumnWidth(i, columnWidths[i] * 256);
		}
		cell(sheet, 0, 0, titleText, title);
		labelled(sheet, 2, "OBRA:", h.projectName(), "PLANOS:", "Versión " + h.drawingSetVersion());
		labelled(sheet, 3, "PROPIETARIO:", h.client(), "MONEDA:", "SOLES (S/)");
		labelled(sheet, 4, "FECHA:", ExportService.DATE.format(h.date()), "ESTADO:", h.status());
		labelled(sheet, 5, "ELABORADO POR:", h.architectName(), "REVISADO POR:", "");
		PrintSetup print = sheet.getPrintSetup();
		print.setLandscape(true);
		print.setPaperSize(PrintSetup.A4_PAPERSIZE);
		print.setFitWidth((short) 1);
		print.setFitHeight((short) 0);
		sheet.setAutobreaks(true);
		sheet.setFitToPage(true);
		return sheet;
	}

	private void labelled(Sheet sheet, int row, String label1, String value1, String label2, String value2) {
		cell(sheet, row, 0, label1, label);
		cell(sheet, row, 1, value1, null);
		cell(sheet, row, 3, label2, label);
		cell(sheet, row, 4, value2, null);
	}

	void headerRow(Sheet sheet, int rowIndex, String... titles) {
		Row row = row(sheet, rowIndex);
		row.setHeightInPoints(30);
		for (int i = 0; i < titles.length; i++) {
			Cell c = row.createCell(i);
			c.setCellValue(titles[i]);
			c.setCellStyle(header);
		}
		sheet.createFreezePane(0, rowIndex + 1);
	}

	static Row row(Sheet sheet, int index) {
		Row row = sheet.getRow(index);
		return row != null ? row : sheet.createRow(index);
	}

	static Cell cell(Sheet sheet, int row, int column, String value, CellStyle style) {
		Cell c = row(sheet, row).createCell(column);
		if (value != null) {
			c.setCellValue(value);
		}
		if (style != null) {
			c.setCellStyle(style);
		}
		return c;
	}

	static Cell number(Sheet sheet, int row, int column, double value, CellStyle style) {
		Cell c = row(sheet, row).createCell(column);
		c.setCellValue(value);
		c.setCellStyle(style);
		return c;
	}

	static Cell number(Sheet sheet, int row, int column, BigDecimal value, CellStyle style) {
		Cell c = row(sheet, row).createCell(column);
		if (value != null) {
			c.setCellValue(value.doubleValue());
		}
		c.setCellStyle(style);
		return c;
	}

	static Cell formula(Sheet sheet, int row, int column, String formula, CellStyle style) {
		Cell c = row(sheet, row).createCell(column);
		c.setCellFormula(formula);
		c.setCellStyle(style);
		return c;
	}

	static String ref(int row, int column) {
		return column(column) + (row + 1);
	}

	static String column(int column) {
		return String.valueOf((char) ('A' + column));
	}

	byte[] bytes() {
		workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
		workbook.setForceFormulaRecalculation(true);
		try (Workbook wb = workbook; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			wb.write(out);
			return out.toByteArray();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
