package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;

import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

public record LineElement(@JsonUnwrapped ElementDetails element, Contribution contribution) {

	public record Contribution(TakeoffFormula formula, BigDecimal ratio, String unit, double length, double width,
			double height, double planArea, double perimeter, double openings, double volume, double quantity) {
	}

}
