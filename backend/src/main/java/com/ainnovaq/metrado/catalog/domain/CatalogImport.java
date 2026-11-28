package com.ainnovaq.metrado.catalog.domain;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "catalog_imports")
public class CatalogImport {

	public enum Status {

		PREVIEW, CONFIRMED

	}

	public record Result(int createdGroups, int updatedGroups, int createdItems, int updatedItems, int createdCosts) {
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "file_name", nullable = false)
	private String fileName;

	@Column(name = "file_hash", nullable = false)
	private String fileHash;

	@Column(nullable = false)
	private String source;

	@Column(name = "cost_date", nullable = false)
	private LocalDate costDate;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status = Status.PREVIEW;

	@Column(name = "page_count", nullable = false)
	private int pageCount;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	@Column(name = "confirmed_at")
	private Instant confirmedAt;

	@Column(name = "created_groups")
	private Integer createdGroups;

	@Column(name = "updated_groups")
	private Integer updatedGroups;

	@Column(name = "created_items")
	private Integer createdItems;

	@Column(name = "updated_items")
	private Integer updatedItems;

	@Column(name = "created_costs")
	private Integer createdCosts;

	protected CatalogImport() {
	}

	public CatalogImport(String fileName, String fileHash, String source, LocalDate costDate, int pageCount) {
		this.fileName = fileName;
		this.fileHash = fileHash;
		this.source = source;
		this.costDate = costDate;
		this.pageCount = pageCount;
	}

	void confirm(Result result) {
		status = Status.CONFIRMED;
		confirmedAt = Instant.now();
		createdGroups = result.createdGroups();
		updatedGroups = result.updatedGroups();
		createdItems = result.createdItems();
		updatedItems = result.updatedItems();
		createdCosts = result.createdCosts();
	}

	public Result getResult() {
		return status == Status.CONFIRMED
				? new Result(createdGroups, updatedGroups, createdItems, updatedItems, createdCosts) : null;
	}

	public Long getId() {
		return id;
	}

	public String getFileName() {
		return fileName;
	}

	public String getFileHash() {
		return fileHash;
	}

	public String getSource() {
		return source;
	}

	public LocalDate getCostDate() {
		return costDate;
	}

	public Status getStatus() {
		return status;
	}

	public int getPageCount() {
		return pageCount;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getConfirmedAt() {
		return confirmedAt;
	}

}
