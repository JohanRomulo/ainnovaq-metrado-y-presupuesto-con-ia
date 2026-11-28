package com.ainnovaq.metrado.catalog;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public final class CatalogCodes {

	private static final Pattern CODE = Pattern.compile("^[A-Z]{2,5}(\\.[0-9]+)+$");

	private static final Map<String, String> NORMA_NAMES = Map.ofEntries(
			Map.entry("OE.1", "OBRAS PROVISIONALES, TRABAJOS PRELIMINARES, SEGURIDAD Y SALUD"),
			Map.entry("OE.2", "ESTRUCTURAS"), Map.entry("OE.2.1", "MOVIMIENTO DE TIERRAS"),
			Map.entry("OE.2.2", "OBRAS DE CONCRETO SIMPLE"), Map.entry("OE.2.3", "OBRAS DE CONCRETO ARMADO"),
			Map.entry("OE.2.2.3", "SOLADOS"), Map.entry("OE.3", "ARQUITECTURA"),
			Map.entry("OE.3.1", "MUROS Y TABIQUES DE ALBAÑILERÍA"), Map.entry("OE.3.12", "VARIOS, LIMPIEZA, JARDINERÍA"),
			Map.entry("OE.4", "INSTALACIONES SANITARIAS"), Map.entry("OE.5", "INSTALACIONES ELÉCTRICAS Y MECÁNICAS"),
			Map.entry("OE.5.2", "SALIDAS PARA ALUMBRADO, TOMACORRIENTES, FUERZA Y SEÑALES"));

	public static final Comparator<String> BY_CODE = (a, b) -> {
		String[] x = a.split("\\.");
		String[] y = b.split("\\.");
		for (int i = 0; i < Math.min(x.length, y.length); i++) {
			int c = compareParts(x[i], y[i]);
			if (c != 0) {
				return c;
			}
		}
		return Integer.compare(x.length, y.length);
	};

	private CatalogCodes() {
	}

	public static boolean isValid(String code) {
		return code != null && CODE.matcher(code).matches();
	}

	public static int level(String code) {
		return (int) code.chars().filter(c -> c == '.').count();
	}

	public static Optional<String> parent(String code) {
		return level(code) > 1 ? Optional.of(code.substring(0, code.lastIndexOf('.'))) : Optional.empty();
	}

	public static boolean isUnder(String code, String ancestor) {
		return code.equals(ancestor) || code.startsWith(ancestor + ".");
	}

	public static Optional<String> normaName(String code) {
		return Optional.ofNullable(NORMA_NAMES.get(code));
	}

	private static int compareParts(String a, String b) {
		try {
			return Integer.compare(Integer.parseInt(a), Integer.parseInt(b));
		}
		catch (NumberFormatException ex) {
			return a.compareTo(b);
		}
	}

}
