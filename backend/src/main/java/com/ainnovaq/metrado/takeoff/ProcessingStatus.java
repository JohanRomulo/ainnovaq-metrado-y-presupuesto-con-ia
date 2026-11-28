package com.ainnovaq.metrado.takeoff;

import java.time.Instant;

public record ProcessingStatus(Long jobId, Long drawingSetId, String status, String phase, int totalFiles,
		int processedFiles,
		String errorMessage, Instant startedAt, Instant finishedAt, Long takeoffId, boolean onlyKeptViews,
		int leftOutCandidates, String errorCode) {
}
