package com.ainnovaq.metrado.dashboard.internal;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.dashboard.Dashboard;
import com.ainnovaq.metrado.dashboard.Dashboard.Movement;
import com.ainnovaq.metrado.dashboard.Dashboard.PendingReview;
import com.ainnovaq.metrado.dashboard.Dashboard.ProjectCounts;
import com.ainnovaq.metrado.dashboard.Dashboard.ProjectSummary;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JdbcDashboard {

	static final int PENDING_LIMIT = 20;

	static final int MOVEMENTS_LIMIT = 10;

	private final NamedParameterJdbcTemplate jdbc;

	JdbcDashboard(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional(readOnly = true)
	public Dashboard dashboard() {
		return new Dashboard(counts(), pendingReview(), movements());
	}

	private ProjectCounts counts() {
		return jdbc.queryForObject("""
				SELECT count(*) FILTER (WHERE p.status = 'IN_TAKEOFF' AND NOT has_drawings) AS without_drawings,
				       count(*) FILTER (WHERE p.status = 'IN_TAKEOFF' AND has_drawings) AS in_takeoff,
				       count(*) FILTER (WHERE p.status = 'IN_BUDGET') AS in_budget,
				       count(*) FILTER (WHERE p.status = 'DELIVERED') AS delivered
				FROM (SELECT status, EXISTS (SELECT 1 FROM drawing_sets s WHERE s.project_id = projects.id) AS has_drawings
				      FROM projects) p
				""", Map.of(), (rs, i) -> new ProjectCounts(rs.getInt("without_drawings"), rs.getInt("in_takeoff"),
				rs.getInt("in_budget"), rs.getInt("delivered")));
	}

	private List<PendingReview> pendingReview() {
		return jdbc.query("""
				WITH latest AS (
				    SELECT DISTINCT ON (project_id) id, project_id, version FROM drawing_sets
				    ORDER BY project_id, version DESC
				)
				SELECT p.id, p.name, c.name AS client_name, p.status, l.id AS drawing_set_id, l.version,
				       count(e.id) AS pending
				FROM latest l
				JOIN projects p ON p.id = l.project_id
				JOIN clients c ON c.id = p.client_id
				JOIN drawings d ON d.drawing_set_id = l.id
				JOIN sheets sh ON sh.drawing_id = d.id
				JOIN drawing_views v ON v.sheet_id = sh.id
				JOIN detected_elements e ON e.drawing_view_id = v.id
				WHERE e.review_status IN ('REVIEW', 'DOUBTFUL', 'UNKNOWN') AND NOT e.corrected
				  AND NOT EXISTS (SELECT 1 FROM takeoffs t WHERE t.drawing_set_id = l.id AND t.approved_at IS NOT NULL)
				GROUP BY p.id, p.name, c.name, p.status, l.id, l.version
				ORDER BY pending DESC, p.id
				LIMIT :limit
				""", Map.of("limit", PENDING_LIMIT), (rs, i) -> new PendingReview(rs.getLong("id"), rs.getString("name"),
				rs.getString("client_name"), rs.getString("status"), rs.getLong("drawing_set_id"), rs.getInt("version"),
				rs.getInt("pending")));
	}

	@Transactional(readOnly = true)
	public List<ProjectSummary> projectSummaries() {
		return jdbc.query("""
				WITH latest AS (
				    SELECT DISTINCT ON (project_id) id, project_id, version FROM drawing_sets
				    ORDER BY project_id, version DESC
				),
				latest_takeoff AS (
				    SELECT DISTINCT ON (t.drawing_set_id) t.id, t.drawing_set_id, t.approved_at FROM takeoffs t
				    JOIN latest l ON l.id = t.drawing_set_id
				    ORDER BY t.drawing_set_id, t.version DESC
				)
				SELECT p.id,
				       (SELECT count(*) FROM drawing_sets s WHERE s.project_id = p.id)::int AS versions,
				       l.id AS drawing_set_id, l.version, lt.id AS takeoff_id, lt.approved_at IS NOT NULL AS approved,
				       CASE WHEN lt.approved_at IS NOT NULL THEN 0 ELSE (
				           SELECT count(*) FROM drawings d
				           JOIN sheets sh ON sh.drawing_id = d.id
				           JOIN drawing_views v ON v.sheet_id = sh.id
				           JOIN detected_elements e ON e.drawing_view_id = v.id
				           WHERE d.drawing_set_id = l.id AND e.review_status IN ('REVIEW', 'DOUBTFUL', 'UNKNOWN') AND NOT e.corrected)
				       END::int AS pending,
				       b.id AS budget_id, bt.total,
				       greatest(p.created_at,
				                (SELECT max(s.uploaded_at) FROM drawing_sets s WHERE s.project_id = p.id),
				                (SELECT max(t.approved_at) FROM takeoffs t JOIN drawing_sets s ON s.id = t.drawing_set_id
				                 WHERE s.project_id = p.id),
				                (SELECT max(bb.generated_at) FROM budgets bb JOIN takeoffs t ON t.id = bb.takeoff_id
				                 JOIN drawing_sets s ON s.id = t.drawing_set_id WHERE s.project_id = p.id)) AS updated_at
				FROM projects p
				LEFT JOIN latest l ON l.project_id = p.id
				LEFT JOIN latest_takeoff lt ON lt.drawing_set_id = l.id
				LEFT JOIN budgets b ON b.takeoff_id = lt.id
				LEFT JOIN budget_totals bt ON bt.budget_id = b.id
				ORDER BY p.id
				""", Map.of(), (rs, i) -> new ProjectSummary(rs.getLong("id"), rs.getInt("versions"),
				rs.getObject("drawing_set_id", Long.class), rs.getObject("version", Integer.class),
				rs.getObject("takeoff_id", Long.class), rs.getBoolean("approved"), rs.getInt("pending"),
				rs.getObject("budget_id", Long.class), rs.getBigDecimal("total"),
				rs.getTimestamp("updated_at").toInstant()));
	}

	@Transactional(readOnly = true)
	public List<Movement> projectMovements(Long projectId) {
		return movements("WHERE project_id = :project", Map.of("project", projectId));
	}

	private List<Movement> movements() {
		return movements("", Map.of()).stream().limit(MOVEMENTS_LIMIT).toList();
	}

	private List<Movement> movements(String where, Map<String, ?> parameters) {
		return jdbc.query("""
				SELECT * FROM (
				    SELECT 'PROJECT_CREATED' AS type, p.created_at AS at, p.id AS project_id, p.name AS project_name,
				           NULL::int AS version, NULL::numeric AS amount, NULL::varchar AS source, NULL::int AS count
				    FROM projects p
				    UNION ALL
				    SELECT 'DRAWING_SET_UPLOADED', s.uploaded_at, p.id, p.name, s.version, NULL, NULL,
				           (SELECT count(*) FROM drawings d WHERE d.drawing_set_id = s.id)::int
				    FROM drawing_sets s JOIN projects p ON p.id = s.project_id
				    UNION ALL
				    SELECT 'TAKEOFF_APPROVED', t.approved_at, p.id, p.name, t.version, NULL, NULL, NULL
				    FROM takeoffs t JOIN drawing_sets s ON s.id = t.drawing_set_id JOIN projects p ON p.id = s.project_id
				    WHERE t.approved_at IS NOT NULL
				    UNION ALL
				    SELECT 'BUDGET_GENERATED', b.generated_at, p.id, p.name, b.version, bt.total, NULL, NULL
				    FROM budgets b JOIN budget_totals bt ON bt.budget_id = b.id JOIN takeoffs t ON t.id = b.takeoff_id
				    JOIN drawing_sets s ON s.id = t.drawing_set_id JOIN projects p ON p.id = s.project_id
				    UNION ALL
				    SELECT 'CATALOG_IMPORTED', i.confirmed_at, NULL, NULL, NULL, NULL, i.source,
				           coalesce(i.created_items, 0) + coalesce(i.updated_items, 0)
				    FROM catalog_imports i WHERE i.confirmed_at IS NOT NULL
				) m
				""" + where + """
				 ORDER BY at DESC
				""", parameters, (rs, i) -> {
			Timestamp at = rs.getTimestamp("at");
			return new Movement(rs.getString("type"), at.toInstant(), rs.getObject("project_id", Long.class),
					rs.getString("project_name"), rs.getObject("version", Integer.class), rs.getBigDecimal("amount"),
					rs.getString("source"), rs.getObject("count", Integer.class));
		});
	}

}
