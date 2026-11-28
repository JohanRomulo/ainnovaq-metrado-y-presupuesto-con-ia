package com.ainnovaq.metrado.budget;

import java.math.BigDecimal;
import java.util.List;

public record BudgetFloorSummary(Long budgetId, BigDecimal directCost, List<Floor> floors, Amounts total) {

	public record Floor(String floorLevel, List<ChapterAmounts> chapters, Amounts total) {
	}

	public record ChapterAmounts(Long chapterId, String number, String code, String name, Amounts amounts) {
	}

	public record Amounts(BigDecimal labor, BigDecimal materials, BigDecimal equipment, BigDecimal withoutBreakdown,
			BigDecimal partial) {

		public static final Amounts ZERO = new Amounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
				BigDecimal.ZERO, BigDecimal.ZERO);

		public Amounts plus(Amounts other) {
			return new Amounts(labor.add(other.labor), materials.add(other.materials), equipment.add(other.equipment),
					withoutBreakdown.add(other.withoutBreakdown), partial.add(other.partial));
		}

	}

}
