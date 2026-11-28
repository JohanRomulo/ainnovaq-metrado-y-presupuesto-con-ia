package com.ainnovaq.metrado.projects.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClientRepository extends JpaRepository<Client, Long> {

	boolean existsByIdentityDocument(String identityDocument);

	boolean existsByIdentityDocumentAndIdNot(String identityDocument, Long id);

	@Query("""
			select c from Client c where :text = ''
			or lower(c.name) like lower(concat('%', :text, '%')) or c.identityDocument like concat('%', :text, '%')""")
	Page<Client> search(@Param("text") String text, Pageable pageable);

}
