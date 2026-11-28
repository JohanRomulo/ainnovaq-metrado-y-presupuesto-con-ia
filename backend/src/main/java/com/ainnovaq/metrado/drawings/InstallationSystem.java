package com.ainnovaq.metrado.drawings;

import java.util.Locale;
import java.util.regex.Pattern;

public enum InstallationSystem {

	WATER("AGUA\\s+FR[IÍ]A|AGUA\\s+CALIENTE|RED\\s+DE\\s+AGUA|AGUA\\s+POTABLE"),
	DRAINAGE("DESAG[UÜ]E|VENTILACI[OÓ]N|RED\\s+DE\\s+DESAG"),
	LIGHTING("ALUMBRADO|ILUMINACI[OÓ]N"),
	OUTLETS("TOMACORRIENTES?|FUERZA"),
	COMMUNICATIONS("COMUNICACIONES|TELEFON|CABLE|DATA"),
	GAS("GAS\\b|GLP");

	private final Pattern title;

	InstallationSystem(String title) {
		this.title = Pattern.compile("\\b(?:" + title + ")", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	}

	public static InstallationSystem inTitle(String text) {
		if (text == null) {
			return null;
		}
		String t = text.toUpperCase(Locale.ROOT);
		InstallationSystem found = null;
		for (InstallationSystem s : values()) {
			if (s.title.matcher(t).find()) {
				if (found != null) {
					return null;
				}
				found = s;
			}
		}
		return found;
	}

}
