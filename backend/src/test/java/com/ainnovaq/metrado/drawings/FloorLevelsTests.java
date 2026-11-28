package com.ainnovaq.metrado.drawings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FloorLevelsTests {

	@Test
	void aRangeGoesFromTheFirstFloorUpToTheLast() {
		assertThat(FloorLevels.range("2", "4")).containsExactly("2", "3", "4");
		assertThat(FloorLevels.range("S1", "1")).containsExactly("S1", "SS", "1");
		assertThat(FloorLevels.range("3", null)).containsExactly("3");
		assertThat(FloorLevels.range(null, null)).isEmpty();
		assertThat(FloorLevels.range("4", "2")).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "PLANTA TÍPICA 2° AL 4° PISO|2|4", "Planta 2do al 5to nivel|2|5",
			"PLANTA PISOS 2-4|2|4", "PLANTA 2°, 3° Y 4° PISO|2|4", "Planta típica (3er - 6to piso)|3|6" })
	void aTitleThatNamesSeveralFloorsGivesThem(String title, String first, String last) {
		assertThat(FloorLevels.rangeInTitle(title)).startsWith(first).endsWith(last);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "PLANTA 1ER PISO", "PLANTA DE TECHOS", "CORTE A-A", "ESC. 1:50",
			"PLANTA 2° PISO - ESC 1/50" })
	void aTitleOfOneFloorOrNoneGivesNoRange(String title) {
		assertThat(FloorLevels.rangeInTitle(title)).isEmpty();
	}

}
