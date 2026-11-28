package com.ainnovaq.metrado.budget;

public interface BudgetLookup {

	BudgetView view(Long budgetId);

	BudgetFloorSummary summaryByFloor(Long budgetId);

}
