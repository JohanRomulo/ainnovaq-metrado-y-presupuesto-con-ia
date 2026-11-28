package com.ainnovaq.metrado.drawings.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.ainnovaq.metrado.drawings.Discipline;
import com.ainnovaq.metrado.drawings.ViewRole;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "sheets")
public class Sheet {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "drawing_id")
	private Drawing drawing;

	private String code;

	private String name;

	@Enumerated(EnumType.STRING)
	private Discipline discipline;

	private String outline;

	@Column(nullable = false)
	private boolean confirmed;

	@OneToMany(mappedBy = "sheet", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<DrawingView> views = new ArrayList<>();

	protected Sheet() {
	}

	Sheet(Drawing drawing, String code, String name, Discipline discipline, String outline) {
		this.drawing = drawing;
		this.code = code;
		this.name = name;
		this.discipline = discipline;
		this.outline = outline;
	}

	void outline(String outline) {
		this.outline = outline;
	}

	public void update(String code, String name, Discipline discipline, boolean confirmed) {
		this.code = code;
		this.name = name;
		this.discipline = discipline;
		this.confirmed = confirmed;
	}

	public DrawingView addView(String title, ViewRole role, Discipline discipline, String floorLevel, String scale,
			String outline, BigDecimal confidence) {
		DrawingView view = new DrawingView(this, title, role, discipline, floorLevel, scale, outline, confidence);
		views.add(view);
		return view;
	}

	void removeView(DrawingView view) {
		views.remove(view);
	}

	Drawing getDrawing() {
		return drawing;
	}

	public Long getId() {
		return id;
	}

	public String getCode() {
		return code;
	}

	public String getName() {
		return name;
	}

	public Discipline getDiscipline() {
		return discipline;
	}

	public String getOutline() {
		return outline;
	}

	public boolean isConfirmed() {
		return confirmed;
	}

	public List<DrawingView> getViews() {
		return views;
	}

}
