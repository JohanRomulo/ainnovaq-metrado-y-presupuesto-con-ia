package com.ainnovaq.metrado.catalog.domain;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UnitCostRepository extends JpaRepository<UnitCost, Long> {

	List<UnitCost> findByWorkItemIdOrderByDateDescIdDesc(Long workItemId);

	@Query(value = """
			SELECT DISTINCT ON (work_item_id) * FROM unit_costs WHERE work_item_id IN (:ids)
			ORDER BY work_item_id, date DESC, id DESC""", nativeQuery = true)
	List<UnitCost> findLatest(@Param("ids") Collection<Long> workItemIds);

	@Query(value = """
			SELECT DISTINCT ON (work_item_id) * FROM unit_costs
			WHERE work_item_id IN (:ids) AND date <= CURRENT_DATE
			ORDER BY work_item_id, date DESC, id DESC""", nativeQuery = true)
	List<UnitCost> findCurrent(@Param("ids") Collection<Long> workItemIds);

}
