package com.ainnovaq.metrado.projects.domain;

import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ClientService {

	private final ClientRepository clients;

	private final ProjectRepository projects;

	public ClientService(ClientRepository clients, ProjectRepository projects) {
		this.clients = clients;
		this.projects = projects;
	}

	@Transactional(readOnly = true)
	public Page<Client> search(String text, Pageable pageable) {
		return clients.search(text == null ? "" : text.trim(), pageable);
	}

	@Transactional(readOnly = true)
	public Client get(Long id) {
		return clients.findById(id).orElseThrow(() -> new ResourceNotFoundException("Client", id));
	}

	public Client create(String name, String identityDocument, String email, String phone) {
		requireValidDocument(identityDocument);
		if (clients.existsByIdentityDocument(identityDocument)) {
			throw documentInUse();
		}
		return clients.save(new Client(name, identityDocument, email, phone));
	}

	public Client update(Long id, String name, String identityDocument, String email, String phone) {
		Client client = get(id);
		requireValidDocument(identityDocument);
		if (clients.existsByIdentityDocumentAndIdNot(identityDocument, id)) {
			throw documentInUse();
		}
		client.update(name, identityDocument, email, phone);
		return client;
	}

	public void delete(Long id) {
		Client client = get(id);
		if (projects.existsByClientId(id)) {
			throw new BusinessRuleException("CLIENT_HAS_PROJECTS", "The client has projects and cannot be deleted");
		}
		clients.delete(client);
	}

	private static void requireValidDocument(String document) {
		if (!IdentityDocuments.isValid(document)) {
			throw new BusinessRuleException("INVALID_IDENTITY_DOCUMENT",
					"Enter a DNI (8 digits) or a valid RUC (11 digits)");
		}
	}

	private static BusinessRuleException documentInUse() {
		return new BusinessRuleException("IDENTITY_DOCUMENT_IN_USE", "Another client has this DNI or RUC");
	}

}
