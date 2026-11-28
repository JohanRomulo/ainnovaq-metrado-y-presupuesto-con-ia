package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "support_rows")
public class SupportRow {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "drawing_set_id", nullable = false)
	private Long drawingSetId;

	@Column(name = "takeoff_rule_id")
	private Long takeoffRuleId;

	@Column(name = "added_takeoff_line_id")
	private Long addedTakeoffLineId;

	@Column(name = "work_item_id", nullable = false)
	private Long workItemId;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false)
	private int times;

	private BigDecimal length;

	private BigDecimal width;

	private BigDecimal height;

	@Column(name = "kg_per_m")
	private BigDecimal kgPerM;

	@Column(nullable = false)
	private boolean deduction;

	@Column(name = "changed_by")
	private String changedBy;

	@Column(name = "changed_at", nullable = false)
	private Instant changedAt;

	protected SupportRow() {
	}

	public SupportRow(Long drawingSetId, Long takeoffRuleId, Long addedTakeoffLineId, Long workItemId,
			String description, int times, BigDecimal length, BigDecimal width, BigDecimal height, BigDecimal kgPerM,
			boolean deduction, String by) {
		this.drawingSetId = drawingSetId;
		this.takeoffRuleId = takeoffRuleId;
		this.addedTakeoffLineId = addedTakeoffLineId;
		this.workItemId = workItemId;
		this.description = description;
		this.times = times;
		this.length = length;
		this.width = width;
		this.height = height;
		this.kgPerM = kgPerM;
		this.deduction = deduction;
		this.changedBy = by;
		this.changedAt = Instant.now();
	}

	public static String missingMeasures(String unit, BigDecimal length, BigDecimal width, BigDecimal height,
			BigDecimal kgPerM) {
		int given = (length != null ? 1 : 0) + (width != null ? 1 : 0) + (height != null ? 1 : 0);
		return switch (unit.toUpperCase(Locale.ROOT)) {
			case "M3" -> given == 3 ? null : "length, width and height";
			case "M2" -> given == 2 ? null : "two of length, width and height";
			case "M", "ML" -> length != null && width == null && height == null ? null : "only the length";
			case "KG" -> length != null && kgPerM != null && width == null && height == null ? null
					: "the length and the kg per metre";
			default -> given == 0 && kgPerM == null ? null : "only the times";
		};
	}

	public BigDecimal quantity() {
		BigDecimal q = BigDecimal.valueOf(times);
		for (BigDecimal m : new BigDecimal[] { length, width, height, kgPerM }) {
			if (m != null) {
				q = q.multiply(m);
			}
		}
		q = q.setScale(4, RoundingMode.HALF_UP);
		return deduction ? q.negate() : q;
	}

	public Long getId() {
		return id;
	}

	public Long getDrawingSetId() {
		return drawingSetId;
	}

	public Long getTakeoffRuleId() {
		return takeoffRuleId;
	}

	public Long getAddedTakeoffLineId() {
		return addedTakeoffLineId;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

	public String getDescription() {
		return description;
	}

	public int getTimes() {
		return times;
	}

	public BigDecimal getLength() {
		return length;
	}

	public BigDecimal getWidth() {
		return width;
	}

	public BigDecimal getHeight() {
		return height;
	}

	public BigDecimal getKgPerM() {
		return kgPerM;
	}

	public boolean isDeduction() {
		return deduction;
	}

	public String getChangedBy() {
		return changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}

}
