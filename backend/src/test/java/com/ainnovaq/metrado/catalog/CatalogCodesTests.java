package com.ainnovaq.metrado.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class CatalogCodesTests {

	@Test
	void codesHaveAFamilyAndNumbers() {
		assertThat(CatalogCodes.isValid("OE.2.3.7.36")).isTrue();
		assertThat(CatalogCodes.isValid("HU.3.4.1.1.35")).isTrue();
		assertThat(CatalogCodes.isValid("OE")).isFalse();
		assertThat(CatalogCodes.isValid("OE.2.3.7.36*")).isFalse();
		assertThat(CatalogCodes.isValid("0E.3.5")).isFalse();
		assertThat(CatalogCodes.isValid(null)).isFalse();
	}

	@Test
	void levelAndParentFollowTheCode() {
		assertThat(CatalogCodes.level("OE.2")).isEqualTo(1);
		assertThat(CatalogCodes.level("OE.2.3.7")).isEqualTo(3);
		assertThat(CatalogCodes.parent("OE.2.3.7")).contains("OE.2.3");
		assertThat(CatalogCodes.parent("OE.2")).isEmpty();
		assertThat(CatalogCodes.isUnder("OE.2.3.7.36", "OE.2.3")).isTrue();
		assertThat(CatalogCodes.isUnder("OE.2.30.1", "OE.2.3")).isFalse();
	}

	@Test
	void codesAreOrderedByTheirNumbers() {
		assertThat(Stream.of("OE.2.3.10", "OE.2.3.9", "OE.2.3", "OE.10", "OE.2.3.81.01").sorted(CatalogCodes.BY_CODE))
			.containsExactly("OE.2.3", "OE.2.3.9", "OE.2.3.10", "OE.2.3.81.01", "OE.10");
	}

	@Test
	void chaptersTheSupplementDoesNotPrintTakeTheNameOfTheNorma() {
		assertThat(CatalogCodes.normaName("OE.2")).contains("ESTRUCTURAS");
		assertThat(CatalogCodes.normaName("OE.2.3.7")).isEmpty();
		assertThat(List.of("OE.1", "OE.3", "OE.4", "OE.5"))
			.allSatisfy(c -> assertThat(CatalogCodes.normaName(c)).isPresent());
	}

}
