package com.ainnovaq.metrado.drawings.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "drawing_inspections")
public class InspectionSnapshot {

	@Id
	@Column(name = "drawing_id")
	private Long drawingId;

	@Column(name = "dxf_version", nullable = false)
	private String dxfVersion;

	@Column(name = "declared_unit")
	private String declaredUnit;

	@Column(name = "estimated_unit", nullable = false)
	private String estimatedUnit;

	@Column(name = "extent_width", nullable = false)
	private double extentWidth;

	@Column(name = "extent_height", nullable = false)
	private double extentHeight;

	@Column(name = "inspected_at", nullable = false)
	private Instant inspectedAt;

	@Column(name = "sheet_count", nullable = false)
	private int sheetCount = 1;

	@Column(name = "outline_unit")
	private String outlineUnit;

	@Column(name = "sheet_width")
	private Double sheetWidth;

	@Column(name = "sheet_height")
	private Double sheetHeight;

	@ElementCollection
	@CollectionTable(name = "drawing_inspection_disciplines", joinColumns = @JoinColumn(name = "drawing_id"))
	@Column(name = "discipline", nullable = false)
	private Set<String> disciplines = new HashSet<>();

	@Column(name = "entity_count")
	private Integer entityCount;

	@Column(name = "detected_unit")
	private String detectedUnit;

	@Column(name = "unit_source")
	private String unitSource;

	@Column(name = "suggested_scale")
	private String suggestedScale;

	@Column(name = "width_m")
	private Double widthM;

	@Column(name = "height_m")
	private Double heightM;

	protected InspectionSnapshot() {
	}

	InspectionSnapshot(Long drawingId) {
		this.drawingId = drawingId;
	}

	void update(String dxfVersion, String declaredUnit, String estimatedUnit, double extentWidth,
			double extentHeight) {
		this.dxfVersion = dxfVersion;
		this.declaredUnit = declaredUnit;
		this.estimatedUnit = estimatedUnit;
		this.extentWidth = extentWidth;
		this.extentHeight = extentHeight;
		this.inspectedAt = Instant.now();
	}

	void updateSheets(int sheetCount, Double sheetWidth, Double sheetHeight) {
		this.sheetCount = Math.max(1, sheetCount);
		this.sheetWidth = sheetWidth;
		this.sheetHeight = sheetHeight;
	}

	void answered(int entityCount, String detectedUnit, String unitSource, String suggestedScale, double widthM,
			double heightM) {
		this.entityCount = entityCount;
		this.detectedUnit = detectedUnit;
		this.unitSource = unitSource;
		this.suggestedScale = suggestedScale;
		this.widthM = widthM;
		this.heightM = heightM;
	}

	boolean canAnswerAgain() {
		return entityCount != null && widthM != null && heightM != null;
	}

	int getEntityCount() {
		return entityCount;
	}

	String getDetectedUnit() {
		return detectedUnit;
	}

	String getUnitSource() {
		return unitSource;
	}

	String getSuggestedScale() {
		return suggestedScale;
	}

	double getWidthM() {
		return widthM;
	}

	double getHeightM() {
		return heightM;
	}

	void outlinesIn(String unit) {
		this.outlineUnit = unit;
	}

	void foundDisciplines(Collection<String> found) {
		disciplines.clear();
		disciplines.addAll(found);
	}

	public Set<String> getDisciplines() {
		return disciplines;
	}

	public String getOutlineUnit() {
		return outlineUnit;
	}

	public int getSheetCount() {
		return sheetCount;
	}

	public Double getSheetWidth() {
		return sheetWidth;
	}

	public Double getSheetHeight() {
		return sheetHeight;
	}

	public Long getDrawingId() {
		return drawingId;
	}

	public String getDxfVersion() {
		return dxfVersion;
	}

	public String getDeclaredUnit() {
		return declaredUnit;
	}

	public String getEstimatedUnit() {
		return estimatedUnit;
	}

	public double getExtentWidth() {
		return extentWidth;
	}

	public double getExtentHeight() {
		return extentHeight;
	}

	public String detectedUnit() {
		return declaredUnit != null ? declaredUnit : estimatedUnit;
	}

}
