package com.ainnovaq.metrado.identity.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

final class ProblemResponses {

	private ProblemResponses() {
	}

	static AuthenticationEntryPoint unauthenticated() {
		return (request, response, ex) -> write(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
				"Sign in to continue");
	}

	static AccessDeniedHandler accessDenied() {
		return (request, response, ex) -> {
			if (ex instanceof CsrfException) {
				write(response, HttpStatus.FORBIDDEN, "CSRF_INVALID", "Missing or invalid CSRF token");
			}
			else {
				write(response, HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Your role cannot perform this action");
			}
		};
	}

	private static void write(HttpServletResponse response, HttpStatus status, String code, String detail)
			throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.getWriter()
			.write("{\"type\":\"about:blank\",\"title\":\"" + status.getReasonPhrase() + "\",\"status\":"
					+ status.value() + ",\"detail\":\"" + detail + "\",\"code\":\"" + code + "\"}");
	}

}
