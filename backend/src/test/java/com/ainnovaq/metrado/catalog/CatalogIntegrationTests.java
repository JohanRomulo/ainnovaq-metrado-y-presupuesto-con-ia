package com.ainnovaq.metrado.catalog;

import static com.ainnovaq.metrado.ApiSession.login;
import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static com.ainnovaq.metrado.ApiSession.xsrf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@AutoConfigureMockMvc
class CatalogIntegrationTests {

	static final String ARCHITECT_EMAIL = "arq.catalogo@ainnovaq.local";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	Cookie[] admin;

	@BeforeEach
	void setUp() throws Exception {
		admin = loginAsAdmin(mvc);
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM unit_costs WHERE work_item_id IN (SELECT id FROM work_items WHERE internal_code LIKE 'OE.9%' OR internal_code LIKE 'AIN-%')");
		jdbc.update("DELETE FROM layer_block_mappings WHERE name LIKE 'PRUEBA%'");
		jdbc.update("DELETE FROM validation_rules WHERE description LIKE 'Prueba%'");
		jdbc.update("DELETE FROM work_items WHERE internal_code LIKE 'OE.9%' OR internal_code LIKE 'AIN-%'");
		jdbc.update("DELETE FROM item_groups WHERE code LIKE 'OE.9.%'");
		jdbc.update("DELETE FROM item_groups WHERE code = 'OE.9'");
		jdbc.update("DELETE FROM takeoff_rules WHERE measure LIKE 'Prueba%'");
		jdbc.update("DELETE FROM budget_suggestion_rules WHERE description LIKE 'Prueba%'");
		jdbc.update("DELETE FROM budget_parameters WHERE effective_from > CURRENT_DATE");
		jdbc.update("UPDATE takeoff_rules SET default_catalog_code = 'OE.3.4.2.54' WHERE default_catalog_code = 'OE.3.4.2.99'");
		jdbc.update("DELETE FROM unit_costs WHERE work_item_id IN (SELECT id FROM work_items WHERE catalog_code IN ('OE.3.4.2.99', 'OE.3.4.2.98'))");
		jdbc.update("DELETE FROM work_items WHERE catalog_code IN ('OE.3.4.2.99', 'OE.3.4.2.98')");
		for (int i = createdGroups.size() - 1; i >= 0; i--) {
			jdbc.update("DELETE FROM item_groups WHERE id = ?", createdGroups.get(i));
		}
		createdGroups.clear();
	}

	private final List<Long> createdGroups = new java.util.ArrayList<>();

	@Test
	void architectReadsTheCatalogButCannotChangeIt() throws Exception {
		Cookie[] architect = architect();

		mvc.perform(get("/api/catalog/groups").cookie(architect)).andExpect(status().isOk());
		mvc.perform(get("/api/catalog/work-items").cookie(architect)).andExpect(status().isOk());
		mvc.perform(get("/api/catalog/budget-parameters/current").cookie(architect)).andExpect(status().isOk());
		mvc.perform(get("/api/catalog/takeoff-rules").cookie(architect)).andExpect(status().isOk());
		mvc.perform(post("/api/catalog/groups").with(xsrf()).cookie(architect)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"OE.9\",\"name\":\"PRUEBA\"}"))
			.andExpect(status().isForbidden());
		mvc.perform(get("/api/catalog/imports").cookie(architect)).andExpect(status().isForbidden());
	}

	@Test
	void groupsFollowTheirCodeAndKeepTheirItems() throws Exception {
		json(post("/api/catalog/groups"), "{\"code\":\"OE.9.1\",\"name\":\"Sin padre\"}")
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("PARENT_GROUP_NOT_FOUND"));
		json(post("/api/catalog/groups"), "{\"code\":\"OE-9\",\"name\":\"Código inválido\"}")
			.andExpect(jsonPath("$.code").value("INVALID_CATALOG_CODE"));

		long chapter = id(json(post("/api/catalog/groups"), "{\"code\":\"OE.9\",\"name\":\"PRUEBAS\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.level").value(1))
			.andExpect(jsonPath("$.parentCode").value(nullValue())));
		long group = id(json(post("/api/catalog/groups"), "{\"code\":\"OE.9.1\",\"name\":\"MUROS DE PRUEBA\"}")
			.andExpect(jsonPath("$.level").value(2))
			.andExpect(jsonPath("$.parentCode").value("OE.9")));
		json(put("/api/catalog/groups/{id}", group), "{\"name\":\"MUROS DE ENSAYO\"}")
			.andExpect(jsonPath("$.name").value("MUROS DE ENSAYO"));

		mvc.perform(delete("/api/catalog/groups/{id}", chapter).with(xsrf()).cookie(admin))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("GROUP_NOT_EMPTY"));
	}

	@Test
	void aWorkItemWithTheSameNameAndUnitIsCreatedWithAWarning() throws Exception {
		long group = createGroups();
		long id = id(json(post("/api/catalog/work-items"), item(group, null, "OE.9.1.11", "MURO DE PRUEBA", "m2"))
			.andExpect(jsonPath("$.similar").isEmpty()));

		mvc.perform(get("/api/catalog/work-items/similar").param("name", "Muro de  prueba.").param("unit", "m2")
				.cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(id));
		json(post("/api/catalog/work-items"), item(group, "AIN-002", null, "Muro de  prueba.", "m2"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.internalCode").value("AIN-002"))
			.andExpect(jsonPath("$.similar.length()").value(1))
			.andExpect(jsonPath("$.similar[0].id").value(id))
			.andExpect(jsonPath("$.similar[0].catalogCode").value("OE.9.1.11"));
		mvc.perform(get("/api/catalog/work-items/similar").param("name", "MURO DE PRUEBA").param("unit", "M3")
				.cookie(admin))
			.andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void workItemsAndTheirCostHistory() throws Exception {
		long group = createGroups();

		json(post("/api/catalog/work-items"), item(group, null, "OE.8.1.11", "MURO", "M2"))
			.andExpect(jsonPath("$.code").value("CATALOG_CODE_OUTSIDE_GROUP"));
		json(post("/api/catalog/work-items"), item(group, null, null, "MURO", "M2"))
			.andExpect(jsonPath("$.code").value("CODE_REQUIRED"));

		long id = id(json(post("/api/catalog/work-items"), item(group, null, "OE.9.1.11", "MURO DE PRUEBA", "m2"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.internalCode").value("OE.9.1.11"))
			.andExpect(jsonPath("$.unit").value("M2"))
			.andExpect(jsonPath("$.currentCost").value(nullValue())));
		json(post("/api/catalog/work-items"), item(group, null, "OE.9.1.11", "OTRO", "M2"))
			.andExpect(jsonPath("$.code").value("CATALOG_CODE_IN_USE"));
		json(post("/api/catalog/work-items"), item(group, "AIN-001", null, "LIMPIEZA DE PRUEBA", "GLB"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.catalogCode").value(nullValue()))
			.andExpect(jsonPath("$.similar").isEmpty());

		json(post("/api/catalog/work-items/{id}/unit-costs", id),
				"{\"date\":\"2026-01-01\",\"laborCost\":10,\"materialsCost\":20,\"equipmentCost\":1,\"totalCost\":40}")
			.andExpect(jsonPath("$.code").value("COST_BREAKDOWN_MISMATCH"));
		json(post("/api/catalog/work-items/{id}/unit-costs", id),
				"{\"date\":\"2026-01-01\",\"source\":\"Revista Costos enero\",\"laborCost\":10,\"materialsCost\":20,\"equipmentCost\":1}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.totalCost").value(31.0));
		json(post("/api/catalog/work-items/{id}/unit-costs", id),
				"{\"date\":\"2026-02-01\",\"laborCost\":11,\"materialsCost\":20,\"equipmentCost\":1,\"totalCost\":32.03}")
			.andExpect(status().isCreated());
		json(post("/api/catalog/work-items/{id}/unit-costs", id), "{\"date\":\"" + LocalDate.now().plusDays(30)
				+ "\",\"laborCost\":50,\"materialsCost\":0,\"equipmentCost\":0}")
			.andExpect(status().isCreated());

		mvc.perform(get("/api/catalog/work-items/{id}/unit-costs", id).cookie(admin))
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[1].totalCost").value(32.03))
			.andExpect(jsonPath("$[2].source").value("Revista Costos enero"));
		mvc.perform(get("/api/catalog/work-items").param("groupCode", "OE.9").param("q", "muro").cookie(admin))
			.andExpect(jsonPath("$.totalElements").value(1))
			.andExpect(jsonPath("$.content[0].currentCost.totalCost").value(32.03));

		mvc.perform(post("/api/catalog/work-items/{id}/deactivate", id).with(xsrf()).cookie(admin))
			.andExpect(jsonPath("$.active").value(false));
		mvc.perform(get("/api/catalog/work-items").param("groupCode", "OE.9").param("active", "true").cookie(admin))
			.andExpect(jsonPath("$.totalElements").value(1))
			.andExpect(jsonPath("$.content[0].internalCode").value("AIN-001"));
	}

	@Test
	void budgetParametersAreAHistoryFromTodayOn() throws Exception {
		String tomorrow = LocalDate.now().plusDays(1).toString();
		json(post("/api/catalog/budget-parameters"), parameters("15", "5", LocalDate.now().minusDays(1).toString()))
			.andExpect(jsonPath("$.code").value("EFFECTIVE_DATE_IN_PAST"));
		json(post("/api/catalog/budget-parameters"), parameters("4", "5", tomorrow))
			.andExpect(jsonPath("$.code").value("PROFIT_BELOW_MINIMUM"));
		json(post("/api/catalog/budget-parameters"), parameters("120", "5", tomorrow))
			.andExpect(status().isBadRequest());

		json(post("/api/catalog/budget-parameters"), parameters("12", "6", tomorrow))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.minProfitPercentage").value(6.0));
		json(post("/api/catalog/budget-parameters"), parameters("12", "6", tomorrow))
			.andExpect(jsonPath("$.code").value("EFFECTIVE_DATE_IN_USE"));

		mvc.perform(get("/api/catalog/budget-parameters/current").cookie(admin))
			.andExpect(jsonPath("$.effectiveFrom").value(containsString("-")))
			.andExpect(jsonPath("$.profitPercentage").value(15.0));
		mvc.perform(get("/api/catalog/budget-parameters").cookie(admin))
			.andExpect(jsonPath("$[0].effectiveFrom").value(tomorrow));
	}

	@Test
	void layerBlockMappings() throws Exception {
		json(post("/api/catalog/layer-block-mappings"),
				"{\"name\":\"prueba-col\",\"elementType\":\"PILLAR\",\"appliesTo\":\"LAYER\"}")
			.andExpect(jsonPath("$.code").value("INVALID_ELEMENT_CLASS"));
		long id = id(json(post("/api/catalog/layer-block-mappings"),
				"{\"name\":\"prueba-col\",\"elementType\":\"COLUMN\",\"appliesTo\":\"LAYER\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("PRUEBA-COL")));
		json(post("/api/catalog/layer-block-mappings"),
				"{\"name\":\"PRUEBA-COL\",\"elementType\":\"BEAM\",\"appliesTo\":\"BOTH\"}")
			.andExpect(jsonPath("$.code").value("MAPPING_NAME_IN_USE"));
		json(put("/api/catalog/layer-block-mappings/{id}", id),
				"{\"name\":\"PRUEBA-COL\",\"elementType\":\"SHEAR_WALL\",\"appliesTo\":\"BOTH\"}")
			.andExpect(jsonPath("$.elementType").value("SHEAR_WALL"));

		mvc.perform(get("/api/catalog/layer-block-mappings/export").cookie(admin))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith("text/csv"))
			.andExpect(content().string(containsString("name,elementType,appliesTo\n")))
			.andExpect(content().string(containsString("PRUEBA-COL,SHEAR_WALL,BOTH\n")));

		mvc.perform(delete("/api/catalog/layer-block-mappings/{id}", id).with(xsrf()).cookie(admin))
			.andExpect(status().isNoContent());
	}

	@Test
	void elementTypesComeFromTheSystemWithTheirMeasures() throws Exception {
		mvc.perform(get("/api/catalog/element-types").cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.elementClass == 'WALL')]", hasSize(5)))
			.andExpect(jsonPath("$[?(@.elementClass == 'WALL' && @.isDefault == true)].code",
					contains("WALL_BEARING_STRETCHER")))
			.andExpect(jsonPath("$[?(@.elementClass == 'FLOOR')].name", contains("General")));
		Long partition = jdbc.queryForObject("SELECT id FROM element_types WHERE code = 'WALL_PARTITION_EDGE'",
				Long.class);
		mvc.perform(get("/api/catalog/takeoff-rules").cookie(admin))
			.andExpect(jsonPath("$[?(@.elementTypeId == " + partition + ")].measure",
					containsInAnyOrder("Muro", "Tarrajeo")))
			.andExpect(jsonPath("$[?(@.elementTypeId == " + partition + " && @.measure == 'Muro')].defaultCatalogCode",
					contains("OE.3.1.3.13")));
	}

	@Test
	void onlyTheWorkItemOfAMeasureIsChosen() throws Exception {
		ensureGroup("OE.3", "ARQUITECTURA");
		ensureGroup("OE.3.4", "PISOS Y PAVIMENTOS");
		long floors = ensureGroup("OE.3.4.2", "PISOS");
		json(post("/api/catalog/work-items"), item(floors, null, "OE.3.4.2.99", "PISO DE PRUEBA", "M2"));
		json(post("/api/catalog/work-items"), item(floors, null, "OE.3.4.2.98", "PISO POR METRO", "M"));
		Long floor = jdbc.queryForObject("""
				SELECT r.id FROM takeoff_rules r JOIN element_types t ON t.id = r.element_type_id
				WHERE t.element_class = 'FLOOR' AND r.measure = 'Piso terminado'
				""", Long.class);

		json(put("/api/catalog/takeoff-rules/{id}", floor), "{\"defaultCatalogCode\":\"OE.8.1.11\"}")
			.andExpect(jsonPath("$.code").value("DEFAULT_ITEM_OUTSIDE_GROUP"));
		json(put("/api/catalog/takeoff-rules/{id}", floor), "{\"defaultCatalogCode\":\"OE.3.4.2.98\"}")
			.andExpect(jsonPath("$.code").value("DEFAULT_ITEM_UNIT_MISMATCH"));
		json(put("/api/catalog/takeoff-rules/{id}", floor), "{\"defaultCatalogCode\":\"OE.3.4.2.97\"}")
			.andExpect(jsonPath("$.code").value("DEFAULT_ITEM_NOT_IN_CATALOG"));
		json(put("/api/catalog/takeoff-rules/{id}", floor), "{\"defaultCatalogCode\":\"\"}")
			.andExpect(status().isBadRequest());
		json(put("/api/catalog/takeoff-rules/{id}", floor),
				"{\"defaultCatalogCode\":\"OE.3.4.2.99\",\"formula\":\"COUNT\",\"unit\":\"UND\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.defaultWorkItem.name").value("PISO DE PRUEBA"))
			.andExpect(jsonPath("$.formula").value("PLAN_AREA"))
			.andExpect(jsonPath("$.unit").value("M2"));
		json(post("/api/catalog/takeoff-rules"), "{\"defaultCatalogCode\":\"OE.3.4.2.99\"}")
			.andExpect(status().is4xxClientError());
		mvc.perform(post("/api/catalog/takeoff-rules/{id}/deactivate", floor).with(xsrf()).cookie(admin))
			.andExpect(status().is4xxClientError());
	}

	@Test
	void suggestionRulesComeFromAMeasureOfTheTakeoff() throws Exception {
		long group = createGroups();
		json(post("/api/catalog/work-items"), item(group, null, "OE.9.1.11", "MURO DE PRUEBA", "M2"));

		json(post("/api/catalog/budget-suggestion-rules"), suggestion("TAKEOFF_RULE", "WALL", "Inexistente"))
			.andExpect(jsonPath("$.code").value("SOURCE_RULE_NOT_FOUND"));
		json(post("/api/catalog/budget-suggestion-rules"), suggestion("TAKEOFF_RULE", "WALL", "Tarrajeo"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.sourceMeasure").value("Tarrajeo"))
			.andExpect(jsonPath("$.defaultWorkItem.unit").value("M2"));
		json(post("/api/catalog/budget-suggestion-rules"), suggestion("BUILT_AREA", "FLOOR", "Piso terminado"))
			.andExpect(jsonPath("$.sourceElementClass").value(nullValue()));
	}

	private long ensureGroup(String code, String name) throws Exception {
		List<Long> existing = jdbc.queryForList("SELECT id FROM item_groups WHERE code = ?", Long.class, code);
		if (!existing.isEmpty()) {
			return existing.get(0);
		}
		long id = id(json(post("/api/catalog/groups"), "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}"));
		createdGroups.add(id);
		return id;
	}

	@Test
	void validationRulesNeedTheBoundsOfTheirOperator() throws Exception {
		json(post("/api/catalog/validation-rules"), validationRule("BETWEEN", "3.0", "2.4"))
			.andExpect(jsonPath("$.code").value("INVALID_RULE_BOUNDS"));
		json(post("/api/catalog/validation-rules"), validationRule("LESS_OR_EQUAL", "2.4", null))
			.andExpect(jsonPath("$.code").value("INVALID_RULE_BOUNDS"));

		long id = id(json(post("/api/catalog/validation-rules"), validationRule("BETWEEN", "2.4", "3.0"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.evaluatedField").value("ELEMENT_HEIGHT"))
			.andExpect(jsonPath("$.applicableProjectType").value("SINGLE_FAMILY")));
		json(put("/api/catalog/validation-rules/{id}", id), validationRule("GREATER_OR_EQUAL", "2.4", "3.0"))
			.andExpect(jsonPath("$.operator").value("GREATER_OR_EQUAL"))
			.andExpect(jsonPath("$.maxValue").value(nullValue()));
		mvc.perform(get("/api/catalog/validation-rules").cookie(admin))
			.andExpect(jsonPath("$[*].id", hasItem((int) id)));
		mvc.perform(delete("/api/catalog/validation-rules/{id}", id).with(xsrf()).cookie(admin))
			.andExpect(status().isNoContent());
	}

	private long createGroups() throws Exception {
		json(post("/api/catalog/groups"), "{\"code\":\"OE.9\",\"name\":\"PRUEBAS\"}");
		return id(json(post("/api/catalog/groups"), "{\"code\":\"OE.9.1\",\"name\":\"MUROS DE PRUEBA\"}"));
	}

	private Cookie[] architect() throws Exception {
		if (jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, ARCHITECT_EMAIL) == 0) {
			json(post("/api/users"), "{\"name\":\"Arquitecto\",\"email\":\"" + ARCHITECT_EMAIL
					+ "\",\"password\":\"clave-segura-1\",\"role\":\"ARCHITECT\"}")
				.andExpect(status().isCreated());
		}
		return login(mvc, ARCHITECT_EMAIL, "clave-segura-1");
	}

	private ResultActions json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
			String body) throws Exception {
		return mvc.perform(request.with(xsrf()).cookie(admin).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static long id(ResultActions result) throws Exception {
		return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}

	private static String item(long groupId, String internalCode, String catalogCode, String name, String unit) {
		return "{\"groupId\":" + groupId + ",\"internalCode\":" + quote(internalCode) + ",\"catalogCode\":"
				+ quote(catalogCode) + ",\"name\":\"" + name + "\",\"unit\":\"" + unit + "\"}";
	}

	private static String parameters(String profit, String minProfit, String from) {
		return "{\"wastePercentage\":5,\"overheadPercentage\":10,\"profitPercentage\":" + profit
				+ ",\"vatPercentage\":18,\"minProfitPercentage\":" + minProfit + ",\"effectiveFrom\":\"" + from + "\"}";
	}

	private static String suggestion(String source, String elementClass, String measure) {
		return "{\"description\":\"Prueba de sugerencia\",\"source\":\"" + source + "\",\"sourceElementClass\":\""
				+ elementClass + "\",\"sourceMeasure\":\"" + measure + "\",\"factor\":1,\"chapterCode\":\"OE.9.1\","
				+ "\"unit\":\"M2\",\"defaultCatalogCode\":\"OE.9.1.11\",\"sortOrder\":900}";
	}

	private static String validationRule(String operator, String min, String max) {
		return "{\"description\":\"Prueba: altura de piso\",\"evaluatedField\":\"ELEMENT_HEIGHT\",\"operator\":\""
				+ operator + "\",\"minValue\":" + min + ",\"maxValue\":" + max
				+ ",\"applicableElement\":\"WALL\",\"applicableProjectType\":\"SINGLE_FAMILY\",\"alertLevel\":\"WARNING\","
				+ "\"standardReference\":\"RNE A.010 art. 22\"}";
	}

	private static String quote(String value) {
		return value == null ? "null" : "\"" + value + "\"";
	}

}
