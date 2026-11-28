package com.ainnovaq.metrado.budget.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.catalog.CatalogCodes;

final class NormaChapters {

	static final String PREFIX = "OE.";

	static final Comparator<String> BY_CODE = CatalogCodes.BY_CODE;

	private NormaChapters() {
	}

	static List<String> path(String code) {
		String[] parts = code.substring(PREFIX.length()).split("\\.");
		List<String> path = new ArrayList<>();
		StringBuilder current = new StringBuilder(PREFIX.substring(0, PREFIX.length() - 1));
		for (String part : parts) {
			current.append('.').append(part);
			path.add(current.toString());
		}
		return path;
	}

	static String display(String code) {
		return code.startsWith(PREFIX) ? code.substring(PREFIX.length()) : code;
	}

	static String name(String code, Map<String, String> catalogNames) {
		String name = catalogNames.getOrDefault(code, CatalogCodes.normaName(code).orElse(null));
		return name != null ? name : "CAPÍTULO " + display(code);
	}

}
