package com.ainnovaq.metrado.catalog.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkItemRepository extends JpaRepository<WorkItem, Long> {

	boolean existsByInternalCode(String internalCode);

	boolean existsByInternalCodeAndIdNot(String internalCode, Long id);

	boolean existsByCatalogCodeAndActiveTrueAndIdNot(String catalogCode, Long id);

	boolean existsByGroupId(Long groupId);

	List<WorkItem> findByUnitIgnoreCaseOrderByIdAsc(String unit);

	Optional<WorkItem> findFirstByCatalogCodeAndActiveTrueOrderByIdAsc(String catalogCode);

	@EntityGraph(attributePaths = "group")
	Optional<WorkItem> findWithGroupById(Long id);

	@EntityGraph(attributePaths = "group")
	List<WorkItem> findByCatalogCodeIsNotNullOrderByIdAsc();

	@EntityGraph(attributePaths = "group")
	@Query("""
			select w from WorkItem w join w.group g
			where (:text = '' or lower(w.name) like lower(concat('%', :text, '%'))
				or lower(w.internalCode) like lower(concat('%', :text, '%'))
				or lower(w.catalogCode) like lower(concat('%', :text, '%')))
			and (:groupCode = '' or g.code = :groupCode or g.code like concat(:groupCode, '.%'))
			and (:active is null or w.active = :active)""")
	Page<WorkItem> search(@Param("text") String text, @Param("groupCode") String groupCode,
			@Param("active") Boolean active, Pageable pageable);

}
