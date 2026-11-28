package com.ainnovaq.metrado.budget.domain;

import com.ainnovaq.metrado.projects.ProjectDataRemover;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class BudgetDataRemover implements ProjectDataRemover {

	private final JdbcTemplate jdbc;

	BudgetDataRemover(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void removeDataOf(Long projectId) {
		jdbc.update("""
				DELETE FROM budgets WHERE takeoff_id IN (
				    SELECT t.id FROM takeoffs t JOIN drawing_sets s ON s.id = t.drawing_set_id WHERE s.project_id = ?)
				""", projectId);
	}

}
