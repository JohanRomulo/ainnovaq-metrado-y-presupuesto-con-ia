package com.ainnovaq.metrado.identity.web;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.identity.UserRole;
import com.ainnovaq.metrado.identity.domain.User;
import com.ainnovaq.metrado.identity.domain.UserService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMINISTRATOR')")
class UserController {

	record CreateUserRequest(@NotBlank @Size(max = 150) String name, @NotBlank @Email @Size(max = 254) String email,
			@NotBlank @Size(min = 8, max = 72) String password, @NotNull UserRole role) {
	}

	record UpdateUserRequest(@NotBlank @Size(max = 150) String name, @NotBlank @Email @Size(max = 254) String email,
			@Size(min = 8, max = 72) String password, @NotNull UserRole role) {
	}

	private final UserService users;

	UserController(UserService users) {
		this.users = users;
	}

	@GetMapping
	List<UserResponse> list() {
		return users.findAll().stream().map(UserResponse::of).toList();
	}

	@GetMapping("/{id}")
	UserResponse get(@PathVariable Long id) {
		return UserResponse.of(users.get(id));
	}

	@PostMapping
	ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
		User user = users.create(request.name(), request.email(), request.password(), request.role());
		return ResponseEntity.created(URI.create("/api/users/" + user.getId())).body(UserResponse.of(user));
	}

	@PutMapping("/{id}")
	UserResponse update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		return UserResponse.of(users.update(id, request.name(), request.email(), request.role(), request.password(),
				currentUserId(jwt)));
	}

	@PostMapping("/{id}/deactivate")
	UserResponse deactivate(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		return UserResponse.of(users.deactivate(id, currentUserId(jwt)));
	}

	@PostMapping("/{id}/activate")
	UserResponse activate(@PathVariable Long id) {
		return UserResponse.of(users.activate(id));
	}

	private static Long currentUserId(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}

}
