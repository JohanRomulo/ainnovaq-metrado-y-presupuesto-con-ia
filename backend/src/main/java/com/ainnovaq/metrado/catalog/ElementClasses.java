package com.ainnovaq.metrado.catalog;

import java.util.Set;

public final class ElementClasses {

	public static final String OTHER = "OTHER";

	public static final String UNKNOWN = "UNKNOWN";

	public static final Set<String> ALL = Set.of("FOOTING", "STRIP_FOUNDATION", "FOUNDATION_BEAM", "PLINTH", "COLUMN",
			"SHEAR_WALL", "BEAM", "SLAB", "STAIRS", "RETAINING_WALL", "WATER_TANK", "WALL", "DOOR", "WINDOW", "FLOOR",
			"RAILING", "ROOF_COVER", "TOILET", "BIDET", "SINK", "KITCHEN_SINK", "SHOWER", "URINAL", "FLOOR_DRAIN", "CLEANOUT_BOX",
			"THREADED_CLEANOUT", "VALVE", "WATER_HEATER", "COLD_WATER_PIPE", "HOT_WATER_PIPE", "DRAIN_PIPE", "VENT_PIPE",
			"OUTLET", "SWITCH", "LIGHT_POINT", "PANEL_BOARD", "ELECTRICAL_CONDUIT", "SPECIAL_OUTLET", "COMMUNICATIONS",
			"DOORBELL", "GROUNDING", "GAS_POINT", "GAS_PIPE", OTHER);

	public static final Set<String> OPENINGS = Set.of("DOOR", "WINDOW");

	public static final String WALL = "WALL";

	public static final Set<String> PIPES = Set.of("COLD_WATER_PIPE", "HOT_WATER_PIPE", "DRAIN_PIPE",
			"ELECTRICAL_CONDUIT", "GAS_PIPE");

	public static final Set<String> PLAN_AREA_CONCRETE = Set.of("COLUMN", "SHEAR_WALL", "FOOTING", "SLAB");

	public static final Set<String> FOUNDATIONS = Set.of("FOOTING", "STRIP_FOUNDATION", "FOUNDATION_BEAM");

	public static final Set<String> PLAN_OUTLINE = Set.of("WALL", "COLUMN", "SHEAR_WALL");

	public static boolean notMeasured(String elementClass) {
		return OTHER.equals(elementClass) || UNKNOWN.equals(elementClass);
	}

	private ElementClasses() {
	}

}
