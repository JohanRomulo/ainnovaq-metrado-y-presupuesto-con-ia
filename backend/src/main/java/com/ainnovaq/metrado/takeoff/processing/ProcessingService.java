package com.ainnovaq.metrado.takeoff.processing;

import java.nio.file.Files;

import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingFile;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingSetFiles;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;
import com.ainnovaq.metrado.takeoff.ProcessingStatus;
import com.ainnovaq.metrado.takeoff.domain.ProcessingJob;
import com.ainnovaq.metrado.takeoff.domain.ProcessingJobRepository;
import com.ainnovaq.metrado.takeoff.domain.Takeoff;
import com.ainnovaq.metrado.takeoff.domain.TakeoffRepository;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ProcessingService {

	private final DrawingLookup drawings;

	private final ProcessingJobRepository jobs;

	private final TakeoffRepository takeoffs;

	private final ProcessingRunner runner;

	private final TransactionTemplate transaction;

	public ProcessingService(DrawingLookup drawings, ProcessingJobRepository jobs, TakeoffRepository takeoffs,
			ProcessingRunner runner, TransactionTemplate transaction) {
		this.drawings = drawings;
		this.jobs = jobs;
		this.takeoffs = takeoffs;
		this.runner = runner;
		this.transaction = transaction;
	}

	public ProcessingStatus start(Long drawingSetId, boolean onlyKeptViews) {
		ProcessingJob job = transaction.execute(tx -> {
			DrawingSetFiles set = drawings.drawingSetFiles(drawingSetId)
				.orElseThrow(() -> new ResourceNotFoundException("Drawing set", drawingSetId));
			for (DrawingFile drawing : set.drawings()) {
				if (drawing.unit() == null) {
					throw new BusinessRuleException("UNITS_NOT_CONFIRMED",
							"Confirm the unit and scale of " + drawing.fileName() + " before processing");
				}
				if (drawing.views().isEmpty()) {
					throw new BusinessRuleException("NOT_INSPECTED",
							"Inspect " + drawing.fileName() + " before processing");
				}
				if (!Files.exists(drawing.file())) {
					throw new BusinessRuleException("DRAWING_FILE_REMOVED",
							drawing.fileName() + " was removed by the retention of delivered projects");
				}
			}
			jobs.findFirstByDrawingSetIdOrderByStartedAtDescIdDesc(drawingSetId)
				.filter(ProcessingJob::isRunning)
				.ifPresent(j -> {
					throw new BusinessRuleException("PROCESSING_IN_PROGRESS", "The drawing set is being processed");
				});
			takeoffs.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId)
				.filter(Takeoff::isApproved)
				.ifPresent(t -> {
					throw new BusinessRuleException("TAKEOFF_APPROVED",
							"The takeoff of this drawing set is approved; upload a new version to change it");
				});
			return jobs.save(new ProcessingJob(drawingSetId, set.drawings().size(), onlyKeptViews));
		});
		runner.run(job.getId());
		return status(job, null);
	}

	public ProcessingStatus cancel(Long drawingSetId) {
		return transaction.execute(tx -> {
			ProcessingJob job = jobs.findFirstByDrawingSetIdOrderByStartedAtDescIdDesc(drawingSetId)
				.filter(ProcessingJob::isRunning)
				.orElseThrow(() -> new BusinessRuleException("NOT_PROCESSING", "The drawing set is not being processed"));
			job.cancel();
			return status(job, null);
		});
	}

	@EventListener(ApplicationReadyEvent.class)
	public void closeInterrupted() {
		transaction.executeWithoutResult(tx -> jobs.findByStatus(ProcessingJob.Status.RUNNING)
			.forEach(job -> job.fail("PROCESSING_INTERRUPTED", "The backend restarted while processing")));
	}

	public ProcessingStatus status(Long drawingSetId) {
		return transaction.execute(tx -> {
			ProcessingJob job = jobs.findFirstByDrawingSetIdOrderByStartedAtDescIdDesc(drawingSetId)
				.orElseThrow(() -> new ResourceNotFoundException("Processing of drawing set", drawingSetId));
			Long takeoffId = job.getStatus() == ProcessingJob.Status.DONE ? takeoffs
				.findFirstByDrawingSetIdOrderByVersionDesc(drawingSetId)
				.map(Takeoff::getId)
				.orElse(null) : null;
			return status(job, takeoffId);
		});
	}

	private static ProcessingStatus status(ProcessingJob job, Long takeoffId) {
		return new ProcessingStatus(job.getId(), job.getDrawingSetId(), job.getStatus().name(), job.getPhase().name(),
				job.getTotalFiles(), job.getProcessedFiles(), job.getErrorMessage(), job.getStartedAt(),
				job.getFinishedAt(), takeoffId, job.isOnlyKeptViews(), job.getLeftOutCandidates(), job.getErrorCode());
	}

}
