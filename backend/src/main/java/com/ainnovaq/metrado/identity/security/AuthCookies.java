package com.ainnovaq.metrado.identity.security;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class AuthCookies {

	public static final String ACCESS_COOKIE = "access_token";

	public static final String REFRESH_COOKIE = "refresh_token";

	static final String ACCESS_PATH = "/api";

	static final String REFRESH_PATH = "/api/auth";

	private final SecurityProperties properties;

	public AuthCookies(SecurityProperties properties) {
		this.properties = properties;
	}

	public void write(HttpServletResponse response, String accessToken, String refreshToken) {
		add(response, ACCESS_COOKIE, accessToken, ACCESS_PATH, properties.accessTokenTtl());
		add(response, REFRESH_COOKIE, refreshToken, REFRESH_PATH, properties.refreshTokenTtl());
	}

	public void clear(HttpServletResponse response) {
		add(response, ACCESS_COOKIE, "", ACCESS_PATH, Duration.ZERO);
		add(response, REFRESH_COOKIE, "", REFRESH_PATH, Duration.ZERO);
	}

	public static Optional<String> read(HttpServletRequest request, String name) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return Optional.empty();
		}
		return Arrays.stream(cookies).filter(c -> name.equals(c.getName())).map(Cookie::getValue).findFirst();
	}

	private void add(HttpServletResponse response, String name, String value, String path, Duration maxAge) {
		ResponseCookie cookie = ResponseCookie.from(name, value)
			.httpOnly(true)
			.secure(properties.secureCookies())
			.sameSite("Lax")
			.path(path)
			.maxAge(maxAge)
			.build();
		response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
	}

}
