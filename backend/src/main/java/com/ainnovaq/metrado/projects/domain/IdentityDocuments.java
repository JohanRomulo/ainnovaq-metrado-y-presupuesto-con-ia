package com.ainnovaq.metrado.projects.domain;

final class IdentityDocuments {

	private static final int[] RUC_WEIGHTS = { 5, 4, 3, 2, 7, 6, 5, 4, 3, 2 };

	private IdentityDocuments() {
	}

	static boolean isValid(String document) {
		if (document == null) {
			return false;
		}
		if (document.matches("\\d{8}")) {
			return true;
		}
		return document.matches("(10|15|16|17|20)\\d{9}") && rucCheckDigit(document) == document.charAt(10) - '0';
	}

	static int rucCheckDigit(String ruc) {
		int sum = 0;
		for (int i = 0; i < RUC_WEIGHTS.length; i++) {
			sum += (ruc.charAt(i) - '0') * RUC_WEIGHTS[i];
		}
		int digit = 11 - sum % 11;
		return digit == 10 ? 0 : digit == 11 ? 1 : digit;
	}

}
