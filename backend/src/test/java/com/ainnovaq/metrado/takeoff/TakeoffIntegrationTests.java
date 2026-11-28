package com.ainnovaq.metrado.takeoff;

import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static com.ainnovaq.metrado.ApiSession.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.startsWith;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.ainnovaq.metrado.shared.aiservice.AiJobCancelledException;
import com.ainnovaq.metrado.shared.aiservice.AiJobFailedException;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient;
import com.ainnovaq.metrado.shared.aiservice.AnalysisHints;
import com.ainnovaq.metrado.takeoff.processing.ProcessingService;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Alternative;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Analysis;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.AnalyzedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ComparedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ComparedPair;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Comparison;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Correction;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Extent;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.FeedbackResult;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedHeight;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedSheet;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.InspectedView;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Inspection;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Measurements;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
@AutoConfigureMockMvc
class TakeoffIntegrationTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ProcessingService processing;

	@Autowired
	AiServiceClient aiService;

	Cookie[] session;

	long clientId;

	long projectId;

	long drawingSetId;

	@BeforeEach
	void setUp() throws Exception {
		session = loginAsAdmin(mvc);
		loadCatalog();
		clientId = jdbc.queryForObject(
				"INSERT INTO clients (name, identity_document) VALUES ('Cliente', ?) RETURNING id", Long.class,
				String.valueOf(10_000_000 + (System.nanoTime() % 89_999_999)));
		projectId = jdbc.queryForObject("""
				INSERT INTO projects (client_id, user_id, name, type, floor_count)
				VALUES (?, (SELECT id FROM users LIMIT 1), 'Vivienda', 'SINGLE_FAMILY', 1) RETURNING id
				""", Long.class, clientId);
		given(aiService.inspect(any(), anyBoolean())).willReturn(inspection());
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(analysis());
		drawingSetId = uploadInspectAndConfirmUnits();
	}

	@AfterEach
	void removeProject() {
		jdbc.update("DELETE FROM projects WHERE id = ?", projectId);
		jdbc.update("DELETE FROM clients WHERE id = ?", clientId);
	}

	@Test
	void processingStoresTheElementsAndCalculatesTheTakeoff() throws Exception {
		long takeoffId = process();

		mvc.perform(get("/api/drawing-sets/{id}/elements", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[0].handles[0]").value("1A"))
			.andExpect(jsonPath("$[0].alternatives[0].elementClass").value("BEAM"));

		assertThat(jdbc.queryForObject("SELECT layer_block_mapping_id FROM detected_elements WHERE id = ?", Long.class,
				elementId("WALL")))
			.isEqualTo(jdbc.queryForObject("SELECT id FROM layer_block_mappings WHERE name = 'MURO'", Long.class));

		mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("PENDING"))
			.andExpect(jsonPath("$.alerts[*].code", hasItem("MISSING_PARAMETER")))
			.andExpect(jsonPath("$.alerts[*].code", hasItem("DOUBTFUL_NOT_REVIEWED")));
	}

	@Test
	void theReasonOfTheAiIsKeptAndShownWithTheElement() throws Exception {
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(new Analysis(1.0, "CONFIRMED", 10, 2,
				0.1, "test",
				List.of(element("WALL", "OK", "1A", rectangle(0, 0, 5, 0.15), 5, "m",
						"Espesor de muro fuera de lo habitual"),
						element("OTHER", "OK", "4A", rectangle(0, 3, 1, 4), 0, null,
								"Está en la lámina IE-01: se metra en arquitectura"),
						element("COLUMN", "DOUBTFUL", "3A", rectangle(6, 0, 6.25, 0.5), 0.125, "m2", " "))));
		process();

		mvc.perform(get("/api/drawing-sets/{id}/elements", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[?(@.handles[0] == '1A')].warning").value("Espesor de muro fuera de lo habitual"))
			.andExpect(jsonPath("$[?(@.handles[0] == '4A')].warning")
				.value("Está en la lámina IE-01: se metra en arquitectura"))
			.andExpect(jsonPath("$[?(@.handles[0] == '3A')].warning").value(hasItem((Object) null)));
		assertThat(jdbc.queryForObject("SELECT ai_warning FROM detected_elements WHERE id = ?", String.class,
				elementId("COLUMN")))
			.isNull();
	}

	@Test
	@EnabledIfSystemProperty(named = "perf", matches = "true")
	void aCorrectionInABigDrawingSetIsSavedQuickly() throws Exception {
		int count = Integer.getInteger("perf.elements", 54_000);
		List<AnalyzedElement> many = new java.util.ArrayList<>();
		String[] classes = { "WALL", "WALL", "WALL", "DOOR", "COLUMN", "DRAIN_PIPE", "OTHER", "OTHER", "OTHER",
				"OTHER" };
		for (int i = 0; i < count; i++) {
			String c = classes[i % classes.length];
			double x = (i % 250) * 1.2;
			double y = (i / 250) * 1.2;
			List<List<Double>> outline = switch (c) {
				case "WALL" -> rectangle(x, y, x + 1, y + 0.15);
				case "DOOR" -> rectangle(x, y, x + 0.9, y + 0.15);
				case "COLUMN" -> rectangle(x, y, x + 0.25, y + 0.5);
				case "DRAIN_PIPE" -> List.of(List.of(x, y), List.of(x + 1, y));
				default -> rectangle(x, y, x + 0.05, y + 0.05);
			};
			double quantity = switch (c) {
				case "COLUMN" -> 0.125;
				case "OTHER" -> 0;
				default -> 1;
			};
			String unit = "COLUMN".equals(c) ? "m2" : "OTHER".equals(c) ? null : "m";
			many.add(element(c, "COLUMN".equals(c) || "OTHER".equals(c) ? "DOUBTFUL" : "OK", "H" + i, outline,
					quantity, unit));
		}
		given(aiService.analyze(any(), eq("m"), anyList(), any()))
			.willReturn(new Analysis(1.0, "CONFIRMED", 10, count, 0.1, "test", many));
		long t0 = System.nanoTime();
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted());
		String status = "RUNNING";
		while ("RUNNING".equals(status)) {
			Thread.sleep(500);
			status = JsonPath.read(mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
				.andReturn()
				.getResponse()
				.getContentAsString(), "$.status");
		}
		assertThat(status).isEqualTo("DONE");
		System.out.printf("PERF procesar %d elementos: %d ms%n", count, (System.nanoTime() - t0) / 1_000_000);
		List<Long> doubtful = jdbc.queryForList("""
				SELECT e.id FROM detected_elements e JOIN drawing_views v ON v.id = e.drawing_view_id
				JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id
				WHERE d.drawing_set_id = ? AND e.element_class = 'COLUMN' ORDER BY e.id LIMIT 5
				""", Long.class, drawingSetId);
		for (Long id : doubtful) {
			long t = System.nanoTime();
			mvc.perform(patch("/api/detected-elements/{id}", id).with(xsrf())
				.cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"confirm\":true}")).andExpect(status().isOk());
			System.out.printf("PERF guardar una correccion: %d ms%n", (System.nanoTime() - t) / 1_000_000);
		}
		List<Long> others = jdbc.queryForList("""
				SELECT e.id FROM detected_elements e JOIN drawing_views v ON v.id = e.drawing_view_id
				JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id
				WHERE d.drawing_set_id = ? AND e.element_class = 'OTHER' ORDER BY e.id LIMIT 10
				""", Long.class, drawingSetId);
		java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(10);
		long parallel = System.nanoTime();
		List<java.util.concurrent.Future<Integer>> answers = new java.util.ArrayList<>();
		for (Long id : others) {
			answers.add(pool.submit(() -> mvc.perform(patch("/api/detected-elements/{id}", id).with(xsrf())
				.cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"OTHER\"}")).andReturn().getResponse().getStatus()));
		}
		for (java.util.concurrent.Future<Integer> answer : answers) {
			assertThat(answer.get(5, TimeUnit.MINUTES)).isEqualTo(200);
		}
		pool.shutdown();
		System.out.printf("PERF 10 correcciones a la vez: %d ms%n", (System.nanoTime() - parallel) / 1_000_000);
		long takeoffId = jdbc.queryForObject("SELECT id FROM takeoffs WHERE drawing_set_id = ?", Long.class,
				drawingSetId);
		for (int k = 0; k < 2; k++) {
			long t = System.nanoTime();
			mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session)).andExpect(status().isOk());
			System.out.printf("PERF hoja del metrado: %d ms%n", (System.nanoTime() - t) / 1_000_000);
		}
	}

	@Test
	void stoppingTheProcessingEndsItAndAllowsANewOne() throws Exception {
		CountDownLatch working = new CountDownLatch(1);
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willAnswer(call -> {
			AnalysisHints hints = call.getArgument(3);
			working.countDown();
			long deadline = System.currentTimeMillis() + 30_000;
			while (!hints.cancelled().getAsBoolean() && System.currentTimeMillis() < deadline) {
				Thread.sleep(20);
			}
			throw new AiJobCancelledException();
		});
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted());
		assertThat(working.await(30, TimeUnit.SECONDS)).isTrue();
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(jsonPath("$.code").value("PROCESSING_IN_PROGRESS"));

		mvc.perform(post("/api/drawing-sets/{id}/process/cancel", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CANCELLED"));

		mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
			.andExpect(jsonPath("$.status").value("CANCELLED"))
			.andExpect(jsonPath("$.errorCode").isEmpty());
		mvc.perform(post("/api/drawing-sets/{id}/process/cancel", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("NOT_PROCESSING"));

		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(analysis());
		process();
		mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
			.andExpect(jsonPath("$.status").value("DONE"));
	}

	@Test
	void whatARestartCutOffIsClosedAtStartup() throws Exception {
		jdbc.update("INSERT INTO processing_jobs (drawing_set_id, status, phase, total_files, processed_files, "
				+ "started_at, only_kept_views, left_out_candidates) "
				+ "VALUES (?, 'RUNNING', 'IDENTIFYING', 1, 0, now(), false, 0)", drawingSetId);
		mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
			.andExpect(jsonPath("$.status").value("RUNNING"));

		processing.closeInterrupted();

		mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
			.andExpect(jsonPath("$.status").value("FAILED"))
			.andExpect(jsonPath("$.errorCode").value("PROCESSING_INTERRUPTED"));
		process();
	}

	@Test
	void aFailureCarriesTheCodeTheScreensExplain() throws Exception {
		given(aiService.analyze(any(), eq("m"), anyList(), any()))
			.willThrow(new AiJobFailedException("AI_JOB_KILLED", "Exit code -9"));
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted());

		String ended = awaitEnd();

		assertThat((String) JsonPath.read(ended, "$.status")).isEqualTo("FAILED");
		assertThat((String) JsonPath.read(ended, "$.errorCode")).isEqualTo("AI_JOB_KILLED");
		assertThat((String) JsonPath.read(ended, "$.errorMessage")).isEqualTo("Exit code -9");
	}

	@Test
	void anErrorInTheProcessingDoesNotLeaveItRunning() throws Exception {
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willThrow(new OutOfMemoryError("Java heap space"));
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted());

		String ended = awaitEnd();

		assertThat((String) JsonPath.read(ended, "$.status")).isEqualTo("FAILED");
		assertThat((String) JsonPath.read(ended, "$.errorCode")).isEqualTo("PROCESSING_FAILED");
	}

	private String awaitEnd() throws Exception {
		long deadline = System.currentTimeMillis() + 30_000;
		while (System.currentTimeMillis() < deadline) {
			String body = mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
				.andReturn()
				.getResponse()
				.getContentAsString();
			if (!"RUNNING".equals(JsonPath.read(body, "$.status"))) {
				return body;
			}
			Thread.sleep(20);
		}
		throw new AssertionError("The processing did not end");
	}

	@Test
	void aHandleRepeatedInOneElementIsStoredOnce() throws Exception {
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(new Analysis(1.0, "CONFIRMED", 10, 1, 0.1,
				"test",
				List.of(new AnalyzedElement("E1", "WALL", 0.95, List.of(), "OK", null, List.of("1A>1B", "1A>1B", "2C"),
						rectangle(0, 0, 5, 0.15), 5, "m", new Measurements(0, 0, 0, 0, 0), "CAPA", null, null, null,
						"hash-1", "muro"))));
		process();

		mvc.perform(get("/api/drawing-sets/{id}/elements", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].handles.length()").value(2))
			.andExpect(jsonPath("$[0].handles", containsInAnyOrder("1A>1B", "2C")));
	}

	@Test
	void anUnknownElementIsNotMeasuredAndBlocksTheApprovalUntilItHasAClass() throws Exception {
		AnalyzedElement unknown = element("UNKNOWN", "UNKNOWN", "5A", rectangle(8, 0, 8.3, 0.3), 0, null,
				"La IA no reconoce este elemento (confianza 30%): clasifícalo");
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(new Analysis(1.0, "CONFIRMED", 10, 2,
				0.1, "test", List.of(element("WALL", "OK", "1A", rectangle(0, 0, 5, 0.15), 5, "m"),
						new AnalyzedElement(unknown.id(), unknown.elementClass(), unknown.confidence(),
								unknown.alternatives(), unknown.reviewStatus(), unknown.warning(), unknown.handles(),
								unknown.outline(), unknown.baseQuantity(), unknown.baseUnit(), unknown.measurements(),
								unknown.sourceLayer(), "bloque raro", null, null, unknown.geometryHash(), null, null,
								"BLOCK:bloque raro"))));
		long takeoffId = process();
		long element = elementId("UNKNOWN");

		mvc.perform(get("/api/drawing-sets/{id}/elements", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.handles[0] == '5A')].reviewStatus").value("UNKNOWN"))
			.andExpect(jsonPath("$[?(@.handles[0] == '5A')].unknownGroup").value("BLOCK:bloque raro"));
		batch("{\"elementIds\":[" + element + "],\"confirm\":true}").andExpect(status().isOk());
		assertThat(JsonPath.<List<String>>read(sheet(takeoffId), "$.alerts[*].code")).contains("UNKNOWN_NOT_CLASSIFIED");

		batch("{\"elementIds\":[" + element + "],\"elementClass\":\"COLUMN\"}").andExpect(status().isOk());
		assertThat(JsonPath.<List<String>>read(sheet(takeoffId), "$.alerts[*].code"))
			.doesNotContain("UNKNOWN_NOT_CLASSIFIED");
	}

	@Test
	void theTypeOfAWallIsProposedWithItsReasonUntilTheArchitectConfirmsIt() throws Exception {
		jdbc.update("""
				UPDATE drawing_views SET view_role = 'PLAN', floor_level = '1' WHERE sheet_id IN (SELECT s.id FROM sheets s
				JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?)""", drawingSetId);
		jdbc.update("""
				UPDATE sheets SET discipline = 'ARCHITECTURE' WHERE drawing_id IN
				(SELECT id FROM drawings WHERE drawing_set_id = ?)""", drawingSetId);
		long takeoffId = process();
		long wall = elementId("WALL");
		long column = elementId("COLUMN");
		long bearing = elementType("WALL_BEARING_STRETCHER");
		long partition = elementType("WALL_PARTITION_STRETCHER");

		mvc.perform(get("/api/drawing-sets/{id}/elements", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == " + wall + ")].elementTypeId", hasItem((int) bearing)))
			.andExpect(jsonPath("$[?(@.id == " + wall + ")].typeProposed", hasItem(true)))
			.andExpect(jsonPath("$[?(@.id == " + wall + ")].typeReason",
					hasItem("Portante: 0.15 m (soga), 5.00 m de largo; un solo piso")))
			.andExpect(jsonPath("$[?(@.id == " + wall + ")].missingData[*]", containsInAnyOrder("HEIGHT", "TYPE")))
			.andExpect(jsonPath("$[?(@.id == " + column + ")].elementTypeId",
					hasItem((int) elementType("COLUMN"))))
			.andExpect(jsonPath("$[?(@.id == " + column + ")].typeProposed", hasItem(false)));
		assertThat(JsonPath.<List<String>>read(sheet(takeoffId),
				"$.sections[*].lines[?(@.measure == 'Muro')].catalogCode"))
			.containsExactly("OE.3.1.1.12");

		batch("{\"elementIds\":[" + wall + "],\"confirmType\":true,\"height\":2.40}").andExpect(status().isOk())
			.andExpect(jsonPath("$[0].missingData").isEmpty())
			.andExpect(jsonPath("$[0].typeProposed").value(false))
			.andExpect(jsonPath("$[0].typeReason").doesNotExist())
			.andExpect(jsonPath("$[0].elementTypeId").value(bearing));
		batch("{\"elementIds\":[" + wall + "],\"elementTypeId\":" + partition + "}").andExpect(status().isOk())
			.andExpect(jsonPath("$[0].elementTypeId").value(partition));
		String sheet = sheet(takeoffId);
		assertThat(JsonPath.<List<String>>read(sheet, "$.sections[*].lines[?(@.measure == 'Muro')].catalogCode"))
			.containsExactly("OE.3.1.3.12");
		assertThat(JsonPath.<List<Integer>>read(sheet, "$.sections[*].lines[?(@.measure == 'Muro')].takeoffRuleId"))
			.containsExactly((int) lineRule("WALL", "Muro"));

		batch("{\"elementIds\":[" + column + "],\"elementTypeId\":" + partition + "}")
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("TYPE_NOT_FOR_CLASS"));
		batch("{\"elementIds\":[" + wall + "],\"elementClass\":\"COLUMN\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$[0].elementTypeId").value(elementType("COLUMN")));
	}

	@Test
	void correctionsAreSimulatedFirstAndKeepTheCalculation() throws Exception {
		long takeoffId = process();
		long column = elementId("COLUMN");
		long wall = elementId("WALL");
		batch("{\"elementIds\":[" + wall + "," + column + "," + elementId("DOOR") + "],\"confirm\":true,\"height\":2.60}")
			.andExpect(status().isOk());
		long plaster = lineRule("COLUMN", "Tarrajeo");
		long formwork = lineRule("COLUMN", "Encofrado");
		double plasterBefore = this.<Number>first(sheet(takeoffId), "$.sections[*].lines[?(@.takeoffRuleId == " + plaster
				+ ")].quantity").doubleValue();
		assertThat(plasterBefore).isPositive();

		correction(post("/api/drawing-sets/{id}/corrections/adjust?preview=true", drawingSetId),
				"{\"elementIds\":[" + column + "],\"takeoffRuleId\":" + plaster + ",\"sides\":[0,1]}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.saved").value(false))
			.andExpect(jsonPath("$.lines[0].before").value(plasterBefore))
			.andExpect(jsonPath("$.lines[0].after").value(closeTo(0.75 * 2.6 * 1.05, 0.0001)));
		assertThat(this.<Number>first(sheet(takeoffId), "$.sections[*].lines[?(@.takeoffRuleId == " + plaster
				+ ")].quantity").doubleValue()).isEqualTo(plasterBefore);
		correction(post("/api/drawing-sets/{id}/corrections/adjust", drawingSetId),
				"{\"elementIds\":[" + column + "],\"takeoffRuleId\":" + plaster + ",\"sides\":[7]}")
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("SIDES_INVALID"));
		correction(post("/api/drawing-sets/{id}/corrections/adjust", drawingSetId),
				"{\"elementIds\":[" + column + "],\"takeoffRuleId\":" + plaster + ",\"sides\":[0,1]}")
			.andExpect(jsonPath("$.saved").value(true));
		String sheet = sheet(takeoffId);
		assertThat(this.<Boolean>first(sheet, "$.sections[*].lines[?(@.takeoffRuleId == " + plaster + ")].corrected"))
			.isTrue();
		assertThat(this.<Number>first(sheet, "$.sections[*].lines[?(@.takeoffRuleId == " + plaster
				+ ")].calculatedQuantity").doubleValue()).isEqualTo(plasterBefore);

		correction(put("/api/drawing-sets/{id}/corrections/removed-rules/{rule}", drawingSetId, formwork),
				"{\"removed\":true}")
			.andExpect(jsonPath("$.lines[0].removed").value(true))
			.andExpect(jsonPath("$.newAlerts[*].message", hasItem(startsWith("Columnas con concreto llevan encofrado"))));
		assertThat(JsonPath.<List<Boolean>>read(sheet(takeoffId),
				"$.sections[*].lines[?(@.takeoffRuleId == " + formwork + ")].removed")).containsExactly(true);
		correction(put("/api/drawing-sets/{id}/corrections/removed-rules/{rule}", drawingSetId, formwork),
				"{\"removed\":false}")
			.andExpect(jsonPath("$.solvedAlerts[*].message", hasItem(startsWith("Columnas con concreto llevan encofrado"))));

		long masonry = lineRule("WALL", "Muro");
		long soga = workItem("OE.3.1.1.12");
		correction(post("/api/drawing-sets/{id}/corrections/support-rows", drawingSetId),
				"{\"takeoffRuleId\":" + masonry + ",\"workItemId\":" + soga
						+ ",\"description\":\"Muro del patio\",\"times\":1,\"length\":3}")
			.andExpect(jsonPath("$.code").value("SUPPORT_MEASURES"));
		correction(post("/api/drawing-sets/{id}/corrections/support-rows", drawingSetId),
				"{\"takeoffRuleId\":" + masonry + ",\"workItemId\":" + soga
						+ ",\"description\":\"Muro del patio\",\"times\":1,\"length\":300,\"height\":2.4}")
			.andExpect(jsonPath("$.code").value("SUPPORT_OUT_OF_RANGE"));
		correction(post("/api/drawing-sets/{id}/corrections/support-rows", drawingSetId),
				"{\"takeoffRuleId\":" + masonry + ",\"workItemId\":" + soga
						+ ",\"description\":\"Descuento grande\",\"times\":20,\"length\":5,\"height\":2.4,\"deduction\":true}")
			.andExpect(jsonPath("$.code").value("DEDUCTION_TOO_LARGE"));
		correction(post("/api/drawing-sets/{id}/corrections/support-rows", drawingSetId),
				"{\"takeoffRuleId\":" + masonry + ",\"workItemId\":" + soga
						+ ",\"description\":\"Muro del patio\",\"times\":2,\"length\":3,\"height\":2.4}")
			.andExpect(jsonPath("$.saved").value(true))
			.andExpect(jsonPath("$.lines[0].after").value(closeTo(
					this.<Number>first(sheet(takeoffId), "$.sections[*].lines[?(@.takeoffRuleId == " + masonry
							+ ")].quantity").doubleValue(), 0.0001)));

		long paint = workItem("OE.3.8.1.11");
		correction(post("/api/drawing-sets/{id}/corrections/added-lines", drawingSetId),
				"{\"workItemId\":" + paint + ",\"formula\":\"LENGTH\",\"elementIds\":[" + column + "]}")
			.andExpect(jsonPath("$.code").value("FORMULA_UNIT_MISMATCH"));
		correction(post("/api/drawing-sets/{id}/corrections/added-lines", drawingSetId),
				"{\"workItemId\":" + paint + ",\"formula\":\"PERIMETER_X_HEIGHT\",\"elementIds\":[" + column + "]}")
			.andExpect(jsonPath("$.saved").value(true))
			.andExpect(jsonPath("$.lines[0].addedTakeoffLineId").isNumber())
			.andExpect(jsonPath("$.lines[0].after").value(closeTo(1.5 * 2.6 * 1.05, 0.0001)));

		mvc.perform(get("/api/drawing-sets/{id}/corrections", drawingSetId).cookie(session))
			.andExpect(jsonPath("$.adjustments[0].sides", contains(0, 1)))
			.andExpect(jsonPath("$.supportRows[0].quantity").value(14.4))
			.andExpect(jsonPath("$.addedLines[0].chapterCode").value("OE.3.8.1"))
			.andExpect(jsonPath("$.removed").isEmpty());
	}

	private ResultActions correction(MockHttpServletRequestBuilder request, String body) throws Exception {
		return mvc.perform(request.with(xsrf()).cookie(session).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private <T> T first(String json, String path) {
		List<T> values = JsonPath.read(json, path);
		return values.get(0);
	}

	private long elementType(String code) {
		return jdbc.queryForObject("SELECT id FROM element_types WHERE code = ?", Long.class, code);
	}

	private long lineRule(String elementClass, String measure) {
		return jdbc.queryForObject("""
				SELECT r.id FROM takeoff_rules r JOIN element_types t ON t.id = r.element_type_id
				WHERE t.element_class = ? AND t.is_default AND r.measure = ?
				""", Long.class, elementClass, measure);
	}

	@Test
	void reviewParametersAndApprove() throws Exception {
		long takeoffId = process();
		long viewId = jdbc.queryForObject("""
				SELECT v.id FROM drawing_views v JOIN sheets s ON s.id = v.sheet_id
				JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?
				""", Long.class, drawingSetId);

		mvc.perform(post("/api/takeoffs/{id}/approve", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("TAKEOFF_HAS_ERRORS"));

		mvc.perform(put("/api/drawing-views/{id}/parameters", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"WALL\",\"height\":2.40}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.updated").value(1));
		setHeight(elementId("DOOR"), "2.10");
		setHeight(elementId("COLUMN"), "2.60");
		mvc.perform(patch("/api/detected-elements/{id}", elementId("COLUMN")).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"confirm\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reviewed").value(true));

		mvc.perform(get("/api/drawing-sets/{id}/takeoff", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.alerts").isEmpty())
			.andExpect(jsonPath("$.sections[?(@.discipline == 'ARCHITECTURE')].lines[?(@.measure == 'Muro')].quantity")
				.value(10.6155))
			.andExpect(jsonPath("$.sections[?(@.discipline == 'STRUCTURES')].lines[?(@.measure == 'Concreto')].quantity")
				.value(0.3413));

		given(aiService.feedback(any(), any(), anyList(), anyList(), anyString()))
			.willReturn(new FeedbackResult(1, List.of()));
		mvc.perform(post("/api/takeoffs/{id}/approve", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("APPROVED"))
			.andExpect(jsonPath("$.approvedAt").isNotEmpty());

		verify(aiService, timeout(5000)).feedback(any(), eq("m"), anyList(),
				eq(List.of(new Correction(List.of("3A"), "COLUMN", "COLUMN"))), anyString());

		setHeightExpecting(elementId("DOOR"), "2.00").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("TAKEOFF_APPROVED"));
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("TAKEOFF_APPROVED"));
	}

	@Test
	void rulesOfTheRneAreAlertsAndAnErrorBlocksTheApproval() throws Exception {
		long takeoffId = process();
		long viewId = jdbc.queryForObject("""
				SELECT v.id FROM drawing_views v JOIN sheets s ON s.id = v.sheet_id
				JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?
				""", Long.class, drawingSetId);
		mvc.perform(put("/api/drawing-views/{id}/parameters", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"WALL\",\"height\":2.20}"))
			.andExpect(status().isOk());
		setHeight(elementId("DOOR"), "2.10");
		setHeight(elementId("COLUMN"), "2.60");
		mvc.perform(patch("/api/detected-elements/{id}", elementId("COLUMN")).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"confirm\":true}"))
			.andExpect(status().isOk());

		long ruleId = jdbc.queryForObject("""
				SELECT id FROM validation_rules WHERE applicable_element = 'WALL' AND evaluated_field = 'ELEMENT_HEIGHT'
				""", Long.class);
		mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session))
			.andExpect(jsonPath("$.alerts.length()").value(1))
			.andExpect(jsonPath("$.alerts[0].code").value("VALIDATION_RULE"))
			.andExpect(jsonPath("$.alerts[0].level").value("WARNING"))
			.andExpect(jsonPath("$.alerts[0].validationRuleId").value(ruleId))
			.andExpect(jsonPath("$.alerts[0].elementId").value(elementId("WALL")))
			.andExpect(jsonPath("$.alerts[0].message").value(containsString("A.020 art. 9.1")));

		jdbc.update("UPDATE validation_rules SET alert_level = 'ERROR' WHERE id = ?", ruleId);
		try {
			mvc.perform(post("/api/takeoffs/{id}/approve", takeoffId).with(xsrf()).cookie(session))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("TAKEOFF_HAS_ERRORS"));
		}
		finally {
			jdbc.update("UPDATE validation_rules SET alert_level = 'WARNING' WHERE id = ?", ruleId);
		}
		mvc.perform(post("/api/takeoffs/{id}/approve", takeoffId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
	}

	@Test
	void aNewVersionKeepsTheReviewOfTheUnchangedElementsAndListsTheChanges() throws Exception {
		process();
		long viewId = jdbc.queryForObject("""
				SELECT v.id FROM drawing_views v JOIN sheets s ON s.id = v.sheet_id
				JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?
				""", Long.class, drawingSetId);
		mvc.perform(put("/api/drawing-views/{id}/parameters", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"WALL\",\"height\":2.40}"))
			.andExpect(status().isOk());
		setHeight(elementId("DOOR"), "2.10");
		setHeight(elementId("COLUMN"), "2.60");
		mvc.perform(patch("/api/detected-elements/{id}", elementId("DOOR")).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"WINDOW\"}"))
			.andExpect(status().isOk());

		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(new Analysis(1.0, "CONFIRMED", 10, 3, 0.1,
				"test", List.of(element("WALL", "OK", "1A", rectangle(0, 0, 5, 0.15), 5, "m"),
						element("DOOR", "OK", "2A", rectangle(2, 0, 2.9, 0.15), 0.9, "m"),
						element("WALL", "OK", "5A", rectangle(0, 2, 4, 2.15), 4, "m"))));
		given(aiService.compare(anyList(), anyList()))
			.willAnswer(call -> pairByHandles(call.getArgument(0), call.getArgument(1)));
		drawingSetId = uploadInspectAndConfirmUnits();
		long takeoffId = process();
		verify(aiService).compare(org.mockito.ArgumentMatchers.argThat(previous -> previous.stream()
			.anyMatch(e -> e.outline().equals(List.of(List.of(0.0, 0.0), List.of(5.0, 0.0), List.of(5.0, 0.15),
					List.of(0.0, 0.15))))), anyList());

		assertThat(jdbc.queryForObject("""
				SELECT p.height FROM element_parameters p JOIN detected_elements e ON e.id = p.detected_element_id
				JOIN detected_element_handles h ON h.detected_element_id = e.id
				WHERE h.handle = '1A' AND e.drawing_view_id IN (SELECT v.id FROM drawing_views v
				JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?)
				""", BigDecimal.class, drawingSetId)).isEqualByComparingTo("2.40");
		assertThat(jdbc.queryForMap("""
				SELECT e.element_class, e.corrected, e.change_status FROM detected_elements e
				JOIN detected_element_handles h ON h.detected_element_id = e.id
				WHERE h.handle = '2A' AND e.drawing_view_id IN (SELECT v.id FROM drawing_views v
				JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?)
				""", drawingSetId)).containsEntry("element_class", "WINDOW")
			.containsEntry("corrected", true)
			.containsEntry("change_status", "UNCHANGED");
		mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session))
			.andExpect(jsonPath("$.alerts[?(@.code == 'MISSING_PARAMETER')]", hasSize(1)));

		mvc.perform(get("/api/drawing-sets/{id}/changes", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.previousVersion").value(1))
			.andExpect(jsonPath("$.unchanged").value(2))
			.andExpect(jsonPath("$.added").value(1))
			.andExpect(jsonPath("$.removed").value(1))
			.andExpect(jsonPath("$.elements[?(@.change == 'REMOVED')].elementClass").value("COLUMN"))
			.andExpect(jsonPath("$.elements[?(@.change == 'NEW')].handles").value("5A"))
			.andExpect(jsonPath("$.lines[?(@.measure == 'Concreto')].previousQuantity").value(0.3413))
			.andExpect(jsonPath("$.lines[?(@.measure == 'Concreto')].difference").value(-0.3413));
	}

	private static Comparison pairByHandles(List<ComparedElement> previous, List<ComparedElement> current) {
		List<ComparedPair> pairs = new java.util.ArrayList<>();
		java.util.Set<String> used = new java.util.HashSet<>();
		for (ComparedElement e : current) {
			ComparedElement before = previous.stream().filter(p -> p.handles().equals(e.handles())).findFirst().orElse(null);
			if (before == null) {
				pairs.add(new ComparedPair(null, e.id(), "NEW", null));
			}
			else {
				used.add(before.id());
				pairs.add(new ComparedPair(before.id(), e.id(),
						before.geometryHash().equals(e.geometryHash()) ? "UNCHANGED" : "MODIFIED", "HANDLES"));
			}
		}
		return new Comparison(pairs, previous.stream().map(ComparedElement::id).filter(id -> !used.contains(id)).toList());
	}

	@Test
	void workItemCanBeChangedForALineAndOnlyWithinItsGroup() throws Exception {
		long takeoffId = process();
		long kingKongHeader = workItem("OE.3.1.1.11");

		mvc.perform(put("/api/takeoff-items/{id}/work-item", lineId(takeoffId, "Muro")).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"workItemId\":" + kingKongHeader + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sections[*].lines[?(@.measure == 'Muro')].catalogCode").value("OE.3.1.1.11"));

		mvc.perform(put("/api/takeoff-items/{id}/work-item", lineId(takeoffId, "Tarrajeo")).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"workItemId\":" + workItem("OE.2.3.7.36") + "}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("WORK_ITEM_NOT_IN_GROUP"));
	}

	@Test
	void manyElementsAreCorrectedTogetherWithOneRecalculation() throws Exception {
		long takeoffId = process();
		long wall = elementId("WALL");
		long door = elementId("DOOR");
		long column = elementId("COLUMN");

		batch("{\"elementIds\":[" + wall + "," + door + "," + column + "],\"confirm\":true,\"height\":2.60}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[*].reviewed", everyItem(is(true))))
			.andExpect(jsonPath("$[0].parameters.height").value(2.6));
		String sheet = sheet(takeoffId);
		assertThat(JsonPath.<List<String>>read(sheet, "$.alerts[*].code")).doesNotContain("MISSING_PARAMETER",
				"DOUBTFUL_NOT_REVIEWED");

		long wallRule = lineRule("WALL", "Muro");
		batch("{\"elementIds\":[" + wall + "," + column + "],\"elementClass\":\"WALL\",\"takeoffRuleId\":" + wallRule
				+ ",\"workItemId\":" + workItem("OE.3.1.1.11") + ",\"thickness\":0.25}")
			.andExpect(status().isOk());
		batch("{\"elementIds\":[" + wall + "," + door + "],\"takeoffRuleId\":" + wallRule + ",\"workItemId\":"
				+ workItem("OE.3.1.1.12") + ",\"height\":3.00}")
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("RULE_NOT_FOR_CLASS"));
		assertThat(jdbc.queryForObject("SELECT height FROM element_parameters WHERE detected_element_id = ?",
				BigDecimal.class, wall))
			.isEqualByComparingTo("2.60");
		assertThat(JsonPath.<List<String>>read(sheet(takeoffId),
				"$.sections[*].lines[?(@.measure == 'Muro')].catalogCode"))
			.containsExactly("OE.3.1.1.11");

		batch("{\"elementIds\":[" + wall + ",-1],\"confirm\":true}").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("ELEMENT_NOT_IN_DRAWING_SET"));
		batch("{\"elementIds\":[" + wall + "]}").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("NOTHING_TO_CHANGE"));
	}

	@Test
	void theShapeCanBeChangedAndTakenBackToTheOneOfTheAi() throws Exception {
		process();
		long column = elementId("COLUMN");
		long wall = elementId("WALL");

		outline(column, "[[6,0],[6.30,0],[6.30,0.5],[6,0.5]]").andExpect(status().isOk())
			.andExpect(jsonPath("$.baseQuantity").value(0.15))
			.andExpect(jsonPath("$.reviewed").value(true))
			.andExpect(jsonPath("$.outline[1][0]").value(6.3))
			.andExpect(jsonPath("$.proposedOutline[1][0]").value(6.25));
		outline(column, "[[6,0],[6.40,0],[6.40,0.5],[6,0.5]]").andExpect(status().isOk())
			.andExpect(jsonPath("$.baseQuantity").value(0.2))
			.andExpect(jsonPath("$.proposedOutline[1][0]").value(6.25));
		outline(wall, "[[0,0],[4,0],[4,0.15],[0,0.15]]").andExpect(status().isOk())
			.andExpect(jsonPath("$.baseQuantity").value(4.0));

		mvc.perform(delete("/api/detected-elements/{id}/outline", column).with(xsrf()).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.outline[1][0]").value(6.25))
			.andExpect(jsonPath("$.baseQuantity").value(0.125))
			.andExpect(jsonPath("$.proposedOutline.length()").value(0));
		mvc.perform(delete("/api/detected-elements/{id}/outline", column).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("OUTLINE_NOT_CHANGED"));

		outline(column, "[[6,0],[6.30,0]]").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_OUTLINE"));

		outline(column, "[[6,0],[6.30,0],[6.30,0.5],[6,0.5]]").andExpect(status().isOk());
		setHeight(wall, "2.40");
		setHeight(elementId("DOOR"), "2.10");
		setHeight(column, "2.60");
		given(aiService.feedback(any(), any(), anyList(), anyList(), anyString()))
			.willReturn(new FeedbackResult(2, List.of(), 2));
		mvc.perform(post("/api/takeoffs/{id}/approve", takeoffId(drawingSetId)).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
		verify(aiService, timeout(5000)).feedback(any(), eq("m"), anyList(),
				argThat(corrections -> corrections.stream()
					.anyMatch(c -> c.handles().equals(List.of("3A")) && c.outline().get(1).get(0) == 6.3
							&& c.proposedOutline().get(1).get(0) == 6.25)),
				anyString());
	}

	private long takeoffId(long setId) {
		return jdbc.queryForObject("SELECT id FROM takeoffs WHERE drawing_set_id = ? ORDER BY version DESC LIMIT 1",
				Long.class, setId);
	}

	private ResultActions outline(long elementId, String points) throws Exception {
		return mvc.perform(put("/api/detected-elements/{id}/outline", elementId).with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"outline\":" + points + "}"));
	}

	private ResultActions batch(String body) throws Exception {
		return mvc.perform(post("/api/drawing-sets/{id}/elements/batch", drawingSetId).with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	@Test
	void everyLineLeadsToItsElementsAndHandles() throws Exception {
		long takeoffId = process();

		List<Number> doorLine = JsonPath.read(sheet(takeoffId),
				"$.sections[*].lines[?(@.measure == 'Puerta')].elementIds[*]");
		assertThat(doorLine).extracting(Number::longValue).containsExactly(elementId("DOOR"));

		mvc.perform(get("/api/takeoff-items/{id}/elements", lineId(takeoffId, "Puerta")).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].elementClass").value("DOOR"))
			.andExpect(jsonPath("$[0].handles[0]").value("2A"));
	}

	@Test
	void aMeasureWithoutWorkItemIsChosenFromItsPendingRow() throws Exception {
		jdbc.update("UPDATE work_items SET active = false WHERE catalog_code = 'OE.3.7.1.11'");
		jdbc.update("""
				INSERT INTO work_items (item_group_id, internal_code, catalog_code, name, unit)
				VALUES ((SELECT id FROM item_groups WHERE code = 'TEST'), 'T-OE.3.7.1.19', 'OE.3.7.1.19', 'PUERTA DE PRUEBA', 'M2')
				ON CONFLICT (internal_code) DO UPDATE SET active = true
				""");
		try {
			long takeoffId = process();
			setHeight(elementId("DOOR"), "2.10");
			String sheet = sheet(takeoffId);
			List<Number> ruleIds = JsonPath.read(sheet, "$.pendingLines[?(@.elementClass == 'DOOR')].takeoffRuleId");
			assertThat(ruleIds).hasSize(1);
			List<List<Number>> ids = JsonPath.read(sheet, "$.pendingLines[?(@.elementClass == 'DOOR')].elementIds");
			assertThat(ids.get(0)).hasSize(1);
			assertThat((List<String>) JsonPath.read(sheet, "$.alerts[?(@.code == 'MISSING_WORK_ITEM')].code")).hasSize(1);

			mvc.perform(post("/api/drawing-sets/{id}/elements/batch", drawingSetId).with(xsrf())
				.cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementIds\":[" + ids.get(0).get(0) + "],\"takeoffRuleId\":" + ruleIds.get(0)
						+ ",\"workItemId\":" + workItem("OE.3.7.1.19") + "}"))
				.andExpect(status().isOk());
			String after = sheet(takeoffId);
			assertThat((List<?>) JsonPath.read(after, "$.pendingLines")).isEmpty();
			assertThat((List<String>) JsonPath.read(after, "$.alerts[?(@.code == 'MISSING_WORK_ITEM')].code")).isEmpty();
			assertThat((List<String>) JsonPath.read(after, "$.sections[*].lines[*].catalogCode")).contains("OE.3.7.1.19");
		}
		finally {
			jdbc.update("UPDATE work_items SET active = true WHERE catalog_code = 'OE.3.7.1.11'");
			jdbc.update("UPDATE work_items SET active = false WHERE catalog_code = 'OE.3.7.1.19'");
		}
	}

	@Test
	void theHeightsOfTheSectionsOfStepThreeAreKeptWhenProcessing() throws Exception {
		Analysis base = analysis();
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(new Analysis(base.unitFactor(),
				base.unitSource(), base.entityCount(), base.candidateCount(), base.seconds(), base.modelVersion(),
				base.elements(), base.views(), 0, List.of(new InspectedHeight("COLUMN", "HEIGHT", 2.8, "1", null,
						"Corte A-A", "Niveles +0.15 y +2.95"))));
		process();
		assertThat(jdbc.queryForList("""
				SELECT h.value FROM height_suggestions h JOIN drawings d ON d.id = h.drawing_id
				WHERE d.drawing_set_id = ? AND h.element_class = 'COLUMN' AND h.view_title = 'Corte A-A'
				""", BigDecimal.class, drawingSetId)).singleElement()
			.satisfies(v -> assertThat(v).isEqualByComparingTo("2.8"));
	}

	@Test
	void aCorrectionKeepsTheLinesAndATypicalPlanCountsEachFloor() throws Exception {
		long takeoffId = process();
		setHeight(elementId("WALL"), "2.60");
		setHeight(elementId("DOOR"), "2.10");
		List<Long> before = jdbc.queryForList("SELECT id FROM takeoff_items WHERE takeoff_id = ? ORDER BY id",
				Long.class, takeoffId);
		long wallLine = lineId(takeoffId, "Muro");
		List<Number> quantities = JsonPath.read(sheet(takeoffId),
				"$.sections[*].lines[?(@.id == " + wallLine + ")].quantity");
		double once = quantities.get(0).doubleValue();
		assertThat(once).isGreaterThan(0);

		setHeight(elementId("DOOR"), "2.10");
		assertThat(jdbc.queryForList("SELECT id FROM takeoff_items WHERE takeoff_id = ? ORDER BY id", Long.class,
				takeoffId)).isEqualTo(before);

		jdbc.update("""
				UPDATE drawing_views SET floor_level = '1', floor_level_to = '3' WHERE id IN (
				SELECT v.id FROM drawing_views v JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id
				WHERE d.drawing_set_id = ?)""", drawingSetId);
		setHeight(elementId("WALL"), "2.60");
		List<Number> thrice = JsonPath.read(sheet(takeoffId),
				"$.sections[*].lines[?(@.id == " + wallLine + ")].quantity");
		assertThat(thrice.get(0).doubleValue()).isCloseTo(3 * once, within(1e-3));
	}

	@Test
	void everyElementOfALineShowsWhatItAdds() throws Exception {
		long takeoffId = process();
		setHeight(elementId("WALL"), "2.60");
		setHeight(elementId("DOOR"), "2.10");

		String elements = mvc.perform(get("/api/takeoff-items/{id}/elements", lineId(takeoffId, "Muro")).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].elementClass").value("WALL"))
			.andExpect(jsonPath("$[0].contribution.formula").value("WALL_AREA"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(number(elements, "$[0].contribution.length")).isCloseTo(5.0, within(1e-9));
		assertThat(number(elements, "$[0].contribution.height")).isCloseTo(2.6, within(1e-9));
		assertThat(number(elements, "$[0].contribution.openings")).isCloseTo(-1.89, within(1e-9));
		assertThat(number(elements, "$[0].contribution.quantity")).isCloseTo(11.11, within(1e-9));
	}

	private static double number(String json, String path) {
		return ((Number) JsonPath.read(json, path)).doubleValue();
	}

	@Test
	void correctingTheClassMovesTheElementToAnotherRule() throws Exception {
		long takeoffId = process();

		mvc.perform(patch("/api/detected-elements/{id}", elementId("COLUMN")).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"OTHER\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.elementClass").value("OTHER"))
			.andExpect(jsonPath("$.proposedClass").value("COLUMN"));

		assertThat((List<?>) JsonPath.read(sheet(takeoffId), "$.sections[*].lines[?(@.elementClass == 'COLUMN')]"))
			.isEmpty();
	}

	@Test
	void processingNeedsConfirmedUnits() throws Exception {
		jdbc.update("UPDATE drawings SET unit = NULL WHERE drawing_set_id = ?", drawingSetId);

		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("UNITS_NOT_CONFIRMED"));
	}

	@Test
	void aiServiceFailureIsReportedInTheStatus() throws Exception {
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willThrow(new IllegalStateException("ai-service down"));

		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted());
		String status = waitForProcessing();

		assertThat((String) JsonPath.read(status, "$.status")).isEqualTo("FAILED");
		assertThat((String) JsonPath.read(status, "$.errorMessage")).isEqualTo("ai-service down");
	}

	@Test
	void heightsReadInTheDrawingsAreOfferedByViewAndClassUntilTheArchitectAcceptsThem() throws Exception {
		List<List<Double>> outline = List.of(List.of(0.0, 0.0), List.of(10.0, 0.0), List.of(10.0, 5.0));
		given(aiService.inspect(any(), anyBoolean())).willReturn(new Inspection("AC1032", 10, "m", "m", "m", "DECLARED",
				new Extent(List.of(0.0, 0.0), List.of(10.0, 5.0), 10, 5), "1:50",
				List.of(new InspectedSheet("A-01", "ARQUITECTURA", "ARCHITECTURE", outline,
						List.of(new InspectedView("PLANTA PRIMER PISO", "PLAN", null, "1", "1:50", outline, 0.99)))),
				List.of(new InspectedHeight("COLUMN", "HEIGHT", 2.8, "1", "A-03", "CORTE A-A", "Niveles +0.15 y +2.95"),
						new InspectedHeight("COLUMN", "HEIGHT", 2.7, "2", "A-03", "CORTE A-A", "Niveles +2.95 y +5.65"),
						new InspectedHeight("WALL", "HEIGHT", 2.6, null, "A-03", "CORTE A-A", "Altura libre 2.60"),
						new InspectedHeight("DOOR", "HEIGHT", 2.1, null, "A-01", "CUADRO DE VANOS", "ALTO 2.10 de P-1"))));
		drawingSetId = uploadInspectAndConfirmUnits();

		mvc.perform(get("/api/drawing-sets/{id}/height-suggestions", drawingSetId).cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].elementClass", org.hamcrest.Matchers.contains("COLUMN", "DOOR", "WALL")))
			.andExpect(jsonPath("$[0].height").value(2.8))
			.andExpect(jsonPath("$[0].elements").value(0))
			.andExpect(jsonPath("$[0].source").value("CORTE A-A (A-03): Niveles +0.15 y +2.95"));

		process();
		String body = mvc.perform(get("/api/drawing-sets/{id}/height-suggestions", drawingSetId).cookie(session))
			.andExpect(jsonPath("$[?(@.elementClass == 'WALL')].elementsWithoutHeight", hasItem(1)))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		long viewId = ((Number) JsonPath.read(body, "$[0].drawingViewId")).longValue();

		mvc.perform(put("/api/drawing-views/{id}/parameters", viewId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"elementClass\":\"WALL\",\"height\":2.6}"))
			.andExpect(jsonPath("$.updated").value(1));
		mvc.perform(get("/api/drawing-sets/{id}/height-suggestions", drawingSetId).cookie(session))
			.andExpect(jsonPath("$[?(@.elementClass == 'WALL')].elementsWithoutHeight", hasItem(0)))
			.andExpect(jsonPath("$[?(@.elementClass == 'COLUMN')].elementsWithoutHeight", hasItem(1)));
	}

	@Test
	void processingSendsTheSheetsAndViewsTheArchitectLeft() throws Exception {
		long drawingId = jdbc.queryForObject("SELECT id FROM drawings WHERE drawing_set_id = ?", Long.class,
				drawingSetId);
		addSheet(drawingId);

		process();

		verify(aiService).analyze(any(), eq("m"), anyList(), argThat(h -> h.layout().size() == 2
				&& h.layout().get(1).code().equals("A-02")
				&& h.layout().get(1).views().get(0).outline().get(2).equals(List.of(30.0, 8.0))));
	}

	@Test
	void byDefaultTheWholeDrawingIsProcessed() throws Exception {
		process();

		verify(aiService).analyze(any(), eq("m"), anyList(), argThat(h -> !h.onlyKeptViews()));
		mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
			.andExpect(jsonPath("$.onlyKeptViews").value(false))
			.andExpect(jsonPath("$.leftOutCandidates").value(0));
	}

	@Test
	void theOptionSendsOnlyTheViewsKeptAndCountsWhatWasLeftOut() throws Exception {
		long drawingId = jdbc.queryForObject("SELECT id FROM drawings WHERE drawing_set_id = ?", Long.class,
				drawingSetId);
		jdbc.update("""
				INSERT INTO drawing_inspection_disciplines (drawing_id, discipline) VALUES (?, 'ELECTRICAL')""",
				drawingId);
		Analysis base = analysis();
		given(aiService.analyze(any(), eq("m"), anyList(), any())).willReturn(new Analysis(base.unitFactor(),
				base.unitSource(), base.entityCount(), base.candidateCount(), base.seconds(), base.modelVersion(),
				base.elements(), base.views(), 7));

		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"onlyKeptViews\":true}"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.onlyKeptViews").value(true));
		String finished = waitForProcessing();

		assertThat((String) JsonPath.read(finished, "$.status")).isEqualTo("DONE");
		assertThat((Boolean) JsonPath.read(finished, "$.onlyKeptViews")).isTrue();
		assertThat((Integer) JsonPath.read(finished, "$.leftOutCandidates")).isEqualTo(7);
		verify(aiService).analyze(any(), eq("m"), anyList(),
				argThat(h -> h.onlyKeptViews() && h.disciplines().contains("ELECTRICAL")));
	}

	@Test
	void removingAViewWithProcessedElementsNeedsConfirmationAndRecalculates() throws Exception {
		long takeoffId = process();
		long view = jdbc.queryForObject("SELECT drawing_view_id FROM detected_elements LIMIT 1", Long.class);
		long drawingId = jdbc.queryForObject("SELECT id FROM drawings WHERE drawing_set_id = ?", Long.class,
				drawingSetId);
		addSheet(drawingId);
		mvc.perform(get("/api/drawing-sets/{id}/sheets", drawingSetId).cookie(session))
			.andExpect(jsonPath("$[0].sheets[0].views[0].elementCount").value(3))
			.andExpect(jsonPath("$[0].sheets[1].views[0].elementCount").value(0));

		mvc.perform(delete("/api/drawing-views/{id}", view).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("VIEW_HAS_ELEMENTS"));
		mvc.perform(delete("/api/drawing-views/{id}", view).param("withElements", "true").with(xsrf())
				.cookie(session))
			.andExpect(status().isNoContent());

		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM detected_elements e JOIN drawing_views v ON v.id = e.drawing_view_id
				JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id WHERE d.drawing_set_id = ?""",
				Long.class, drawingSetId)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM takeoff_items WHERE takeoff_id = ?", Long.class,
				takeoffId)).isZero();
	}

	private void addSheet(long drawingId) throws Exception {
		mvc.perform(post("/api/drawings/{id}/sheets", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"A-02\",\"outline\":[[20,0],[30,0],[30,8],[20,8]]}"))
			.andExpect(status().isCreated());
	}

	private long process() throws Exception {
		mvc.perform(post("/api/drawing-sets/{id}/process", drawingSetId).with(xsrf()).cookie(session))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.status").value("RUNNING"))
			.andExpect(jsonPath("$.phase").value("READING"));
		String status = waitForProcessing();
		assertThat((String) JsonPath.read(status, "$.status")).isEqualTo("DONE");
		assertThat((String) JsonPath.read(status, "$.phase")).isEqualTo("CALCULATING");
		assertThat((Integer) JsonPath.read(status, "$.processedFiles")).isEqualTo(1);
		return ((Number) JsonPath.read(status, "$.takeoffId")).longValue();
	}

	private String waitForProcessing() throws Exception {
		for (int i = 0; i < 100; i++) {
			String status = mvc.perform(get("/api/drawing-sets/{id}/process/status", drawingSetId).cookie(session))
				.andReturn()
				.getResponse()
				.getContentAsString();
			if (!"RUNNING".equals(JsonPath.read(status, "$.status"))) {
				return status;
			}
			Thread.sleep(100);
		}
		throw new AssertionError("Processing did not finish");
	}

	private long uploadInspectAndConfirmUnits() throws Exception {
		MockMultipartFile file = new MockMultipartFile("files", "planta.dxf", "application/octet-stream",
				("0\nSECTION\n2\nENTITIES\n0\nENDSEC\n0\nEOF\n" + System.nanoTime()).getBytes(StandardCharsets.UTF_8));
		String body = mvc.perform(multipart("/api/projects/{id}/drawing-sets", projectId).file(file)
				.with(xsrf())
				.cookie(session))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		long setId = ((Number) JsonPath.read(body, "$.id")).longValue();
		long drawingId = ((Number) JsonPath.read(body, "$.drawings[0].id")).longValue();
		mvc.perform(post("/api/drawing-sets/{id}/inspect", setId).with(xsrf()).cookie(session))
			.andExpect(status().isOk());
		mvc.perform(put("/api/drawings/{id}/units", drawingId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"unit\":\"m\",\"scale\":\"1:50\"}"))
			.andExpect(status().isOk());
		return setId;
	}

	private void setHeight(long elementId, String height) throws Exception {
		setHeightExpecting(elementId, height).andExpect(status().isOk());
	}

	private ResultActions setHeightExpecting(long elementId, String height) throws Exception {
		return mvc.perform(put("/api/detected-elements/{id}/parameters", elementId).with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"height\":" + height + "}"));
	}

	private long elementId(String elementClass) {
		return jdbc.queryForObject("""
				SELECT e.id FROM detected_elements e JOIN drawing_views v ON v.id = e.drawing_view_id
				JOIN sheets s ON s.id = v.sheet_id JOIN drawings d ON d.id = s.drawing_id
				WHERE d.drawing_set_id = ? AND e.proposed_class = ?
				""", Long.class, drawingSetId, elementClass);
	}

	private String sheet(long takeoffId) throws Exception {
		return mvc.perform(get("/api/takeoffs/{id}", takeoffId).cookie(session))
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private long lineId(long takeoffId, String measure) throws Exception {
		List<Number> ids = JsonPath.read(sheet(takeoffId), "$.sections[*].lines[?(@.measure == '" + measure + "')].id");
		return ids.get(0).longValue();
	}

	private long workItem(String catalogCode) {
		return jdbc.queryForObject("SELECT id FROM work_items WHERE catalog_code = ?", Long.class, catalogCode);
	}

	private void loadCatalog() {
		jdbc.update("""
				INSERT INTO item_groups (code, name) VALUES ('TEST', 'Partidas de prueba')
				ON CONFLICT (code) DO NOTHING
				""");
		String[][] items = { { "OE.2.3.7.36", "CONCRETO F'C 210 COLUMNA", "M3" },
				{ "OE.2.3.7.81", "ENCOFRADO COLUMNA", "M2" }, { "OE.3.2.5.11", "TARRAJEO COLUMNAS", "M2" },
				{ "OE.3.1.1.12", "MURO KK DE SOGA", "M2" }, { "OE.3.1.1.11", "MURO KK DE CABEZA", "M2" },
				{ "OE.3.1.3.12", "MURO PANDERETA DE SOGA", "M2" }, { "OE.3.8.1.11", "PINTURA DE COLUMNAS", "M2" },
				{ "OE.3.2.2.11", "TARRAJEO MUROS INTERIORES", "M2" }, { "OE.3.7.1.11", "PUERTA CONTRAPLACADA", "M2" },
				{ "OE.2.3.81.01", "ACERO FY=4,200 KG/CM2", "KG" } };
		for (String[] item : items) {
			jdbc.update("""
					INSERT INTO work_items (item_group_id, internal_code, catalog_code, name, unit)
					VALUES ((SELECT id FROM item_groups WHERE code = 'TEST'), ?, ?, ?, ?)
					ON CONFLICT (internal_code) DO NOTHING
					""", "T-" + item[0], item[0], item[1], item[2]);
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
		return new Analysis(1.0, "CONFIRMED", 10, 4, 0.1, "test", List.of(
				element("WALL", "OK", "1A", rectangle(0, 0, 5, 0.15), 5, "m"),
				element("DOOR", "OK", "2A", rectangle(2, 0, 2.9, 0.15), 0.9, "m"),
				element("COLUMN", "DOUBTFUL", "3A", rectangle(6, 0, 6.25, 0.5), 0.125, "m2"),
				element("OTHER", "OK", "4A", rectangle(0, 3, 1, 4), 0, null)));
	}

	private static AnalyzedElement element(String elementClass, String status, String handle,
			List<List<Double>> outline, double baseQuantity, String baseUnit) {
		return element(elementClass, status, handle, outline, baseQuantity, baseUnit, null);
	}

	private static AnalyzedElement element(String elementClass, String status, String handle,
			List<List<Double>> outline, double baseQuantity, String baseUnit, String warning) {
		return new AnalyzedElement("E" + handle, elementClass, "OK".equals(status) ? 0.95 : 0.4,
				List.of(new Alternative("BEAM", 0.03), new Alternative("OTHER", 0.02)), status, warning, List.of(handle),
				outline, baseQuantity, baseUnit, new Measurements(0, 0, 0, 0, 0), "CAPA", null, null, null,
				"hash-" + handle, "WALL".equals(elementClass) ? "muro" : null);
	}

	private static List<List<Double>> rectangle(double x0, double y0, double x1, double y1) {
		return List.of(List.of(x0, y0), List.of(x1, y0), List.of(x1, y1), List.of(x0, y1));
	}

}
