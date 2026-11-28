package com.ainnovaq.metrado.takeoff.calculation;

import java.util.Map;
import java.util.Set;

import com.ainnovaq.metrado.catalog.CatalogLookup.TakeoffRuleRef;

final class InstallationSystems {

	private static final Map<String, String> PLUMBING_GROUPS = Map.of("OE.4.1", "WATER", "OE.4.2", "WATER", "OE.4.3",
			"WATER", "OE.4.6", "DRAINAGE");

	private static final Map<String, String> ELECTRICAL_CLASSES = Map.of("LIGHT_POINT", "LIGHTING", "SWITCH",
			"LIGHTING", "PANEL_BOARD", "LIGHTING", "OUTLET", "OUTLETS", "SPECIAL_OUTLET", "OUTLETS", "COMMUNICATIONS",
			"COMMUNICATIONS", "DOORBELL", "COMMUNICATIONS", "GAS_POINT", "GAS", "GAS_PIPE", "GAS");

	private static final Set<String> SYSTEMS = Set.of("WATER", "DRAINAGE", "LIGHTING", "OUTLETS", "COMMUNICATIONS",
			"GAS");

	private InstallationSystems() {
	}

	static boolean measures(String system, String elementClass, TakeoffRuleRef rule) {
		if (system == null || !SYSTEMS.contains(system)) {
			return true;
		}
		String own = systemOf(elementClass, rule);
		return own == null || own.equals(system);
	}

	static String systemOf(String elementClass, TakeoffRuleRef rule) {
		String byClass = ELECTRICAL_CLASSES.get(elementClass);
		if (byClass != null) {
			return byClass;
		}
		String group = rule.itemGroupCode();
		if (group == null) {
			return null;
		}
		return PLUMBING_GROUPS.entrySet()
			.stream()
			.filter(g -> group.equals(g.getKey()) || group.startsWith(g.getKey() + "."))
			.map(Map.Entry::getValue)
			.findFirst()
			.orElse(null);
	}

}
