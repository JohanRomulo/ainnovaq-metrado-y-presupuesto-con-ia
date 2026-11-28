package com.ainnovaq.metrado.catalog.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemGroupRepository extends JpaRepository<ItemGroup, Long> {

	Optional<ItemGroup> findByCode(String code);

	boolean existsByCode(String code);

	boolean existsByParentGroupId(Long parentGroupId);

}
