package com.ainnovaq.metrado.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.Cookie;

import com.ainnovaq.metrado.IntegrationTest;
import com.ainnovaq.metrado.identity.security.AuthCookies;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class IdentityIntegrationTests {

	static final String ADMIN_EMAIL = "admin@ainnovaq.local";

	static final String ADMIN_PASSWORD = "admin-dev-2026";

	@Autowired
	MockMvc mvc;

	@Test
	void loginSetsHttpOnlyCookiesAndOpensTheSession() throws Exception {
		MvcResult result = mvc.perform(post("/api/auth/login").with(xsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(credentials("ADMIN@ainnovaq.local", ADMIN_PASSWORD)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("ADMINISTRATOR"))
			.andReturn();

		Cookie access = result.getResponse().getCookie(AuthCookies.ACCESS_COOKIE);
		assertThat(access).isNotNull();
		assertThat(access.isHttpOnly()).isTrue();
		assertThat(access.getSecure()).isTrue();
		assertThat(result.getResponse().getHeaders("Set-Cookie")).anyMatch(h -> h.contains("SameSite=Lax"));

		mvc.perform(get("/api/auth/me").cookie(access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(ADMIN_EMAIL));
	}

	@Test
	void wrongPasswordIsRejected() throws Exception {
		mvc.perform(post("/api/auth/login").with(xsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(credentials(ADMIN_EMAIL, "wrong-password")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void changingTheOwnPasswordEndsTheOtherSessions() throws Exception {
		createUser(login(ADMIN_EMAIL, ADMIN_PASSWORD), "arq.clave@ainnovaq.local", "ARCHITECT");
		Cookie[] laptop = login("arq.clave@ainnovaq.local", "clave-segura-1");
		Cookie[] phone = login("arq.clave@ainnovaq.local", "clave-segura-1");

		changePassword(phone, "otra-clave", "clave-nueva-2").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"));
		changePassword(phone, "clave-segura-1", "clave-segura-1").andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("SAME_PASSWORD"));
		changePassword(phone, "clave-segura-1", "corta").andExpect(status().isBadRequest());
		Cookie[] renewed = changePassword(phone, "clave-segura-1", "clave-nueva-2").andExpect(status().isNoContent())
			.andReturn()
			.getResponse()
			.getCookies();

		mvc.perform(post("/api/auth/refresh").with(xsrf()).cookie(find(renewed, AuthCookies.REFRESH_COOKIE)))
			.andExpect(status().isOk());
		mvc.perform(post("/api/auth/refresh").with(xsrf()).cookie(find(laptop, AuthCookies.REFRESH_COOKIE)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
		mvc.perform(post("/api/auth/login").with(xsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(credentials("arq.clave@ainnovaq.local", "clave-segura-1")))
			.andExpect(status().isUnauthorized());
		login("arq.clave@ainnovaq.local", "clave-nueva-2");
	}

	private ResultActions changePassword(Cookie[] session, String current, String next) throws Exception {
		return mvc.perform(put("/api/auth/me/password").with(xsrf())
			.cookie(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}"));
	}

	@Test
	void deactivatedUserCannotSignIn() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		long id = createUser(admin, "arq.inactivo@ainnovaq.local", "ARCHITECT");
		mvc.perform(post("/api/users/{id}/deactivate", id).with(xsrf()).cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false));

		mvc.perform(post("/api/auth/login").with(xsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(credentials("arq.inactivo@ainnovaq.local", "clave-segura-1")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void architectIsForbiddenFromUserAdministration() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		createUser(admin, "arquitecto@ainnovaq.local", "ARCHITECT");
		Cookie[] architect = login("arquitecto@ainnovaq.local", "clave-segura-1");

		mvc.perform(get("/api/users").cookie(architect))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		mvc.perform(get("/api/auth/me").cookie(architect))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("ARCHITECT"));
	}

	@Test
	void emailMustBeUnique() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mvc.perform(post("/api/users").with(xsrf()).cookie(admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content(newUser("Admin@AINNOVAQ.local", "ARCHITECT")))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
	}

	@Test
	void administratorCannotDeactivateOrDemoteThemselves() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		long adminId = me(admin);

		mvc.perform(post("/api/users/{id}/deactivate", adminId).with(xsrf()).cookie(admin))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("CANNOT_DEACTIVATE_SELF"));
		mvc.perform(put("/api/users/{id}", adminId).with(xsrf()).cookie(admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Administrador\",\"email\":\"" + ADMIN_EMAIL + "\",\"role\":\"ARCHITECT\"}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("CANNOT_CHANGE_OWN_ROLE"));
	}

	@Test
	void stateChangingRequestWithoutCsrfTokenIsRejected() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mvc.perform(post("/api/users").cookie(admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content(newUser("sin.csrf@ainnovaq.local", "ARCHITECT")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF_INVALID"));
	}

	@Test
	void bearerHeaderRequestsDoNotNeedCsrfToken() throws Exception {
		String token = find(login(ADMIN_EMAIL, ADMIN_PASSWORD), AuthCookies.ACCESS_COOKIE).getValue();

		mvc.perform(post("/api/users").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(newUser("con.header@ainnovaq.local", "ARCHITECT")))
			.andExpect(status().isCreated());
	}

	@Test
	void csrfTokenStaysTheSameAcrossAuthenticatedRequests() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		MvcResult result = mvc.perform(get("/api/users").with(xsrf()).cookie(admin))
			.andExpect(status().isOk())
			.andReturn();

		assertThat(result.getResponse().getHeaders("Set-Cookie")).noneMatch(h -> h.startsWith("XSRF-TOKEN"));
	}

	@Test
	void csrfEndpointHandsOutTheTokenCookie() throws Exception {
		MvcResult result = mvc.perform(get("/api/auth/csrf"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
			.andReturn();

		assertThat(result.getResponse().getCookie("XSRF-TOKEN")).isNotNull();
	}

	@Test
	void refreshIssuesNewTokensButIsNotAnAccessToken() throws Exception {
		Cookie[] admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		Cookie refresh = find(admin, AuthCookies.REFRESH_COOKIE);

		MvcResult result = mvc.perform(post("/api/auth/refresh").with(xsrf()).cookie(refresh))
			.andExpect(status().isOk())
			.andReturn();
		assertThat(result.getResponse().getCookie(AuthCookies.ACCESS_COOKIE).getValue()).isNotBlank();

		mvc.perform(get("/api/auth/me").cookie(new Cookie(AuthCookies.ACCESS_COOKIE, refresh.getValue())))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void refreshWithoutCookieExpiresTheSession() throws Exception {
		mvc.perform(post("/api/auth/refresh").with(xsrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
	}

	@Test
	void logoutClearsBothCookies() throws Exception {
		MvcResult result = mvc.perform(post("/api/auth/logout").with(xsrf()))
			.andExpect(status().isNoContent())
			.andReturn();

		assertThat(result.getResponse().getCookie(AuthCookies.ACCESS_COOKIE).getMaxAge()).isZero();
		assertThat(result.getResponse().getCookie(AuthCookies.REFRESH_COOKIE).getMaxAge()).isZero();
	}

	@Test
	void apiRequiresAuthenticationButHealthAndDevApiDocsAreOpen() throws Exception {
		mvc.perform(get("/api/users"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		mvc.perform(get("/actuator/health")).andExpect(status().isOk());
		mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.info.title").value("AINNOVAQ — Metrado y presupuesto"))
			.andExpect(jsonPath("$.components.securitySchemes.session.name").value("access_token"))
			.andExpect(jsonPath("$.components.securitySchemes.csrf.name").value("X-XSRF-TOKEN"))
			.andExpect(jsonPath("$.paths['/api/budgets/{id}/export']").exists());
	}

	private Cookie[] login(String email, String password) throws Exception {
		return mvc.perform(post("/api/auth/login").with(xsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(credentials(email, password)))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getCookies();
	}

	private long createUser(Cookie[] admin, String email, String role) throws Exception {
		String body = mvc.perform(post("/api/users").with(xsrf()).cookie(admin)
				.contentType(MediaType.APPLICATION_JSON)
				.content(newUser(email, role)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
	}

	private long me(Cookie[] session) throws Exception {
		String body = mvc.perform(get("/api/auth/me").cookie(session)).andReturn().getResponse().getContentAsString();
		return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
	}

	private static RequestPostProcessor xsrf() {
		return request -> {
			List<Cookie> cookies = new ArrayList<>();
			if (request.getCookies() != null) {
				cookies.addAll(List.of(request.getCookies()));
			}
			cookies.add(new Cookie("XSRF-TOKEN", "test-csrf-token"));
			request.setCookies(cookies.toArray(Cookie[]::new));
			request.addHeader("X-XSRF-TOKEN", "test-csrf-token");
			return request;
		};
	}

	private static Cookie find(Cookie[] cookies, String name) {
		for (Cookie cookie : cookies) {
			if (cookie.getName().equals(name)) {
				return cookie;
			}
		}
		throw new AssertionError("Missing cookie " + name);
	}

	private static String credentials(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

	private static String newUser(String email, String role) {
		return "{\"name\":\"Arquitecto\",\"email\":\"" + email + "\",\"password\":\"clave-segura-1\",\"role\":\"" + role
				+ "\"}";
	}

}
