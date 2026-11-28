package com.ainnovaq.metrado.projects.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdentityDocumentsTests {

	@ParameterizedTest
	@ValueSource(strings = { "12345678", "20131312955", "10467893217" })
	void acceptsDniAndRucWithItsCheckDigit(String document) {
		assertThat(IdentityDocuments.isValid(document)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "1234567", "123456789", "20131312954", "30131312955", "2013131295A", "" })
	void rejectsWrongLengthsWrongCheckDigitsAndUnknownPrefixes(String document) {
		assertThat(IdentityDocuments.isValid(document)).isFalse();
	}

}
