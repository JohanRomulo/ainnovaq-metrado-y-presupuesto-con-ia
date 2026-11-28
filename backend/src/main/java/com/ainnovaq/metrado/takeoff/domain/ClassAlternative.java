package com.ainnovaq.metrado.takeoff.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record ClassAlternative(@Column(name = "element_class", nullable = false) String elementClass,
		@Column(nullable = false) BigDecimal confidence) {
}
