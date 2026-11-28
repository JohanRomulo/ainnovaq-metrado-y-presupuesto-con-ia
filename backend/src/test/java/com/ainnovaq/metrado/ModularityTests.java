package com.ainnovaq.metrado;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

	private final ApplicationModules modules = ApplicationModules.of(MetradoApplication.class);

	@Test
	void verifiesModularStructure() {
		modules.verify();
	}

	@Test
	void listsAllModules() {
		modules.forEach(System.out::println);
	}

}
