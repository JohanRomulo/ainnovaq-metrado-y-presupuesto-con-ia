package com.ainnovaq.metrado.projects.domain;

import java.util.Objects;
import java.util.Optional;

import com.ainnovaq.metrado.identity.UserLookup;
import com.ainnovaq.metrado.projects.ProjectDataRemover;
import com.ainnovaq.metrado.projects.ProjectDeliveryGuard;
import com.ainnovaq.metrado.projects.ProjectHistory;
import com.ainnovaq.metrado.projects.ProjectHistoryProvider;
import com.ainnovaq.metrado.projects.ProjectLookup;
import com.ainnovaq.metrado.projects.ProjectStatus;
import com.ainnovaq.metrado.projects.ProjectType;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProjectService implements ProjectLookup {

	private final ProjectRepository projects;

	private final ClientService clients;

	private final UserLookup users;

	private final ObjectProvider<ProjectDataRemover> dataRemovers;

	private final ObjectProvider<ProjectHistoryProvider> historyProvider;

	private final ObjectProvider<ProjectDeliveryGuard> deliveryGuards;

	public ProjectService(ProjectRepository projects, ClientService clients, UserLookup users,
			ObjectProvider<ProjectDataRemover> dataRemovers, ObjectProvider<ProjectHistoryProvider> historyProvider,
			ObjectProvider<ProjectDeliveryGuard> deliveryGuards) {
		this.projects = projects;
		this.clients = clients;
		this.users = users;
		this.dataRemovers = dataRemovers;
		this.historyProvider = historyProvider;
		this.deliveryGuards = deliveryGuards;
	}

	@Transactional(readOnly = true)
	public Page<Project> search(Long clientId, ProjectStatus status, String text, Pageable pageable) {
		return projects.search(clientId, status, text == null ? "" : text.trim(), pageable);
	}

	@Transactional(readOnly = true)
	public Project get(Long id) {
		return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project", id));
	}

	public Project create(Long clientId, String name, ProjectType type, Integer floorCount, Long responsibleUserId,
			Long currentUserId) {
		Long responsible = Objects.requireNonNullElse(responsibleUserId, currentUserId);
		requireActiveUser(responsible);
		return projects.save(new Project(clients.get(clientId), responsible, name, type,
				floorCount == null ? 1 : floorCount));
	}

	public Project update(Long id, Long clientId, String name, ProjectType type, Integer floorCount,
			Long responsibleUserId) {
		Project project = get(id);
		Long responsible = Objects.requireNonNullElse(responsibleUserId, project.getUserId());
		if (!responsible.equals(project.getUserId())) {
			requireActiveUser(responsible);
		}
		if (!clientId.equals(project.getClient().getId())) {
			project.moveTo(clients.get(clientId));
		}
		project.update(responsible, name, type, floorCount == null ? project.getFloorCount() : floorCount);
		return project;
	}

	public void delete(Long id) {
		Project project = get(id);
		dataRemovers.orderedStream().forEach(remover -> remover.removeDataOf(id));
		projects.delete(project);
	}

	public Project deliver(Long id) {
		Project project = get(id);
		if (project.getStatus() != ProjectStatus.IN_BUDGET) {
			throw new BusinessRuleException("PROJECT_NOT_BUDGETED",
					"Only a project with an approved takeoff can be delivered");
		}
		deliveryGuards.orderedStream().forEach(guard -> guard.checkDelivery(id));
		project.changeStatus(ProjectStatus.DELIVERED);
		return project;
	}

	@Transactional(readOnly = true)
	public ProjectHistory history(Long id) {
		get(id);
		return historyProvider.getObject().history(id);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean exists(Long projectId) {
		return projects.existsById(projectId);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isDelivered(Long projectId) {
		return projects.findById(projectId).map(p -> p.getStatus() == ProjectStatus.DELIVERED).orElse(false);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ProjectSummary> summary(Long projectId) {
		return projects.findById(projectId).map(p -> new ProjectSummary(p.getId(), p.getName(),
				p.getClient().getName(), p.getClient().getIdentityDocument(),
				users.user(p.getUserId()).map(UserLookup.UserSummary::name).orElse(null), p.getType(),
				p.getFloorCount()));
	}

	@Override
	public void drawingSetUploaded(Long projectId) {
		get(projectId).changeStatus(ProjectStatus.IN_TAKEOFF);
	}

	@Override
	public void takeoffApproved(Long projectId) {
		get(projectId).changeStatus(ProjectStatus.IN_BUDGET);
	}

	private void requireActiveUser(Long userId) {
		boolean active = users.user(userId).map(UserLookup.UserSummary::active).orElse(false);
		if (!active) {
			throw new BusinessRuleException("INVALID_RESPONSIBLE", "The architect in charge must be an active user");
		}
	}

}
