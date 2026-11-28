package com.ainnovaq.metrado.budget.domain;

import java.util.Comparator;

import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.projects.ProjectDeliveryGuard;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.takeoff.TakeoffLookup;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
class BudgetDeliveryGuard implements ProjectDeliveryGuard {

	private final DrawingLookup drawings;

	private final TakeoffLookup takeoffs;

	private final BudgetRepository budgets;

	BudgetDeliveryGuard(DrawingLookup drawings, TakeoffLookup takeoffs, BudgetRepository budgets) {
		this.drawings = drawings;
		this.takeoffs = takeoffs;
		this.budgets = budgets;
	}

	@Override
	public void checkDelivery(Long projectId) {
		Budget budget = drawings.drawingSetsOfProject(projectId)
			.stream()
			.max(Comparator.comparingInt(set -> set.version()))
			.flatMap(set -> takeoffs.takeoffOfDrawingSet(set.id()))
			.flatMap(takeoff -> budgets.findByTakeoffId(takeoff.id()))
			.orElseThrow(() -> new BusinessRuleException("BUDGET_MISSING",
					"Generate the budget of the approved takeoff before delivering the project"));
		if (!budget.isWithinMargin()) {
			throw new BusinessRuleException("PROFIT_BELOW_MINIMUM",
					"The profit is below the minimum; raise it before delivering the project (UC-31)");
		}
	}

}
