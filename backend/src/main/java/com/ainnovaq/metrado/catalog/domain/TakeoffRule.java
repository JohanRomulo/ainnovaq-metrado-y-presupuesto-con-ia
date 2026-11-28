package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;

import com.ainnovaq.metrado.catalog.TakeoffFormula;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "takeoff_rules")
public class TakeoffRule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.EAGER, optional = false)
	@JoinColumn(name = "element_type_id")
	private ElementType elementType;

	@Column(nullable = false)
	private String measure;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TakeoffFormula formula;

	@Column(name = "item_group_code", nullable = false)
	private String itemGroupCode;

	@Column(nullable = false)
	private String unit;

	@Column(name = "default_catalog_code")
	private String defaultCatalogCode;

	private BigDecimal ratio;

	@Column(name = "chapter_code")
	private String chapterCode;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@Column(nullable = false)
	private boolean active = true;

	protected TakeoffRule() {
	}

	public void chooseDefaultItem(String defaultCatalogCode) {
		this.defaultCatalogCode = defaultCatalogCode;
	}

	public Long getId() {
		return id;
	}

	public ElementType getElementType() {
		return elementType;
	}

	public String getElementClass() {
		return elementType.getElementClass();
	}

	public String getMeasure() {
		return measure;
	}

	public TakeoffFormula getFormula() {
		return formula;
	}

	public String getItemGroupCode() {
		return itemGroupCode;
	}

	public String getUnit() {
		return unit;
	}

	public String getDefaultCatalogCode() {
		return defaultCatalogCode;
	}

	public BigDecimal getRatio() {
		return ratio;
	}

	public String getChapterCode() {
		return chapterCode;
	}

	public int getSortOrder() {
		return sortOrder;
	}

	public boolean isActive() {
		return active;
	}

}
