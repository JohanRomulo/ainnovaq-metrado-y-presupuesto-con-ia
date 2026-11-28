package com.ainnovaq.metrado.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "element_types")
public class ElementType {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String code;

	@Column(name = "element_class", nullable = false)
	private String elementClass;

	@Column(nullable = false)
	private String name;

	@Column(name = "is_default", nullable = false)
	private boolean isDefault;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	protected ElementType() {
	}

	public Long getId() {
		return id;
	}

	public String getCode() {
		return code;
	}

	public String getElementClass() {
		return elementClass;
	}

	public String getName() {
		return name;
	}

	public boolean isDefault() {
		return isDefault;
	}

	public int getSortOrder() {
		return sortOrder;
	}

}
