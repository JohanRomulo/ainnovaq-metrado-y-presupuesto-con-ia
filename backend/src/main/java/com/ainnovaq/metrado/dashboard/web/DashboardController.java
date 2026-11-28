package com.ainnovaq.metrado.dashboard.web;

import java.util.List;

import com.ainnovaq.metrado.dashboard.Dashboard;
import com.ainnovaq.metrado.dashboard.Dashboard.Movement;
import com.ainnovaq.metrado.dashboard.Dashboard.ProjectSummary;
import com.ainnovaq.metrado.dashboard.internal.JdbcDashboard;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DashboardController {

	private final JdbcDashboard dashboard;

	DashboardController(JdbcDashboard dashboard) {
		this.dashboard = dashboard;
	}

	@GetMapping("/api/dashboard")
	Dashboard dashboard() {
		return dashboard.dashboard();
	}

	@GetMapping("/api/dashboard/projects")
	List<ProjectSummary> projects() {
		return dashboard.projectSummaries();
	}

	@GetMapping("/api/dashboard/projects/{id}/movements")
	List<Movement> projectMovements(@PathVariable Long id) {
		return dashboard.projectMovements(id);
	}

}
