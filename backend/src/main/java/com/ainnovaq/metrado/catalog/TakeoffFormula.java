package com.ainnovaq.metrado.catalog;

public enum TakeoffFormula {

	PLAN_AREA_X_HEIGHT(true),

	PLAN_AREA(false),

	PERIMETER_X_HEIGHT(true),

	TWO_SIDES_LENGTH_X_HEIGHT(true),

	LENGTH_X_WIDTH_X_HEIGHT(true),

	BEAM_EXPOSED_SURFACE(true),

	WALL_AREA(true),

	WALL_TWO_FACES(true),

	OPENING_AREA(true, false),

	LENGTH(false),

	COUNT(false, false),

	STEEL_BY_RATIO(true);

	private final boolean needsHeight;

	private final boolean takesWaste;

	TakeoffFormula(boolean needsHeight) {
		this(needsHeight, true);
	}

	TakeoffFormula(boolean needsHeight, boolean takesWaste) {
		this.needsHeight = needsHeight;
		this.takesWaste = takesWaste;
	}

	public boolean needsHeight() {
		return needsHeight;
	}

	public boolean takesWaste() {
		return takesWaste;
	}

}
