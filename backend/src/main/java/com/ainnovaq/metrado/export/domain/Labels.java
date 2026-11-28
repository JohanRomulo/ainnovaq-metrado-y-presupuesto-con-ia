package com.ainnovaq.metrado.export.domain;

import java.util.Locale;
import java.util.Map;

import com.ainnovaq.metrado.catalog.AlertLevel;
import com.ainnovaq.metrado.drawings.Discipline;
import com.ainnovaq.metrado.drawings.FloorLevels;

final class Labels {

	private static final Map<String, String> CLASSES = Map.ofEntries(Map.entry("FOOTING", "Zapata"),
			Map.entry("STRIP_FOUNDATION", "Cimiento corrido"), Map.entry("FOUNDATION_BEAM", "Viga de cimentación"),
			Map.entry("PLINTH", "Sobrecimiento"), Map.entry("COLUMN", "Columna"), Map.entry("SHEAR_WALL", "Placa"),
			Map.entry("BEAM", "Viga"), Map.entry("SLAB", "Losa"), Map.entry("STAIRS", "Escalera"),
			Map.entry("RETAINING_WALL", "Muro de contención"), Map.entry("WATER_TANK", "Cisterna o tanque"),
			Map.entry("WALL", "Muro"), Map.entry("DOOR", "Puerta"), Map.entry("WINDOW", "Ventana"),
			Map.entry("FLOOR", "Piso"), Map.entry("RAILING", "Baranda"), Map.entry("TOILET", "Inodoro"),
			Map.entry("BIDET", "Bidet"), Map.entry("SINK", "Lavatorio"), Map.entry("KITCHEN_SINK", "Lavadero"),
			Map.entry("SHOWER", "Ducha"), Map.entry("URINAL", "Urinario"), Map.entry("FLOOR_DRAIN", "Sumidero"),
			Map.entry("CLEANOUT_BOX", "Caja de registro"), Map.entry("THREADED_CLEANOUT", "Registro roscado"),
			Map.entry("VALVE", "Válvula"), Map.entry("WATER_HEATER", "Terma"),
			Map.entry("COLD_WATER_PIPE", "Tubería de agua fría"), Map.entry("HOT_WATER_PIPE", "Tubería de agua caliente"),
			Map.entry("DRAIN_PIPE", "Tubería de desagüe"), Map.entry("VENT_PIPE", "Salida de ventilación"),
			Map.entry("OUTLET", "Tomacorriente"), Map.entry("SWITCH", "Interruptor"),
			Map.entry("LIGHT_POINT", "Salida de luz"), Map.entry("PANEL_BOARD", "Tablero"),
			Map.entry("ELECTRICAL_CONDUIT", "Canalización eléctrica"), Map.entry("SPECIAL_OUTLET", "Salida especial"),
			Map.entry("COMMUNICATIONS", "Comunicaciones"), Map.entry("DOORBELL", "Timbre"),
			Map.entry("GROUNDING", "Pozo a tierra"), Map.entry("GAS_POINT", "Punto de gas"),
			Map.entry("GAS_PIPE", "Tubería de gas"), Map.entry("OTHER", "Otro"),
			Map.entry("UNKNOWN", "No reconocido"));

	private static final Map<String, String> PENDING_REASONS = Map.of("NOT_IN_CATALOG",
			"La partida no está en el catálogo", "WITHOUT_UNIT_COST", "La partida no tiene costo unitario vigente");

	private static final Map<String, String> ALERTS = Map.ofEntries(
			Map.entry("DOUBTFUL_NOT_REVIEWED", "La IA no está segura de la clase del elemento: confirmarla o corregirla"),
			Map.entry("UNKNOWN_NOT_CLASSIFIED", "La IA no reconoce el elemento: darle una clase"),
			Map.entry("MISSING_PARAMETER", "Falta la altura del elemento"),
			Map.entry("MISSING_WORK_ITEM", "Falta elegir la partida: la partida por defecto no está en el catálogo"),
			Map.entry("NO_TAKEOFF_RULE", "No hay regla de metrado para esta clase de elemento: no se metra"),
			Map.entry("OPENING_WITHOUT_WALL", "El vano no toca ningún muro"),
			Map.entry("REVIEW_PENDING", "Revisar la clase propuesta por la IA"),
			Map.entry("PENDING_SUGGESTIONS", "Hay partidas sugeridas pendientes (ver la lista)"),
			Map.entry("PROFIT_BELOW_MINIMUM", "La utilidad está por debajo de la utilidad mínima"),
			Map.entry("QUANTITY_REQUIRED", "Falta la cantidad de una partida"),
			Map.entry("TAKEOFF_ITEMS_MISSING", "Hay partidas del metrado que no están en el presupuesto ni excluidas"),
			Map.entry("TAKEOFF_ITEMS_REPEATED", "Hay partidas del metrado repetidas en el presupuesto"));

	private Labels() {
	}

	static String elementClass(String code) {
		return code == null ? "" : CLASSES.getOrDefault(code, code);
	}

	static String discipline(Discipline discipline) {
		if (discipline == null) {
			return "OTROS";
		}
		return switch (discipline) {
			case STRUCTURES -> "ESTRUCTURAS";
			case ARCHITECTURE -> "ARQUITECTURA";
			case PLUMBING -> "INSTALACIONES SANITARIAS";
			case ELECTRICAL -> "INSTALACIONES ELÉCTRICAS";
		};
	}

	static String alert(AlertLevel level, String code, String message, Long elementId) {
		String text = (level == AlertLevel.ERROR ? "ERROR" : "AVISO") + ": " + ALERTS.getOrDefault(code, message);
		return elementId == null ? text : text + " (elemento " + elementId + ")";
	}

	static String floor(String floorLevel) {
		if (floorLevel == null || floorLevel.isBlank()) {
			return "GENERAL (SIN PISO)";
		}
		return FloorLevels.name(floorLevel).toUpperCase(Locale.ROOT);
	}

	static String pendingReason(String code) {
		return PENDING_REASONS.getOrDefault(code, code);
	}

}
