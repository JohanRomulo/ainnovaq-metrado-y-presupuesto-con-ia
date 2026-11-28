package com.ainnovaq.metrado.budget.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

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
@Table(name = "budget_chapters")
public class BudgetChapter {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "budget_id")
	private Budget budget;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_chapter_id")
	private BudgetChapter parent;

	@Column(nullable = false)
	private String code;

	@Column(nullable = false)
	private String name;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@OneToMany(mappedBy = "chapter", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder, id")
	private List<BudgetItem> items = new ArrayList<>();

	protected BudgetChapter() {
	}

	BudgetChapter(Budget budget, BudgetChapter parent, String code, String name, int sortOrder) {
		this.budget = budget;
		this.parent = parent;
		this.code = code;
		this.name = name;
		this.sortOrder = sortOrder;
	}

	public BudgetItem addItem(BudgetItem item) {
		item.moveTo(this, items.size());
		items.add(item);
		return item;
	}

	void removeItem(BudgetItem item) {
		items.remove(item);
	}

	public void place(BudgetItem item, int position) {
		if (item.getChapter() != null) {
			item.getChapter().removeItem(item);
		}
		int index = Math.max(0, Math.min(position, items.size()));
		items.add(index, item);
		for (int i = 0; i < items.size(); i++) {
			items.get(i).moveTo(this, i);
		}
	}

	public void rename(String code, String name) {
		this.code = code;
		this.name = name;
	}

	public void moveUnder(BudgetChapter newParent, int sortOrder) {
		this.parent = newParent;
		this.sortOrder = sortOrder;
	}

	public boolean contains(BudgetChapter other) {
		for (BudgetChapter c = other; c != null; c = c.parent) {
			if (c == this) {
				return true;
			}
		}
		return false;
	}

	public BigDecimal itemsSubtotal() {
		return items.stream().map(BudgetItem::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public Long getId() {
		return id;
	}

	public Budget getBudget() {
		return budget;
	}

	public BudgetChapter getParent() {
		return parent;
	}

	public String getCode() {
		return code;
	}

	public String getName() {
		return name;
	}

	public int getLevel() {
		return parent == null ? 1 : parent.getLevel() + 1;
	}

	public int getSortOrder() {
		return sortOrder;
	}

	public void setSortOrder(int sortOrder) {
		this.sortOrder = sortOrder;
	}

	public List<BudgetItem> getItems() {
		return items;
	}

}
