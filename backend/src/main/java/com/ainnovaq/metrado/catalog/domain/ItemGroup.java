package com.ainnovaq.metrado.catalog.domain;

import com.ainnovaq.metrado.catalog.CatalogCodes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "item_groups")
public class ItemGroup {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_group_id")
	private ItemGroup parentGroup;

	@Column(nullable = false, unique = true)
	private String code;

	@Column(nullable = false)
	private String name;

	protected ItemGroup() {
	}

	public ItemGroup(String code, String name, ItemGroup parentGroup) {
		this.code = code;
		this.parentGroup = parentGroup;
		rename(name);
	}

	public void rename(String name) {
		this.name = name.trim();
	}

	void moveUnder(ItemGroup parent) {
		this.parentGroup = parent;
	}

	Long parentId() {
		return parentGroup == null ? null : parentGroup.getId();
	}

	public Long getId() {
		return id;
	}

	public ItemGroup getParentGroup() {
		return parentGroup;
	}

	public String getCode() {
		return code;
	}

	public String getName() {
		return name;
	}

	public int getLevel() {
		return CatalogCodes.level(code);
	}

}
