package com.ainnovaq.metrado.export.domain;

import java.util.Locale;

import com.ainnovaq.metrado.export.domain.ExportDocuments.Element;
import com.ainnovaq.metrado.export.domain.ExportDocuments.Line;

final class Calculations {

	private Calculations() {
	}

	static String text(Line line, Element e) {
		return switch (line.formula()) {
			case PLAN_AREA_X_HEIGHT -> n(e.planArea()) + " m² × " + n(e.height()) + " m";
			case PLAN_AREA -> n(e.planArea()) + " m²";
			case PERIMETER_X_HEIGHT -> n(e.perimeter()) + " m × " + n(e.height()) + " m";
			case TWO_SIDES_LENGTH_X_HEIGHT -> "2 × " + n(e.length()) + " × " + n(e.height());
			case LENGTH_X_WIDTH_X_HEIGHT -> n(e.length()) + " × " + n(e.width()) + " × " + n(e.height());
			case BEAM_EXPOSED_SURFACE -> n(e.length()) + " × (" + n(e.width()) + " + 2 × " + n(e.height()) + ")";
			case WALL_AREA -> n(e.length()) + " × " + n(e.height()) + openings(e);
			case WALL_TWO_FACES -> "2 × (" + n(e.length()) + " × " + n(e.height()) + openings(e) + ")";
			case OPENING_AREA -> n(e.length()) + " × " + n(e.height());
			case LENGTH -> n(e.length()) + " m";
			case COUNT -> "1";
			case STEEL_BY_RATIO -> n(e.volume()) + " m³ × " + n(line.ratio().doubleValue()) + " kg/m³";
		};
	}

	private static String openings(Element e) {
		if (Math.abs(e.openings()) < 0.005) {
			return "";
		}
		return (e.openings() < 0 ? " − " : " + ") + n(Math.abs(e.openings())) + " (vanos)";
	}

	private static String n(double value) {
		return String.format(Locale.ROOT, "%.2f", value);
	}

}
