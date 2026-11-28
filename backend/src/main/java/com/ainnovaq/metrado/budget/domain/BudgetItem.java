package com.ainnovaq.metrado.budget.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

import com.ainnovaq.metrado.budget.BudgetItemOrigin;

import org.hibernate.annotations.Formula;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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
@Table(name = "budget_items")
public class BudgetItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "budget_chapter_id")
	private BudgetChapter chapter;

	@Column(name = "unit_cost_id", nullable = false)
	private Long unitCostId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private BudgetItemOrigin origin;

	@Column(name = "budget_suggestion_rule_id")
	private Long suggestionRuleId;

	@Column(nullable = false)
	private BigDecimal quantity;

	@Formula("(SELECT uc.total_cost FROM unit_costs uc WHERE uc.id = unit_cost_id)")
	private BigDecimal appliedUnitCost;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@ElementCollection
	@CollectionTable(name = "budget_item_takeoff_items", joinColumns = @JoinColumn(name = "budget_item_id"))
	@Column(name = "takeoff_item_id")
	private Set<Long> takeoffItemIds = new LinkedHashSet<>();

	protected BudgetItem() {
	}

	private BudgetItem(BudgetItemOrigin origin, Long unitCostId, BigDecimal appliedUnitCost, BigDecimal quantity,
			Long suggestionRuleId, Collection<Long> takeoffItemIds) {
		this.origin = origin;
		this.unitCostId = unitCostId;
		this.appliedUnitCost = appliedUnitCost;
		this.suggestionRuleId = suggestionRuleId;
		this.takeoffItemIds.addAll(takeoffItemIds);
		changeQuantity(quantity);
	}

	public static BudgetItem fromTakeoff(Long unitCostId, BigDecimal unitCost, BigDecimal quantity,
			Collection<Long> takeoffItemIds) {
		return new BudgetItem(BudgetItemOrigin.TAKEOFF, unitCostId, unitCost, quantity, null, takeoffItemIds);
	}

	public static BudgetItem suggested(Long suggestionRuleId, Long unitCostId, BigDecimal unitCost,
			BigDecimal quantity) {
		return new BudgetItem(BudgetItemOrigin.SUGGESTED, unitCostId, unitCost, quantity, suggestionRuleId, Set.of());
	}

	public static BudgetItem manual(Long unitCostId, BigDecimal unitCost, BigDecimal quantity) {
		return new BudgetItem(BudgetItemOrigin.MANUAL, unitCostId, unitCost, quantity, null, Set.of());
	}

	public void changeQuantity(BigDecimal quantity) {
		this.quantity = quantity.setScale(4, RoundingMode.HALF_UP);
	}

	public void absorb(BudgetItem other) {
		takeoffItemIds.addAll(other.takeoffItemIds);
		changeQuantity(quantity.add(other.quantity));
	}

	void moveTo(BudgetChapter chapter, int sortOrder) {
		this.chapter = chapter;
		this.sortOrder = sortOrder;
	}

	public Long getId() {
		return id;
	}

	public BudgetChapter getChapter() {
		return chapter;
	}

	public Long getUnitCostId() {
		return unitCostId;
	}

	public BudgetItemOrigin getOrigin() {
		return origin;
	}

	public Long getSuggestionRuleId() {
		return suggestionRuleId;
	}

	public BigDecimal getQuantity() {
		return quantity;
	}

	public BigDecimal getAppliedUnitCost() {
		return appliedUnitCost;
	}

	public BigDecimal getSubtotal() {
		return quantity.multiply(appliedUnitCost).setScale(2, RoundingMode.HALF_UP);
	}

	public int getSortOrder() {
		return sortOrder;
	}

	public Set<Long> getTakeoffItemIds() {
		return takeoffItemIds;
	}

}
