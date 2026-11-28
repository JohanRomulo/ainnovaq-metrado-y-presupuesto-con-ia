package com.ainnovaq.metrado.catalog;

import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static com.ainnovaq.metrado.ApiSession.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.CatalogExtraction;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ExtractedRow;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.RowIssue;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@AutoConfigureMockMvc
class CatalogImportIntegrationTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	AiServiceClient aiService;

	Cookie[] admin;

	@BeforeEach
	void setUp() throws Exception {
		admin = loginAsAdmin(mvc);
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM catalog_imports");
		jdbc.update("DELETE FROM work_items WHERE internal_code LIKE 'OE.9%' OR internal_code LIKE 'HU.9%'");
		jdbc.update("DELETE FROM item_groups WHERE (code LIKE 'OE.9.%' OR code LIKE 'HU.9.%')");
		jdbc.update("DELETE FROM item_groups WHERE code IN ('OE.9', 'HU.9')");
	}

	@Test
	void previewCorrectAndConfirm() throws Exception {
		given(aiService.extractCatalog(any())).willReturn(extraction(firstEdition()));

		long id = upload("08.-SUPLEMENTO AGOSTO 2026.pdf", "2026-08-01").andExpect(status().isCreated())
			.andExpect(jsonPath("$.catalogImport.status").value("PREVIEW"))
			.andExpect(jsonPath("$.catalogImport.source").value("Revista Costos — 08.-SUPLEMENTO AGOSTO 2026"))
			.andExpect(jsonPath("$.summary.rowCount").value(8))
			.andExpect(jsonPath("$.summary.includedCount").value(7))
			.andExpect(jsonPath("$.summary.errorCount").value(2))
			.andExpect(jsonPath("$.summary.newItems").value(4))
			.andReturn()
			.getResponse()
			.getContentAsString()
			.transform(body -> ((Number) JsonPath.read(body, "$.catalogImport.id")).longValue());

		mvc.perform(get("/api/catalog/imports/{id}/rows", id).param("filter", "ERRORS").cookie(admin))
			.andExpect(jsonPath("$.content[*].issues[0].code", contains("DUPLICATE_CODE", "MISSING_CODE")))
			.andExpect(jsonPath("$.content[*].suggestedCode", contains("OE.9.1.12", "OE.9.1.12")));
		mvc.perform(get("/api/catalog/imports/{id}/rows", id).param("filter", "WARNINGS").cookie(admin))
			.andExpect(jsonPath("$.content[0].code").value("OE.9.1.81"))
			.andExpect(jsonPath("$.content[0].kind").value("GROUP"))
			.andExpect(jsonPath("$.content[0].issues[0].code").value("GROUP_MARKED_AS_ITEM"));
		mvc.perform(post("/api/catalog/imports/{id}/confirm", id).with(xsrf()).cookie(admin))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("IMPORT_HAS_ERRORS"));

		editRow(id, 4, "{\"code\":\"oe.9.1.12\",\"kind\":\"WORK_ITEM\",\"name\":\"MURO CARAVISTA\",\"unit\":\"M2\","
				+ "\"totalCost\":93.82,\"laborCost\":55.21,\"materialsCost\":35.85,\"equipmentCost\":2.76,\"included\":true}")
			.andExpect(jsonPath("$.code").value("OE.9.1.12"))
			.andExpect(jsonPath("$.issues").isEmpty())
			.andExpect(jsonPath("$.edited").value(true));
		editRow(id, 5, "{\"code\":\"OE.9.1.81\",\"kind\":\"WORK_ITEM\",\"name\":\"SIN CODIGO\",\"unit\":\"M2\","
				+ "\"totalCost\":10,\"included\":true}")
			.andExpect(jsonPath("$.issues[*].code", hasItem("DUPLICATE_CODE")))
			.andExpect(jsonPath("$.issues[*].code", hasItem("CODE_IS_GROUP")));
		editRow(id, 5, "{\"kind\":\"WORK_ITEM\",\"name\":\"SIN CODIGO\",\"unit\":\"M2\",\"totalCost\":10,"
				+ "\"included\":false}")
			.andExpect(jsonPath("$.included").value(false));

		mvc.perform(post("/api/catalog/imports/{id}/confirm", id).with(xsrf()).cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CONFIRMED"))
			.andExpect(jsonPath("$.result.createdGroups").value(3))
			.andExpect(jsonPath("$.result.createdItems").value(4))
			.andExpect(jsonPath("$.result.createdCosts").value(4));

		assertThat(jdbc.queryForObject("SELECT name FROM item_groups WHERE code = 'OE.9'", String.class))
			.isEqualTo("GRUPO OE.9");
		assertThat(jdbc.queryForObject("""
				SELECT g.code FROM work_items w JOIN item_groups g ON g.id = w.item_group_id
				WHERE w.catalog_code = 'OE.9.1.81.01'""", String.class)).isEqualTo("OE.9.1.81");
		assertThat(jdbc.queryForObject("""
				SELECT c.source || ' ' || c.date || ' ' || c.total_cost FROM unit_costs c
				JOIN work_items w ON w.id = c.work_item_id WHERE w.catalog_code = 'OE.9.1.11'""", String.class))
			.isEqualTo("Revista Costos — 08.-SUPLEMENTO AGOSTO 2026 2026-08-01 94.66");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM work_items WHERE catalog_code LIKE 'HU.9%'",
				Integer.class)).isZero();

		mvc.perform(put("/api/catalog/imports/{id}/rows/{row}", id, rowId(id, 1)).with(xsrf()).cookie(admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"kind\":\"GROUP\",\"name\":\"X\",\"included\":true}"))
			.andExpect(jsonPath("$.code").value("IMPORT_ALREADY_CONFIRMED"));

		long next = importId(upload("08.-SUPLEMENTO AGOSTO 2026.pdf", "2026-08-01"));
		mvc.perform(get("/api/catalog/imports/{id}/rows", next).param("filter", "ERRORS").cookie(admin))
			.andExpect(jsonPath("$.content[*].suggestedCode", contains("OE.9.1.12", "OE.9.1.13")));
	}

	@Test
	void aNewEditionAddsCostsAndUpdatesNamesWithoutTouchingTheRest() throws Exception {
		List<ExtractedRow> first = firstEdition();
		first.removeIf(r -> r.code() == null || r.rowNumber() == 4);
		given(aiService.extractCatalog(any())).willReturn(extraction(first));
		jdbc.update("INSERT INTO item_groups (code, name) VALUES ('OE.9.1', 'MUROS DE PRUEBA')");
		long firstId = importId(upload("agosto.pdf", "2026-08-01"));
		mvc.perform(get("/api/catalog/imports/{id}/rows", firstId).param("filter", "CHANGES").cookie(admin))
			.andExpect(jsonPath("$.content[0].code").value("OE.9.1"))
			.andExpect(jsonPath("$.content[0].change").value("UPDATED"));
		mvc.perform(post("/api/catalog/imports/{id}/confirm", firstId).with(xsrf()).cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.createdGroups").value(2))
			.andExpect(jsonPath("$.result.updatedGroups").value(1));
		assertThat(jdbc.queryForObject("""
				SELECT p.code FROM item_groups g JOIN item_groups p ON p.id = g.parent_group_id WHERE g.code = 'OE.9.1'""",
				String.class)).isEqualTo("OE.9");
		long wall = jdbc.queryForObject("SELECT id FROM work_items WHERE catalog_code = 'OE.9.1.11'", Long.class);

		long again = importId(upload("agosto.pdf", "2026-08-01").andExpect(jsonPath("$.summary.newItems").value(0))
			.andExpect(jsonPath("$.summary.costChanges").value(0))
			.andExpect(jsonPath("$.summary.earlierImportsOfTheSameFile[0]").value(firstId)));
		mvc.perform(post("/api/catalog/imports/{id}/confirm", again).with(xsrf()).cookie(admin))
			.andExpect(jsonPath("$.result.createdCosts").value(0))
			.andExpect(jsonPath("$.result.updatedItems").value(0));

		List<ExtractedRow> second = new ArrayList<>(List.of(group(1, "OE.9.1", "MUROS DE PRUEBA"),
				item(2, "OE.9.1.11", "MURO KK DE SOGA", "M2", "99.10"),
				item(3, "OE.9.1.13", "MURO NUEVO", "M2", "50.00")));
		given(aiService.extractCatalog(any())).willReturn(extraction(second));
		long next = importId(upload("setiembre.pdf", "2026-09-01").andExpect(jsonPath("$.summary.newItems").value(1))
			.andExpect(jsonPath("$.summary.updatedItems").value(1))
			.andExpect(jsonPath("$.summary.costChanges").value(1)));
		mvc.perform(get("/api/catalog/imports/{id}/rows", next).param("filter", "CHANGES").cookie(admin))
			.andExpect(jsonPath("$.totalElements").value(2))
			.andExpect(jsonPath("$.content[0].previousName").value("MURO DE PRUEBA"))
			.andExpect(jsonPath("$.content[0].previousTotalCost").value(94.66));
		mvc.perform(post("/api/catalog/imports/{id}/confirm", next).with(xsrf()).cookie(admin))
			.andExpect(jsonPath("$.result.updatedItems").value(1))
			.andExpect(jsonPath("$.result.createdItems").value(1))
			.andExpect(jsonPath("$.result.createdCosts").value(2));

		mvc.perform(get("/api/catalog/work-items/{id}/unit-costs", wall).cookie(admin))
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].totalCost").value(99.10));
		mvc.perform(get("/api/catalog/work-items/{id}", wall).cookie(admin))
			.andExpect(jsonPath("$.name").value("MURO KK DE SOGA"))
			.andExpect(jsonPath("$.currentCost.totalCost").value(99.10));
		assertThat(jdbc.queryForObject("SELECT active FROM work_items WHERE catalog_code = 'OE.9.1.81.01'",
				Boolean.class)).isTrue();
	}

	@Test
	void anImportCanBeDiscardedAndOnlyPdfFilesAreRead() throws Exception {
		given(aiService.extractCatalog(any())).willReturn(extraction(firstEdition()));
		long id = importId(upload("agosto.pdf", "2026-08-01"));
		mvc.perform(delete("/api/catalog/imports/{id}", id).with(xsrf()).cookie(admin))
			.andExpect(status().isNoContent());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM catalog_import_rows WHERE catalog_import_id = ?",
				Integer.class, id)).isZero();

		mvc.perform(multipart("/api/catalog/imports")
				.file(new MockMultipartFile("file", "costos.xlsx", "application/octet-stream", new byte[] { 1 }))
				.with(xsrf())
				.cookie(admin))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_FILE_TYPE"));

		given(aiService.extractCatalog(any()))
			.willThrow(new BusinessRuleException("INVALID_PDF", "The file is not a readable PDF"));
		upload("roto.pdf", "2026-08-01").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_PDF"));
	}

	private static List<ExtractedRow> firstEdition() {
		return new ArrayList<>(List.of(group(1, "OE.9.1", "MUROS DE PRUEBA"),
				item(2, "OE.9.1.11", "MURO DE PRUEBA", "M2", "94.66"),
				new ExtractedRow(3, 7, "OE.9.1.81*", "OE.9.1.81", "GROUP", "OE", "ACERO DE PRUEBA", null, null, null,
						null, null, List.of(new RowIssue("WARNING", "GROUP_MARKED_AS_ITEM", "Imported as a group"))),
				item(4, "OE.9.1.11", "MURO CARAVISTA", "M2", "93.82"),
				new ExtractedRow(5, 7, "", null, "WORK_ITEM", null, "SIN CODIGO", "M2", new BigDecimal("10.00"),
						null, null, null, List.of(new RowIssue("ERROR", "MISSING_CODE", "No code"))),
				item(6, "OE.9.1.81.01", "ACERO REND 200", "KG", "6.08"),
				item(7, "OE.9.1.81.02", "ACERO REND 250", "KG", "5.59"),
				item(8, "HU.9.1.11", "PISTA DE PRUEBA", "M2", "40.00")));
	}

	private static ExtractedRow group(int number, String code, String name) {
		return new ExtractedRow(number, 6, code, code, "GROUP", code.substring(0, 2), name, null, null, null, null,
				null, List.of());
	}

	private static ExtractedRow item(int number, String code, String name, String unit, String total) {
		BigDecimal cost = new BigDecimal(total);
		return new ExtractedRow(number, 6, code + "*", code, "WORK_ITEM", code.substring(0, 2), name, unit, cost,
				cost, BigDecimal.ZERO, BigDecimal.ZERO, List.of());
	}

	private static CatalogExtraction extraction(List<ExtractedRow> rows) {
		return new CatalogExtraction(62, List.of(6, 7), rows.size(), 0, rows);
	}

	private ResultActions upload(String fileName, String costDate) throws Exception {
		return mvc.perform(multipart("/api/catalog/imports")
			.file(new MockMultipartFile("file", fileName, "application/pdf", "%PDF-1.7".getBytes()))
			.param("costDate", costDate)
			.with(xsrf())
			.cookie(admin));
	}

	private ResultActions editRow(long importId, int rowNumber, String body) throws Exception {
		return mvc.perform(put("/api/catalog/imports/{id}/rows/{row}", importId, rowId(importId, rowNumber))
			.with(xsrf())
			.cookie(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private long rowId(long importId, int rowNumber) {
		return jdbc.queryForObject("SELECT id FROM catalog_import_rows WHERE catalog_import_id = ? AND row_number = ?",
				Long.class, importId, rowNumber);
	}

	private static long importId(ResultActions result) throws Exception {
		String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.catalogImport.id")).longValue();
	}

}
