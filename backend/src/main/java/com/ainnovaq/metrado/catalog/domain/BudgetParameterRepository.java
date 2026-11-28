package com.ainnovaq.metrado.catalog.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetParameterRepository extends JpaRepository<BudgetParameter, Long> {

	List<BudgetParameter> findAllByOrderByEffectiveFromDesc();

	Optional<BudgetParameter> findFirstByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(LocalDate date);

	boolean existsByEffectiveFrom(LocalDate effectiveFrom);

}
