package com.ainnovaq.metrado.dashboard;

import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class DashboardIntegrationTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	Cookie[] session;

	long clientId;

	@BeforeEach
	void setUp() throws Exception {
		session = loginAsAdmin(mvc);
		clientId = jdbc.queryForObject(
				"INSERT INTO clients (name, identity_document) VALUES ('Cliente del panel', ?) RETURNING id", Long.class,
				String.valueOf(10_000_000 + (System.nanoTime() % 89_999_999)));
	}

	@AfterEach
	void removeData() {
		jdbc.update("DELETE FROM projects WHERE client_id = ?", clientId);
		jdbc.update("DELETE FROM clients WHERE id = ?", clientId);
	}

	@Test
	void countsProjectsListsPendingReviewAndTheLatestMovements() throws Exception {
		String before = dashboard();

		project("Sin planos");
		long withDrawings = project("Con planos");
		long setId = jdbc.queryForObject(
				"INSERT INTO drawing_sets (project_id, version) VALUES (?, 1) RETURNING id", Long.class, withDrawings);
		long drawingId = jdbc.queryForObject("""
				INSERT INTO drawings (drawing_set_id, file_name, file_path, file_hash, original_size, stored_size)
				VALUES (?, 'planta.dxf', 'x', 'hash', 1, 1) RETURNING id
				""", Long.class, setId);
		long sheetId = jdbc.queryForObject("INSERT INTO sheets (drawing_id) VALUES (?) RETURNING id", Long.class,
				drawingId);
		long viewId = jdbc.queryForObject("INSERT INTO drawing_views (sheet_id) VALUES (?) RETURNING id", Long.class,
				sheetId);
		for (String[] e : new String[][] { { "REVIEW", "false" }, { "DOUBTFUL", "false" }, { "DOUBTFUL", "true" },
				{ "OK", "false" } }) {
			jdbc.update("""
					INSERT INTO detected_elements (drawing_view_id, element_class, proposed_class, confidence,
					review_status, corrected) VALUES (?, 'WALL', 'WALL', 0.5, ?, ?)
					""", viewId, e[0], Boolean.parseBoolean(e[1]));
		}

		String after = dashboard();
		assertThat(count(after, "withoutDrawings")).isEqualTo(count(before, "withoutDrawings") + 1);
		assertThat(count(after, "inTakeoff")).isEqualTo(count(before, "inTakeoff") + 1);
		assertThat(JsonPath.<List<Integer>>read(after,
				"$.pendingReview[?(@.projectId == " + withDrawings + ")].pendingElements"))
			.containsExactly(2);
		assertThat(JsonPath.<String>read(after, "$.movements[0].type")).isEqualTo("DRAWING_SET_UPLOADED");
		assertThat(JsonPath.<Integer>read(after, "$.movements[0].projectId")).isEqualTo((int) withDrawings);
		assertThat(JsonPath.<Integer>read(after, "$.movements[0].count")).isEqualTo(1);
		assertThat(JsonPath.<List<String>>read(after, "$.movements[1:3].type"))
			.containsOnly("PROJECT_CREATED");

		jdbc.update("INSERT INTO takeoffs (drawing_set_id, version, approved_at) VALUES (?, 1, now())",
				setId);
		assertThat(JsonPath.<List<Object>>read(dashboard(), "$.pendingReview[?(@.projectId == " + withDrawings + ")]"))
			.isEmpty();
	}

	@Test
	void summarizesEachProjectAndListsItsHistory() throws Exception {
		long empty = project("Sin planos");
		long withDrawings = project("Con planos");
		long setId = jdbc.queryForObject(
				"INSERT INTO drawing_sets (project_id, version) VALUES (?, 1) RETURNING id", Long.class, withDrawings);
		long drawingId = jdbc.queryForObject("""
				INSERT INTO drawings (drawing_set_id, file_name, file_path, file_hash, original_size, stored_size)
				VALUES (?, 'planta.dxf', 'x', 'hash', 1, 1) RETURNING id
				""", Long.class, setId);
		long viewId = jdbc.queryForObject("INSERT INTO drawing_views (sheet_id) VALUES (?) RETURNING id", Long.class,
				jdbc.queryForObject("INSERT INTO sheets (drawing_id) VALUES (?) RETURNING id", Long.class, drawingId));
		jdbc.update("""
				INSERT INTO detected_elements (drawing_view_id, element_class, proposed_class, confidence,
				review_status, corrected) VALUES (?, 'WALL', 'WALL', 0.5, 'REVIEW', false)
				""", viewId);
		long takeoffId = jdbc.queryForObject(
				"INSERT INTO takeoffs (drawing_set_id, version) VALUES (?, 1) RETURNING id", Long.class,
				setId);

		String projects = mvc.perform(get("/api/dashboard/projects").cookie(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(JsonPath.<List<Integer>>read(projects, "$[?(@.projectId == " + empty + ")].versions"))
			.containsExactly(0);
		assertThat(JsonPath.<List<Object>>read(projects, "$[?(@.projectId == " + empty + ")].latestDrawingSetId"))
			.containsExactly((Object) null);
		String with = "$[?(@.projectId == " + withDrawings + ")]";
		assertThat(JsonPath.<List<Integer>>read(projects, with + ".versions")).containsExactly(1);
		assertThat(JsonPath.<List<Integer>>read(projects, with + ".latestDrawingSetId")).containsExactly((int) setId);
		assertThat(JsonPath.<List<Integer>>read(projects, with + ".takeoffId")).containsExactly((int) takeoffId);
		assertThat(JsonPath.<List<Integer>>read(projects, with + ".pendingElements")).containsExactly(1);
		assertThat(JsonPath.<List<Object>>read(projects, with + ".budgetId")).containsExactly((Object) null);

		mvc.perform(get("/api/dashboard/projects/{id}/movements", withDrawings).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].type").value("DRAWING_SET_UPLOADED"))
			.andExpect(jsonPath("$[1].type").value("PROJECT_CREATED"))
			.andExpect(jsonPath("$[1].projectId").value(withDrawings));
	}

	private long project(String name) {
		return jdbc.queryForObject("""
				INSERT INTO projects (client_id, user_id, name, type, floor_count)
				VALUES (?, (SELECT id FROM users LIMIT 1), ?, 'SINGLE_FAMILY', 1) RETURNING id
				""", Long.class, clientId, name);
	}

	private String dashboard() throws Exception {
		return mvc.perform(get("/api/dashboard").cookie(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private static int count(String json, String field) {
		return JsonPath.<Integer>read(json, "$.projects." + field);
	}

}
