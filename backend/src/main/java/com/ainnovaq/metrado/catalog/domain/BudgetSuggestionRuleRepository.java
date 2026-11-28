package com.ainnovaq.metrado.catalog.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetSuggestionRuleRepository extends JpaRepository<BudgetSuggestionRule, Long> {

	List<BudgetSuggestionRule> findAllByOrderBySortOrderAscIdAsc();

}
