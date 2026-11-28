package com.ainnovaq.metrado.drawings.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.ainnovaq.metrado.drawings.UnitWarning;

final class UnitCheck {

	static final Map<String, Double> FACTORS = new LinkedHashMap<>();

	static {
		FACTORS.put("m", 1.0);
		FACTORS.put("cm", 0.01);
		FACTORS.put("mm", 0.001);
		FACTORS.put("dm", 0.1);
		FACTORS.put("in", 0.0254);
		FACTORS.put("ft", 0.3048);
	}

	private static final Map<String, String> NAMES = Map.of("m", "metros", "cm", "centímetros", "mm",
			"milímetros", "dm", "decímetros", "in", "pulgadas", "ft", "pies");

	static final double MIN_SIZE = 2, MAX_SIZE = 1000;

	static final List<Integer> STANDARD_SCALES = List.of(20, 25, 50, 75, 100, 125, 200, 250, 500, 1000);

	static final Set<Integer> USUAL_SCALES = Set.of(50, 75, 100);

	static final double A1_LONG = 0.80, A1_SHORT = 0.55;

	static final double A1_SHEET_LONG = 0.841 * 1.02, A1_SHEET_SHORT = 0.594 * 1.02;

	private UnitCheck() {
	}

	static List<UnitWarning> check(InspectionSnapshot inspection, String confirmedUnit, String confirmedScale) {
		if (inspection == null || Math.max(inspection.getExtentWidth(), inspection.getExtentHeight()) <= 0) {
			return List.of();
		}
		List<UnitWarning> warnings = new ArrayList<>();
		if (confirmedUnit == null) {
			checkDeclared(inspection, warnings);
		}
		else if (checkConfirmed(inspection, confirmedUnit, warnings) && confirmedScale != null) {
			checkScale(inspection, confirmedUnit, confirmedScale, warnings);
		}
		return warnings;
	}

	private static void checkDeclared(InspectionSnapshot inspection, List<UnitWarning> warnings) {
		String declared = inspection.getDeclaredUnit();
		String estimated = inspection.getEstimatedUnit();
		if (declared == null) {
			if (!plausible(inspection, estimated)) {
				String suggested = suggestion(inspection);
				warnings.add(new UnitWarning("UNIT_SIZE_IMPLAUSIBLE", "El archivo no declara unidades y con "
						+ NAMES.get(estimated) + " el plano mediría " + size(inspection, estimated) + "."
						+ seemsToBe(inspection), suggested, null));
			}
		}
		else if (!plausible(inspection, declared)) {
			String suggested = suggestion(inspection);
			warnings.add(new UnitWarning("UNIT_SIZE_IMPLAUSIBLE", "El archivo declara " + NAMES.get(declared)
					+ ", pero el plano mediría " + size(inspection, declared) + "." + seemsToBe(inspection),
					suggested, null));
		}
		else if (!declared.equals(estimated)) {
			warnings.add(new UnitWarning("UNIT_MISMATCH", "El archivo declara " + NAMES.get(declared)
					+ ", pero por su tamaño parece estar en " + NAMES.get(estimated) + " (" + size(inspection, estimated)
					+ "). Verifique una cota conocida antes de confirmar.", estimated, null));
		}
	}

	private static boolean checkConfirmed(InspectionSnapshot inspection, String unit, List<UnitWarning> warnings) {
		if (!plausible(inspection, unit)) {
			String suggested = suggestion(inspection);
			warnings.add(new UnitWarning("CONFIRMED_UNIT_SIZE_IMPLAUSIBLE", "Con " + NAMES.get(unit)
					+ " el plano mediría " + size(inspection, unit) + "." + seemsToBe(inspection), suggested,
					null));
			return false;
		}
		String detected = inspection.detectedUnit();
		if (!unit.equals(detected) && plausible(inspection, detected)) {
			String source = inspection.getDeclaredUnit() != null ? "el archivo declara " + NAMES.get(detected)
					: "por su tamaño parece estar en " + NAMES.get(detected);
			warnings.add(new UnitWarning("CONFIRMED_UNIT_DIFFERS", "Se confirmó " + NAMES.get(unit) + ", pero "
					+ source + ". Con " + NAMES.get(unit) + " el plano mide " + size(inspection, unit) + ".",
					detected, null));
		}
		return true;
	}

	private static void checkScale(InspectionSnapshot inspection, String unit, String scale,
			List<UnitWarning> warnings) {
		Integer denominator = denominator(scale);
		if (denominator == null) {
			return;
		}
		double factor = FACTORS.get(unit);
		boolean sheets = inspection.getSheetCount() > 1 && inspection.getSheetWidth() != null;
		double width = (sheets ? inspection.getSheetWidth() : inspection.getExtentWidth()) * factor;
		double height = (sheets ? inspection.getSheetHeight() : inspection.getExtentHeight()) * factor;
		double longSide = sheets ? A1_SHEET_LONG : A1_LONG;
		double shortSide = sheets ? A1_SHEET_SHORT : A1_SHORT;
		if (!fits(width, height, denominator, longSide, shortSide)) {
			String suggested = suggestedScale(width, height, longSide, shortSide);
			String what = sheets ? String.format(Locale.ROOT, "la lámina más grande (%.2f × %.2f m)", width, height)
					: "el plano (" + size(inspection, unit) + ")";
			warnings.add(new UnitWarning("SCALE_DOES_NOT_FIT_A1", "A " + scale + " " + what
					+ " no entra en una lámina A1; la escala sugerida es " + suggested + ".", null, suggested));
		}
		else if (!USUAL_SCALES.contains(denominator)) {
			warnings.add(new UnitWarning("SCALE_NOT_USUAL", "La escala " + scale
					+ " no es una de las usuales de la empresa (1:50, 1:75 y 1:100).", null, null));
		}
	}

	static boolean plausible(InspectionSnapshot inspection, String unit) {
		double longest = Math.max(inspection.getExtentWidth(), inspection.getExtentHeight()) * FACTORS.get(unit);
		return longest >= MIN_SIZE && longest <= MAX_SIZE;
	}

	static List<String> plausibleUnits(InspectionSnapshot inspection) {
		List<String> units = Stream.of(inspection.getEstimatedUnit(), "m", "cm", "mm")
			.distinct()
			.filter(unit -> plausible(inspection, unit))
			.toList();
		return !units.isEmpty() ? units
				: FACTORS.keySet().stream().filter(unit -> plausible(inspection, unit)).toList();
	}

	static String suggestion(InspectionSnapshot inspection) {
		List<String> units = plausibleUnits(inspection);
		return units.isEmpty() ? null : units.get(0);
	}

	static String suggestedScale(double width, double height) {
		return suggestedScale(width, height, A1_LONG, A1_SHORT);
	}

	private static String suggestedScale(double width, double height, double longSide, double shortSide) {
		return "1:" + STANDARD_SCALES.stream()
			.filter(scale -> fits(width, height, scale, longSide, shortSide))
			.findFirst()
			.orElse(STANDARD_SCALES.get(STANDARD_SCALES.size() - 1));
	}

	private static boolean fits(double width, double height, int scale, double longSide, double shortSide) {
		return Math.max(width, height) / scale <= longSide && Math.min(width, height) / scale <= shortSide;
	}

	private static Integer denominator(String scale) {
		try {
			return scale.startsWith("1:") ? Integer.valueOf(scale.substring(2)) : null;
		}
		catch (NumberFormatException ex) {
			return null;
		}
	}

	private static String seemsToBe(InspectionSnapshot inspection) {
		List<String> units = plausibleUnits(inspection);
		if (units.isEmpty()) {
			return " Verifique la unidad con una cota conocida.";
		}
		return " Parece estar en " + String.join(" o en ", units.stream()
			.map(unit -> NAMES.get(unit) + " (" + size(inspection, unit) + ")")
			.toList()) + (units.size() > 1 ? "; verifique una cota conocida." : ".");
	}

	private static String size(InspectionSnapshot inspection, String unit) {
		double factor = FACTORS.get(unit);
		return String.format(Locale.ROOT, "%.2f × %.2f m", inspection.getExtentWidth() * factor,
				inspection.getExtentHeight() * factor);
	}

}
