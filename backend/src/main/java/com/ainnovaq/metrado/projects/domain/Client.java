package com.ainnovaq.metrado.projects.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "clients")
public class Client {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	@Column(name = "identity_document", nullable = false, unique = true)
	private String identityDocument;

	private String email;

	private String phone;

	protected Client() {
	}

	public Client(String name, String identityDocument, String email, String phone) {
		update(name, identityDocument, email, phone);
	}

	public void update(String name, String identityDocument, String email, String phone) {
		this.name = name.trim();
		this.identityDocument = identityDocument;
		this.email = email == null || email.isBlank() ? null : email.trim().toLowerCase();
		this.phone = phone == null || phone.isBlank() ? null : phone.trim();
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getIdentityDocument() {
		return identityDocument;
	}

	public String getEmail() {
		return email;
	}

	public String getPhone() {
		return phone;
	}

}
