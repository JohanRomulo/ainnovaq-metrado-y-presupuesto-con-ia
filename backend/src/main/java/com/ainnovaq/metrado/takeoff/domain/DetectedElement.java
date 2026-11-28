package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.ainnovaq.metrado.takeoff.ChangeStatus;
import com.ainnovaq.metrado.takeoff.ReviewStatus;

import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "detected_elements")
public class DetectedElement {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "drawing_view_id", nullable = false)
	private Long drawingViewId;

	@Column(name = "layer_block_mapping_id")
	private Long layerBlockMappingId;

	@Column(name = "previous_element_id")
	private Long previousElementId;

	@Column(name = "element_class", nullable = false)
	private String elementClass;

	@Column(name = "proposed_class", nullable = false)
	private String proposedClass;

	@Column(nullable = false)
	private BigDecimal confidence;

	@Enumerated(EnumType.STRING)
	@Column(name = "review_status", nullable = false)
	private ReviewStatus reviewStatus;

	@Column(nullable = false)
	private boolean corrected;

	@ElementCollection(fetch = FetchType.EAGER)
	@Fetch(FetchMode.SUBSELECT)
	@CollectionTable(name = "detected_element_handles", joinColumns = @JoinColumn(name = "detected_element_id"))
	@Column(name = "handle")
	@OrderBy
	private List<String> handles = new ArrayList<>();

	private String outline;

	@Column(name = "base_quantity")
	private BigDecimal baseQuantity;

	@Column(name = "base_unit")
	private String baseUnit;

	@Column(name = "source_layer")
	private String sourceLayer;

	@Column(name = "block_name")
	private String blockName;

	@Enumerated(EnumType.STRING)
	@Column(name = "change_status")
	private ChangeStatus changeStatus;

	@Column(name = "geometry_hash")
	private String geometryHash;

	@ElementCollection(fetch = FetchType.EAGER)
	@Fetch(FetchMode.SUBSELECT)
	@CollectionTable(name = "element_class_alternatives", joinColumns = @JoinColumn(name = "detected_element_id"))
	@OrderColumn(name = "position")
	private List<ClassAlternative> alternatives = new ArrayList<>();

	@Column(name = "ai_warning")
	private String aiWarning;

	private String unknownGroup;

	@Column(name = "proposed_outline")
	private String proposedOutline;

	@OneToOne(mappedBy = "element", cascade = CascadeType.ALL, orphanRemoval = true)
	private ElementParameter parameter;

	@Column(name = "element_type_id")
	private Long elementTypeId;

	@Column(name = "type_proposed", nullable = false)
	private boolean typeProposed;

	@Column(name = "type_reason")
	private String typeReason;

	protected DetectedElement() {
	}

	public static DetectedElement detected(Long drawingViewId, String elementClass, BigDecimal confidence,
			ReviewStatus reviewStatus, List<String> handles, String outline, BigDecimal baseQuantity, String baseUnit,
			String sourceLayer, String blockName, String geometryHash, List<ClassAlternative> alternatives,
			String aiWarning) {
		DetectedElement e = new DetectedElement();
		e.drawingViewId = drawingViewId;
		e.elementClass = elementClass;
		e.proposedClass = elementClass;
		e.confidence = confidence;
		e.reviewStatus = reviewStatus;
		handles.stream().distinct().forEach(e.handles::add);
		e.outline = outline;
		e.baseQuantity = baseQuantity;
		e.baseUnit = baseUnit;
		e.sourceLayer = sourceLayer;
		e.blockName = blockName;
		e.geometryHash = geometryHash;
		e.alternatives.addAll(alternatives);
		e.aiWarning = aiWarning;
		return e;
	}

	public static DetectedElement added(Long drawingViewId, String elementClass, String outline,
			BigDecimal baseQuantity, String baseUnit) {
		DetectedElement e = detected(drawingViewId, elementClass, BigDecimal.ONE, ReviewStatus.OK, List.of(), outline,
				baseQuantity, baseUnit, null, null, null, List.of(), null);
		e.corrected = true;
		return e;
	}

	public void inUnknownGroup(String unknownGroup) {
		this.unknownGroup = unknownGroup;
	}

	public void recognizedBy(Long layerBlockMappingId) {
		this.layerBlockMappingId = layerBlockMappingId;
	}

	public void linkToPrevious(Long previousElementId, ChangeStatus changeStatus) {
		this.previousElementId = previousElementId;
		this.changeStatus = changeStatus;
	}

	public void inheritReview(String elementClass, boolean stillReviewed) {
		if (!elementClass.equals(this.elementClass)) {
			clearType();
		}
		this.elementClass = elementClass;
		this.corrected = stillReviewed;
		if (!stillReviewed && reviewStatus == ReviewStatus.OK) {
			reviewStatus = ReviewStatus.REVIEW;
		}
	}

	public void correctClass(String elementClass) {
		if (!elementClass.equals(this.elementClass)) {
			clearType();
		}
		this.elementClass = elementClass;
		this.corrected = true;
	}

	public void confirm() {
		this.corrected = true;
	}

	public void changeOutline(String outline, BigDecimal baseQuantity) {
		if (proposedOutline == null && !handles.isEmpty()) {
			proposedOutline = this.outline;
		}
		this.outline = outline;
		this.baseQuantity = baseQuantity;
		this.corrected = true;
	}

	public void restoreProposedOutline(BigDecimal baseQuantity) {
		this.outline = proposedOutline;
		this.baseQuantity = baseQuantity;
		this.proposedOutline = null;
	}

	public void updateParameters(BigDecimal height, BigDecimal thickness, BigDecimal floorLevel) {
		if (parameter == null) {
			parameter = new ElementParameter(this);
		}
		parameter.update(height, thickness, floorLevel);
	}

	public void proposeType(Long elementTypeId, String reason) {
		if (this.elementTypeId != null && !typeProposed) {
			return;
		}
		this.elementTypeId = elementTypeId;
		this.typeProposed = true;
		this.typeReason = reason;
	}

	public void chooseType(Long elementTypeId) {
		this.elementTypeId = elementTypeId;
		this.typeProposed = false;
		this.typeReason = null;
	}

	public void confirmType() {
		this.typeProposed = false;
		this.typeReason = null;
	}

	public void inheritType(Long elementTypeId, boolean proposed, String reason) {
		this.elementTypeId = elementTypeId;
		this.typeProposed = proposed;
		this.typeReason = reason;
	}

	private void clearType() {
		this.elementTypeId = null;
		this.typeProposed = false;
		this.typeReason = null;
	}

	public Long getElementTypeId() {
		return elementTypeId;
	}

	public boolean isTypeProposed() {
		return typeProposed;
	}

	public String getTypeReason() {
		return typeReason;
	}

	public Long getId() {
		return id;
	}

	public Long getDrawingViewId() {
		return drawingViewId;
	}

	public String getElementClass() {
		return elementClass;
	}

	public String getProposedClass() {
		return proposedClass;
	}

	public BigDecimal getConfidence() {
		return confidence;
	}

	public ReviewStatus getReviewStatus() {
		return reviewStatus;
	}

	public boolean isCorrected() {
		return corrected;
	}

	public List<String> getHandles() {
		return handles;
	}

	public String getOutline() {
		return outline;
	}

	public BigDecimal getBaseQuantity() {
		return baseQuantity;
	}

	public String getBaseUnit() {
		return baseUnit;
	}

	public String getSourceLayer() {
		return sourceLayer;
	}

	public String getBlockName() {
		return blockName;
	}

	public Long getPreviousElementId() {
		return previousElementId;
	}

	public Long getLayerBlockMappingId() {
		return layerBlockMappingId;
	}

	public ChangeStatus getChangeStatus() {
		return changeStatus;
	}

	public String getGeometryHash() {
		return geometryHash;
	}

	public List<ClassAlternative> getAlternatives() {
		return alternatives;
	}

	public String getUnknownGroup() {
		return unknownGroup;
	}

	public String getAiWarning() {
		return aiWarning;
	}

	public String getProposedOutline() {
		return proposedOutline;
	}

	public ElementParameter getParameter() {
		return parameter;
	}

}
