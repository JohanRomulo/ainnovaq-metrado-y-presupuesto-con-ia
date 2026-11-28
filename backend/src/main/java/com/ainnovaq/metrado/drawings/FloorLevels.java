package com.ainnovaq.metrado.drawings;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class FloorLevels {

	public static final String PATTERN = "^$|S[12]|SS|[1-9]|10|AZ";

	public static final Map<String, String> NAMES;

	static {
		Map<String, String> names = new LinkedHashMap<>();
		names.put("S2", "Sótano 2");
		names.put("S1", "Sótano 1");
		names.put("SS", "Semisótano");
		for (int floor = 1; floor <= 10; floor++) {
			names.put(String.valueOf(floor), "Piso " + floor);
		}
		names.put("AZ", "Azotea / techo");
		NAMES = Map.copyOf(names);
	}

	private FloorLevels() {
	}

	public static String normalize(String floorLevel) {
		if (floorLevel == null || floorLevel.isBlank()) {
			return null;
		}
		String code = floorLevel.trim().toUpperCase(java.util.Locale.ROOT);
		code = switch (code) {
			case "SOTANO", "SÓTANO" -> "S1";
			case "SEMISOTANO", "SEMISÓTANO" -> "SS";
			case "AZOTEA" -> "AZ";
			default -> code;
		};
		return NAMES.containsKey(code) ? code : null;
	}

	private static final List<String> ORDER = List.of("S2", "S1", "SS", "1", "2", "3", "4", "5", "6", "7", "8", "9",
			"10", "AZ");

	public static List<String> range(String from, String to) {
		int a = from == null ? -1 : ORDER.indexOf(from);
		if (a < 0) {
			return from == null ? List.of() : List.of(from);
		}
		int b = to == null ? a : ORDER.indexOf(to);
		return b < a ? List.of() : ORDER.subList(a, b + 1);
	}

	private static final String ORDINAL = "\\s*(?:°|º|ER|RO|DO|TO|VO|NO|MO|\\.)?\\s*";

	private static final Pattern RANGE = Pattern.compile("(?<!\\d)(10|[1-9])" + ORDINAL + "(?:AL|A|-|–|HASTA|Y|,)\\s*"
			+ "(?:(?:10|[1-9])" + ORDINAL + "(?:,|Y)\\s*)*(10|[1-9])" + ORDINAL + "(?:PISOS?|NIVEL(?:ES)?|PLANTAS?)\\b");

	private static final Pattern RANGE_AFTER = Pattern.compile(
			"\\b(?:PISOS|NIVELES|PLANTAS)\\s*(10|[1-9])\\s*(?:°|º)?\\s*(?:AL|A|-|–|HASTA)\\s*(10|[1-9])(?!\\d)");

	public static List<String> rangeInTitle(String title) {
		if (title == null) {
			return List.of();
		}
		String t = title.toUpperCase(java.util.Locale.ROOT);
		Matcher m = RANGE.matcher(t);
		if (!m.find()) {
			m = RANGE_AFTER.matcher(t);
			if (!m.find()) {
				return List.of();
			}
		}
		List<String> floors = range(m.group(1), m.group(2));
		return floors.size() > 1 ? floors : List.of();
	}

	public static String name(String floorLevel) {
		return floorLevel == null ? null : NAMES.getOrDefault(floorLevel, floorLevel);
	}

}
