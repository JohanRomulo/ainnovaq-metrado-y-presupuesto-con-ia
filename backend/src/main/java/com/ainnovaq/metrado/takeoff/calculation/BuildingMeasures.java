package com.ainnovaq.metrado.takeoff.calculation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.takeoff.TakeoffMeasures;
import com.ainnovaq.metrado.takeoff.calculation.TakeoffCalculator.ElementInput;

import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.operation.buffer.BufferOp;
import org.locationtech.jts.operation.buffer.BufferParameters;
import org.locationtech.jts.operation.union.UnaryUnionOp;

public final class BuildingMeasures {

	static final double CLOSING_DISTANCE = 1.5;

	static final double MIN_PLAN_AREA = 6.0;

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private static final BufferParameters SQUARE_CORNERS = new BufferParameters(8, BufferParameters.CAP_FLAT,
			BufferParameters.JOIN_MITRE, 10);

	private BuildingMeasures() {
	}

	public static TakeoffMeasures compute(Map<Long, List<ElementInput>> elementsByView,
			Map<Long, BigDecimal> netQuantityByRule) {
		double footprint = 0;
		double built = 0;
		double foundationVolume = 0;
		double footingArea = 0;
		double openingPerimeter = 0;
		for (List<ElementInput> elements : elementsByView.values()) {
			int floors = elements.isEmpty() ? 1 : elements.get(0).floors();
			for (double plan : floorPlanAreas(elements)) {
				footprint = Math.max(footprint, plan);
				built += plan * floors;
			}
			for (ElementInput e : elements) {
				ElementGeometry g = ElementGeometry.of(e.outline());
				if (ElementClasses.FOUNDATIONS.contains(e.elementClass())) {
					foundationVolume += TakeoffCalculator.concreteVolume(e, g) * e.floors();
				}
				if ("FOOTING".equals(e.elementClass())) {
					footingArea += TakeoffCalculator.planArea(e, g) * e.floors();
				}
				if (ElementClasses.OPENINGS.contains(e.elementClass()) && e.height() != null) {
					double width = TakeoffCalculator.length(e, g);
					double height = e.height().doubleValue();
					openingPerimeter += e.floors()
							* ("DOOR".equals(e.elementClass()) ? width + 2 * height : 2 * (width + height));
				}
			}
		}
		return new TakeoffMeasures(round(footprint), round(built), round(foundationVolume), round(footingArea),
				round(openingPerimeter), netQuantityByRule);
	}

	static List<Double> floorPlanAreas(Collection<ElementInput> elements) {
		List<Geometry> shapes = new ArrayList<>();
		for (ElementInput e : elements) {
			if (ElementClasses.PLAN_OUTLINE.contains(e.elementClass())) {
				ElementGeometry g = ElementGeometry.of(e.outline());
				if (g.isArea()) {
					shapes.add(BufferOp.bufferOp(g.shape(), CLOSING_DISTANCE, SQUARE_CORNERS));
				}
			}
		}
		List<Double> areas = new ArrayList<>();
		if (shapes.isEmpty()) {
			return areas;
		}
		Geometry grown = UnaryUnionOp.union(shapes);
		for (int i = 0; i < grown.getNumGeometries(); i++) {
			if (grown.getGeometryN(i) instanceof Polygon polygon) {
				Geometry filled = FACTORY.createPolygon(polygon.getExteriorRing().getCoordinates());
				double area = BufferOp.bufferOp(filled, -CLOSING_DISTANCE, SQUARE_CORNERS).getArea();
				if (area >= MIN_PLAN_AREA) {
					areas.add(area);
				}
			}
		}
		return areas;
	}

	private static BigDecimal round(double value) {
		return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
	}

}
