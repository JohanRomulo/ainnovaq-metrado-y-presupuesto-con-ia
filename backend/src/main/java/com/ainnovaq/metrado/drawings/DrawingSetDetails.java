package com.ainnovaq.metrado.drawings;

import java.time.Instant;
import java.util.List;

public record DrawingSetDetails(Long id, Long projectId, int version, Instant uploadedAt, String description,
		List<DrawingDetails> drawings) {

	public record DrawingDetails(Long id, String fileName, String fileHash, long originalSize, long storedSize,
			String unit, String scale, List<EarlierCopy> earlierCopies, List<UnitWarning> unitWarnings) {
	}

	public record EarlierCopy(int drawingSetVersion, String fileName) {
	}

}
