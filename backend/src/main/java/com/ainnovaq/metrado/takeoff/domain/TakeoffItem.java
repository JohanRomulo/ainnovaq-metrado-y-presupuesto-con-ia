package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "takeoff_items")
public class TakeoffItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "takeoff_id")
	private Takeoff takeoff;

	@Column(name = "work_item_id", nullable = false)
	private Long workItemId;

	@Column(name = "takeoff_rule_id")
	private Long takeoffRuleId;

	@Column(name = "calculated_quantity")
	private BigDecimal calculatedQuantity;

	@Column(nullable = false)
	private boolean removed;

	@Column(name = "added_takeoff_line_id")
	private Long addedTakeoffLineId;

	@Column(nullable = false)
	private BigDecimal quantity;

	@Column(nullable = false)
	private String unit;

	@Column(name = "waste_applied", nullable = false)
	private BigDecimal wasteApplied;

	@ElementCollection
	@CollectionTable(name = "takeoff_item_elements", joinColumns = @JoinColumn(name = "takeoff_item_id"))
	@Column(name = "detected_element_id")
	private Set<Long> elementIds = new LinkedHashSet<>();

	protected TakeoffItem() {
	}

	public TakeoffItem(Long workItemId, Long takeoffRuleId, BigDecimal quantity, String unit, BigDecimal wasteApplied,
			Set<Long> elementIds) {
		this.workItemId = workItemId;
		this.takeoffRuleId = takeoffRuleId;
		this.quantity = quantity;
		this.unit = unit;
		this.wasteApplied = wasteApplied;
		this.elementIds.addAll(elementIds);
		this.calculatedQuantity = quantity;
	}

	public TakeoffItem(Long workItemId, Long takeoffRuleId, BigDecimal quantity, String unit, BigDecimal wasteApplied,
			Set<Long> elementIds, BigDecimal calculatedQuantity, boolean removed, Long addedTakeoffLineId) {
		this(workItemId, takeoffRuleId, quantity, unit, wasteApplied, elementIds);
		this.calculatedQuantity = calculatedQuantity;
		this.removed = removed;
		this.addedTakeoffLineId = addedTakeoffLineId;
	}

	public BigDecimal getCalculatedQuantity() {
		return calculatedQuantity == null ? quantity : calculatedQuantity;
	}

	public boolean isRemoved() {
		return removed;
	}

	public Long getAddedTakeoffLineId() {
		return addedTakeoffLineId;
	}

	List<Long> key() {
		return Arrays.asList(takeoffRuleId, workItemId, addedTakeoffLineId);
	}

	void takeValuesOf(TakeoffItem other) {
		this.quantity = other.quantity;
		this.unit = other.unit;
		this.wasteApplied = other.wasteApplied;
		this.calculatedQuantity = other.calculatedQuantity;
		this.removed = other.removed;
		this.elementIds.retainAll(other.elementIds);
		this.elementIds.addAll(other.elementIds);
	}

	void attachTo(Takeoff takeoff) {
		this.takeoff = takeoff;
	}

	public Long getId() {
		return id;
	}

	public Takeoff getTakeoff() {
		return takeoff;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

	public Long getTakeoffRuleId() {
		return takeoffRuleId;
	}

	public BigDecimal getQuantity() {
		return quantity;
	}

	public String getUnit() {
		return unit;
	}

	public BigDecimal getWasteApplied() {
		return wasteApplied;
	}

	public Set<Long> getElementIds() {
		return elementIds;
	}

}
