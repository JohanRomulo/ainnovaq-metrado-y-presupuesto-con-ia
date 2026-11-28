package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "catalog_import_rows")
public class CatalogImportRow {

	public enum Kind {

		GROUP, WORK_ITEM

	}

	public record Values(String code, Kind kind, String name, String unit, BigDecimal totalCost, BigDecimal laborCost,
			BigDecimal materialsCost, BigDecimal equipmentCost) {
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "catalog_import_id", nullable = false)
	private Long importId;

	@Column(name = "row_number", nullable = false)
	private int rowNumber;

	@Column(nullable = false)
	private int page;

	@Column(name = "raw_code", nullable = false)
	private String rawCode;

	private String code;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Kind kind;

	@Column(nullable = false)
	private String name;

	private String unit;

	@Column(name = "total_cost")
	private BigDecimal totalCost;

	@Column(name = "labor_cost")
	private BigDecimal laborCost;

	@Column(name = "materials_cost")
	private BigDecimal materialsCost;

	@Column(name = "equipment_cost")
	private BigDecimal equipmentCost;

	@Column(nullable = false)
	private boolean included;

	@Column(nullable = false)
	private boolean edited;

	@Column(nullable = false)
	private String warnings;

	protected CatalogImportRow() {
	}

	public CatalogImportRow(Long importId, int rowNumber, int page, String rawCode, Values values, boolean included,
			String warnings) {
		this.importId = importId;
		this.rowNumber = rowNumber;
		this.page = page;
		this.rawCode = rawCode;
		this.included = included;
		this.warnings = warnings;
		apply(values);
	}

	void edit(Values values, boolean included) {
		apply(values);
		this.included = included;
		this.edited = true;
	}

	private void apply(Values v) {
		this.code = v.code();
		this.kind = v.kind();
		this.name = v.name() == null ? "" : v.name().trim();
		boolean item = v.kind() == Kind.WORK_ITEM;
		this.unit = item && v.unit() != null && !v.unit().isBlank() ? v.unit().trim().toUpperCase() : null;
		this.totalCost = item ? v.totalCost() : null;
		this.laborCost = item ? v.laborCost() : null;
		this.materialsCost = item ? v.materialsCost() : null;
		this.equipmentCost = item ? v.equipmentCost() : null;
	}

	public Values values() {
		return new Values(code, kind, name, unit, totalCost, laborCost, materialsCost, equipmentCost);
	}

	public Long getId() {
		return id;
	}

	public Long getImportId() {
		return importId;
	}

	public int getRowNumber() {
		return rowNumber;
	}

	public int getPage() {
		return page;
	}

	public String getRawCode() {
		return rawCode;
	}

	public String getCode() {
		return code;
	}

	public Kind getKind() {
		return kind;
	}

	public String getName() {
		return name;
	}

	public String getUnit() {
		return unit;
	}

	public BigDecimal getTotalCost() {
		return totalCost;
	}

	public BigDecimal getLaborCost() {
		return laborCost;
	}

	public BigDecimal getMaterialsCost() {
		return materialsCost;
	}

	public BigDecimal getEquipmentCost() {
		return equipmentCost;
	}

	public boolean isIncluded() {
		return included;
	}

	public boolean isEdited() {
		return edited;
	}

	public String getWarnings() {
		return warnings;
	}

}
