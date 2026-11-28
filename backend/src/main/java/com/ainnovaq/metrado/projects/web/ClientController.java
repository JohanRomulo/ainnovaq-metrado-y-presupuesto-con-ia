package com.ainnovaq.metrado.projects.web;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.ainnovaq.metrado.projects.domain.Client;
import com.ainnovaq.metrado.projects.domain.ClientService;
import com.ainnovaq.metrado.shared.web.PageResponse;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clients")
class ClientController {

	record ClientRequest(@NotBlank @Size(max = 150) String name, @NotBlank String identityDocument,
			@Email @Size(max = 254) String email, @Size(max = 20) String phone) {
	}

	record ClientResponse(Long id, String name, String identityDocument, String email, String phone) {

		static ClientResponse of(Client c) {
			return new ClientResponse(c.getId(), c.getName(), c.getIdentityDocument(), c.getEmail(), c.getPhone());
		}

	}

	private final ClientService clients;

	ClientController(ClientService clients) {
		this.clients = clients;
	}

	@GetMapping
	PageResponse<ClientResponse> search(@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return PageResponse.of(clients.search(q, PageRequest.of(page, Math.min(size, 100), Sort.by("name"))),
				ClientResponse::of);
	}

	@GetMapping("/{id}")
	ClientResponse get(@PathVariable Long id) {
		return ClientResponse.of(clients.get(id));
	}

	@PostMapping
	ResponseEntity<ClientResponse> create(@Valid @RequestBody ClientRequest request) {
		Client client = clients.create(request.name(), request.identityDocument(), request.email(), request.phone());
		return ResponseEntity.created(URI.create("/api/clients/" + client.getId())).body(ClientResponse.of(client));
	}

	@PutMapping("/{id}")
	ClientResponse update(@PathVariable Long id, @Valid @RequestBody ClientRequest request) {
		return ClientResponse.of(
				clients.update(id, request.name(), request.identityDocument(), request.email(), request.phone()));
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable Long id) {
		clients.delete(id);
		return ResponseEntity.noContent().build();
	}

}
