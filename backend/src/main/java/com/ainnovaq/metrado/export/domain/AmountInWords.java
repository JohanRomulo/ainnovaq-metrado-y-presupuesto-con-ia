package com.ainnovaq.metrado.export.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class AmountInWords {

	private static final String[] UNITS = { "", "UNO", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE",
			"DIEZ", "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISÉIS", "DIECISIETE", "DIECIOCHO", "DIECINUEVE",
			"VEINTE", "VEINTIUNO", "VEINTIDÓS", "VEINTITRÉS", "VEINTICUATRO", "VEINTICINCO", "VEINTISÉIS", "VEINTISIETE",
			"VEINTIOCHO", "VEINTINUEVE" };

	private static final String[] TENS = { "", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA",
			"NOVENTA" };

	private static final String[] HUNDREDS = { "", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS",
			"SEISCIENTOS", "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS" };

	private AmountInWords() {
	}

	static String soles(BigDecimal amount) {
		BigDecimal rounded = amount.abs().setScale(2, RoundingMode.HALF_UP);
		long whole = rounded.longValue();
		int cents = rounded.remainder(BigDecimal.ONE).movePointRight(2).intValue();
		return words(whole) + " CON " + String.format("%02d", cents) + "/100 SOLES";
	}

	static String words(long n) {
		if (n == 0) {
			return "CERO";
		}
		StringBuilder out = new StringBuilder();
		long millions = n / 1_000_000;
		long thousands = n / 1_000 % 1_000;
		long rest = n % 1_000;
		if (millions > 0) {
			out.append(millions == 1 ? "UN MILLÓN" : apocope(words(millions)) + " MILLONES");
		}
		if (thousands > 0) {
			out.append(out.isEmpty() ? "" : " ").append(thousands == 1 ? "MIL" : apocope(hundreds((int) thousands)) + " MIL");
		}
		if (rest > 0) {
			out.append(out.isEmpty() ? "" : " ").append(hundreds((int) rest));
		}
		return out.toString();
	}

	private static String apocope(String words) {
		if (words.endsWith("VEINTIUNO")) {
			return words.substring(0, words.length() - 9) + "VEINTIÚN";
		}
		return words.endsWith("UNO") ? words.substring(0, words.length() - 1) : words;
	}

	private static String hundreds(int n) {
		if (n == 100) {
			return "CIEN";
		}
		String head = HUNDREDS[n / 100];
		int last = n % 100;
		String tail = last < 30 ? UNITS[last] : TENS[last / 10] + (last % 10 == 0 ? "" : " Y " + UNITS[last % 10]);
		return (head + " " + tail).trim();
	}

}
