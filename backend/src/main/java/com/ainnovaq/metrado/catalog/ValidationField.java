package com.ainnovaq.metrado.catalog;

public enum ValidationField {

	ELEMENT_HEIGHT, ELEMENT_THICKNESS, ELEMENT_LENGTH, ELEMENT_WIDTH, ELEMENT_PLAN_AREA, ELEMENT_HEIGHT_TO_THICKNESS,
	ITEM_QUANTITY, ITEM_RATIO, BUILT_AREA_INDICATOR;

	public boolean comparesMeasures() {
		return this == ITEM_RATIO || this == BUILT_AREA_INDICATOR;
	}

}
