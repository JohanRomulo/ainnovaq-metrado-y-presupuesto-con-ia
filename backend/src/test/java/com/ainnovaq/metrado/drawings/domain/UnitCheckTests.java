package com.ainnovaq.metrado.drawings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.ainnovaq.metrado.drawings.UnitWarning;

import org.junit.jupiter.api.Test;

class UnitCheckTests {

	@Test
	void aPlausibleDeclaredUnitHasNoWarning() {
		assertThat(UnitCheck.check(inspection("m", "m", 12.5, 8), null, null)).isEmpty();
		assertThat(UnitCheck.check(inspection("m", "m", 12.5, 8), "m", "1:50")).isEmpty();
	}

	@Test
	void aDeclaredUnitThatGivesAnImpossibleSizeSuggestsTheOthers() {
		List<UnitWarning> warnings = UnitCheck.check(inspection("m", "cm", 12000, 8000), null, null);

		assertThat(warnings).singleElement().satisfies(w -> {
			assertThat(w.code()).isEqualTo("UNIT_SIZE_IMPLAUSIBLE");
			assertThat(w.suggestedUnit()).isEqualTo("cm");
			assertThat(w.message()).isEqualTo("El archivo declara metros, pero el plano mediría 12000.00 × 8000.00 m."
					+ " Parece estar en centímetros (120.00 × 80.00 m) o en milímetros (12.00 × 8.00 m);"
					+ " verifique una cota conocida.");
		});
	}

	@Test
	void aDeclaredUnitThatDoesNotMatchTheEstimateIsWarned() {
		assertThat(UnitCheck.check(inspection("mm", "m", 12.5, 8), null, null)).singleElement()
			.satisfies(w -> {
				assertThat(w.code()).isEqualTo("UNIT_SIZE_IMPLAUSIBLE");
				assertThat(w.suggestedUnit()).isEqualTo("m");
			});
		assertThat(UnitCheck.check(inspection("m", "cm", 900, 600), null, null)).singleElement()
			.satisfies(w -> {
				assertThat(w.code()).isEqualTo("UNIT_MISMATCH");
				assertThat(w.message()).isEqualTo("El archivo declara metros, pero por su tamaño parece estar en"
						+ " centímetros (9.00 × 6.00 m). Verifique una cota conocida antes de confirmar.");
			});
	}

	@Test
	void withoutDeclaredUnitOnlyAnImpossibleEstimateIsWarned() {
		assertThat(UnitCheck.check(inspection(null, "cm", 1250, 800), null, null)).isEmpty();
		assertThat(UnitCheck.check(inspection(null, "mm", 5_000_000, 3_000_000), null, null)).singleElement()
			.satisfies(w -> {
				assertThat(w.code()).isEqualTo("UNIT_SIZE_IMPLAUSIBLE");
				assertThat(w.suggestedUnit()).isNull();
				assertThat(w.message()).endsWith("Verifique la unidad con una cota conocida.");
			});
	}

	@Test
	void theConfirmedUnitIsCheckedInsteadOfTheDeclaredOne() {
		InspectionSnapshot declaredInM = inspection("m", "m", 12.5, 8);

		assertThat(UnitCheck.check(declaredInM, "mm", "1:50")).extracting(UnitWarning::code)
			.containsExactly("CONFIRMED_UNIT_SIZE_IMPLAUSIBLE");
		assertThat(UnitCheck.check(inspection("m", "m", 125, 80), "dm", "1:50")).singleElement().satisfies(w -> {
			assertThat(w.code()).isEqualTo("CONFIRMED_UNIT_DIFFERS");
			assertThat(w.suggestedUnit()).isEqualTo("m");
			assertThat(w.message()).isEqualTo("Se confirmó decímetros, pero el archivo declara metros."
					+ " Con decímetros el plano mide 12.50 × 8.00 m.");
		});
		assertThat(UnitCheck.check(inspection("m", "cm", 1250, 800), "cm", "1:50")).isEmpty();
	}

	@Test
	void theScaleMustFitOnAnA1SheetAndBeAUsualOne() {
		InspectionSnapshot house = inspection("m", "m", 12.5, 8);

		assertThat(UnitCheck.check(house, "m", "1:10")).singleElement().satisfies(w -> {
			assertThat(w.code()).isEqualTo("SCALE_DOES_NOT_FIT_A1");
			assertThat(w.suggestedScale()).isEqualTo("1:20");
		});
		assertThat(UnitCheck.check(house, "m", "1:20")).extracting(UnitWarning::code)
			.containsExactly("SCALE_NOT_USUAL");
		assertThat(UnitCheck.check(house, "m", "1:75")).isEmpty();
	}

	@Test
	void withSeveralSheetsTheLargestSheetMustFitAnA1() {
		InspectionSnapshot project = inspection("m", "m", 180, 30);
		project.updateSheets(4, 42.05, 29.7);

		assertThat(UnitCheck.check(project, "m", "1:50")).isEmpty();
		assertThat(UnitCheck.check(project, "m", "1:25")).singleElement().satisfies(w -> {
			assertThat(w.code()).isEqualTo("SCALE_DOES_NOT_FIT_A1");
			assertThat(w.suggestedScale()).isEqualTo("1:50");
			assertThat(w.message()).isEqualTo("A 1:25 la lámina más grande (42.05 × 29.70 m) no entra en una lámina A1;"
					+ " la escala sugerida es 1:50.");
		});
	}

	private static InspectionSnapshot inspection(String declared, String estimated, double width, double height) {
		InspectionSnapshot snapshot = new InspectionSnapshot(1L);
		snapshot.update("AC1032", declared, estimated, width, height);
		return snapshot;
	}

}
