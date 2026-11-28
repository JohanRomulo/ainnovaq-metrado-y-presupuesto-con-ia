package com.ainnovaq.metrado.identity.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.identity.domain.User;
import com.ainnovaq.metrado.identity.domain.UserRepository;
import com.ainnovaq.metrado.identity.domain.UserService;
import com.ainnovaq.metrado.identity.security.AuthCookies;
import com.ainnovaq.metrado.identity.security.TokenService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

	record LoginRequest(@NotBlank String email, @NotBlank String password) {
	}

	record CsrfResponse(String headerName, String token) {
	}

	record PasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {
	}

	private final AuthenticationManager authenticationManager;

	private final UserRepository users;

	private final UserService userService;

	private final TokenService tokens;

	private final AuthCookies cookies;

	AuthController(AuthenticationManager authenticationManager, UserRepository users, UserService userService,
			TokenService tokens, AuthCookies cookies) {
		this.authenticationManager = authenticationManager;
		this.users = users;
		this.userService = userService;
		this.tokens = tokens;
		this.cookies = cookies;
	}

	@GetMapping("/csrf")
	CsrfResponse csrf(CsrfToken token) {
		return new CsrfResponse(token.getHeaderName(), token.getToken());
	}

	@PostMapping("/login")
	UserResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
		authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password()));
		User user = users.findByEmail(User.normalizeEmail(request.email())).orElseThrow();
		cookies.write(response, tokens.accessToken(user), tokens.refreshToken(user));
		return UserResponse.of(user);
	}

	@PostMapping("/refresh")
	ResponseEntity<?> refresh(HttpServletRequest request, HttpServletResponse response) {
		String refreshToken = AuthCookies.read(request, AuthCookies.REFRESH_COOKIE).orElse(null);
		User user = tokens.refreshSession(refreshToken)
			.flatMap(s -> users.findById(s.userId()).filter(u -> u.getSessionVersion() == s.sessionVersion()))
			.filter(User::isActive)
			.orElse(null);
		if (user == null) {
			cookies.clear(response);
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(problem(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Sign in again"));
		}
		cookies.write(response, tokens.accessToken(user), tokens.refreshToken(user));
		return ResponseEntity.ok(UserResponse.of(user));
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(HttpServletResponse response) {
		cookies.clear(response);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/me")
	UserResponse me(@AuthenticationPrincipal Jwt jwt) {
		return UserResponse.of(userService.get(Long.valueOf(jwt.getSubject())));
	}

	@PutMapping("/me/password")
	ResponseEntity<Void> changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordRequest request,
			HttpServletResponse response) {
		User user = userService.changeOwnPassword(Long.valueOf(jwt.getSubject()), request.currentPassword(),
				request.newPassword());
		cookies.write(response, tokens.accessToken(user), tokens.refreshToken(user));
		return ResponseEntity.noContent().build();
	}

	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<ProblemDetail> handleBadCredentials() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
			.body(problem(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Wrong email or password"));
	}

	private static ProblemDetail problem(HttpStatus status, String code, String detail) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
		body.setProperty("code", code);
		return body;
	}

}
