package com.ainnovaq.metrado.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

class NextFreeCodeTests {

	@Test
	void takesTheNextNumberThatIsFree() {
		assertThat(CatalogImportService.nextFreeCode("OE.3.4.2.92", Set.of())).isEqualTo("OE.3.4.2.93");
		assertThat(CatalogImportService.nextFreeCode("OE.2.3.8.81", Set.of("OE.2.3.8.82", "OE.2.3.8.83")))
			.isEqualTo("OE.2.3.8.84");
	}

	@Test
	void keepsTheLeadingZeros() {
		assertThat(CatalogImportService.nextFreeCode("OE.2.3.81.01", Set.of("OE.2.3.81.02"))).isEqualTo("OE.2.3.81.03");
	}

	@Test
	void withoutAPreviousCodeThereIsNoSuggestion() {
		assertThat(CatalogImportService.nextFreeCode(null, Set.of())).isNull();
	}

}
