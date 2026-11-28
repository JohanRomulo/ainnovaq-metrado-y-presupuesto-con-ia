package com.ainnovaq.metrado.takeoff.domain;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ainnovaq.metrado.takeoff.TakeoffStatus;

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
@Table(name = "takeoffs")
public class Takeoff {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "drawing_set_id", nullable = false)
	private Long drawingSetId;

	@Column(nullable = false)
	private int version;

	@Column(name = "approved_at")
	private Instant approvedAt;

	@OneToMany(mappedBy = "takeoff", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<TakeoffItem> items = new ArrayList<>();

	protected Takeoff() {
	}

	public Takeoff(Long drawingSetId, int version) {
		this.drawingSetId = drawingSetId;
		this.version = version;
	}

	public void replaceItems(List<TakeoffItem> newItems) {
		Map<List<Long>, Deque<TakeoffItem>> current = new HashMap<>();
		items.forEach(i -> current.computeIfAbsent(i.key(), k -> new ArrayDeque<>()).add(i));
		Set<TakeoffItem> kept = Collections.newSetFromMap(new IdentityHashMap<>());
		List<TakeoffItem> added = new ArrayList<>();
		for (TakeoffItem item : newItems) {
			Deque<TakeoffItem> same = current.get(item.key());
			TakeoffItem existing = same == null ? null : same.poll();
			if (existing != null) {
				existing.takeValuesOf(item);
				kept.add(existing);
			}
			else {
				item.attachTo(this);
				added.add(item);
			}
		}
		items.removeIf(i -> !kept.contains(i));
		items.addAll(added);
	}

	public void approve() {
		this.approvedAt = Instant.now();
	}

	public boolean isApproved() {
		return approvedAt != null;
	}

	public Long getId() {
		return id;
	}

	public Long getDrawingSetId() {
		return drawingSetId;
	}

	public int getVersion() {
		return version;
	}

	public TakeoffStatus getStatus() {
		return isApproved() ? TakeoffStatus.APPROVED : TakeoffStatus.PENDING;
	}

	public Instant getApprovedAt() {
		return approvedAt;
	}

	public List<TakeoffItem> getItems() {
		return items;
	}

}
