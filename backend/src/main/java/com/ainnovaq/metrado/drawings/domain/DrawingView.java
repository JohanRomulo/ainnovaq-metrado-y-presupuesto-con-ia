package com.ainnovaq.metrado.drawings.domain;

import java.math.BigDecimal;

import com.ainnovaq.metrado.drawings.Discipline;
import com.ainnovaq.metrado.drawings.InstallationSystem;
import com.ainnovaq.metrado.drawings.ViewRole;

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
@Table(name = "drawing_views")
public class DrawingView {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "sheet_id")
	private Sheet sheet;

	private String title;

	@Enumerated(EnumType.STRING)
	@Column(name = "view_role", nullable = false)
	private ViewRole role;

	@Enumerated(EnumType.STRING)
	private Discipline discipline;

	@Column(name = "floor_level")
	private String floorLevel;

	@Column(name = "floor_level_to")
	private String floorLevelTo;

	@Enumerated(EnumType.STRING)
	@Column(name = "installation_system")
	private InstallationSystem system;

	private String scale;

	private String outline;

	private BigDecimal confidence;

	@Column(nullable = false)
	private boolean confirmed;

	protected DrawingView() {
	}

	DrawingView(Sheet sheet, String title, ViewRole role, Discipline discipline, String floorLevel, String scale,
			String outline, BigDecimal confidence) {
		this.sheet = sheet;
		this.title = title;
		this.role = role;
		this.discipline = own(discipline);
		this.floorLevel = floorLevel;
		this.scale = scale;
		this.outline = outline;
		this.confidence = confidence;
	}

	void outline(String outline) {
		this.outline = outline;
	}

	public void update(String title, ViewRole role, Discipline discipline, String floorLevel, String floorLevelTo,
			InstallationSystem system, String scale, boolean confirmed) {
		this.system = system;
		this.title = title;
		this.role = role;
		this.discipline = own(discipline);
		this.floorLevel = floorLevel;
		this.floorLevelTo = floorLevel == null || floorLevel.equals(floorLevelTo) ? null : floorLevelTo;
		this.scale = scale;
		this.confirmed = confirmed;
	}

	public Long getId() {
		return id;
	}

	public String getTitle() {
		return title;
	}

	public ViewRole getRole() {
		return role;
	}

	public Discipline getDiscipline() {
		return discipline;
	}

	public Discipline effectiveDiscipline() {
		return discipline != null ? discipline : sheet.getDiscipline();
	}

	private Discipline own(Discipline discipline) {
		return discipline == sheet.getDiscipline() ? null : discipline;
	}

	public String getFloorLevel() {
		return floorLevel;
	}

	public InstallationSystem getSystem() {
		return system;
	}

	void system(InstallationSystem system) {
		this.system = system;
	}

	public String getFloorLevelTo() {
		return floorLevelTo;
	}

	void floorRange(String to) {
		this.floorLevelTo = floorLevel == null || floorLevel.equals(to) ? null : to;
	}

	public String getScale() {
		return scale;
	}

	public String getOutline() {
		return outline;
	}

	Sheet getSheet() {
		return sheet;
	}

	public BigDecimal getConfidence() {
		return confidence;
	}

	public boolean isConfirmed() {
		return confirmed;
	}

}
