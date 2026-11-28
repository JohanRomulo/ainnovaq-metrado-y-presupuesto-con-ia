package com.ainnovaq.metrado.catalog.internal;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.catalog.BudgetSuggestionSource;
import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.catalog.RuleOperator;
import com.ainnovaq.metrado.catalog.TakeoffFormula;
import com.ainnovaq.metrado.catalog.ValidationField;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class JdbcCatalogLookup implements CatalogLookup {

	private static final RowMapper<WorkItemRef> WORK_ITEM = (rs, i) -> new WorkItemRef(rs.getLong("id"),
			rs.getString("catalog_code"), rs.getString("name"), rs.getString("unit"), rs.getBoolean("active"));

	private static final RowMapper<TakeoffRuleRef> RULE = (rs, i) -> new TakeoffRuleRef(rs.getLong("id"),
			rs.getLong("element_type_id"), rs.getLong("line_rule_id"), rs.getString("element_class"),
			rs.getString("measure"), TakeoffFormula.valueOf(rs.getString("formula")), rs.getString("item_group_code"),
			rs.getString("unit"), rs.getString("default_catalog_code"), rs.getBigDecimal("ratio"),
			rs.getString("chapter_code"));

	private static final String RULES = """
			SELECT r.*, t.element_class,
			       (SELECT r2.id FROM takeoff_rules r2 JOIN element_types t2 ON t2.id = r2.element_type_id
			        WHERE t2.element_class = t.element_class AND r2.measure = r.measure
			        ORDER BY t2.is_default DESC, r2.id LIMIT 1) AS line_rule_id
			FROM takeoff_rules r JOIN element_types t ON t.id = r.element_type_id
			""";

	private static final RowMapper<ElementTypeRef> TYPE = (rs, i) -> new ElementTypeRef(rs.getLong("id"),
			rs.getString("code"), rs.getString("element_class"), rs.getString("name"), rs.getBoolean("is_default"));

	private static final RowMapper<BudgetSuggestionRuleRef> SUGGESTION = (rs, i) -> new BudgetSuggestionRuleRef(
			rs.getLong("id"), rs.getString("description"), BudgetSuggestionSource.valueOf(rs.getString("source")),
			rs.getString("source_element_class"), rs.getString("source_measure"), rs.getBigDecimal("factor"),
			rs.getString("chapter_code"), rs.getString("unit"), rs.getString("default_catalog_code"));

	private static final RowMapper<ValidationRuleRef> VALIDATION = (rs, i) -> new ValidationRuleRef(rs.getLong("id"),
			rs.getString("description"), ValidationField.valueOf(rs.getString("evaluated_field")),
			RuleOperator.valueOf(rs.getString("operator")), rs.getBigDecimal("min_value"),
			rs.getBigDecimal("max_value"), rs.getString("expected_unit"), rs.getString("applicable_element"),
			rs.getString("applicable_project_type"), AlertLevel.valueOf(rs.getString("alert_level")),
			rs.getString("standard_reference"), (Long) rs.getObject("work_item_id"), rs.getString("measure"),
			rs.getString("denominator_element"), rs.getString("denominator_measure"));

	private final NamedParameterJdbcTemplate jdbc;

	JdbcCatalogLookup(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<TakeoffRuleRef> activeTakeoffRules() {
		return jdbc.query(RULES + " WHERE r.active ORDER BY r.sort_order, t.sort_order, r.id", RULE);
	}

	@Override
	public List<ElementTypeRef> elementTypes() {
		return jdbc.query("SELECT * FROM element_types ORDER BY element_class, sort_order, id", TYPE);
	}

	@Override
	public Optional<TakeoffRuleRef> takeoffRule(Long id) {
		return jdbc.query(RULES + " WHERE r.id = :id", Map.of("id", id), RULE).stream().findFirst();
	}

	@Override
	public Map<Long, WorkItemRef> workItems(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		Map<Long, WorkItemRef> result = new LinkedHashMap<>();
		jdbc.query("SELECT * FROM work_items WHERE id IN (:ids)", Map.of("ids", ids), WORK_ITEM)
			.forEach(w -> result.put(w.id(), w));
		return result;
	}

	@Override
	public Map<String, WorkItemRef> activeWorkItemsByCatalogCode(Collection<String> catalogCodes) {
		if (catalogCodes.isEmpty()) {
			return Map.of();
		}
		Map<String, WorkItemRef> result = new LinkedHashMap<>();
		jdbc.query("SELECT * FROM work_items WHERE active AND catalog_code IN (:codes) ORDER BY id",
				Map.of("codes", catalogCodes), WORK_ITEM)
			.forEach(w -> result.putIfAbsent(w.catalogCode(), w));
		return result;
	}

	@Override
	public List<LayerBlockMappingRef> layerBlockMappings() {
		return jdbc.query("SELECT id, name, element_type, applies_to FROM layer_block_mappings ORDER BY id",
				(rs, i) -> new LayerBlockMappingRef(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)));
	}

	@Override
	public List<BudgetSuggestionRuleRef> activeBudgetSuggestionRules() {
		return jdbc.query("SELECT * FROM budget_suggestion_rules WHERE active ORDER BY sort_order, id", SUGGESTION);
	}

	@Override
	public List<ValidationRuleRef> validationRules() {
		return jdbc.query("SELECT * FROM validation_rules ORDER BY id", VALIDATION);
	}

	@Override
	public Map<Long, UnitCostRef> currentUnitCosts(Collection<Long> workItemIds) {
		if (workItemIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, UnitCostRef> result = new LinkedHashMap<>();
		jdbc.query("""
				SELECT DISTINCT ON (work_item_id) id, work_item_id, total_cost, labor_cost, materials_cost, equipment_cost
				FROM unit_costs
				WHERE work_item_id IN (:ids) AND date <= CURRENT_DATE
				ORDER BY work_item_id, date DESC, id DESC
				""", Map.of("ids", workItemIds), JdbcCatalogLookup::unitCost)
			.forEach(c -> result.put(c.workItemId(), c));
		return result;
	}

	@Override
	public Map<Long, UnitCostRef> unitCosts(Collection<Long> unitCostIds) {
		if (unitCostIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, UnitCostRef> result = new LinkedHashMap<>();
		jdbc.query("""
				SELECT id, work_item_id, total_cost, labor_cost, materials_cost, equipment_cost FROM unit_costs
				WHERE id IN (:ids)
				""", Map.of("ids", unitCostIds), JdbcCatalogLookup::unitCost)
			.forEach(c -> result.put(c.id(), c));
		return result;
	}

	private static UnitCostRef unitCost(ResultSet rs, int row) throws SQLException {
		return new UnitCostRef(rs.getLong("id"), rs.getLong("work_item_id"), rs.getBigDecimal("total_cost"),
				rs.getBigDecimal("labor_cost"), rs.getBigDecimal("materials_cost"), rs.getBigDecimal("equipment_cost"));
	}

	@Override
	public Optional<BudgetParametersRef> currentBudgetParameters() {
		return jdbc.query("""
				SELECT * FROM budget_parameters WHERE effective_from <= CURRENT_DATE
				ORDER BY effective_from DESC LIMIT 1
				""", Map.of(), (rs, i) -> new BudgetParametersRef(rs.getLong("id"), rs.getBigDecimal("waste_percentage"),
				rs.getBigDecimal("overhead_percentage"), rs.getBigDecimal("profit_percentage"),
				rs.getBigDecimal("vat_percentage"), rs.getBigDecimal("min_profit_percentage")))
			.stream()
			.findFirst();
	}

	@Override
	public Map<String, String> itemGroupNames(Collection<String> codes) {
		if (codes.isEmpty()) {
			return Map.of();
		}
		Map<String, String> result = new LinkedHashMap<>();
		jdbc.query("SELECT code, name FROM item_groups WHERE code IN (:codes)", Map.of("codes", codes),
				rs -> {
					result.put(rs.getString(1), rs.getString(2));
				});
		return result;
	}

	@Override
	public BigDecimal currentWastePercentage() {
		List<BigDecimal> waste = jdbc.queryForList("""
				SELECT waste_percentage FROM budget_parameters
				WHERE effective_from <= CURRENT_DATE ORDER BY effective_from DESC LIMIT 1
				""", Map.of(), BigDecimal.class);
		return waste.isEmpty() ? BigDecimal.ZERO : waste.get(0);
	}

}
