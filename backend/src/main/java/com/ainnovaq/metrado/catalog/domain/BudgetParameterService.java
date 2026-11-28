package com.ainnovaq.metrado.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BudgetParameterService {

	private final BudgetParameterRepository parameters;

	public BudgetParameterService(BudgetParameterRepository parameters) {
		this.parameters = parameters;
	}

	@Transactional(readOnly = true)
	public List<BudgetParameter> history() {
		return parameters.findAllByOrderByEffectiveFromDesc();
	}

	@Transactional(readOnly = true)
	public BudgetParameter current() {
		return parameters.findFirstByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(LocalDate.now())
			.orElseThrow(() -> new ResourceNotFoundException("Budget parameters in force on", LocalDate.now()));
	}

	public BudgetParameter create(BigDecimal wastePercentage, BigDecimal overheadPercentage,
			BigDecimal profitPercentage, BigDecimal vatPercentage, BigDecimal minProfitPercentage,
			LocalDate effectiveFrom) {
		LocalDate from = effectiveFrom != null ? effectiveFrom : LocalDate.now();
		if (from.isBefore(LocalDate.now())) {
			throw new BusinessRuleException("EFFECTIVE_DATE_IN_PAST", "The parameters must take effect today or later");
		}
		if (parameters.existsByEffectiveFrom(from)) {
			throw new BusinessRuleException("EFFECTIVE_DATE_IN_USE", "Other parameters take effect on " + from);
		}
		if (profitPercentage.compareTo(minProfitPercentage) < 0) {
			throw new BusinessRuleException("PROFIT_BELOW_MINIMUM",
					"The default profit cannot be below the minimum profit");
		}
		return parameters.save(new BudgetParameter(wastePercentage, overheadPercentage, profitPercentage,
				vatPercentage, minProfitPercentage, from));
	}

}
