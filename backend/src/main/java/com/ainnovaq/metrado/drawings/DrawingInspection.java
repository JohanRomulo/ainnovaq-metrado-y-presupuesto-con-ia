package com.ainnovaq.metrado.drawings;

import java.math.BigDecimal;
import java.util.List;

public record DrawingInspection(Long drawingId, String fileName, String dxfVersion, int entityCount,
		String declaredUnit, String detectedUnit, String unitSource, String suggestedScale, double widthM,
		double heightM, String confirmedUnit, String confirmedScale, List<UnitWarning> unitWarnings,
		List<SheetDetails> sheets) {

	public record SheetDetails(Long id, String code, String name, Discipline discipline, boolean confirmed,
			List<List<Double>> outline, List<ViewDetails> views) {
	}

	public record ViewDetails(Long id, String title, ViewRole role, Discipline discipline,
			Discipline effectiveDiscipline, String floorLevel, String floorLevelTo, InstallationSystem system, String scale, BigDecimal confidence, boolean confirmed,
			List<List<Double>> outline, long elementCount) {
	}

}
