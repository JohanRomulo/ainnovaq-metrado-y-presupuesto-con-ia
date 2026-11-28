package com.ainnovaq.metrado.catalog.domain;

import com.ainnovaq.metrado.catalog.LayerBlockScope;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "layer_block_mappings")
public class LayerBlockMapping {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "work_item_id")
	private Long workItemId;

	@Column(nullable = false, unique = true)
	private String name;

	@Column(name = "element_type", nullable = false)
	private String elementType;

	@Enumerated(EnumType.STRING)
	@Column(name = "applies_to", nullable = false)
	private LayerBlockScope appliesTo;

	protected LayerBlockMapping() {
	}

	public LayerBlockMapping(String name, String elementType, LayerBlockScope appliesTo, Long workItemId) {
		update(name, elementType, appliesTo, workItemId);
	}

	public void update(String name, String elementType, LayerBlockScope appliesTo, Long workItemId) {
		this.name = name;
		this.elementType = elementType;
		this.appliesTo = appliesTo;
		this.workItemId = workItemId;
	}

	public Long getId() {
		return id;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

	public String getName() {
		return name;
	}

	public String getElementType() {
		return elementType;
	}

	public LayerBlockScope getAppliesTo() {
		return appliesTo;
	}

}
