package com.ainnovaq.metrado.drawings.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "height_suggestions")
public class HeightSuggestion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "drawing_id", nullable = false)
	private Long drawingId;

	@Column(name = "element_class", nullable = false)
	private String elementClass;

	@Column(nullable = false)
	private String parameter;

	@Column(nullable = false)
	private BigDecimal value;

	@Column(name = "floor_level")
	private String floorLevel;

	@Column(name = "sheet_code")
	private String sheetCode;

	@Column(name = "view_title")
	private String viewTitle;

	private String evidence;

	protected HeightSuggestion() {
	}

	HeightSuggestion(Long drawingId, String elementClass, String parameter, BigDecimal value, String floorLevel,
			String sheetCode, String viewTitle, String evidence) {
		this.drawingId = drawingId;
		this.elementClass = elementClass;
		this.parameter = parameter;
		this.value = value;
		this.floorLevel = floorLevel;
		this.sheetCode = sheetCode;
		this.viewTitle = viewTitle;
		this.evidence = evidence;
	}

	public Long getDrawingId() {
		return drawingId;
	}

	public String getElementClass() {
		return elementClass;
	}

	public String getParameter() {
		return parameter;
	}

	public BigDecimal getValue() {
		return value;
	}

	public String getFloorLevel() {
		return floorLevel;
	}

	public String getSheetCode() {
		return sheetCode;
	}

	public String getViewTitle() {
		return viewTitle;
	}

	public String getEvidence() {
		return evidence;
	}

}
