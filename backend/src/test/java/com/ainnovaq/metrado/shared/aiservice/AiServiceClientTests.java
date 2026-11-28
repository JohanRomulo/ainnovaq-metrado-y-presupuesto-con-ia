package com.ainnovaq.metrado.shared.aiservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;

class AiServiceClientTests {

	static final String INSPECTION = """
			{"dxfVersion": "AC1032", "entityCount": 534, "declaredUnit": "m", "detectedUnit": "m",
			 "estimatedUnit": "m", "unitSource": "DECLARED",
			 "extent": {"min": [0.0, 0.0], "max": [12.5, 8.0], "widthM": 12.5, "heightM": 8.0},
			 "suggestedScale": "1:50",
			 "sheets": [{"code": null, "name": null, "discipline": null,
			             "outline": [[0.0, 0.0], [12.5, 0.0], [12.5, 8.0], [0.0, 8.0]],
			             "views": [{"title": null, "role": "OTHER", "discipline": null, "floorLevel": null, "scale": null,
			                        "outline": [[0.0, 0.0], [12.5, 8.0]], "confidence": null}]}]}
			""";

	@TempDir
	Path tmp;

	MockRestServiceServer server;

	AiServiceClient client;

	Path drawing;

	@BeforeEach
	void setUp() throws IOException {
		RestClient.Builder builder = RestClient.builder().baseUrl("http://ai-service");
		server = MockRestServiceServer.bindTo(builder).build();
		client = new AiServiceClient(AiServiceConfig.configure(builder).build(), Duration.ofMillis(1),
				Duration.ofMinutes(1));
		drawing = Files.writeString(tmp.resolve("plano.dxf.gz"), "dxf");
	}

	@Test
	void inspectSendsTheFileAsMultipartAndReadsTheInspection() {
		server.expect(requestTo("http://ai-service/v1/jobs/inspect"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
			.andRespond(started());
		expectStatus("RUNNING");
		expectStatus("DONE");
		server.expect(requestTo("http://ai-service/v1/jobs/j1/result"))
			.andRespond(withSuccess(INSPECTION, MediaType.APPLICATION_JSON));

		AiServiceClient.Inspection inspection = client.inspect(drawing, false);

		assertThat(inspection.detectedUnit()).isEqualTo("m");
		assertThat(inspection.estimatedUnit()).isEqualTo("m");
		assertThat(inspection.suggestedScale()).isEqualTo("1:50");
		assertThat(inspection.sheets()).singleElement()
			.satisfies(s -> assertThat(s.views()).singleElement()
				.satisfies(v -> assertThat(v.role()).isEqualTo("OTHER")));
		server.verify();
	}

	@Test
	void unreadableDrawingIsTheUsersProblem() {
		server.expect(requestTo("http://ai-service/v1/jobs/inspect")).andRespond(started());
		expectFailure("INVALID_DXF");
		expectStopped();

		assertThatThrownBy(() -> client.inspect(drawing, false)).isInstanceOf(BusinessRuleException.class)
			.hasFieldOrPropertyWithValue("code", "INVALID_DXF");
		server.verify();
	}

	@Test
	void aJobKilledFromOutsideSaysSo() {
		server.expect(requestTo("http://ai-service/v1/jobs/inspect")).andRespond(started());
		expectFailure("JOB_KILLED");
		expectStopped();

		assertThatThrownBy(() -> client.inspect(drawing, false)).isInstanceOf(AiJobFailedException.class)
			.hasFieldOrPropertyWithValue("code", "AI_JOB_KILLED");
		server.verify();
	}

	@Test
	void aJobWaitsItsTurnWhileAnotherRuns() {
		server.expect(requestTo("http://ai-service/v1/jobs/inspect")).andRespond(withStatus(HttpStatus.CONFLICT));
		server.expect(requestTo("http://ai-service/v1/jobs/inspect")).andRespond(started());
		expectStatus("DONE");
		server.expect(requestTo("http://ai-service/v1/jobs/j1/result"))
			.andRespond(withSuccess(INSPECTION, MediaType.APPLICATION_JSON));

		assertThat(client.inspect(drawing, false).detectedUnit()).isEqualTo("m");
		server.verify();
	}

	@Test
	void stoppingAnAnalysisKillsItsJob() {
		server.expect(requestTo("http://ai-service/v1/jobs/analyze")).andRespond(started());
		expectStatus("RUNNING");
		expectStopped();
		AtomicInteger asked = new AtomicInteger();
		AnalysisHints hints = AnalysisHints.NONE.cancelledWhen(() -> asked.incrementAndGet() > 2);

		assertThatThrownBy(() -> client.analyze(drawing, "m", List.of(), hints))
			.isInstanceOf(AiJobCancelledException.class);
		server.verify();
	}

	@Test
	void aJobThatTakesTooLongIsKilled() {
		RestClient.Builder builder = RestClient.builder().baseUrl("http://ai-service");
		MockRestServiceServer slow = MockRestServiceServer.bindTo(builder).build();
		AiServiceClient impatient = new AiServiceClient(AiServiceConfig.configure(builder).build(), Duration.ofMillis(1),
				Duration.ofMillis(-1));
		slow.expect(requestTo("http://ai-service/v1/jobs/inspect")).andRespond(withStatus(HttpStatus.CONFLICT));

		assertThatThrownBy(() -> impatient.inspect(drawing, false)).isInstanceOf(AiJobFailedException.class)
			.hasFieldOrPropertyWithValue("code", "AI_TIMEOUT");
	}

	private static DefaultResponseCreator started() {
		return withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON).body("{\"jobId\": \"j1\"}");
	}

	private void expectStatus(String status) {
		server.expect(requestTo("http://ai-service/v1/jobs/j1"))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("{\"status\": \"" + status + "\"}", MediaType.APPLICATION_JSON));
	}

	private void expectFailure(String code) {
		server.expect(requestTo("http://ai-service/v1/jobs/j1"))
			.andRespond(withSuccess("{\"status\": \"FAILED\", \"error\": {\"code\": \"" + code
					+ "\", \"detail\": \"x\"}}", MediaType.APPLICATION_JSON));
	}

	private void expectStopped() {
		server.expect(requestTo("http://ai-service/v1/jobs/j1"))
			.andExpect(method(HttpMethod.DELETE))
			.andRespond(withStatus(HttpStatus.NO_CONTENT));
	}

	@Test
	void extractCatalogReadsTheRowsWithTheirIssues() throws IOException {
		server.expect(requestTo("http://ai-service/v1/catalog/extract"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
			.andRespond(withSuccess("""
					{"pageCount": 62, "sectionPages": [6, 7], "rowCount": 1, "errorCount": 0,
					 "rows": [{"rowNumber": 1, "page": 7, "rawCode": "OE.2.3.81*", "code": "OE.2.3.81",
					           "kind": "GROUP", "level": 3, "parentCode": "OE.2.3", "family": "OE",
					           "name": "ACERO DE REFUERZO FY=4200 KG/CM2", "unit": null, "totalCost": null,
					           "laborCost": null, "materialsCost": null, "equipmentCost": null,
					           "issues": [{"level": "WARNING", "code": "GROUP_MARKED_AS_ITEM", "message": "..."}]}]}
					""", MediaType.APPLICATION_JSON));

		AiServiceClient.CatalogExtraction extraction = client
			.extractCatalog(Files.writeString(tmp.resolve("c.pdf"), "pdf"));

		assertThat(extraction.rows()).singleElement().satisfies(r -> {
			assertThat(r.kind()).isEqualTo("GROUP");
			assertThat(r.issues()).extracting(AiServiceClient.RowIssue::code).containsExactly("GROUP_MARKED_AS_ITEM");
		});
		server.verify();
	}

	@Test
	void unreadablePdfKeepsItsOwnCode() throws IOException {
		server.expect(requestTo("http://ai-service/v1/catalog/extract"))
			.andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
				.body("{\"status\": 422, \"code\": \"INVALID_PDF\", \"detail\": \"The file is not a readable PDF\"}"));

		assertThatThrownBy(() -> client.extractCatalog(Files.writeString(tmp.resolve("c.pdf"), "x")))
			.isInstanceOf(BusinessRuleException.class)
			.hasFieldOrPropertyWithValue("code", "INVALID_PDF");
	}

	@Test
	void compareSendsBothVersionsAsJson() {
		server.expect(requestTo("http://ai-service/v1/drawings/compare"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.previous[0].handles[0]").value("1A"))
			.andExpect(jsonPath("$.current[0].geometryHash").value("g2"))
			.andRespond(withSuccess("""
					{"pairs": [{"previousId": "10", "currentId": "20", "changeStatus": "MODIFIED", "matchedBy": "HANDLES"}],
					 "removed": []}
					""", MediaType.APPLICATION_JSON));

		AiServiceClient.Comparison comparison = client.compare(
				List.of(new AiServiceClient.ComparedElement("10", "WALL", List.of("1A"), "g1")),
				List.of(new AiServiceClient.ComparedElement("20", "WALL", List.of("1A"), "g2")));

		assertThat(comparison.pairs()).singleElement().satisfies(p -> assertThat(p.changeStatus()).isEqualTo("MODIFIED"));
		server.verify();
	}

	@Test
	void feedbackSendsTheDrawingWithItsCorrections() {
		server.expect(requestTo("http://ai-service/v1/drawings/feedback"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
			.andRespond(withSuccess("{\"recorded\": 1, \"skipped\": []}", MediaType.APPLICATION_JSON));

		AiServiceClient.FeedbackResult result = client.feedback(drawing, "m", List.of(),
				List.of(new AiServiceClient.Correction(List.of("1A"), "SHEAR_WALL", "WALL")), "test");

		assertThat(result.recorded()).isEqualTo(1);
		server.verify();
	}

	@Test
	void serverErrorMeansTheServiceIsUnavailable() {
		server.expect(requestTo("http://ai-service/v1/drawings/render-svg")).andRespond(withServerError());

		assertThatThrownBy(() -> client.renderSvg(drawing, "m")).isInstanceOf(AiServiceUnavailableException.class);
	}

}
