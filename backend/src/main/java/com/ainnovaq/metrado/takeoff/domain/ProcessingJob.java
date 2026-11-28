package com.ainnovaq.metrado.takeoff.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processing_jobs")
public class ProcessingJob {

	public enum Status {

		RUNNING, DONE, FAILED, CANCELLED

	}

	public enum Phase {

		READING, IDENTIFYING, LOCATING, CALCULATING

	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "drawing_set_id", nullable = false)
	private Long drawingSetId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status = Status.RUNNING;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Phase phase = Phase.READING;

	@Column(name = "total_files", nullable = false)
	private int totalFiles;

	@Column(name = "processed_files", nullable = false)
	private int processedFiles;

	@Column(name = "error_message")
	private String errorMessage;

	@Column(name = "error_code")
	private String errorCode;

	@Column(name = "started_at", nullable = false)
	private Instant startedAt = Instant.now();

	@Column(name = "finished_at")
	private Instant finishedAt;

	@Column(name = "only_kept_views", nullable = false)
	private boolean onlyKeptViews;

	@Column(name = "left_out_candidates", nullable = false)
	private int leftOutCandidates;

	protected ProcessingJob() {
	}

	public ProcessingJob(Long drawingSetId, int totalFiles, boolean onlyKeptViews) {
		this.drawingSetId = drawingSetId;
		this.totalFiles = totalFiles;
		this.onlyKeptViews = onlyKeptViews;
	}

	public void enter(Phase phase) {
		this.phase = phase;
	}

	public void fileProcessed(int leftOut) {
		processedFiles++;
		leftOutCandidates += leftOut;
	}

	public boolean isOnlyKeptViews() {
		return onlyKeptViews;
	}

	public int getLeftOutCandidates() {
		return leftOutCandidates;
	}

	public boolean isRunning() {
		return status == Status.RUNNING;
	}

	public void finish() {
		if (isRunning()) {
			status = Status.DONE;
			finishedAt = Instant.now();
		}
	}

	public void fail(String code, String message) {
		if (isRunning()) {
			status = Status.FAILED;
			errorCode = code;
			errorMessage = message;
			finishedAt = Instant.now();
		}
	}

	public void cancel() {
		if (isRunning()) {
			status = Status.CANCELLED;
			finishedAt = Instant.now();
		}
	}

	public Long getId() {
		return id;
	}

	public Long getDrawingSetId() {
		return drawingSetId;
	}

	public Status getStatus() {
		return status;
	}

	public Phase getPhase() {
		return phase;
	}

	public int getTotalFiles() {
		return totalFiles;
	}

	public int getProcessedFiles() {
		return processedFiles;
	}

	public String getErrorMessage() {
		return errorMessage;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public Instant getFinishedAt() {
		return finishedAt;
	}

}
