package com.ainnovaq.metrado.takeoff.calculation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.locationtech.jts.algorithm.MinimumDiameter;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.util.AffineTransformation;
import org.locationtech.jts.operation.union.UnaryUnionOp;

public final class WallTypes {

	static final long EDGE_MAX_CM = 12;

	static final long HEADER_MIN_CM = 20;

	static final double BEARING_MIN_LENGTH = 1.20;

	static final double CONTINUITY = 0.5;

	static final double TOLERANCE = 0.05;

	static final int MIN_MATCHES = 3;

	static final double SAME_ANGLE = 5;

	static final double SAME_THICKNESS = 0.02;

	static final double COLUMN_GAP = 0.55;

	static final double LINE_HALF_WIDTH = 0.08;

	static final double COLUMN_RATIO = 2.5;

	public enum Kind {
		BEARING, PARTITION
	}

	public enum Bond {

		HEADER("cabeza"), STRETCHER("soga"), EDGE("canto");

		private final String spanish;

		Bond(String spanish) {
			this.spanish = spanish;
		}

	}

	public record Wall(Long id, double[][] points) {
	}

	public record PlanView(Long id, Integer floor, boolean roof, List<Wall> walls, List<double[]> columns) {
	}

	public record Suggestion(Kind kind, Bond bond, String reason) {
	}

	private record Piece(Long id, Geometry shape, double angle, double width, double area, double[] centre) {
	}

	private WallTypes() {
	}

	public static Map<Long, Suggestion> suggest(List<PlanView> plans) {
		List<Integer> floors = plans.stream()
			.filter(p -> !p.roof() && p.floor() != null)
			.map(PlanView::floor)
			.distinct()
			.sorted()
			.toList();
		Map<Long, List<Piece>> pieces = new HashMap<>();
		plans.forEach(p -> pieces.put(p.id(), pieces(p)));
		Map<Long, List<Geometry>> footprints = new HashMap<>();
		plans.forEach(p -> footprints.put(p.id(), footprints(p)));
		Map<Long, Suggestion> out = new HashMap<>();
		for (PlanView plan : plans) {
			for (List<Piece> wall : walls(pieces.get(plan.id()))) {
				Suggestion s = suggestion(plan, wall, floors, plans, footprints);
				wall.forEach(piece -> out.put(piece.id(), s));
			}
		}
		Map<Long, Suggestion> lines = new HashMap<>();
		for (PlanView plan : plans) {
			for (Wall w : plan.walls()) {
				ElementGeometry g = ElementGeometry.of(w.points());
				if (g.shape() != null && !g.isArea()) {
					lines.put(w.id(), lineSuggestion(plan, g.shape(), floors, plans, pieces, out));
				}
			}
		}
		out.putAll(lines);
		return out;
	}

	private static Suggestion lineSuggestion(PlanView plan, Geometry line, List<Integer> floors, List<PlanView> plans,
			Map<Long, List<Piece>> pieces, Map<Long, Suggestion> typed) {
		double length = line.getLength();
		Piece best = null;
		double most = 0;
		String where = null;
		for (PlanView other : plans) {
			String side = side(plan, other, floors);
			double[] offset = side == null ? null : offset(plan, other);
			if (offset == null) {
				continue;
			}
			AffineTransformation move = AffineTransformation.translationInstance(offset[0], offset[1]);
			for (Piece p : pieces.get(other.id())) {
				Suggestion s = typed.get(p.id());
				if (s == null || s.kind() == null) {
					continue;
				}
				double covered = line.intersection(move.transform(p.shape()).buffer(TOLERANCE)).getLength();
				if (covered >= CONTINUITY * length && covered > most) {
					most = covered;
					best = p;
					where = side + " (" + other.floor() + ")";
				}
			}
		}
		if (best == null) {
			return new Suggestion(null, null, "Sin datos para decidir: dibujado como una línea, sin espesor");
		}
		Suggestion s = typed.get(best.id());
		Kind kind = plan.roof() ? Kind.PARTITION : s.kind();
		String label = plan.roof() ? "Parapeto de la azotea" : kind == Kind.BEARING ? "Portante" : "Tabique";
		return new Suggestion(kind, s.bond(), String.format(Locale.ROOT,
				"%s: dibujado como una línea, %.2f m de largo; toma %.2f m (%s) del muro %s", label, length,
				best.width(), s.bond().spanish, where));
	}

	private static String side(PlanView plan, PlanView other, List<Integer> floors) {
		if (other.roof() || other.floor() == null || floors.isEmpty()) {
			return null;
		}
		int there = floors.indexOf(other.floor());
		if (plan.roof()) {
			return there == floors.size() - 1 ? "del piso de abajo" : null;
		}
		int here = plan.floor() == null ? -1 : floors.indexOf(plan.floor());
		if (here < 0) {
			return null;
		}
		return there == here - 1 ? "del piso de abajo" : there == here + 1 ? "del piso de arriba" : null;
	}

	private static List<Piece> pieces(PlanView plan) {
		List<Piece> out = new ArrayList<>();
		for (Wall w : plan.walls()) {
			ElementGeometry g = ElementGeometry.of(w.points());
			if (!g.isArea() || g.area() <= 0) {
				continue;
			}
			Coordinate[] r = new MinimumDiameter(g.shape()).getMinimumRectangle().getCoordinates();
			Coordinate a = r[0];
			Coordinate b = r.length > 3 && r[0].distance(r[1]) < r[1].distance(r[2]) ? r[3] : r[1];
			double angle = Math.atan2(b.y - a.y, b.x - a.x);
			angle = ((angle % Math.PI) + Math.PI) % Math.PI;
			Coordinate c = g.shape().getCentroid().getCoordinate();
			out.add(new Piece(w.id(), g.shape(), angle, g.width(), g.area(), new double[] { c.x, c.y }));
		}
		return out;
	}

	private static List<Geometry> footprints(PlanView plan) {
		List<Geometry> out = new ArrayList<>();
		for (Wall w : plan.walls()) {
			ElementGeometry g = ElementGeometry.of(w.points());
			if (g.shape() != null) {
				out.add(g.isArea() ? g.shape() : g.shape().buffer(LINE_HALF_WIDTH));
			}
		}
		return out;
	}

	private static List<List<Piece>> walls(List<Piece> pieces) {
		int n = pieces.size();
		int[] parent = new int[n];
		for (int i = 0; i < n; i++) {
			parent[i] = i;
		}
		for (int i = 0; i < n; i++) {
			for (int j = i + 1; j < n; j++) {
				if (sameWall(pieces.get(i), pieces.get(j))) {
					parent[find(parent, i)] = find(parent, j);
				}
			}
		}
		Map<Integer, List<Piece>> groups = new HashMap<>();
		for (int i = 0; i < n; i++) {
			groups.computeIfAbsent(find(parent, i), k -> new ArrayList<>()).add(pieces.get(i));
		}
		return new ArrayList<>(groups.values());
	}

	private static int find(int[] parent, int i) {
		while (parent[i] != i) {
			parent[i] = parent[parent[i]];
			i = parent[i];
		}
		return i;
	}

	private static boolean sameWall(Piece a, Piece b) {
		double turn = Math.abs(a.angle() - b.angle());
		turn = Math.min(turn, Math.PI - turn);
		if (Math.toDegrees(turn) > SAME_ANGLE || Math.abs(a.width() - b.width()) > SAME_THICKNESS) {
			return false;
		}
		double dx = b.centre()[0] - a.centre()[0];
		double dy = b.centre()[1] - a.centre()[1];
		double across = Math.abs(-Math.sin(a.angle()) * dx + Math.cos(a.angle()) * dy);
		return across <= Math.max(a.width(), b.width()) / 2 && a.shape().distance(b.shape()) <= COLUMN_GAP;
	}

	private static double length(List<Piece> wall) {
		double angle = wall.get(0).angle();
		double ux = Math.cos(angle);
		double uy = Math.sin(angle);
		double min = Double.POSITIVE_INFINITY;
		double max = Double.NEGATIVE_INFINITY;
		for (Piece p : wall) {
			for (Coordinate c : p.shape().getCoordinates()) {
				double t = c.x * ux + c.y * uy;
				min = Math.min(min, t);
				max = Math.max(max, t);
			}
		}
		return max - min;
	}

	private static Suggestion suggestion(PlanView plan, List<Piece> wall, List<Integer> floors, List<PlanView> plans,
			Map<Long, List<Geometry>> footprints) {
		double width = wall.stream().mapToDouble(p -> p.width() * p.area()).sum()
				/ wall.stream().mapToDouble(Piece::area).sum();
		double length = length(wall);
		long cm = Math.round(width * 100);
		Bond bond = cm <= EDGE_MAX_CM ? Bond.EDGE : cm >= HEADER_MIN_CM ? Bond.HEADER : Bond.STRETCHER;
		String size = String.format(Locale.ROOT, "%.2f m (%s), %.2f m de largo", width, bond.spanish, length);
		if (plan.roof()) {
			return new Suggestion(Kind.PARTITION, bond, "Parapeto de la azotea: no es portante (E.070, art. 70); "
					+ size);
		}
		if (cm <= EDGE_MAX_CM) {
			return new Suggestion(Kind.PARTITION, bond,
					"Tabique: " + size + "; tan delgado no es portante (E.070: la pandereta y el drywall no se usan"
							+ " en muros portantes)");
		}
		if (length < COLUMN_RATIO * width) {
			return new Suggestion(null, bond, "Sin datos para decidir: parece una columna, no un muro; " + size);
		}
		if (plan.floor() == null) {
			return new Suggestion(null, bond, "Sin datos para decidir: la vista no dice su piso; " + size);
		}
		if (floors.size() <= 1) {
			return length >= BEARING_MIN_LENGTH
					? new Suggestion(Kind.BEARING, bond, "Portante: " + size + "; un solo piso")
					: new Suggestion(null, bond, "Sin datos para decidir: mide menos de 1.20 m; " + size);
		}
		boolean upper = plan.floor() > floors.get(0);
		int index = floors.indexOf(plan.floor());
		Integer next = upper ? floors.get(index - 1) : index + 1 < floors.size() ? floors.get(index + 1) : null;
		double continuity = next == null ? 0 : continuity(plan, wall, plans, next, footprints);
		String where = (upper ? "el piso de abajo (" : "el piso de arriba (") + next + ")";
		if (upper && continuity < CONTINUITY) {
			return new Suggestion(Kind.PARTITION, bond, "Tabique: no tiene muro debajo en " + where + "; " + size);
		}
		if (continuity >= CONTINUITY) {
			return new Suggestion(Kind.BEARING, bond, "Portante: " + size + ", sigue en " + where
					+ (length < BEARING_MIN_LENGTH ? "; tramo corto de un muro portante" : ""));
		}
		return new Suggestion(null, bond, "Sin datos para decidir: no sigue en " + where + "; " + size);
	}

	private static double continuity(PlanView plan, List<Piece> wall, List<PlanView> plans, int floor,
			Map<Long, List<Geometry>> footprints) {
		double area = wall.stream().mapToDouble(Piece::area).sum();
		double best = 0;
		for (PlanView other : plans) {
			List<Geometry> below = footprints.get(other.id());
			if (other.roof() || !Objects.equals(other.floor(), floor) || below.isEmpty()) {
				continue;
			}
			double[] offset = offset(plan, other);
			if (offset == null) {
				continue;
			}
			AffineTransformation move = AffineTransformation.translationInstance(offset[0], offset[1]);
			Geometry walls = UnaryUnionOp.union(below.stream().map(move::transform).toList()).buffer(TOLERANCE);
			double on = wall.stream().mapToDouble(p -> p.shape().intersection(walls).getArea()).sum();
			best = Math.max(best, on / area);
		}
		return best;
	}

	static double[] offset(PlanView plan, PlanView other) {
		double[] byColumns = mostRepeated(plan.columns(), other.columns());
		return byColumns != null ? byColumns : mostRepeated(corners(plan.walls()), corners(other.walls()));
	}

	private static double[] mostRepeated(List<double[]> here, List<double[]> there) {
		Map<Long, Integer> votes = new HashMap<>();
		long best = 0;
		int most = 0;
		for (double[] a : here) {
			for (double[] b : there) {
				long key = key(Math.round((a[0] - b[0]) / TOLERANCE), Math.round((a[1] - b[1]) / TOLERANCE));
				int n = votes.merge(key, 1, Integer::sum);
				if (n > most) {
					most = n;
					best = key;
				}
			}
		}
		if (most < MIN_MATCHES) {
			return null;
		}
		return new double[] { (best >> 32) * TOLERANCE, ((int) best) * TOLERANCE };
	}

	private static long key(long i, long j) {
		return (i << 32) | (j & 0xffffffffL);
	}

	private static List<double[]> corners(List<Wall> walls) {
		List<double[]> out = new ArrayList<>();
		for (Wall w : walls) {
			if (w.points().length >= 3) {
				out.addAll(List.of(w.points()));
			}
		}
		return out;
	}

}
