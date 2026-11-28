package com.ainnovaq.metrado.budget;

import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static com.ainnovaq.metrado.ApiSession.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Alternative;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Analysis;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.AnalyzedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Extent;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedSheet;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedView;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Inspection;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Measurements;
import com.jayway.jsonpath.JsonPath;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
@SuppressWarnings("unchecked")
class BudgetIntegrationTests {

	static final String[][] CATALOG = { { "OE.2.3.7.36", "CONCRETO F'C 210 COLUMNA", "M3", "670.40" },
			{ "OE.2.3.7.81", "ENCOFRADO COLUMNA", "M2", "83.03" }, { "OE.3.2.5.11", "TARRAJEO COLUMNAS", "M2", "41.99" },
			{ "OE.2.3.81.01", "ACERO FY=4,200 KG/CM2", "KG", "6.08" }, { "OE.3.1.1.12", "MURO KK DE SOGA", "M2", "91.76" },
			{ "OE.3.1.1.11", "MURO KK DE CABEZA", "M2", "152.86" },
			{ "OE.3.2.2.11", "TARRAJEO MUROS INTERIORES", "M2", "27.44" },
			{ "OE.3.7.1.11", "PUERTA CONTRAPLACADA", "M2", "257.14" }, { "OE.4.1.1.11", "INODORO", "PZA", "230.13" },
			{ "OE.4.6.1.12", "SALIDA DE DESAGUE 4\"", "PTO", "223.29" },
			{ "OE.4.2.1.11", "SALIDA DE AGUA FRIA", "PTO", "136.59" }, { "OE.4.1.1.32", "LAVATORIO", "PZA", "200.54" },
			{ "OE.4.6.1.11", "SALIDA DE DESAGUE 2\"", "PTO", "144.02" },
			{ "OE.3.11.1.13", "PINTURA MUROS INTERIORES", "M2", "14.29" } };

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	AiServiceClient aiService;

	Cookie[] session;

	long clientId;

	long projectId;

	long takeoffId;

	@BeforeEach
	void setUp() throws Exception {
		session = loginAsAdmin(mvc);
		loadCatalog();
		clientId = jdbc.queryForObject(
				"INSERT INTO clients (name, identity_document) VALUES ('Cliente', ?) RETURNING id", Long.class,
				String.valueOf(20_000_000 + (System.nanoTime() % 79_999_999)));
		projectId = jdbc.queryForObject("""
				INSERT INTO projects (client_id, user_id, name, type, floor_count)
				VALUES (?, (SELECT id FROM users LIMIT 1), 'Vivienda', 'SINGLE_FAMILY', 1) RETURNING id
				""", Long.class, clientId);
		given(aiService.inspect(any(), anyBoolean())).willReturn(inspection());
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(analysis());
		takeoffId = processedTakeoff();
	}

	@AfterEach
	void removeProject() {
		jdbc.update("""
				DELETE FROM budgets WHERE takeoff_id IN (SELECT t.id FROM takeoffs t
				JOIN drawing_sets s ON s.id = t.drawing_set_id WHERE s.project_id = ?)
				""", projectId);
		jdbc.update("DELETE FROM projects WHERE id = ?", projectId);
		jdbc.update("DELETE FROM clients WHERE id = ?", clientId);
	}

	@Test
	void suggestsTheWholeBudgetGroupedAsTheNorma() throws Exception {
		approveTakeoff();

		String budget = mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.chapters[?(@.code == '2')].name").value("ESTRUCTURAS"))
			.andExpect(jsonPath("$.chapters[?(@.code == '2')].chapters[0].code").value("2.3"))
			.andExpect(jsonPath("$.chapters[?(@.code == '2')].chapters[0].chapters[0].code").value("2.3.7"))
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.4.2.1.11')].quantity").value(2.0))
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.4.2.1.11')].takeoffItemIds.length()").value(2))
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.3.11.1.13')].origin").value("SUGGESTED"))
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.3.11.1.13')].quantity").value(20.22))
			.andExpect(jsonPath("$.pendingSuggestions[*].description", hasItem("Limpieza del terreno")))
			.andExpect(jsonPath("$.alerts[*].level", not(hasItem("ERROR"))))
			.andExpect(jsonPath("$.withinMargin").value(true))
			.andReturn()
			.getResponse()
			.getContentAsString();

		assertThat((List<Object>) JsonPath.read(budget, "$..chapters[?(@.code == '2.3.7')].items[*].catalogCode"))
			.containsExactly("OE.2.3.7.36", "OE.2.3.7.81", "OE.2.3.81.01");
		assertThat(JsonPath.<List<String>>read(budget, "$.chapters[*].number")).startsWith("01", "02");
		String columns = JsonPath.<List<String>>read(budget, "$..chapters[?(@.code == '2.3.7')].number").get(0);
		assertThat(columns).matches("[0-9]{2}[.][0-9]{2}[.][0-9]{2}");
		assertThat((List<Object>) JsonPath.read(budget, "$..chapters[?(@.code == '2.3.7')].items[*].number"))
			.containsExactly(columns + ".01", columns + ".02", columns + ".03");

		BigDecimal direct = decimal(budget, "$.directCost");
		assertThat(direct).isEqualByComparingTo(sum(JsonPath.read(budget, "$..items[*].subtotal")));
		assertThat(decimal(budget, "$.overheadAmount")).isEqualByComparingTo(percent(direct, "10"));
		assertThat(decimal(budget, "$.profitAmount")).isEqualByComparingTo(percent(direct, "15"));
		BigDecimal subtotal = decimal(budget, "$.subtotal");
		assertThat(decimal(budget, "$.vatAmount")).isEqualByComparingTo(percent(subtotal, "18"));
		assertThat(decimal(budget, "$.total")).isEqualByComparingTo(subtotal.add(decimal(budget, "$.vatAmount")));
		assertThat(jdbc.queryForMap("SELECT direct_cost, vat_amount, total FROM budget_totals WHERE budget_id = ?",
				id(budget, "$.id")))
			.satisfies(row -> {
				assertThat((BigDecimal) row.get("direct_cost")).isEqualByComparingTo(direct);
				assertThat((BigDecimal) row.get("vat_amount")).isEqualByComparingTo(decimal(budget, "$.vatAmount"));
				assertThat((BigDecimal) row.get("total")).isEqualByComparingTo(decimal(budget, "$.total"));
			});

		mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("BUDGET_EXISTS"));
	}

	@Test
	void theProjectFollowsTheFlowAndKeepsItsHistory() throws Exception {
		mvc.perform(get("/api/projects/{id}", projectId).cookie(session))
			.andExpect(jsonPath("$.status").value("IN_TAKEOFF"));

		String budget = generate();

		mvc.perform(get("/api/projects/{id}", projectId).cookie(session))
			.andExpect(jsonPath("$.status").value("IN_BUDGET"));
		mvc.perform(get("/api/projects/{id}/history", projectId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.versions.length()").value(1))
			.andExpect(jsonPath("$.versions[0].version").value(1))
			.andExpect(jsonPath("$.versions[0].files[0].fileName").value("planta.dxf"))
			.andExpect(jsonPath("$.versions[0].files[0].unit").value("m"))
			.andExpect(jsonPath("$.versions[0].takeoff.status").value("APPROVED"))
			.andExpect(jsonPath("$.versions[0].budget.id").value(id(budget, "$.id")))
			.andExpect(jsonPath("$.versions[0].budget.total").value(decimal(budget, "$.total").doubleValue()));

		long budgetId = id(budget, "$.id");
		mvc.perform(put("/api/budgets/{id}/percentages", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"overheadPercentage\":10,\"profitPercentage\":3}"))
			.andExpect(status().isOk());
		mvc.perform(post("/api/projects/{id}/deliver", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("PROFIT_BELOW_MINIMUM"));
		mvc.perform(put("/api/budgets/{id}/percentages", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"overheadPercentage\":10,\"profitPercentage\":15}"))
			.andExpect(status().isOk());

		mvc.perform(post("/api/projects/{id}/deliver", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("DELIVERED"));
	}

	@Test
	void anApprovedTakeoffWithoutBudgetIsNotDelivered() throws Exception {
		approveTakeoff();
		mvc.perform(post("/api/projects/{id}/deliver", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("BUDGET_MISSING"));
	}

	@Test
	void aProjectWithABudgetIsDeletedWithEverything() throws Exception {
		approveTakeoff();
		mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isCreated());

		mvc.perform(delete("/api/projects/{id}", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isNoContent());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM takeoffs WHERE id = ?", Long.class, takeoffId)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM budgets WHERE takeoff_id = ?", Long.class, takeoffId))
			.isZero();
	}

	@Test
	void onlyAnApprovedTakeoffIsBudgeted() throws Exception {
		mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("TAKEOFF_NOT_APPROVED"));
	}

	@Test
	void workItemsWithoutUnitCostAreListedAndNothingIsGenerated() throws Exception {
		approveTakeoff();
		jdbc.update("""
				UPDATE unit_costs SET date = CURRENT_DATE + 365
				WHERE work_item_id IN (SELECT id FROM work_items WHERE catalog_code = 'OE.3.7.1.11')
				""");
		try {
			mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("MISSING_UNIT_COSTS"))
				.andExpect(jsonPath("$.detail", containsString("OE.3.7.1.11")));
		}
		finally {
			jdbc.update("""
					UPDATE unit_costs SET date = CURRENT_DATE
					WHERE work_item_id IN (SELECT id FROM work_items WHERE catalog_code = 'OE.3.7.1.11')
					""");
		}
	}

	@Test
	void splitAndMergeKeepEveryTakeoffItem() throws Exception {
		String budget = generate();
		long budgetId = id(budget, "$.id");
		long water = id(budget, "$..items[?(@.catalogCode == 'OE.4.2.1.11')].id");

		String split = mvc.perform(post("/api/budget-items/{id}/split", water).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat((List<Object>) JsonPath.read(split, "$..items[?(@.catalogCode == 'OE.4.2.1.11')].quantity"))
			.containsExactly(1.0, 1.0);
		List<Number> parts = JsonPath.read(split, "$..items[?(@.catalogCode == 'OE.4.2.1.11')].id");

		mvc.perform(post("/api/budgets/{id}/merge", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"itemIds\":[" + parts.get(0) + "," + parts.get(1) + "]}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.4.2.1.11')].quantity").value(2.0))
			.andExpect(jsonPath("$.alerts[*].level", not(hasItem("ERROR"))));

		long door = id(split, "$..items[?(@.catalogCode == 'OE.3.7.1.11')].id");
		mvc.perform(post("/api/budgets/{id}/merge", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"itemIds\":[" + parts.get(0) + "," + door + "]}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("MERGE_DIFFERENT_WORK_ITEMS"));
	}

	@Test
	void takeoffLinesLeaveOnlyWithAReasonAndCanComeBack() throws Exception {
		String budget = generate();
		long door = id(budget, "$..items[?(@.catalogCode == 'OE.3.7.1.11')].id");

		mvc.perform(delete("/api/budget-items/{id}", door).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("EXCLUDE_WITH_REASON"));
		mvc.perform(put("/api/budget-items/{id}/quantity", door).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":5}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("QUANTITY_FROM_TAKEOFF"));
		mvc.perform(post("/api/budget-items/{id}/exclude", door).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\" \"}"))
			.andExpect(status().isBadRequest());

		String excluded = mvc.perform(post("/api/budget-items/{id}/exclude", door).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"La puerta la suministra el cliente\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.3.7.1.11')]").isEmpty())
			.andExpect(jsonPath("$.exclusions[0].reason").value("La puerta la suministra el cliente"))
			.andExpect(jsonPath("$.exclusions[0].description").value("Puerta · DOOR"))
			.andExpect(jsonPath("$.alerts[*].code", not(hasItem("TAKEOFF_ITEMS_MISSING"))))
			.andReturn()
			.getResponse()
			.getContentAsString();

		mvc.perform(delete("/api/budget-exclusions/{id}", id(excluded, "$.exclusions[0].id")).with(xsrf())
				.cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exclusions").isEmpty())
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.3.7.1.11')].origin").value("TAKEOFF"));
	}

	@Test
	void aChapterGoesWhereItIsPutAndItsSiblingsAreNumberedAgain() throws Exception {
		String budget = generate();
		long budgetId = id(budget, "$.id");
		List<String> codes = JsonPath.read(budget, "$.chapters[*].code");
		long structures = id(budget, "$.chapters[?(@.code == '2')].id");

		String withChapter = mvc.perform(post("/api/budgets/{id}/chapters", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"9\",\"name\":\"OBRAS EXTERIORES\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[-1:].code").value(hasItem("9")))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long exterior = id(withChapter, "$.chapters[?(@.code == '9')].id");

		mvc.perform(put("/api/budget-chapters/{id}", exterior).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"9\",\"name\":\"OBRAS EXTERIORES\",\"sortOrder\":0}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[0].code").value("9"))
			.andExpect(jsonPath("$.chapters[0].number").value("01"))
			.andExpect(jsonPath("$.chapters[1].code").value(codes.get(0)))
			.andExpect(jsonPath("$.chapters[1].number").value("02"));

		mvc.perform(put("/api/budget-chapters/{id}", structures).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"parentId\":" + exterior + ",\"code\":\"2\",\"name\":\"ESTRUCTURAS\",\"sortOrder\":0}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[0].chapters[0].code").value("2"))
			.andExpect(jsonPath("$.chapters[0].chapters[0].level").value(2))
			.andExpect(jsonPath("$.chapters[0].chapters[0].number").value("01.01"));
		mvc.perform(put("/api/budget-chapters/{id}", structures).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"2\",\"name\":\"ESTRUCTURAS\",\"sortOrder\":1}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[0].chapters").isEmpty())
			.andExpect(jsonPath("$.chapters[1].code").value("2"))
			.andExpect(jsonPath("$.chapters[1].level").value(1));

		mvc.perform(put("/api/budget-chapters/{id}", exterior).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"9\",\"name\":\"OBRAS EXTERIORES\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[0].code").value("9"));
		mvc.perform(delete("/api/budget-chapters/{id}", exterior).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[*].code").value(codes))
			.andExpect(jsonPath("$.chapters[0].number").value("01"));
	}

	@Test
	void pendingSuggestionsAreDiscardedWithAReasonAndCanComeBack() throws Exception {
		String budget = generate();
		long budgetId = id(budget, "$.id");
		long cleaning = id(budget, "$.pendingSuggestions[?(@.description == 'Limpieza del terreno')].suggestionRuleId");
		long wallPaint = id(budget, "$..items[?(@.catalogCode == 'OE.3.11.1.13')].suggestionRuleId");
		String discard = "/api/budgets/{id}/pending-suggestions/{ruleId}/discard";

		mvc.perform(post(discard, budgetId, cleaning).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\" \"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(post(discard, budgetId, wallPaint).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"No va\"}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("SUGGESTION_NOT_PENDING"));

		String discarded = mvc.perform(post(discard, budgetId, cleaning).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"El terreno se entrega limpio\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pendingSuggestions[*].description", not(hasItem("Limpieza del terreno"))))
			.andExpect(jsonPath("$.exclusions[0].suggestionRuleId").value(cleaning))
			.andExpect(jsonPath("$.exclusions[0].reason").value("El terreno se entrega limpio"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		mvc.perform(post(discard, budgetId, cleaning).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"Otra vez\"}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("SUGGESTION_NOT_PENDING"));

		mvc.perform(delete("/api/budget-exclusions/{id}", id(discarded, "$.exclusions[0].id")).with(xsrf())
				.cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.exclusions").isEmpty())
			.andExpect(jsonPath("$.pendingSuggestions[*].description", hasItem("Limpieza del terreno")));
	}

	@Test
	void theDirectCostSplitsByFloorAndAddsUp() throws Exception {
		String budget = generate();
		long budgetId = id(budget, "$.id");
		long viewId = jdbc.queryForObject("""
				SELECT DISTINCT e.drawing_view_id FROM detected_elements e JOIN takeoff_item_elements l
				ON l.detected_element_id = e.id JOIN takeoff_items i ON i.id = l.takeoff_item_id WHERE i.takeoff_id = ?
				""", Long.class, takeoffId);
		jdbc.update("UPDATE drawing_views SET floor_level = '1' WHERE id = ?", viewId);
		long secondFloor = jdbc.queryForObject("""
				INSERT INTO drawing_views (sheet_id, title, view_role, floor_level, confirmed)
				SELECT sheet_id, 'Planta 2', view_role, '2', true FROM drawing_views WHERE id = ? RETURNING id
				""", Long.class, viewId);
		jdbc.update("""
				UPDATE detected_elements SET drawing_view_id = ? WHERE drawing_view_id = ? AND proposed_class = 'SINK'
				""", secondFloor, viewId);
		jdbc.update("""
				UPDATE unit_costs SET labor_cost = 20, materials_cost = 50, equipment_cost = 30
				WHERE id = (SELECT unit_cost_id FROM budget_items WHERE id = ?)
				""", id(budget, "$..items[?(@.catalogCode == 'OE.3.1.1.12')].id"));
		long architecture = id(budget, "$.chapters[?(@.code == '3')].id");
		mvc.perform(post("/api/budgets/{id}/items", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"chapterId\":" + architecture + ",\"workItemId\":" + workItem("OE.3.1.1.11")
						+ ",\"quantity\":10}"))
			.andExpect(status().isOk());

		String summary = mvc.perform(get("/api/budgets/{id}/summary", budgetId).param("by", "floor").cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.floors[*].floorLevel").value(contains("1", "2", null)))
			.andReturn()
			.getResponse()
			.getContentAsString();
		double directCost = number(summary, "$.directCost");
		assertThat(number(summary, "$.total.partial")).isEqualTo(directCost);
		List<Number> floorTotals = JsonPath.read(summary, "$.floors[*].total.partial");
		assertThat(floorTotals.stream().mapToDouble(Number::doubleValue).sum()).isCloseTo(directCost, within(1e-6));
		assertThat(number(summary, "$.floors[1].total.partial")).isGreaterThanOrEqualTo(337.13);
		String withWall = mvc.perform(get("/api/budgets/{id}", budgetId).cookie(session))
			.andReturn()
			.getResponse()
			.getContentAsString();
		List<Number> general = JsonPath.read(withWall,
				"$..items[?(@.origin == 'MANUAL' || @.takeoffItemIds.length() == 0)].subtotal");
		assertThat(general.stream().mapToDouble(Number::doubleValue).sum()).isGreaterThan(1528.60)
			.isCloseTo(number(summary, "$.floors[2].total.partial"), within(1e-6));
		double wall = number(withWall, "$..items[?(@.catalogCode == 'OE.3.1.1.12')].subtotal");
		assertThat(number(summary, "$.floors[0].chapters[?(@.code == '3')].amounts.labor"))
			.isCloseTo(Math.round(wall * 20) / 100.0, within(1e-6));

		mvc.perform(get("/api/budgets/{id}/summary", budgetId).param("by", "chapter").cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("UNKNOWN_SUMMARY"));
	}

	private static double number(String json, String path) {
		Object value = JsonPath.read(json, path);
		if (value instanceof List<?> list) {
			value = list.get(0);
		}
		return ((Number) value).doubleValue();
	}

	@Test
	void aWorkItemIsNotRepeatedAndGoesWhereTheArchitectPutsIt() throws Exception {
		String budget = generate();
		long budgetId = id(budget, "$.id");
		long architecture = id(budget, "$.chapters[?(@.code == '3')].id");
		long wallLine = id(budget, "$..items[?(@.catalogCode == 'OE.3.1.1.12')].id");

		mvc.perform(post("/api/budgets/{id}/items", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"chapterId\":" + architecture + ",\"workItemId\":" + workItem("OE.3.1.1.12")
						+ ",\"quantity\":10}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("WORK_ITEM_ALREADY_IN_BUDGET"))
			.andExpect(jsonPath("$.budgetItemId").value(wallLine))
			.andExpect(jsonPath("$.chapterId").isNumber());

		mvc.perform(post("/api/budgets/{id}/items", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"chapterId\":" + architecture + ",\"workItemId\":" + workItem("OE.3.1.1.11")
						+ ",\"quantity\":10,\"position\":0}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.chapters[?(@.id == " + architecture + ")].items[0].catalogCode")
				.value("OE.3.1.1.11"));
	}

	@Test
	void manualLinesChaptersAndTheProfitMargin() throws Exception {
		String budget = generate();
		long budgetId = id(budget, "$.id");
		long architecture = id(budget, "$.chapters[?(@.code == '3')].id");

		String withManual = mvc.perform(post("/api/budgets/{id}/items", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"chapterId\":" + architecture + ",\"workItemId\":" + workItem("OE.3.1.1.11")
						+ ",\"quantity\":10}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.3.1.1.11')].origin").value("MANUAL"))
			.andExpect(jsonPath("$..items[?(@.catalogCode == 'OE.3.1.1.11')].subtotal").value(1528.60))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long manual = id(withManual, "$..items[?(@.catalogCode == 'OE.3.1.1.11')].id");

		String withChapter = mvc.perform(post("/api/budgets/{id}/chapters", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"parentId\":" + architecture + ",\"code\":\"3.99\",\"name\":\"PARAPETOS\"}"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		long parapets = id(withChapter, "$..chapters[?(@.code == '3.99')].id");
		mvc.perform(put("/api/budget-items/{id}/position", manual).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"chapterId\":" + parapets + ",\"position\":0}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$..chapters[?(@.code == '3.99')].number")
				.value(hasItem(matchesPattern("[0-9]{2}[.][0-9]{2}"))))
			.andExpect(jsonPath("$..chapters[?(@.code == '3.99')].items[0].number")
				.value(hasItem(matchesPattern("[0-9]{2}[.][0-9]{2}[.]01"))));
		mvc.perform(delete("/api/budget-chapters/{id}", parapets).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("CHAPTER_NOT_EMPTY"));
		mvc.perform(delete("/api/budget-items/{id}", manual).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
		mvc.perform(delete("/api/budget-chapters/{id}", parapets).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$..chapters[?(@.code == '3.99')]").isEmpty());

		mvc.perform(put("/api/budgets/{id}/percentages", budgetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"overheadPercentage\":10,\"profitPercentage\":3}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.withinMargin").value(false))
			.andExpect(jsonPath("$.alerts[*].code", hasItem("PROFIT_BELOW_MINIMUM")));
	}

	private String generate() throws Exception {
		approveTakeoff();
		return mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private long processedTakeoff() throws Exception {
		MockMultipartFile file = new MockMultipartFile("files", "planta.dxf", "application/octet-stream",
				("0\nEOF\n" + System.nanoTime()).getBytes(StandardCharsets.UTF_8));
		String set = mvc.perform(multipart("/api/projects/{id}/drawing-sets", projectId).file(file)
				.with(xsrf())
				.cookie(session))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long setId = id(set, "$.id");
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session));
		mvc.perform(put("/api/drawings/{id}/units", id(set, "$.drawings[0].id")).with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"unit\":\"m\",\"scale\":\"1:50\"}"));
		mvc.perform(post("/api/drawing-sets/{id}/process", setId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted());
		for (int i = 0; i < 100; i++) {
			String status = mvc.perform(get("/api/drawing-sets/{id}/process/status", setId).cookie(session))
				.andReturn()
				.getResponse()
				.getContentAsString();
			if ("DONE".equals(JsonPath.read(status, "$.status"))) {
				return id(status, "$.takeoffId");
			}
			Thread.sleep(100);
		}
		throw new AssertionError("Processing did not finish");
	}

	@Test
	void exportsTheTakeoffSheetAndTheBudgetInExcelAndPdf() throws Exception {
		byte[] draft = download("/api/takeoffs/{id}/export", takeoffId, "xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Metrado - Vivienda - planos v1.xlsx");
		try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(draft))) {
			assertThat(wb.getSheet("RESUMEN").getRow(4).getCell(4).getStringCellValue()).startsWith("BORRADOR");
			assertThat(wb.getSheet("OBSERVACIONES")).isNotNull();
		}
		approveTakeoff();
		String sheet = mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session))
			.andReturn()
			.getResponse()
			.getContentAsString();
		List<Number> quantities = JsonPath.read(sheet, "$.sections[*].lines[*].quantity");
		byte[] approved = download("/api/takeoffs/{id}/export", takeoffId, "xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", null);
		try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(approved))) {
			Sheet summary = wb.getSheet("RESUMEN");
			assertThat(summary.getRow(4).getCell(4).getStringCellValue()).startsWith("APROBADO EL");
			for (int i = 0; i < quantities.size(); i++) {
				assertThat(summary.getRow(8 + i).getCell(4).getNumericCellValue())
					.isCloseTo(quantities.get(i).doubleValue(), org.assertj.core.api.Assertions.within(1e-6));
			}
		}
		assertThat(download("/api/takeoffs/{id}/export", takeoffId, "pdf", "application/pdf",
				"Metrado - Vivienda - planos v1.pdf")).startsWith("%PDF-".getBytes(StandardCharsets.ISO_8859_1));

		String budget = mvc.perform(post("/api/takeoffs/{id}/budget", takeoffId).with(xsrf()).cookie(session))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long budgetId = ((Number) JsonPath.read(budget, "$.id")).longValue();
		double total = ((Number) JsonPath.read(budget, "$.total")).doubleValue();
		byte[] excel = download("/api/budgets/{id}/export", budgetId, "xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
				"Presupuesto - Vivienda - planos v1.xlsx");
		try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
			Sheet sheetBudget = wb.getSheet("PRESUPUESTO");
			double excelTotal = 0;
			for (Row row : sheetBudget) {
				if (row.getCell(1) != null && "TOTAL".equals(row.getCell(1).getStringCellValue())) {
					excelTotal = row.getCell(5).getNumericCellValue();
				}
			}
			assertThat(excelTotal).isEqualTo(total);
			Sheet floors = wb.getSheet("RESUMEN POR PISOS");
			double floorsTotal = -1;
			for (Row row : floors) {
				if (row.getCell(1) != null && "TOTAL (COSTO DIRECTO)".equals(row.getCell(1).getStringCellValue())) {
					floorsTotal = row.getCell(row.getLastCellNum() - 1).getNumericCellValue();
				}
			}
			assertThat(floorsTotal).isEqualTo(((Number) JsonPath.read(budget, "$.directCost")).doubleValue());
		}
		assertThat(download("/api/budgets/{id}/export", budgetId, "pdf", "application/pdf", null))
			.startsWith("%PDF-".getBytes(StandardCharsets.ISO_8859_1));

		mvc.perform(get("/api/budgets/{id}/export", budgetId).param("format", "docx").cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_EXPORT_FORMAT"));
	}

	@Test
	void theSheetLeavesOutARemovedMeasureAndWritesItsSupportRows() throws Exception {
		long drawingSetId = jdbc.queryForObject("SELECT drawing_set_id FROM takeoffs WHERE id = ?", Long.class,
				takeoffId);
		String before = mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session))
			.andReturn()
			.getResponse()
			.getContentAsString();
		List<Number> rules = JsonPath.read(before, "$.sections[*].lines[?(@.takeoffRuleId)].takeoffRuleId");
		List<String> units = JsonPath.read(before, "$.sections[*].lines[?(@.takeoffRuleId)].unit");
		List<Number> workItems = JsonPath.read(before, "$.sections[*].lines[?(@.takeoffRuleId)].workItemId");
		List<String> codes = JsonPath.read(before, "$.sections[*].lines[*].catalogCode");
		assertThat(rules).hasSizeGreaterThanOrEqualTo(2);
		mvc.perform(put("/api/drawing-sets/{id}/corrections/removed-rules/{rule}", drawingSetId, rules.get(0))
			.with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"removed\":true}")).andExpect(status().isOk());
		String measures = switch (units.get(1).toUpperCase()) {
			case "M3" -> ",\"length\":1,\"width\":1,\"height\":1";
			case "M2" -> ",\"length\":1,\"height\":1";
			case "M", "ML" -> ",\"length\":1";
			case "KG" -> ",\"length\":1,\"kgPerM\":1";
			default -> "";
		};
		mvc.perform(post("/api/drawing-sets/{id}/corrections/support-rows", drawingSetId).with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"takeoffRuleId\":" + rules.get(1) + ",\"workItemId\":" + workItems.get(1) + ",\"description\":\"Losa del patio\",\"times\":1"
					+ measures + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.saved").value(true));

		byte[] excel = download("/api/takeoffs/{id}/export", takeoffId, "xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", null);
		try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
			List<String> texts = new java.util.ArrayList<>();
			for (Sheet sheet : wb) {
				if (!"RESUMEN".equals(sheet.getSheetName())) {
					for (Row row : sheet) {
						row.forEach(c -> {
							if (c.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
								texts.add(c.getStringCellValue());
							}
						});
					}
				}
			}
			assertThat(texts).anyMatch(t -> t.strip().equals("Sustento: Losa del patio · 1 vez"));
			Sheet summary = wb.getSheet("RESUMEN");
			int lines = 0;
			for (int r = 8; summary.getRow(r) != null && summary.getRow(r).getCell(4) != null
					&& summary.getRow(r).getCell(4).getCellType() != org.apache.poi.ss.usermodel.CellType.BLANK; r++) {
				lines++;
			}
			assertThat(lines).isEqualTo(codes.size() - 1);
		}
	}

	private byte[] download(String url, long id, String format, String contentType, String fileName)
			throws Exception {
		var response = mvc.perform(get(url, id).param("format", format).cookie(session))
			.andExpect(status().isOk())
			.andExpect(content().contentType(contentType))
			.andReturn()
			.getResponse();
		if (fileName != null) {
			assertThat(response.getHeader("Content-Disposition")).contains("attachment")
				.contains(java.net.URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20"));
		}
		return response.getContentAsByteArray();
	}

	private void approveTakeoff() throws Exception {
		long viewId = jdbc.queryForObject("""
				SELECT DISTINCT e.drawing_view_id FROM detected_elements e JOIN takeoff_item_elements l
				ON l.detected_element_id = e.id JOIN takeoff_items i ON i.id = l.takeoff_item_id WHERE i.takeoff_id = ?
				""", Long.class, takeoffId);
		for (String[] height : new String[][] { { "WALL", "2.40" }, { "DOOR", "2.10" }, { "COLUMN", "2.60" } }) {
			mvc.perform(put("/api/drawing-views/{id}/parameters", viewId).with(xsrf()).cookie(session)
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"elementClass\":\"" + height[0] + "\",\"height\":" + height[1] + "}"))
				.andExpect(status().isOk());
		}
		mvc.perform(post("/api/takeoffs/{id}/approve", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
	}

	private long workItem(String catalogCode) {
		return jdbc.queryForObject("SELECT id FROM work_items WHERE catalog_code = ? LIMIT 1", Long.class, catalogCode);
	}

	private void loadCatalog() {
		jdbc.update("""
				INSERT INTO item_groups (code, name) VALUES ('TEST', 'Partidas de prueba')
				ON CONFLICT (code) DO NOTHING
				""");
		for (String[] item : CATALOG) {
			jdbc.update("""
					INSERT INTO work_items (item_group_id, internal_code, catalog_code, name, unit)
					VALUES ((SELECT id FROM item_groups WHERE code = 'TEST'), ?, ?, ?, ?)
					ON CONFLICT (internal_code) DO NOTHING
					""", "T-" + item[0], item[0], item[1], item[2]);
			jdbc.update("""
					INSERT INTO unit_costs (work_item_id, catalog_code, date, source, total_cost)
					SELECT w.id, w.catalog_code, CURRENT_DATE, 'Costos (prueba)', ?
					FROM work_items w WHERE w.internal_code = ?
					AND NOT EXISTS (SELECT 1 FROM unit_costs c WHERE c.work_item_id = w.id)
					""", new BigDecimal(item[3]), "T-" + item[0]);
		}
	}

	private static Inspection inspection() {
		List<List<Double>> outline = List.of(List.of(0.0, 0.0), List.of(10.0, 0.0), List.of(10.0, 5.0));
		return new Inspection("AC1032", 10, "m", "m", "m", "DECLARED",
				new Extent(List.of(0.0, 0.0), List.of(10.0, 5.0), 10, 5), "1:50",
				List.of(new InspectedSheet(null, null, null, outline,
						List.of(new InspectedView(null, "OTHER", null, null, null, outline, null)))));
	}

	private static Analysis analysis() {
		return new Analysis(1.0, "CONFIRMED", 10, 5, 0.1, "test", List.of(
				element("WALL", rectangle(0, 0, 5, 0.15), 5, "m"),
				element("DOOR", rectangle(2, 0, 2.9, 0.15), 0.9, "m"),
				element("COLUMN", rectangle(6, 0, 6.25, 0.5), 0.125, "m2"),
				element("TOILET", rectangle(1, 2, 1.4, 2.6), 1, "und"),
				element("SINK", rectangle(2, 2, 2.5, 2.4), 1, "und")));
	}

	private static AnalyzedElement element(String elementClass, List<List<Double>> outline, double baseQuantity,
			String baseUnit) {
		return new AnalyzedElement("E-" + elementClass, elementClass, 0.95,
				List.of(new Alternative("OTHER", 0.03), new Alternative("BEAM", 0.02)), "OK", null,
				List.of("H" + elementClass), outline, baseQuantity, baseUnit, new Measurements(0, 0, 0, 0, 0), "CAPA",
				null, null, null, "hash-" + elementClass, null);
	}

	private static List<List<Double>> rectangle(double x0, double y0, double x1, double y1) {
		return List.of(List.of(x0, y0), List.of(x1, y0), List.of(x1, y1), List.of(x0, y1));
	}

	private static long id(String json, String path) {
		Object value = JsonPath.read(json, path);
		if (value instanceof List<?> list) {
			value = list.get(0);
		}
		return ((Number) value).longValue();
	}

	private static BigDecimal decimal(String json, String path) {
		return new BigDecimal(JsonPath.read(json, path).toString());
	}

	private static BigDecimal sum(List<Object> values) {
		return values.stream().map(v -> new BigDecimal(v.toString())).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static BigDecimal percent(BigDecimal amount, String percentage) {
		return amount.multiply(new BigDecimal(percentage)).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
	}

}
