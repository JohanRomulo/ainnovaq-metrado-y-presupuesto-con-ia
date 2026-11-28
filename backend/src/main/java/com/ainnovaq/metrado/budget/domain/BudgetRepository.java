package com.ainnovaq.metrado.budget.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

	Optional<Budget> findByTakeoffId(Long takeoffId);

}
