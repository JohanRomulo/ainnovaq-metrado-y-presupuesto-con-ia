package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "element_parameters")
public class ElementParameter {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(optional = false)
	@JoinColumn(name = "detected_element_id")
	private DetectedElement element;

	private BigDecimal height;

	private BigDecimal thickness;

	@Column(name = "floor_level")
	private BigDecimal floorLevel;

	protected ElementParameter() {
	}

	ElementParameter(DetectedElement element) {
		this.element = element;
	}

	void update(BigDecimal height, BigDecimal thickness, BigDecimal floorLevel) {
		if (height != null) {
			this.height = height;
		}
		if (thickness != null) {
			this.thickness = thickness;
		}
		if (floorLevel != null) {
			this.floorLevel = floorLevel;
		}
	}

	public BigDecimal getHeight() {
		return height;
	}

	public BigDecimal getThickness() {
		return thickness;
	}

	public BigDecimal getFloorLevel() {
		return floorLevel;
	}

}
