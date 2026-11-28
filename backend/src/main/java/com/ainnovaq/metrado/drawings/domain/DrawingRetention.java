package com.ainnovaq.metrado.drawings.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.ainnovaq.metrado.drawings.storage.DrawingStorage;
import com.ainnovaq.metrado.projects.ProjectLookup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DrawingRetention {

	private static final Logger log = LoggerFactory.getLogger(DrawingRetention.class);

	public record Result(int removedFiles, long freedBytes) {
	}

	private final DrawingSetRepository drawingSets;

	private final DrawingStorage storage;

	private final ProjectLookup projects;

	private final Duration period;

	DrawingRetention(DrawingSetRepository drawingSets, DrawingStorage storage, ProjectLookup projects,
			@Value("${ainnovaq.storage.retention-period:90d}") Duration period) {
		this.drawingSets = drawingSets;
		this.storage = storage;
		this.projects = projects;
		this.period = period;
	}

	@Scheduled(cron = "${ainnovaq.storage.retention-cron:0 30 3 * * *}")
	public void nightly() {
		Result result = apply(Instant.now());
		if (result.removedFiles() > 0) {
			log.info("Retention removed {} drawing files ({} bytes)", result.removedFiles(), result.freedBytes());
		}
	}

	@Transactional(readOnly = true)
	public Result apply(Instant now) {
		int removed = 0;
		long freed = 0;
		for (Long projectId : drawingSets.findProjectIds()) {
			List<DrawingSet> sets = drawingSets.findByProjectIdOrderByVersionDesc(projectId);
			if (sets.size() < 2 || sets.get(0).getUploadedAt().plus(period).isAfter(now)
					|| !projects.isDelivered(projectId)) {
				continue;
			}
			for (DrawingSet older : sets.subList(1, sets.size())) {
				for (Drawing drawing : older.getDrawings()) {
					if (storage.exists(drawing.getFilePath())) {
						freed += storage.deleteDrawing(drawing.getFilePath());
						removed++;
					}
				}
			}
		}
		return new Result(removed, freed);
	}

}
