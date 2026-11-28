package com.ainnovaq.metrado.drawings;

import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static com.ainnovaq.metrado.ApiSession.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.ainnovaq.metrado.drawings.domain.DrawingRetention;
import com.ainnovaq.metrado.drawings.storage.DrawingStorage;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Extent;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedLayout;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedSheet;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedView;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Inspection;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class DrawingsIntegrationTests {

	static final byte[] FIRST_FLOOR = dxf("PRIMER PISO");

	static final byte[] SECOND_FLOOR = dxf("SEGUNDO PISO");

	static final List<List<Double>> OUTLINE = List.of(List.of(0.0, 0.0), List.of(12.5, 0.0), List.of(12.5, 8.0));

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	DrawingRetention retention;

	@Autowired
	EntityManager entityManager;

	@Autowired
	DrawingStorage storage;

	@Autowired
	AiServiceClient aiService;

	Cookie[] session;

	long projectId;

	@BeforeEach
	void setUp() throws Exception {
		session = loginAsAdmin(mvc);
		long clientId = jdbc.queryForObject(
				"INSERT INTO clients (name, identity_document) VALUES ('Cliente', '20123456789') RETURNING id",
				Long.class);
		projectId = jdbc.queryForObject("""
				INSERT INTO projects (client_id, user_id, name, type, floor_count)
				VALUES (?, (SELECT id FROM users LIMIT 1), 'Vivienda', 'SINGLE_FAMILY', 2) RETURNING id
				""", Long.class, clientId);
	}

	@Test
	void uploadsSeveralFilesPlainOrCompressedAsTheFirstVersion() throws Exception {
		mvc.perform(upload(projectId, file("primer-piso.dxf", FIRST_FLOOR),
				file("segundo-piso.dxf.gz", gzip(SECOND_FLOOR))).param("description", "Planos iniciales"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.description").value("Planos iniciales"))
			.andExpect(jsonPath("$.drawings.length()").value(2))
			.andExpect(jsonPath("$.drawings[1].fileName").value("segundo-piso.dxf.gz"))
			.andExpect(jsonPath("$.drawings[1].originalSize").value(SECOND_FLOOR.length))
			.andExpect(jsonPath("$.drawings[0].fileHash").isString())
			.andExpect(jsonPath("$.drawings[0].earlierCopies").isEmpty());
	}

	@Test
	void sameFileTwiceInOneSetIsRejected() throws Exception {
		mvc.perform(upload(projectId, file("a.dxf", FIRST_FLOOR), file("a-copia.dxf.gz", gzip(FIRST_FLOOR))))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("DUPLICATE_FILE_IN_SET"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM drawing_sets WHERE project_id = ?", Integer.class,
				projectId)).isZero();
	}

	@Test
	void nextUploadIsTheNextVersionAndReportsUnchangedFiles() throws Exception {
		mvc.perform(upload(projectId, file("primer-piso.dxf", FIRST_FLOOR))).andExpect(status().isCreated());

		mvc.perform(upload(projectId, file("primer-piso-v2.dxf", FIRST_FLOOR), file("segundo.dxf", SECOND_FLOOR)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.drawings[0].earlierCopies[0].drawingSetVersion").value(1))
			.andExpect(jsonPath("$.drawings[0].earlierCopies[0].fileName").value("primer-piso.dxf"))
			.andExpect(jsonPath("$.drawings[1].earlierCopies").isEmpty());

		mvc.perform(get("/api/projects/{id}/drawing-sets", projectId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].version").value(2))
			.andExpect(jsonPath("$[1].version").value(1));
	}

	@Test
	void onlyDxfFilesAreAccepted() throws Exception {
		mvc.perform(upload(projectId, file("plano.dwg", FIRST_FLOOR)))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE_TYPE"));
	}

	@Test
	void uploadToAnUnknownProjectIsNotFound() throws Exception {
		mvc.perform(upload(999_999, file("plano.dxf", FIRST_FLOOR)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
	}

	@Test
	void uploadRequiresASession() throws Exception {
		mvc.perform(multipart("/api/projects/{id}/drawing-sets", projectId).file(file("plano.dxf", FIRST_FLOOR))
				.with(xsrf()))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void inspectionStoresSheetsAndViewsOnlyOnce() throws Exception {
		long setId = uploadOne();
		given(aiService.inspect(any(), anyBoolean())).willReturn(inspection());

		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].detectedUnit").value("cm"))
			.andExpect(jsonPath("$[0].suggestedScale").value("1:50"))
			.andExpect(jsonPath("$[0].sheets[0].id").isNumber())
			.andExpect(jsonPath("$[0].sheets[0].views[0].role").value("OTHER"))
			.andExpect(jsonPath("$[0].sheets[0].views[0].confirmed").value(false));
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());

		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM drawing_views v JOIN sheets s ON s.id = v.sheet_id
				JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?
				""", Integer.class, setId)).isEqualTo(1);
	}

	@Test
	void unitsThatDoNotMatchTheSizeOfTheDrawingAreWarned() throws Exception {
		long setId = uploadOne();
		long drawingId = jdbc.queryForObject("SELECT id FROM drawings WHERE drawing_set_id = ?", Long.class, setId);
		Inspection cm = inspection();
		given(aiService.inspect(any(), anyBoolean())).willReturn(new Inspection(cm.dxfVersion(), cm.entityCount(), "m", "m", "cm",
				"DECLARED", new Extent(List.of(0.0, 0.0), List.of(1250.0, 800.0), 1250, 800), "1:1000", cm.sheets()));

		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].unitWarnings[0].code").value("UNIT_SIZE_IMPLAUSIBLE"))
			.andExpect(jsonPath("$[0].unitWarnings[0].suggestedUnit").value("cm"))
			.andExpect(jsonPath("$[0].unitWarnings[0].message").value("El archivo declara metros, pero el plano "
					+ "mediría 1250.00 × 800.00 m. Parece estar en centímetros (12.50 × 8.00 m)."));

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"unit": "m", "scale": "1:100"}"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.unitWarnings[*].code").value(contains("CONFIRMED_UNIT_SIZE_IMPLAUSIBLE")));

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"unit": "cm", "scale": "1:10"}"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.unitWarnings[*].code").value(contains("SCALE_DOES_NOT_FIT_A1")))
			.andExpect(jsonPath("$.unitWarnings[0].suggestedScale").value("1:20"));

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"unit": "cm", "scale": "1:50"}"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.unitWarnings").isEmpty());
		mvc.perform(get("/api/drawing-sets/{id}", setId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.drawings[0].unitWarnings").isEmpty());
	}

	@Test
	void architectCorrectsAndConfirmsSheetsAndViews() throws Exception {
		long setId = uploadOne();
		mvc.perform(post("/api/drawing-sets/{id}/sheets/confirm", setId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("NOT_INSPECTED"));
		given(aiService.inspect(any(), anyBoolean())).willReturn(inspection());
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
		String sheets = mvc.perform(get("/api/drawing-sets/{id}/sheets", setId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].fileName").value("plano.dxf"))
			.andExpect(jsonPath("$[0].sheets[0].confirmed").value(false))
			.andExpect(jsonPath("$[0].sheets[0].outline[1][0]").value(12.5))
			.andExpect(jsonPath("$[0].sheets[0].views[0].outline[2][1]").value(8.0))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long sheetId = ((Number) JsonPath.read(sheets, "$[0].sheets[0].id")).longValue();
		long viewId = ((Number) JsonPath.read(sheets, "$[0].sheets[0].views[0].id")).longValue();

		mvc.perform(put("/api/sheets/{id}", sheetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"A-01\",\"name\":\"Planta primer piso\",\"discipline\":\"ARCHITECTURE\",\"confirmed\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value("A-01"))
			.andExpect(jsonPath("$.discipline").value("ARCHITECTURE"))
			.andExpect(jsonPath("$.confirmed").value(true));
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"PLANTA 1ER PISO\",\"role\":\"PLAN\",\"floorLevel\":\"1\",\"scale\":\"1:50\",\"confirmed\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("PLAN"))
			.andExpect(jsonPath("$.discipline").doesNotExist())
			.andExpect(jsonPath("$.effectiveDiscipline").value("ARCHITECTURE"))
			.andExpect(jsonPath("$.floorLevel").value("1"));
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"PLANTA 1ER PISO\",\"role\":\"PLAN\",\"discipline\":\"ELECTRICAL\",\"confirmed\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.discipline").value("ELECTRICAL"))
			.andExpect(jsonPath("$.effectiveDiscipline").value("ELECTRICAL"));
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"PLANTA 1ER PISO\",\"role\":\"PLAN\",\"discipline\":\"ARCHITECTURE\",\"floorLevel\":\"1\",\"scale\":\"1:50\",\"confirmed\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.discipline").doesNotExist());
		assertThat(jdbc.queryForObject("SELECT discipline FROM drawing_views WHERE id = ?", String.class, viewId))
			.isNull();
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"ARCHITECTURE_PLAN\",\"confirmed\":true}"))
			.andExpect(status().isBadRequest());
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"PLANTA 1ER PISO\",\"role\":\"PLAN\",\"floorLevel\":\"Primer piso\",\"confirmed\":false}"))
			.andExpect(status().isBadRequest());
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"PLANTA 1ER PISO\",\"role\":\"PLAN\",\"floorLevel\":\"S1\",\"confirmed\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.floorLevel").value("S1"));
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"CORTE A-A\",\"role\":\"SECTION\",\"floorLevel\":\"2\",\"confirmed\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.floorLevel").doesNotExist());
		mvc.perform(get("/api/drawing-sets/{id}/floors-read", setId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$").isArray());
		mvc.perform(put("/api/drawing-views/{id}", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"PLANTA 1ER PISO\",\"role\":\"PLAN\",\"floorLevel\":\"1\",\"scale\":\"1:50\",\"confirmed\":false}"))
			.andExpect(status().isOk());

		mvc.perform(post("/api/drawing-sets/{id}/sheets/confirm", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].sheets[0].views[0].confirmed").value(true))
			.andExpect(jsonPath("$[0].sheets[0].views[0].title").value("PLANTA 1ER PISO"));
	}

	@Test
	void architectAddsMovesAndRemovesSheetsAndViews() throws Exception {
		long setId = uploadOne();
		long drawingId = drawingOf(setId);
		given(aiService.inspect(any(), anyBoolean())).willReturn(inspection());
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
		long inspectedView = jdbc.queryForObject("""
				SELECT v.id FROM drawing_views v JOIN sheets s ON s.id = v.sheet_id WHERE s.drawing_id = ?""",
				Long.class, drawingId);

		String sheet = mvc.perform(post("/api/drawings/{id}/sheets", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"A-02\",\"name\":\"Detalles\",\"outline\":[[20,0],[30,0],[30,8],[20,8]]}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value("A-02"))
			.andExpect(jsonPath("$.views[0].role").value("OTHER"))
			.andExpect(jsonPath("$.views[0].outline[2][0]").value(30.0))
			.andExpect(jsonPath("$.views[0].elementCount").value(0))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long sheetId = ((Number) JsonPath.read(sheet, "$.id")).longValue();
		long wholeView = ((Number) JsonPath.read(sheet, "$.views[0].id")).longValue();
		String view = mvc.perform(post("/api/sheets/{id}/views", sheetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"DETALLE 1\",\"role\":\"DETAIL\",\"outline\":[[21,1],[23,1],[23,3],[21,3]]}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.title").value("DETALLE 1"))
			.andExpect(jsonPath("$.confirmed").value(false))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long detail = ((Number) JsonPath.read(view, "$.id")).longValue();

		mvc.perform(put("/api/sheets/{id}/outline", sheetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[25,0],[35,0],[35,8],[25,8]]}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.outline[0][0]").value(25.0))
			.andExpect(jsonPath("$.views[1].outline[0][0]").value(26.0));
		mvc.perform(put("/api/sheets/{id}/outline", sheetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[25,0],[40,0],[40,10],[25,10]]}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.views[1].outline[0][0]").value(26.0));
		mvc.perform(put("/api/drawing-views/{id}/outline", detail).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[26,1],[29,1],[29,4],[26,4]]}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.outline[1][0]").value(29.0));
		mvc.perform(put("/api/drawing-views/{id}/outline", detail).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[26,1],[29,1],[29,2],[27,2],[27,4],[26,4]]}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.outline.length()").value(6));
		mvc.perform(put("/api/drawing-views/{id}/outline", detail).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[26,1],[29,1],[32,1]]}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_OUTLINE"));
		mvc.perform(put("/api/drawing-views/{id}/outline", detail).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[26,1],[27,2],[28,3]]}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_OUTLINE"));
		mvc.perform(put("/api/drawing-views/{id}/outline", detail).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"outline\":[[26,1],[29,1]]}"))
			.andExpect(status().isBadRequest());

		mvc.perform(delete("/api/drawing-views/{id}", wholeView).with(xsrf()).cookie(session))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/drawing-sets/{id}/sheets", setId).cookie(session))
			.andExpect(jsonPath("$[0].sheets[1].views[*].title").value(contains("DETALLE 1")));
		mvc.perform(delete("/api/sheets/{id}", sheetId).with(xsrf()).cookie(session))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/drawing-sets/{id}/sheets", setId).cookie(session))
			.andExpect(jsonPath("$[0].sheets.length()").value(1));
		mvc.perform(delete("/api/drawing-views/{id}", inspectedView).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("LAST_VIEW"));
		mvc.perform(delete("/api/sheets/{id}", 0).with(xsrf()).cookie(session)).andExpect(status().isNotFound());
	}

	@Test
	void onlyDxfVersionsR12To2018AreAccepted() throws Exception {
		long setId = uploadOne();
		Inspection old = inspection();
		given(aiService.inspect(any(), anyBoolean())).willReturn(new Inspection("AC1006", old.entityCount(), old.declaredUnit(),
				old.detectedUnit(), old.estimatedUnit(), old.unitSource(), old.extent(), old.suggestedScale(), old.sheets()));

		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("UNSUPPORTED_DXF_VERSION"));
	}

	@Test
	void sheetsFollowTheConfirmedUnit() throws Exception {
		long setId = uploadOne();
		long drawingId = drawingOf(setId);
		given(aiService.inspect(any(), anyBoolean())).willReturn(inspection());
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"unit\":\"m\",\"scale\":\"1:50\"}"))
			.andExpect(status().isOk());
		mvc.perform(get("/api/drawing-sets/{id}/sheets", setId).cookie(session))
			.andExpect(jsonPath("$[0].sheets[0].outline[1][0]").value(1250.0))
			.andExpect(jsonPath("$[0].sheets[0].views[0].outline[2][1]").value(800.0));

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"unit\":\"m\",\"scale\":\"1:50\"}"))
			.andExpect(status().isOk());
		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"unit\":\"cm\",\"scale\":\"1:50\"}"))
			.andExpect(status().isOk());
		mvc.perform(get("/api/drawing-sets/{id}/sheets", setId).cookie(session))
			.andExpect(jsonPath("$[0].sheets[0].outline[1][0]").value(12.5));
	}

	@Test
	void architectConfirmsUnitAndScale() throws Exception {
		long drawingId = drawingOf(uploadOne());

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"unit\":\"cm\",\"scale\":\"1:50\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.unit").value("cm"))
			.andExpect(jsonPath("$.scale").value("1:50"));

		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"unit\":\"yd\",\"scale\":\"50\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void svgIsGeneratedOnceAndThenServedFromTheCache() throws Exception {
		long drawingId = drawingOf(uploadOne());
		given(aiService.renderSvg(any(), eq(null))).willReturn("<svg data-unit=\"m\"/>");

		for (int i = 0; i < 2; i++) {
			byte[] body = mvc.perform(get("/api/drawings/{id}/svg", drawingId).cookie(session))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("image/svg+xml"))
				.andExpect(header().string("Content-Encoding", "gzip"))
				.andReturn()
				.getResponse()
				.getContentAsByteArray();
			assertThat(gunzip(body)).isEqualTo("<svg data-unit=\"m\"/>");
		}
		verify(aiService, times(1)).renderSvg(any(), eq(null));
	}

	@Test
	void theInspectionDrawsTheSvgAndAnotherUnitScalesItWithoutReadingTheFile() throws Exception {
		long setId = uploadOne();
		long drawingId = drawingOf(setId);
		String drawn = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"10 -8 12.5 8\" data-unit=\"m\">"
				+ "<g id=\"drawing\" transform=\"scale(1,-1)\"><g transform=\"scale(0.001)\" fill=\"none\">"
				+ "<path d=\"M10000 0l12500 0\"/></g></g></svg>";
		Inspection base = inspection();
		String paper = "<svg data-background=\"#ffffff\"/>";
		given(aiService.inspect(any(), eq(true))).willReturn(new Inspection(base.dxfVersion(), base.entityCount(),
				base.declaredUnit(), base.detectedUnit(), base.estimatedUnit(), base.unitSource(), base.extent(),
				base.suggestedScale(), base.sheets(), List.of(),
				Base64.getEncoder().encodeToString(gzip(drawn.getBytes(StandardCharsets.UTF_8))), "cm",
				List.of(new InspectedLayout("A-01 Presentación",
						Base64.getEncoder().encodeToString(gzip(paper.getBytes(StandardCharsets.UTF_8)))))));
		given(aiService.inspect(any(), eq(false))).willReturn(base);
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());

		assertThat(svgOf(drawingId)).isEqualTo(drawn);
		mvc.perform(get("/api/drawings/{id}/layouts", drawingId).cookie(session))
			.andExpect(jsonPath("$[0].index").value(0))
			.andExpect(jsonPath("$[0].name").value("A-01 Presentación"));
		assertThat(gunzip(mvc.perform(get("/api/drawings/{id}/layouts/{index}/svg", drawingId, 0).cookie(session))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Encoding", "gzip"))
			.andReturn()
			.getResponse()
			.getContentAsByteArray())).isEqualTo(paper);
		mvc.perform(get("/api/drawings/{id}/layouts/{index}/svg", drawingId, 1).cookie(session))
			.andExpect(status().isNotFound());
		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"unit": "m", "scale": "1:50"}"""))
			.andExpect(status().isOk());
		assertThat(svgOf(drawingId)).contains("viewBox=\"1000 -800 1250 800\"")
			.contains("<g transform=\"scale(0.1)\" fill=\"none\">")
			.contains("<path d=\"M10000 0l12500 0\"/>");
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].entityCount").value(base.entityCount()))
			.andExpect(jsonPath("$[0].detectedUnit").value(base.detectedUnit()))
			.andExpect(jsonPath("$[0].suggestedScale").value(base.suggestedScale()));
		verify(aiService, times(1)).inspect(any(), eq(true));
		verify(aiService, times(0)).inspect(any(), eq(false));
		verify(aiService, times(0)).renderSvg(any(), any());
	}

	private String svgOf(long drawingId) throws Exception {
		return gunzip(mvc.perform(get("/api/drawings/{id}/svg", drawingId).cookie(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsByteArray());
	}

	private static String gunzip(byte[] gzipped) throws IOException {
		try (java.util.zip.GZIPInputStream in = new java.util.zip.GZIPInputStream(
				new java.io.ByteArrayInputStream(gzipped))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	void deliveredProjectsKeepOnlyTheFilesOfTheirLastDrawingSet() throws Exception {
		long first = uploadOne();
		long second = uploadOne();
		long oldDrawing = drawingOf(first);
		given(aiService.renderSvg(any(), eq(null))).willReturn("<svg data-unit=\"m\"/>");
		mvc.perform(get("/api/drawings/{id}/svg", oldDrawing).cookie(session)).andExpect(status().isOk());

		assertThat(retention.apply(Instant.now().plus(Duration.ofDays(100))).removedFiles()).isZero();
		jdbc.update("UPDATE projects SET status = 'DELIVERED' WHERE id = ?", projectId);
		entityManager.clear();
		mvc.perform(post("/api/admin/drawings/retention").with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.removedFiles").value(0));

		assertThat(retention.apply(Instant.now().plus(Duration.ofDays(100))).removedFiles()).isEqualTo(1);
		assertThat(storage.exists(filePath(oldDrawing))).isFalse();
		assertThat(storage.exists(filePath(drawingOf(second)))).isTrue();
		mvc.perform(get("/api/drawings/{id}/svg", oldDrawing).cookie(session)).andExpect(status().isOk());
		mvc.perform(post("/api/drawing-sets/{id}/process", first).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent());
	}

	private String filePath(long drawingId) {
		return jdbc.queryForObject("SELECT file_path FROM drawings WHERE id = ?", String.class, drawingId);
	}

	private long uploadOne() throws Exception {
		String body = mvc.perform(upload(projectId, file("plano.dxf", dxf("UNICO " + System.nanoTime()))))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1").replaceAll("(?s)\\D.*", ""));
	}

	private long drawingOf(long drawingSetId) {
		return jdbc.queryForObject("SELECT id FROM drawings WHERE drawing_set_id = ?", Long.class, drawingSetId);
	}

	private MockMultipartHttpServletRequestBuilder upload(long project, MockMultipartFile... files) {
		MockMultipartHttpServletRequestBuilder request = multipart("/api/projects/{id}/drawing-sets", project);
		for (MockMultipartFile f : files) {
			request.file(f);
		}
		request.with(xsrf()).cookie(session);
		return request;
	}

	private static MockMultipartFile file(String name, byte[] content) {
		return new MockMultipartFile("files", name, "application/octet-stream", content);
	}

	private static Inspection inspection() {
		InspectedView view = new InspectedView(null, "OTHER", null, null, null, OUTLINE, null);
		InspectedSheet sheet = new InspectedSheet(null, null, null, OUTLINE, List.of(view));
		return new Inspection("AC1032", 534, null, "cm", "cm", "ESTIMATED",
				new Extent(List.of(0.0, 0.0), List.of(1250.0, 800.0), 12.5, 8.0), "1:50", List.of(sheet));
	}

	private static byte[] dxf(String label) {
		return ("0\nSECTION\n2\nENTITIES\n0\nTEXT\n1\n" + label + "\n0\nENDSEC\n0\nEOF\n")
			.getBytes(StandardCharsets.UTF_8);
	}

	private static byte[] gzip(byte[] data) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
			gz.write(data);
		}
		return out.toByteArray();
	}

}
