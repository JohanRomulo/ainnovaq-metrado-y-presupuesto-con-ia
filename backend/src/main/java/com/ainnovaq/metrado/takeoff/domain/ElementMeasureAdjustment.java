package com.ainnovaq.metrado.takeoff.domain;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "element_measure_adjustments")
public class ElementMeasureAdjustment {

	@Embeddable
	public record Key(@Column(name = "detected_element_id") Long detectedElementId,
			@Column(name = "takeoff_rule_id") Long takeoffRuleId) implements Serializable {
	}

	@EmbeddedId
	private Key id;

	@Column(nullable = false)
	private boolean excluded;

	private String sides;

	private Integer faces;

	private BigDecimal ratio;

	@Column(name = "changed_by")
	private String changedBy;

	@Column(name = "changed_at", nullable = false)
	private Instant changedAt;

	protected ElementMeasureAdjustment() {
	}

	public ElementMeasureAdjustment(Long elementId, Long takeoffRuleId) {
		this.id = new Key(elementId, takeoffRuleId);
		this.changedAt = Instant.now();
	}

	public void exclude(boolean excluded, String by) {
		this.excluded = excluded;
		touch(by);
	}

	public void partial(List<Integer> sides, Integer faces, BigDecimal ratio, String by) {
		this.sides = sides == null ? null : sides.stream().map(String::valueOf).collect(Collectors.joining(","));
		this.faces = faces;
		this.ratio = ratio;
		touch(by);
	}

	public boolean isEmpty() {
		return !excluded && sides == null && faces == null && ratio == null;
	}

	private void touch(String by) {
		this.changedBy = by;
		this.changedAt = Instant.now();
	}

	public Key getId() {
		return id;
	}

	public boolean isExcluded() {
		return excluded;
	}

	public List<Integer> getSides() {
		return sides == null || sides.isBlank() ? null
				: Arrays.stream(sides.split(",")).map(String::trim).map(Integer::valueOf).toList();
	}

	public Integer getFaces() {
		return faces;
	}

	public BigDecimal getRatio() {
		return ratio;
	}

	public String getChangedBy() {
		return changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}

}
