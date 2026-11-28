package com.ainnovaq.metrado.drawings.domain;

import java.util.ArrayList;
import java.util.List;

import com.ainnovaq.metrado.drawings.Discipline;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "drawings")
public class Drawing {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "drawing_set_id")
	private DrawingSet drawingSet;

	@Column(name = "file_name", nullable = false)
	private String fileName;

	@Column(name = "file_path", nullable = false)
	private String filePath;

	@Column(name = "file_hash", nullable = false)
	private String fileHash;

	@Column(name = "original_size", nullable = false)
	private long originalSize;

	@Column(name = "stored_size", nullable = false)
	private long storedSize;

	private String unit;

	private String scale;

	@OneToMany(mappedBy = "drawing", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<Sheet> sheets = new ArrayList<>();

	protected Drawing() {
	}

	Drawing(DrawingSet drawingSet, String fileName, String filePath, String fileHash, long originalSize,
			long storedSize) {
		this.drawingSet = drawingSet;
		this.fileName = fileName;
		this.filePath = filePath;
		this.fileHash = fileHash;
		this.originalSize = originalSize;
		this.storedSize = storedSize;
	}

	public void confirmUnits(String unit, String scale) {
		this.unit = unit;
		this.scale = scale;
	}

	public Sheet addSheet(String code, String name, Discipline discipline, String outline) {
		Sheet sheet = new Sheet(this, code, name, discipline, outline);
		sheets.add(sheet);
		return sheet;
	}

	void removeSheet(Sheet sheet) {
		sheets.remove(sheet);
	}

	public Long getId() {
		return id;
	}

	public DrawingSet getDrawingSet() {
		return drawingSet;
	}

	public String getFileName() {
		return fileName;
	}

	public String getFilePath() {
		return filePath;
	}

	public String getFileHash() {
		return fileHash;
	}

	public long getOriginalSize() {
		return originalSize;
	}

	public long getStoredSize() {
		return storedSize;
	}

	public String getUnit() {
		return unit;
	}

	public String getScale() {
		return scale;
	}

	public List<Sheet> getSheets() {
		return sheets;
	}

}
