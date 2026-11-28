package com.ainnovaq.metrado.projects.domain;

import java.util.Optional;

import com.ainnovaq.metrado.projects.ProjectStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, Long> {

	boolean existsByClientId(Long clientId);

	@Override
	@EntityGraph(attributePaths = "client")
	Optional<Project> findById(Long id);

	@Query(value = """
			select p from Project p join fetch p.client c
			where (:clientId is null or c.id = :clientId) and (:status is null or p.status = :status)
			and (:text = '' or lower(p.name) like lower(concat('%', :text, '%')))""",
			countQuery = """
			select count(p) from Project p join p.client c
			where (:clientId is null or c.id = :clientId) and (:status is null or p.status = :status)
			and (:text = '' or lower(p.name) like lower(concat('%', :text, '%')))""")
	Page<Project> search(@Param("clientId") Long clientId, @Param("status") ProjectStatus status,
			@Param("text") String text, Pageable pageable);

}
