package com.ainnovaq.metrado.takeoff.domain;

import java.io.Serializable;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "removed_takeoff_rules")
public class RemovedTakeoffRule {

	@Embeddable
	public record Key(@Column(name = "drawing_set_id") Long drawingSetId,
			@Column(name = "takeoff_rule_id") Long takeoffRuleId) implements Serializable {
	}

	@EmbeddedId
	private Key id;

	@Column(name = "changed_by")
	private String changedBy;

	@Column(name = "changed_at", nullable = false)
	private Instant changedAt;

	protected RemovedTakeoffRule() {
	}

	public RemovedTakeoffRule(Long drawingSetId, Long takeoffRuleId, String by) {
		this.id = new Key(drawingSetId, takeoffRuleId);
		this.changedBy = by;
		this.changedAt = Instant.now();
	}

	public Key getId() {
		return id;
	}

	public String getChangedBy() {
		return changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}

}
