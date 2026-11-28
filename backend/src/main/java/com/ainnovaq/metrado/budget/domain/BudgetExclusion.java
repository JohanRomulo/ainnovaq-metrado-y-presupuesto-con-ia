package com.ainnovaq.metrado.budget.domain;

import java.time.Instant;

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
@Table(name = "budget_exclusions")
public class BudgetExclusion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "budget_id")
	private Budget budget;

	@Column(name = "takeoff_item_id")
	private Long takeoffItemId;

	@Column(name = "budget_suggestion_rule_id")
	private Long suggestionRuleId;

	@Column(nullable = false)
	private String reason;

	@Column(name = "excluded_at", nullable = false)
	private Instant excludedAt = Instant.now();

	protected BudgetExclusion() {
	}

	BudgetExclusion(Budget budget, Long takeoffItemId, Long suggestionRuleId, String reason) {
		this.budget = budget;
		this.takeoffItemId = takeoffItemId;
		this.suggestionRuleId = suggestionRuleId;
		this.reason = reason;
	}

	public Long getId() {
		return id;
	}

	public Budget getBudget() {
		return budget;
	}

	public Long getTakeoffItemId() {
		return takeoffItemId;
	}

	public Long getSuggestionRuleId() {
		return suggestionRuleId;
	}

	public String getReason() {
		return reason;
	}

	public Instant getExcludedAt() {
		return excludedAt;
	}

}
