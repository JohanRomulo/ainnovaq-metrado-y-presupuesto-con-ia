package com.ainnovaq.metrado.takeoff.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ainnovaq.metrado.catalog.CatalogLookup;
import com.ainnovaq.metrado.catalog.CatalogLookup.ElementTypeRef;
import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.ViewRef;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Bond;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Kind;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.PlanView;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Suggestion;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Wall;

@Service
public class WallTypeSuggestions {

	static String typeCode(Kind kind, Bond bond) {
		if (kind == null || bond == null || (kind == Kind.BEARING && bond == Bond.EDGE)) {
			return null;
		}
		return "WALL_" + kind.name() + "_" + bond.name();
	}

	private final DrawingLookup drawings;

	private final DetectedElementRepository elements;

	private final CatalogLookup catalog;

	WallTypeSuggestions(DrawingLookup drawings, DetectedElementRepository elements, CatalogLookup catalog) {
		this.drawings = drawings;
		this.elements = elements;
		this.catalog = catalog;
	}

	@Transactional
	public int suggest(Long drawingSetId) {
		Map<String, ElementTypeRef> wallTypes = catalog.elementTypes()
			.stream()
			.filter(t -> ElementClasses.WALL.equals(t.elementClass()))
			.collect(Collectors.toMap(ElementTypeRef::code, t -> t));
		ElementTypeRef defaultType = wallTypes.values().stream().filter(ElementTypeRef::isDefault).findFirst().orElse(null);
		List<ViewRef> plans = drawings.drawingSetFiles(drawingSetId)
			.map(set -> set.drawings().stream().flatMap(d -> d.views().stream()).filter(this::architecturePlan).toList())
			.orElse(List.of());
		if (defaultType == null || plans.isEmpty()) {
			return 0;
		}
		Map<Long, List<DetectedElement>> byView = elements.findByViews(plans.stream().map(ViewRef::id).toList())
			.stream()
			.collect(Collectors.groupingBy(DetectedElement::getDrawingViewId));
		List<PlanView> planViews = new ArrayList<>();
		Map<Long, DetectedElement> walls = new HashMap<>();
		for (ViewRef view : plans) {
			List<Wall> viewWalls = new ArrayList<>();
			List<double[]> columns = new ArrayList<>();
			for (DetectedElement e : byView.getOrDefault(view.id(), List.of())) {
				double[][] points = TakeoffService.points(e.getOutline());
				if (points == null) {
					continue;
				}
				if (ElementClasses.WALL.equals(e.getElementClass())) {
					viewWalls.add(new Wall(e.getId(), points));
					walls.put(e.getId(), e);
				}
				else if ("COLUMN".equals(e.getElementClass())) {
					columns.add(centre(points));
				}
			}
			planViews.add(new PlanView(view.id(), floor(view.floorLevel()), roof(view.floorLevel()), viewWalls,
					columns));
		}
		int proposed = 0;
		for (Map.Entry<Long, Suggestion> s : WallTypes.suggest(planViews).entrySet()) {
			DetectedElement wall = walls.get(s.getKey());
			if (wall == null || (wall.getElementTypeId() != null && !wall.isTypeProposed())) {
				continue;
			}
			Suggestion suggestion = s.getValue();
			ElementTypeRef type = wallTypes.get(typeCode(suggestion.kind(), suggestion.bond()));
			String reason = type == null ? suggestion.reason() + ": queda el tipo por defecto" : suggestion.reason();
			wall.proposeType((type == null ? defaultType : type).id(), reason);
			proposed++;
		}
		elements.flush();
		return proposed;
	}

	private boolean architecturePlan(ViewRef view) {
		return view.isPlan() && "ARCHITECTURE".equals(view.discipline());
	}

	static Integer floor(String floorLevel) {
		if (floorLevel == null) {
			return null;
		}
		String digits = floorLevel.replaceAll("\\D", "");
		return digits.isEmpty() || digits.length() > 3 ? null : Integer.valueOf(digits);
	}

	static boolean roof(String floorLevel) {
		String level = floorLevel == null ? "" : floorLevel.toUpperCase(Locale.ROOT);
		return level.contains("AZOTEA") || level.contains("TECHO");
	}

	private static double[] centre(double[][] points) {
		double x = 0;
		double y = 0;
		for (double[] p : points) {
			x += p[0];
			y += p[1];
		}
		return new double[] { x / points.length, y / points.length };
	}

}
