package com.ainnovaq.metrado.budget.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.Formula;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "budgets")
public class Budget {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "takeoff_id", nullable = false)
	private Long takeoffId;

	@Column(name = "budget_parameter_id", nullable = false)
	private Long budgetParameterId;

	@Column(nullable = false)
	private int version;

	@Column(name = "generated_at", nullable = false)
	private Instant generatedAt = Instant.now();

	@Column(name = "overhead_percentage", nullable = false)
	private BigDecimal overheadPercentage;

	@Column(name = "profit_percentage", nullable = false)
	private BigDecimal profitPercentage;

	@Formula("(SELECT bp.vat_percentage FROM budget_parameters bp WHERE bp.id = budget_parameter_id)")
	private BigDecimal vatPercentage;

	@Formula("""
			(SELECT bp.min_profit_percentage FROM budget_parameters bp WHERE bp.effective_from <= CURRENT_DATE
			ORDER BY bp.effective_from DESC LIMIT 1)""")
	private BigDecimal minProfitPercentage;

	@OneToMany(mappedBy = "budget", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder, id")
	private List<BudgetChapter> chapters = new ArrayList<>();

	@OneToMany(mappedBy = "budget", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<BudgetExclusion> exclusions = new ArrayList<>();

	protected Budget() {
	}

	public Budget(Long takeoffId, Long budgetParameterId, BigDecimal overheadPercentage, BigDecimal profitPercentage,
			BigDecimal vatPercentage, BigDecimal minProfitPercentage) {
		this.takeoffId = takeoffId;
		this.budgetParameterId = budgetParameterId;
		this.version = 1;
		this.overheadPercentage = overheadPercentage;
		this.profitPercentage = profitPercentage;
		this.vatPercentage = vatPercentage;
		this.minProfitPercentage = minProfitPercentage;
	}

	public BudgetChapter addChapter(BudgetChapter parent, String code, String name) {
		int sortOrder = (int) chapters.stream().filter(c -> c.getParent() == parent).count();
		BudgetChapter chapter = new BudgetChapter(this, parent, code, name, sortOrder);
		chapters.add(chapter);
		return chapter;
	}

	public void removeChapter(BudgetChapter chapter) {
		chapters.remove(chapter);
	}

	public BudgetExclusion exclude(Long takeoffItemId, Long suggestionRuleId, String reason) {
		BudgetExclusion exclusion = new BudgetExclusion(this, takeoffItemId, suggestionRuleId, reason);
		exclusions.add(exclusion);
		return exclusion;
	}

	public void restore(BudgetExclusion exclusion) {
		exclusions.remove(exclusion);
	}

	public void changePercentages(BigDecimal overheadPercentage, BigDecimal profitPercentage) {
		this.overheadPercentage = overheadPercentage;
		this.profitPercentage = profitPercentage;
	}

	public BigDecimal getSubtotal() {
		return getDirectCost().add(getOverheadAmount()).add(getProfitAmount());
	}

	public BigDecimal getVatAmount() {
		return percent(getSubtotal(), vatPercentage);
	}

	private static BigDecimal percent(BigDecimal amount, BigDecimal percentage) {
		return amount.multiply(percentage).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
	}

	public Long getId() {
		return id;
	}

	public Long getTakeoffId() {
		return takeoffId;
	}

	public Long getBudgetParameterId() {
		return budgetParameterId;
	}

	public int getVersion() {
		return version;
	}

	public Instant getGeneratedAt() {
		return generatedAt;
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

	public BigDecimal getDirectCost() {
		return chapters.stream()
			.flatMap(c -> c.getItems().stream())
			.map(BudgetItem::getSubtotal)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public BigDecimal getOverheadAmount() {
		return percent(getDirectCost(), overheadPercentage);
	}

	public BigDecimal getProfitAmount() {
		return percent(getDirectCost(), profitPercentage);
	}

	public BigDecimal getTotal() {
		return getSubtotal().add(getVatAmount());
	}

	public boolean isWithinMargin() {
		return minProfitPercentage == null || profitPercentage.compareTo(minProfitPercentage) >= 0;
	}

	public List<BudgetChapter> getChapters() {
		return chapters;
	}

	public List<BudgetExclusion> getExclusions() {
		return exclusions;
	}

}
