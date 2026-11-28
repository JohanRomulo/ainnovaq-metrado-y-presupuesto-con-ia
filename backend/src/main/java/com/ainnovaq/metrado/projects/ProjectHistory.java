package com.ainnovaq.metrado.projects;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProjectHistory(Long projectId, List<Version> versions) {

	public record Version(Long drawingSetId, int version, Instant uploadedAt, String description,
			List<DrawingFile> files, TakeoffSummary takeoff, BudgetSummary budget) {
	}

	public record DrawingFile(Long drawingId, String fileName, long originalSize, String unit, String scale) {
	}

	public record TakeoffSummary(Long id, int version, String status, Instant approvedAt) {
	}

	public record BudgetSummary(Long id, Instant generatedAt, BigDecimal directCost, BigDecimal total,
			boolean withinMargin) {
	}

}
