package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

import com.ainnovaq.metrado.catalog.TakeoffFormula;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "added_takeoff_lines")
public class AddedTakeoffLine {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "drawing_set_id", nullable = false)
	private Long drawingSetId;

	@Column(name = "work_item_id", nullable = false)
	private Long workItemId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TakeoffFormula formula;

	private BigDecimal ratio;

	@Column(name = "chapter_code", nullable = false)
	private String chapterCode;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "added_takeoff_line_elements", joinColumns = @JoinColumn(name = "added_takeoff_line_id"))
	@Column(name = "detected_element_id")
	private Set<Long> elementIds = new LinkedHashSet<>();

	@Column(name = "changed_by")
	private String changedBy;

	@Column(name = "changed_at", nullable = false)
	private Instant changedAt;

	protected AddedTakeoffLine() {
	}

	public AddedTakeoffLine(Long drawingSetId, Long workItemId, TakeoffFormula formula, BigDecimal ratio,
			String chapterCode, Set<Long> elementIds, String by) {
		this.drawingSetId = drawingSetId;
		this.workItemId = workItemId;
		this.formula = formula;
		this.ratio = ratio;
		this.chapterCode = chapterCode;
		this.elementIds.addAll(elementIds);
		this.changedBy = by;
		this.changedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Long getDrawingSetId() {
		return drawingSetId;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

	public TakeoffFormula getFormula() {
		return formula;
	}

	public BigDecimal getRatio() {
		return ratio;
	}

	public String getChapterCode() {
		return chapterCode;
	}

	public Set<Long> getElementIds() {
		return elementIds;
	}

	public String getChangedBy() {
		return changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}

}
