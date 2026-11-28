package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.RuleOperator;
import com.ainnovaq.metrado.catalog.ValidationField;
import com.ainnovaq.metrado.projects.ProjectType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "validation_rules")
public class ValidationRule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "work_item_id")
	private Long workItemId;

	@Column(nullable = false)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "evaluated_field", nullable = false)
	private ValidationField evaluatedField;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private RuleOperator operator;

	@Column(name = "min_value")
	private BigDecimal minValue;

	@Column(name = "max_value")
	private BigDecimal maxValue;

	@Column(name = "expected_unit")
	private String expectedUnit;

	@Column(name = "applicable_element")
	private String applicableElement;

	@Enumerated(EnumType.STRING)
	@Column(name = "applicable_project_type")
	private ProjectType applicableProjectType;

	@Enumerated(EnumType.STRING)
	@Column(name = "alert_level", nullable = false)
	private AlertLevel alertLevel;

	@Column(name = "standard_reference")
	private String standardReference;

	private String measure;

	@Column(name = "denominator_element")
	private String denominatorElement;

	@Column(name = "denominator_measure")
	private String denominatorMeasure;

	protected ValidationRule() {
	}

	public ValidationRule(Spec spec) {
		update(spec);
	}

	public record Spec(String description, ValidationField evaluatedField, RuleOperator operator, BigDecimal minValue,
			BigDecimal maxValue, String expectedUnit, String applicableElement, ProjectType applicableProjectType,
			AlertLevel alertLevel, String standardReference, Long workItemId, String measure,
			String denominatorElement, String denominatorMeasure) {

		public Spec(String description, ValidationField evaluatedField, RuleOperator operator, BigDecimal minValue,
				BigDecimal maxValue, String expectedUnit, String applicableElement, ProjectType applicableProjectType,
				AlertLevel alertLevel, String standardReference, Long workItemId) {
			this(description, evaluatedField, operator, minValue, maxValue, expectedUnit, applicableElement,
					applicableProjectType, alertLevel, standardReference, workItemId, null, null, null);
		}

	}

	public void update(Spec spec) {
		this.description = spec.description();
		this.evaluatedField = spec.evaluatedField();
		this.operator = spec.operator();
		this.minValue = spec.minValue();
		this.maxValue = spec.maxValue();
		this.expectedUnit = spec.expectedUnit();
		this.applicableElement = spec.applicableElement();
		this.applicableProjectType = spec.applicableProjectType();
		this.alertLevel = spec.alertLevel();
		this.standardReference = spec.standardReference();
		this.workItemId = spec.workItemId();
		this.measure = spec.measure();
		this.denominatorElement = spec.denominatorElement();
		this.denominatorMeasure = spec.denominatorMeasure();
	}

	public String getMeasure() {
		return measure;
	}

	public String getDenominatorElement() {
		return denominatorElement;
	}

	public String getDenominatorMeasure() {
		return denominatorMeasure;
	}

	public Long getId() {
		return id;
	}

	public Long getWorkItemId() {
		return workItemId;
	}

	public String getDescription() {
		return description;
	}

	public ValidationField getEvaluatedField() {
		return evaluatedField;
	}

	public RuleOperator getOperator() {
		return operator;
	}

	public BigDecimal getMinValue() {
		return minValue;
	}

	public BigDecimal getMaxValue() {
		return maxValue;
	}

	public String getExpectedUnit() {
		return expectedUnit;
	}

	public String getApplicableElement() {
		return applicableElement;
	}

	public ProjectType getApplicableProjectType() {
		return applicableProjectType;
	}

	public AlertLevel getAlertLevel() {
		return alertLevel;
	}

	public String getStandardReference() {
		return standardReference;
	}

}
