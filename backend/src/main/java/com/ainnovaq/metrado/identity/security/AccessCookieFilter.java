package com.ainnovaq.metrado.identity.security;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

class AccessCookieFilter extends OncePerRequestFilter {

	private static final Set<String> SESSION_ENDPOINTS = Set.of("/api/auth/login", "/api/auth/refresh",
			"/api/auth/logout", "/api/auth/csrf");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String token = AuthCookies.read(request, AuthCookies.ACCESS_COOKIE).filter(v -> !v.isBlank()).orElse(null);
		boolean applies = token != null && request.getHeader(HttpHeaders.AUTHORIZATION) == null
				&& !SESSION_ENDPOINTS.contains(request.getRequestURI());
		chain.doFilter(applies ? new BearerHeaderRequest(request, "Bearer " + token) : request, response);
	}

	private static final class BearerHeaderRequest extends HttpServletRequestWrapper {

		private final String authorization;

		BearerHeaderRequest(HttpServletRequest request, String authorization) {
			super(request);
			this.authorization = authorization;
		}

		@Override
		public String getHeader(String name) {
			return HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name) ? authorization : super.getHeader(name);
		}

		@Override
		public Enumeration<String> getHeaders(String name) {
			return HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name) ? Collections.enumeration(Set.of(authorization))
					: super.getHeaders(name);
		}

		@Override
		public Enumeration<String> getHeaderNames() {
			var names = Collections.list(super.getHeaderNames());
			names.add(HttpHeaders.AUTHORIZATION);
			return Collections.enumeration(names);
		}

	}

}
