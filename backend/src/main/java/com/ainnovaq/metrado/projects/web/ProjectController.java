package com.ainnovaq.metrado.projects.web;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.identity.UserLookup;
import com.ainnovaq.metrado.identity.UserLookup.UserSummary;
import com.ainnovaq.metrado.projects.ProjectHistory;
import com.ainnovaq.metrado.projects.ProjectStatus;
import com.ainnovaq.metrado.projects.ProjectType;
import com.ainnovaq.metrado.projects.domain.Project;
import com.ainnovaq.metrado.projects.domain.ProjectService;
import com.ainnovaq.metrado.shared.web.PageResponse;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects")
class ProjectController {

	record ProjectRequest(@NotNull Long clientId, @NotBlank @Size(max = 150) String name, @NotNull ProjectType type,
			@Min(1) @Max(100) Integer floorCount, Long responsibleUserId) {
	}

	record ProjectResponse(Long id, String name, Long clientId, String clientName, ProjectType type, int floorCount,
			ProjectStatus status, Instant createdAt, Long responsibleUserId, String responsibleName) {
	}

	private final ProjectService projects;

	private final UserLookup users;

	ProjectController(ProjectService projects, UserLookup users) {
		this.projects = projects;
		this.users = users;
	}

	@GetMapping
	PageResponse<ProjectResponse> search(@RequestParam(required = false) Long clientId,
			@RequestParam(required = false) ProjectStatus status, @RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		Page<Project> found = projects.search(clientId, status, q,
				PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt")));
		Map<Long, UserSummary> responsible = users
			.users(found.getContent().stream().map(Project::getUserId).collect(Collectors.toSet()));
		return PageResponse.of(found, p -> response(p, responsible.get(p.getUserId())));
	}

	@GetMapping("/{id}")
	ProjectResponse get(@PathVariable Long id) {
		return response(projects.get(id));
	}

	@PostMapping
	ResponseEntity<ProjectResponse> create(@Valid @RequestBody ProjectRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		Project project = projects.create(request.clientId(), request.name(), request.type(), request.floorCount(),
				request.responsibleUserId(), Long.valueOf(jwt.getSubject()));
		return ResponseEntity.created(URI.create("/api/projects/" + project.getId())).body(response(project));
	}

	@PutMapping("/{id}")
	ProjectResponse update(@PathVariable Long id, @Valid @RequestBody ProjectRequest request) {
		return response(projects.update(id, request.clientId(), request.name(), request.type(), request.floorCount(),
				request.responsibleUserId()));
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable Long id) {
		projects.delete(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/deliver")
	ProjectResponse deliver(@PathVariable Long id) {
		return response(projects.deliver(id));
	}

	@GetMapping("/{id}/history")
	ProjectHistory history(@PathVariable Long id) {
		return projects.history(id);
	}

	private ProjectResponse response(Project p) {
		return response(p, users.user(p.getUserId()).orElse(null));
	}

	private static ProjectResponse response(Project p, UserSummary responsible) {
		return new ProjectResponse(p.getId(), p.getName(), p.getClient().getId(), p.getClient().getName(), p.getType(),
				p.getFloorCount(), p.getStatus(), p.getCreatedAt(), p.getUserId(),
				responsible == null ? null : responsible.name());
	}

}
