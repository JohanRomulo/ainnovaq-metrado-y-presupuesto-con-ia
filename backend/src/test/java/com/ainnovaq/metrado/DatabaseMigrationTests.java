package com.ainnovaq.metrado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@Transactional
class DatabaseMigrationTests {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void createsTheDomainTablesOfTheModel() {
		List<String> tables = jdbc.queryForList("""
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
				  AND table_name NOT IN ('flyway_schema_history', 'event_publication', 'event_publication_archive',
				                         'processing_jobs', 'catalog_imports', 'catalog_import_rows',
				                         'drawing_inspections', 'drawing_inspection_disciplines', 'height_suggestions')
				""", String.class);

		assertThat(tables).containsExactlyInAnyOrder("users", "clients", "projects", "drawing_sets", "drawings",
				"sheets", "drawing_views", "detected_elements", "element_parameters", "layer_block_mappings",
				"work_items", "item_groups", "unit_costs", "validation_rules", "budget_parameters", "takeoffs",
				"takeoff_items", "takeoff_item_elements", "budgets", "budget_chapters", "budget_items",
				"takeoff_rules", "element_work_items", "budget_item_takeoff_items", "budget_exclusions",
				"budget_suggestion_rules",
				"detected_element_handles", "element_class_alternatives",
				"element_types",
				"element_measure_adjustments", "removed_takeoff_rules", "added_takeoff_lines",
				"added_takeoff_line_elements", "support_rows");
	}

	@Test
	void seedsTheFirstAdministratorWithABcryptPassword() {
		Map<String, Object> admin = jdbc.queryForMap("SELECT email, password_hash, role, active FROM users");

		assertThat(admin).containsEntry("email", "admin@ainnovaq.local")
			.containsEntry("role", "ADMINISTRATOR")
			.containsEntry("active", true);
		assertThat(new BCryptPasswordEncoder().matches("admin-dev-2026", (String) admin.get("password_hash")))
			.isTrue();
	}

	@Test
	void seedsDefaultBudgetParameters() {
		Map<String, Object> parameters = jdbc.queryForMap("""
				SELECT waste_percentage, overhead_percentage, profit_percentage, vat_percentage
				FROM budget_parameters
				""");

		assertThat(parameters.values()).extracting(v -> ((BigDecimal) v).intValue()).containsExactly(5, 10, 15, 18);
	}

	@Test
	void seedsLayerBlockMappingsWithEnglishClasses() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM layer_block_mappings", Integer.class)).isEqualTo(108);
		assertThat(jdbc.queryForList("SELECT DISTINCT element_type FROM layer_block_mappings", String.class))
			.doesNotContain("MURO", "VIGA", "OTRO")
			.contains("WALL", "BEAM", "OTHER");
		assertThat(jdbc.queryForObject(
				"SELECT element_type || '/' || applies_to FROM layer_block_mappings WHERE name = 'WC'", String.class))
			.isEqualTo("TOILET/BLOCK");
	}

	@Test
	void seedsATakeoffRuleWithADefaultWorkItemForEveryMeasuredClass() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM takeoff_rules WHERE active", Integer.class)).isEqualTo(74);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM takeoff_rules WHERE formula = 'STEEL_BY_RATIO'",
				Integer.class))
			.isEqualTo(6);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM budget_suggestion_rules WHERE active", Integer.class))
			.isEqualTo(13);
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM takeoff_rules WHERE default_catalog_code NOT LIKE item_group_code || '.%'",
				Integer.class))
			.isZero();
		assertThat(jdbc.queryForList("""
				SELECT DISTINCT t.element_class FROM takeoff_rules r JOIN element_types t ON t.id = r.element_type_id
				""", String.class)).hasSize(39)
			.contains("FLOOR", "CLEANOUT_BOX", "FLOOR_DRAIN", "COMMUNICATIONS", "ROOF_COVER")
			.doesNotContain("OTHER", "DRAIN_OR_CLEANOUT", "STAIRS", "WATER_TANK", "GAS_POINT", "GAS_PIPE");
	}

	@Test
	void everyMeasuredClassHasOneDefaultTypeAndAMeasureIsTheSameInEveryType() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM element_types", Integer.class)).isEqualTo(46);
		assertThat(jdbc.queryForList("""
				SELECT element_class FROM element_types GROUP BY element_class HAVING count(*) FILTER (WHERE is_default) <> 1
				""", String.class)).isEmpty();
		assertThat(jdbc.queryForList("""
				SELECT t.element_class || ' ' || r.measure FROM takeoff_rules r
				JOIN element_types t ON t.id = r.element_type_id
				GROUP BY t.element_class, r.measure
				HAVING count(DISTINCT (r.formula, r.item_group_code, r.unit)) > 1
				""", String.class)).isEmpty();
		assertThat(jdbc.queryForList("""
				SELECT r.default_catalog_code FROM takeoff_rules r JOIN element_types t ON t.id = r.element_type_id
				WHERE t.element_class = 'WALL' AND r.measure = 'Muro' ORDER BY t.sort_order
				""", String.class))
			.containsExactly("OE.3.1.1.11", "OE.3.1.1.12", "OE.3.1.3.11", "OE.3.1.3.12", "OE.3.1.3.13");
	}

	@Test
	void theChecksOfTheFinalQuantitiesNeverWarnOnTheDefaultRatios() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM validation_rules WHERE evaluated_field = 'ITEM_RATIO'",
				Integer.class)).isEqualTo(13);
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM validation_rules WHERE evaluated_field = 'BUILT_AREA_INDICATOR'", Integer.class))
			.isEqualTo(4);
		assertThat(jdbc.queryForList("""
				SELECT t.element_class FROM takeoff_rules r JOIN element_types t ON t.id = r.element_type_id
				JOIN validation_rules v ON v.applicable_element = t.element_class AND v.measure = 'Acero'
				    AND v.denominator_measure = 'Concreto'
				WHERE r.formula = 'STEEL_BY_RATIO' AND r.ratio NOT BETWEEN v.min_value AND v.max_value
				""", String.class)).isEmpty();
		assertThat(jdbc.queryForObject("""
				SELECT count(DISTINCT applicable_element) FROM validation_rules
				WHERE measure = 'Acero' AND denominator_measure = 'Concreto'
				""", Integer.class)).isEqualTo(6);
	}

	@Test
	void rejectsAnIdentityDocumentThatIsNeitherDniNorRuc() {
		assertThatThrownBy(() -> jdbc.update("INSERT INTO clients (name, identity_document) VALUES ('X', '1234')"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void rejectsTheSameFileTwiceInADrawingSet() {
		long setId = insertDrawingSet();
		String insert = """
				INSERT INTO drawings (drawing_set_id, file_name, file_path, file_hash, original_size, stored_size)
				VALUES (?, ?, 'x.dxf.gz', 'abc', 1, 1)
				""";
		jdbc.update(insert, setId, "a.dxf");

		assertThatThrownBy(() -> jdbc.update(insert, setId, "b.dxf")).isInstanceOf(DataIntegrityViolationException.class);
	}

	private long insertDrawingSet() {
		long clientId = jdbc.queryForObject(
				"INSERT INTO clients (name, identity_document) VALUES ('Cliente', '12345678') RETURNING id", Long.class);
		long userId = jdbc.queryForObject("SELECT id FROM users", Long.class);
		long projectId = jdbc.queryForObject("""
				INSERT INTO projects (client_id, user_id, name, type, floor_count)
				VALUES (?, ?, 'Casa', 'SINGLE_FAMILY', 2) RETURNING id
				""", Long.class, clientId, userId);
		return jdbc.queryForObject("INSERT INTO drawing_sets (project_id, version) VALUES (?, 1) RETURNING id",
				Long.class, projectId);
	}

}
