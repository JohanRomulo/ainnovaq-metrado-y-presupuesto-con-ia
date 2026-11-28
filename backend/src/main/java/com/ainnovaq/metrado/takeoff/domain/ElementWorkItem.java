package com.ainnovaq.metrado.takeoff.domain;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "element_work_items")
public class ElementWorkItem {

	@Embeddable
	public record Key(@Column(name = "detected_element_id") Long detectedElementId,
			@Column(name = "takeoff_rule_id") Long takeoffRuleId) implements Serializable {
	}

	@EmbeddedId
	private Key id;

	@Column(name = "work_item_id", nullable = false)
	private Long workItemId;

	protected ElementWorkItem() {
	}

	public ElementWorkItem(Long detectedElementId, Long takeoffRuleId, Long workItemId) {
		this.id = new Key(detectedElementId, takeoffRuleId);
		this.workItemId = workItemId;
	}

	public void choose(Long workItemId) {
		this.workItemId = workItemId;
	}

	public Key getId() {
		return id;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

}
