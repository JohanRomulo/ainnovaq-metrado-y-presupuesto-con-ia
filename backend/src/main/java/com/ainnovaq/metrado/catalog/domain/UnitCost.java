package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "unit_costs")
public class UnitCost {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "work_item_id", nullable = false)
	private Long workItemId;

	@Column(name = "catalog_code")
	private String catalogCode;

	@Column(nullable = false)
	private LocalDate date;

	private String source;

	@Column(name = "labor_cost", nullable = false)
	private BigDecimal laborCost;

	@Column(name = "materials_cost", nullable = false)
	private BigDecimal materialsCost;

	@Column(name = "equipment_cost", nullable = false)
	private BigDecimal equipmentCost;

	@Column(name = "total_cost", nullable = false)
	private BigDecimal totalCost;

	protected UnitCost() {
	}

	public UnitCost(Long workItemId, String catalogCode, LocalDate date, String source, BigDecimal laborCost,
			BigDecimal materialsCost, BigDecimal equipmentCost, BigDecimal totalCost) {
		this.workItemId = workItemId;
		this.catalogCode = catalogCode;
		this.date = date;
		this.source = source;
		this.laborCost = laborCost;
		this.materialsCost = materialsCost;
		this.equipmentCost = equipmentCost;
		this.totalCost = totalCost;
	}

	public boolean sameAs(LocalDate date, BigDecimal labor, BigDecimal materials, BigDecimal equipment,
			BigDecimal total) {
		return this.date.equals(date) && laborCost.compareTo(labor) == 0 && materialsCost.compareTo(materials) == 0
				&& equipmentCost.compareTo(equipment) == 0 && totalCost.compareTo(total) == 0;
	}

	public Long getId() {
		return id;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

	public String getCatalogCode() {
		return catalogCode;
	}

	public LocalDate getDate() {
		return date;
	}

	public String getSource() {
		return source;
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

	public BigDecimal getTotalCost() {
		return totalCost;
	}

}
