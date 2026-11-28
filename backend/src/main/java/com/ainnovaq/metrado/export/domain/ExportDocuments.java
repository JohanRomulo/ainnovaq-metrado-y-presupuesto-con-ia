package com.ainnovaq.metrado.export.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.ainnovaq.metrado.budget.BudgetFloorSummary;
import com.ainnovaq.metrado.budget.BudgetView;
import com.ainnovaq.metrado.catalog.TakeoffFormula;

final class ExportDocuments {

	private ExportDocuments() {
	}

	record Header(String projectName, String clientName, String clientDocument, String architectName,
			int drawingSetVersion, String status, LocalDate date) {

		String client() {
			return clientDocument == null ? clientName : clientName + " (" + clientDocument + ")";
		}

	}

	record TakeoffDocument(Header header, List<Section> sections, List<String> alerts) {
	}

	record Section(String title, List<Line> lines) {
	}

	record Line(String code, String name, String measure, String unit, BigDecimal wastePercentage,
			BigDecimal quantity, TakeoffFormula formula, BigDecimal ratio, List<Element> elements,
			boolean breakdownMatches) {
	}

	record Element(String label, boolean planAreaConcrete, double length, double width, double height,
			double planArea, double perimeter, double openings, double volume, double quantity) {
	}

	record BudgetDocument(Header header, BudgetView budget, BudgetFloorSummary floors) {
	}

}
