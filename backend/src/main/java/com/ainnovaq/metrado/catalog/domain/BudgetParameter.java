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
@Table(name = "budget_parameters")
public class BudgetParameter {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "waste_percentage", nullable = false)
	private BigDecimal wastePercentage;

	@Column(name = "overhead_percentage", nullable = false)
	private BigDecimal overheadPercentage;

	@Column(name = "profit_percentage", nullable = false)
	private BigDecimal profitPercentage;

	@Column(name = "vat_percentage", nullable = false)
	private BigDecimal vatPercentage;

	@Column(name = "min_profit_percentage", nullable = false)
	private BigDecimal minProfitPercentage;

	@Column(name = "effective_from", nullable = false, unique = true)
	private LocalDate effectiveFrom;

	protected BudgetParameter() {
	}

	public BudgetParameter(BigDecimal wastePercentage, BigDecimal overheadPercentage, BigDecimal profitPercentage,
			BigDecimal vatPercentage, BigDecimal minProfitPercentage, LocalDate effectiveFrom) {
		this.wastePercentage = wastePercentage;
		this.overheadPercentage = overheadPercentage;
		this.profitPercentage = profitPercentage;
		this.vatPercentage = vatPercentage;
		this.minProfitPercentage = minProfitPercentage;
		this.effectiveFrom = effectiveFrom;
	}

	public Long getId() {
		return id;
	}

	public BigDecimal getWastePercentage() {
		return wastePercentage;
	}

	public BigDecimal getOverheadPercentage() {
		return overheadPercentage;
	}

	public BigDecimal getProfitPercentage() {
		return profitPercentage;
	}

	public BigDecimal getVatPercentage() {
		return vatPercentage;
	}

	public BigDecimal getMinProfitPercentage() {
		return minProfitPercentage;
	}

	public LocalDate getEffectiveFrom() {
		return effectiveFrom;
	}

}
