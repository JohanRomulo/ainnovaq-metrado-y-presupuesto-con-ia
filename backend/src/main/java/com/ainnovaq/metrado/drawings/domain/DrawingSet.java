package com.ainnovaq.metrado.drawings.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "drawing_sets")
public class DrawingSet {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "project_id", nullable = false)
	private Long projectId;

	@Column(nullable = false)
	private int version;

	@Column(name = "uploaded_at", nullable = false)
	private Instant uploadedAt;

	private String description;

	@OneToMany(mappedBy = "drawingSet", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<Drawing> drawings = new ArrayList<>();

	protected DrawingSet() {
	}

	public DrawingSet(Long projectId, int version, String description) {
		this.projectId = projectId;
		this.version = version;
		this.description = description;
		this.uploadedAt = Instant.now();
	}

	public Drawing addDrawing(String fileName, String filePath, String fileHash, long originalSize, long storedSize) {
		Drawing drawing = new Drawing(this, fileName, filePath, fileHash, originalSize, storedSize);
		drawings.add(drawing);
		return drawing;
	}

	public Long getId() {
		return id;
	}

	public Long getProjectId() {
		return projectId;
	}

	public int getVersion() {
		return version;
	}

	public Instant getUploadedAt() {
		return uploadedAt;
	}

	public String getDescription() {
		return description;
	}

	public List<Drawing> getDrawings() {
		return drawings;
	}

}
