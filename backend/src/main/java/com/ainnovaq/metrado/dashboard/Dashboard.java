package com.ainnovaq.metrado.dashboard;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record Dashboard(ProjectCounts projects, List<PendingReview> pendingReview, List<Movement> movements) {

	public record ProjectCounts(int withoutDrawings, int inTakeoff, int inBudget, int delivered) {
	}

	public record PendingReview(Long projectId, String projectName, String clientName, String status,
			Long drawingSetId, int drawingSetVersion, int pendingElements) {
	}

	public record Movement(String type, Instant at, Long projectId, String projectName, Integer version,
			BigDecimal amount, String source, Integer count) {
	}

	public record ProjectSummary(Long projectId, int versions, Long latestDrawingSetId, Integer latestVersion,
			Long takeoffId, boolean takeoffApproved, int pendingElements, Long budgetId, BigDecimal budgetTotal,
			Instant updatedAt) {
	}

}
