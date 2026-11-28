package com.ainnovaq.metrado.budget;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.ainnovaq.metrado.catalog.AlertLevel;

public record BudgetView(Long id, Long takeoffId, int version, Instant generatedAt, BigDecimal overheadPercentage,
		BigDecimal profitPercentage, BigDecimal vatPercentage, BigDecimal minProfitPercentage, BigDecimal directCost,
		BigDecimal overheadAmount, BigDecimal profitAmount, BigDecimal subtotal, BigDecimal vatAmount,
		BigDecimal total, boolean withinMargin, List<Chapter> chapters, List<Exclusion> exclusions,
		List<PendingSuggestion> pendingSuggestions, List<Alert> alerts) {

	public record Chapter(Long id, String number, String code, String name, int level, int sortOrder,
			BigDecimal subtotal, List<Item> items, List<Chapter> chapters) {
	}

	public record Item(Long id, String number, Long workItemId, String catalogCode, String name, String unit,
			BigDecimal quantity, BigDecimal unitCost, BigDecimal subtotal, BudgetItemOrigin origin,
			Set<Long> takeoffItemIds, Long suggestionRuleId) {
	}

	public record Exclusion(Long id, Long takeoffItemId, Long suggestionRuleId, String description, String reason,
			Instant excludedAt) {
	}

	public record PendingSuggestion(Long suggestionRuleId, String description, String chapterCode, String unit,
			BigDecimal quantity, String reason) {
	}

	public record Alert(AlertLevel level, String code, String message) {
	}

}
