package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;

import com.ainnovaq.metrado.catalog.BudgetSuggestionSource;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "budget_suggestion_rules")
public class BudgetSuggestionRule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private BudgetSuggestionSource source;

	@Column(name = "source_element_class")
	private String sourceElementClass;

	@Column(name = "source_measure")
	private String sourceMeasure;

	@Column(nullable = false)
	private BigDecimal factor;

	@Column(name = "chapter_code", nullable = false)
	private String chapterCode;

	@Column(nullable = false)
	private String unit;

	@Column(name = "default_catalog_code")
	private String defaultCatalogCode;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@Column(nullable = false)
	private boolean active = true;

	protected BudgetSuggestionRule() {
	}

	public BudgetSuggestionRule(String description, BudgetSuggestionSource source, String sourceElementClass,
			String sourceMeasure, BigDecimal factor, String chapterCode, String unit, String defaultCatalogCode,
			int sortOrder) {
		update(description, source, sourceElementClass, sourceMeasure, factor, chapterCode, unit, defaultCatalogCode,
				sortOrder);
	}

	public void update(String description, BudgetSuggestionSource source, String sourceElementClass,
			String sourceMeasure, BigDecimal factor, String chapterCode, String unit, String defaultCatalogCode,
			int sortOrder) {
		this.description = description;
		this.source = source;
		this.sourceElementClass = sourceElementClass;
		this.sourceMeasure = sourceMeasure;
		this.factor = factor;
		this.chapterCode = chapterCode;
		this.unit = unit;
		this.defaultCatalogCode = defaultCatalogCode;
		this.sortOrder = sortOrder;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public Long getId() {
		return id;
	}

	public String getDescription() {
		return description;
	}

	public BudgetSuggestionSource getSource() {
		return source;
	}

	public String getSourceElementClass() {
		return sourceElementClass;
	}

	public String getSourceMeasure() {
		return sourceMeasure;
	}

	public BigDecimal getFactor() {
		return factor;
	}

	public String getChapterCode() {
		return chapterCode;
	}

	public String getUnit() {
		return unit;
	}

	public String getDefaultCatalogCode() {
		return defaultCatalogCode;
	}

	public int getSortOrder() {
		return sortOrder;
	}

	public boolean isActive() {
		return active;
	}

}
