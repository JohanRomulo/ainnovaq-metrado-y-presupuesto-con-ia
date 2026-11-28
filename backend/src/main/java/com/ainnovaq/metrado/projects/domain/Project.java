package com.ainnovaq.metrado.projects.domain;

import java.time.Instant;

import com.ainnovaq.metrado.projects.ProjectStatus;
import com.ainnovaq.metrado.projects.ProjectType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "projects")
public class Project {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "client_id")
	private Client client;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(nullable = false)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ProjectType type;

	@Column(name = "floor_count", nullable = false)
	private int floorCount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ProjectStatus status = ProjectStatus.IN_TAKEOFF;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected Project() {
	}

	public Project(Client client, Long userId, String name, ProjectType type, int floorCount) {
		this.client = client;
		update(userId, name, type, floorCount);
	}

	public void update(Long userId, String name, ProjectType type, int floorCount) {
		this.userId = userId;
		this.name = name.trim();
		this.type = type;
		this.floorCount = floorCount;
	}

	public void moveTo(Client client) {
		this.client = client;
	}

	public void changeStatus(ProjectStatus status) {
		this.status = status;
	}

	public Long getId() {
		return id;
	}

	public Client getClient() {
		return client;
	}

	public Long getUserId() {
		return userId;
	}

	public String getName() {
		return name;
	}

	public ProjectType getType() {
		return type;
	}

	public int getFloorCount() {
		return floorCount;
	}

	public ProjectStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
