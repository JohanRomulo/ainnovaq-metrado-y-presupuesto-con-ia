package com.ainnovaq.metrado.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "work_items")
public class WorkItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "item_group_id")
	private ItemGroup group;

	@Column(name = "internal_code", nullable = false, unique = true)
	private String internalCode;

	@Column(name = "catalog_code")
	private String catalogCode;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String unit;

	@Column(nullable = false)
	private boolean active = true;

	protected WorkItem() {
	}

	public WorkItem(ItemGroup group, String internalCode, String catalogCode, String name, String unit) {
		this.internalCode = internalCode;
		update(group, catalogCode, name, unit);
	}

	public void update(ItemGroup group, String catalogCode, String name, String unit) {
		this.group = group;
		this.catalogCode = catalogCode;
		this.name = name.trim();
		this.unit = unit.trim().toUpperCase();
	}

	public void changeInternalCode(String internalCode) {
		this.internalCode = internalCode;
	}

	public void activate() {
		active = true;
	}

	public void deactivate() {
		active = false;
	}

	public Long getId() {
		return id;
	}

	public ItemGroup getGroup() {
		return group;
	}

	public String getInternalCode() {
		return internalCode;
	}

	public String getCatalogCode() {
		return catalogCode;
	}

	public String getName() {
		return name;
	}

	public String getUnit() {
		return unit;
	}

	public boolean isActive() {
		return active;
	}

}
