package com.ainnovaq.metrado.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ElementClassesTests {

	@Test
	void theClassesAreTheReferenceList() throws Exception {
		JsonNode reference = JsonMapper.builder().build().readTree(Files.readString(Path.of("..", "docs", "clases.json")));
		Set<String> codes = new HashSet<>();
		reference.get("classes").forEach(c -> codes.add(c.get("code").asString()));

		assertThat(ElementClasses.ALL).containsExactlyInAnyOrderElementsOf(codes);
	}

}
