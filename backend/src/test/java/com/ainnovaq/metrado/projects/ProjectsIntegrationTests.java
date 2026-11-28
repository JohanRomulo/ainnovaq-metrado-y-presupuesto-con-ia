package com.ainnovaq.metrado.projects;

import static com.ainnovaq.metrado.ApiSession.loginAsAdmin;
import static com.ainnovaq.metrado.ApiSession.xsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class ProjectsIntegrationTests {

	@Autowired
	EntityManager em;

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	Cookie[] session;

	@BeforeEach
	void setUp() throws Exception {
		session = loginAsAdmin(mvc);
	}

	@Test
	void clientsAreCreatedWithAValidAndUniqueDocument() throws Exception {
		createClient("Inmobiliaria M S.A.C.", "20131312955");

		mvc.perform(post("/api/clients").with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(client("Otra", "20131312955")))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("IDENTITY_DOCUMENT_IN_USE"));
		mvc.perform(post("/api/clients").with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(client("Otra", "20131312954")))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_IDENTITY_DOCUMENT"));

		mvc.perform(get("/api/clients").param("q", "inmobiliaria").cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].identityDocument").value("20131312955"))
			.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void aClientWithProjectsIsKept() throws Exception {
		long withProject = createClient("Juan Pérez", "45678912");
		createProject(withProject, "Casa Pérez");
		long withoutProjects = createClient("Ana Ruiz", "45678913");

		mvc.perform(delete("/api/clients/{id}", withProject).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("CLIENT_HAS_PROJECTS"));
		mvc.perform(delete("/api/clients/{id}", withoutProjects).with(xsrf()).cookie(session))
			.andExpect(status().isNoContent());
	}

	@Test
	void projectsStartInTakeoffWithTheCreatorInCharge() throws Exception {
		long clientId = createClient("Juan Pérez", "45678912");

		mvc.perform(post("/api/projects").with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(project(clientId, "Vivienda multifamiliar XYZ")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("IN_TAKEOFF"))
			.andExpect(jsonPath("$.clientName").value("Juan Pérez"))
			.andExpect(jsonPath("$.responsibleName").value("Administrador"))
			.andExpect(jsonPath("$.createdAt").isNotEmpty());
	}

	@Test
	void projectsAreFilteredByClientStatusAndName() throws Exception {
		long first = createClient("Juan Pérez", "45678912");
		long second = createClient("Ana Ruiz", "45678913");
		createProject(first, "Casa de playa");
		long delivered = createProject(first, "Edificio Miraflores");
		createProject(second, "Casa de campo");
		jdbc.update("UPDATE projects SET status = 'DELIVERED' WHERE id = ?", delivered);

		mvc.perform(get("/api/projects").param("clientId", String.valueOf(first)).cookie(session))
			.andExpect(jsonPath("$.totalElements").value(2));
		mvc.perform(get("/api/projects").param("clientId", String.valueOf(first)).param("status", "DELIVERED")
				.cookie(session))
			.andExpect(jsonPath("$.content[0].name").value("Edificio Miraflores"))
			.andExpect(jsonPath("$.totalElements").value(1));
		mvc.perform(get("/api/projects").param("q", "CASA").param("size", "1").cookie(session))
			.andExpect(jsonPath("$.content.length()").value(1))
			.andExpect(jsonPath("$.totalElements").value(2))
			.andExpect(jsonPath("$.totalPages").value(2));
	}

	@Test
	void uploadingDrawingsReopensTheProjectAndItIsDeletedWithThem() throws Exception {
		long projectId = createProject(createClient("Juan Pérez", "45678912"), "Casa Pérez");
		jdbc.update("UPDATE projects SET status = 'DELIVERED' WHERE id = ?", projectId);

		mvc.perform(multipart("/api/projects/{id}/drawing-sets", projectId)
				.file(new MockMultipartFile("files", "planta.dxf", "application/octet-stream",
						"0\nEOF\n".getBytes(StandardCharsets.UTF_8)))
				.with(xsrf())
				.cookie(session))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/projects/{id}", projectId).cookie(session))
			.andExpect(jsonPath("$.status").value("IN_TAKEOFF"));

		mvc.perform(post("/api/projects/{id}/deliver", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("PROJECT_NOT_BUDGETED"));

		mvc.perform(delete("/api/projects/{id}", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/projects/{id}", projectId).cookie(session)).andExpect(status().isNotFound());
		em.flush();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM drawing_sets WHERE project_id = ?", Long.class,
				projectId)).isZero();
	}

	@Test
	void anEmptyProjectCanBeEditedAndDeleted() throws Exception {
		long clientId = createClient("Juan Pérez", "45678912");
		long projectId = createProject(clientId, "Casa Pérez");

		mvc.perform(put("/api/projects/{id}", projectId).with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"clientId\":" + clientId + ",\"name\":\"Casa Pérez II\",\"type\":\"MULTI_FAMILY\","
						+ "\"floorCount\":3}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Casa Pérez II"))
			.andExpect(jsonPath("$.floorCount").value(3));
		mvc.perform(delete("/api/projects/{id}", projectId).with(xsrf()).cookie(session))
			.andExpect(status().isNoContent());
	}

	@Test
	void theArchitectInChargeMustBeAnActiveUser() throws Exception {
		long clientId = createClient("Juan Pérez", "45678912");
		long inactive = jdbc.queryForObject("""
				INSERT INTO users (name, email, password_hash, role, active)
				VALUES ('Ex arquitecto', 'ex@ainnovaq.local', 'x', 'ARCHITECT', false) RETURNING id
				""", Long.class);

		mvc.perform(post("/api/projects").with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"clientId\":" + clientId + ",\"name\":\"Casa\",\"type\":\"SINGLE_FAMILY\",\"floorCount\":2,"
						+ "\"responsibleUserId\":" + inactive + "}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("INVALID_RESPONSIBLE"));
	}

	private long createClient(String name, String document) throws Exception {
		String body = mvc.perform(post("/api/clients").with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(client(name, document)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private long createProject(long clientId, String name) throws Exception {
		String body = mvc.perform(post("/api/projects").with(xsrf()).cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(project(clientId, name)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private static String client(String name, String document) {
		return "{\"name\":\"" + name + "\",\"identityDocument\":\"" + document + "\",\"email\":\"cliente@correo.pe\"}";
	}

	private static String project(long clientId, String name) {
		return "{\"clientId\":" + clientId + ",\"name\":\"" + name + "\",\"type\":\"SINGLE_FAMILY\",\"floorCount\":2}";
	}

}
