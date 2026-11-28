package com.ainnovaq.metrado.takeoff.calculation;

import java.util.Arrays;

import org.locationtech.jts.algorithm.MinimumDiameter;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;

public final class ElementGeometry {

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private static final ElementGeometry NONE = new ElementGeometry(null, 0, 0, 0, 0);

	private final Geometry shape;

	private final double length;

	private final double width;

	private final double area;

	private final double perimeter;

	private ElementGeometry(Geometry shape, double length, double width, double area, double perimeter) {
		this.shape = shape;
		this.length = length;
		this.width = width;
		this.area = area;
		this.perimeter = perimeter;
	}

	public static ElementGeometry of(double[][] points) {
		if (points == null || points.length < 2) {
			return NONE;
		}
		Coordinate[] coordinates = Arrays.stream(points).map(p -> new Coordinate(p[0], p[1])).toArray(Coordinate[]::new);
		if (coordinates.length == 2) {
			Geometry line = FACTORY.createLineString(coordinates);
			return new ElementGeometry(line, line.getLength(), 0, 0, 0);
		}
		Coordinate[] ring = Arrays.copyOf(coordinates, coordinates.length + 1);
		ring[coordinates.length] = coordinates[0];
		Geometry polygon = FACTORY.createPolygon(ring);
		if (!polygon.isValid()) {
			polygon = polygon.convexHull();
		}
		Geometry rectangle = MinimumDiameter.getMinimumRectangle(polygon);
		Coordinate[] corners = rectangle.getCoordinates();
		double sideA = corners.length > 2 ? corners[0].distance(corners[1]) : rectangle.getLength();
		double sideB = corners.length > 2 ? corners[1].distance(corners[2]) : 0;
		return new ElementGeometry(polygon, Math.max(sideA, sideB), Math.min(sideA, sideB), polygon.getArea(),
				polygon.getLength());
	}

	Geometry shape() {
		return shape;
	}

	public boolean isArea() {
		return shape != null && shape.getDimension() == 2;
	}

	public double overlapRatio(ElementGeometry other) {
		if (!isArea() || !other.isArea() || area == 0) {
			return 0;
		}
		return shape.intersection(other.shape).getArea() / area;
	}

	public double distance(ElementGeometry other) {
		if (shape == null || other.shape == null) {
			return Double.POSITIVE_INFINITY;
		}
		return shape.distance(other.shape);
	}

	public double length() {
		return length;
	}

	public double width() {
		return width;
	}

	public double area() {
		return area;
	}

	public double perimeter() {
		return perimeter;
	}

}
