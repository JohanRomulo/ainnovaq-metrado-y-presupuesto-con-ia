package com.ainnovaq.metrado;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.Cookie;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public final class ApiSession {

	public static final String ADMIN_EMAIL = "admin@ainnovaq.local";

	public static final String ADMIN_PASSWORD = "admin-dev-2026";

	private ApiSession() {
	}

	public static Cookie[] login(MockMvc mvc, String email, String password) throws Exception {
		return mvc.perform(post("/api/auth/login").with(xsrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getCookies();
	}

	public static Cookie[] loginAsAdmin(MockMvc mvc) throws Exception {
		return login(mvc, ADMIN_EMAIL, ADMIN_PASSWORD);
	}

	public static RequestPostProcessor xsrf() {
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

}
