package com.ainnovaq.metrado.budget.domain;

import java.util.List;

import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.projects.ProjectHistory;
import com.ainnovaq.metrado.projects.ProjectHistory.BudgetSummary;
import com.ainnovaq.metrado.projects.ProjectHistory.DrawingFile;
import com.ainnovaq.metrado.projects.ProjectHistory.TakeoffSummary;
import com.ainnovaq.metrado.projects.ProjectHistory.Version;
import com.ainnovaq.metrado.projects.ProjectHistoryProvider;
import com.ainnovaq.metrado.takeoff.TakeoffLookup;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
class ProjectHistoryAssembler implements ProjectHistoryProvider {

	private final DrawingLookup drawings;

	private final TakeoffLookup takeoffs;

	private final BudgetRepository budgets;

	ProjectHistoryAssembler(DrawingLookup drawings, TakeoffLookup takeoffs, BudgetRepository budgets) {
		this.drawings = drawings;
		this.takeoffs = takeoffs;
		this.budgets = budgets;
	}

	@Override
	public ProjectHistory history(Long projectId) {
		List<Version> versions = drawings.drawingSetsOfProject(projectId).stream().map(set -> {
			List<DrawingFile> files = set.drawings()
				.stream()
				.map(d -> new DrawingFile(d.id(), d.fileName(), d.originalSize(), d.unit(), d.scale()))
				.toList();
			TakeoffSummary takeoff = takeoffs.takeoffOfDrawingSet(set.id())
				.map(t -> new TakeoffSummary(t.id(), t.version(), t.status().name(), t.approvedAt()))
				.orElse(null);
			BudgetSummary budget = takeoff == null ? null
					: budgets.findByTakeoffId(takeoff.id())
						.map(b -> new BudgetSummary(b.getId(), b.getGeneratedAt(), b.getDirectCost(), b.getTotal(),
								b.isWithinMargin()))
						.orElse(null);
			return new Version(set.id(), set.version(), set.uploadedAt(), set.description(), files, takeoff, budget);
		}).toList();
		return new ProjectHistory(projectId, versions);
	}

}
