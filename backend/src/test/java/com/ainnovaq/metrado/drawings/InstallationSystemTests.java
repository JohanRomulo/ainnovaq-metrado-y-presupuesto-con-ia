package com.ainnovaq.metrado.drawings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InstallationSystemTests {

	@Test
	void aTitleThatNamesOneSystemGivesIt() {
		assertThat(InstallationSystem.inTitle("PRIMER PISO - RED DE ALUMBRADO")).isEqualTo(InstallationSystem.LIGHTING);
		assertThat(InstallationSystem.inTitle("Planta 2° piso tomacorrientes")).isEqualTo(InstallationSystem.OUTLETS);
		assertThat(InstallationSystem.inTitle("SEGUNDO PISO - DESAGÜE")).isEqualTo(InstallationSystem.DRAINAGE);
		assertThat(InstallationSystem.inTitle("RED DE AGUA FRIA Y CALIENTE")).isEqualTo(InstallationSystem.WATER);
	}

	@Test
	void aTitleOfNoneOrSeveralSystemsGivesNone() {
		assertThat(InstallationSystem.inTitle("PRIMER PISO")).isNull();
		assertThat(InstallationSystem.inTitle("AGUA FRIA Y DESAGUE")).isNull();
		assertThat(InstallationSystem.inTitle(null)).isNull();
	}

}
