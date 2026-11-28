package com.ainnovaq.metrado.takeoff.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Bond;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Kind;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.PlanView;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Suggestion;
import com.ainnovaq.metrado.takeoff.calculation.WallTypes.Wall;

class WallTypesTests {

	private static double[][] wall(double x0, double x1, double y, double thickness, double dx) {
		return new double[][] { { x0 + dx, y }, { x1 + dx, y }, { x1 + dx, y + thickness }, { x0 + dx, y + thickness } };
	}

	private static List<double[]> columns(double dx) {
		return List.of(new double[] { dx, 0 }, new double[] { 8 + dx, 0 }, new double[] { dx, 6 },
				new double[] { 8 + dx, 6 });
	}

	private static final double SHIFT = 30;

	private static Map<Long, Suggestion> twoFloors() {
		PlanView first = new PlanView(1L, 1, false,
				List.of(new Wall(10L, wall(0, 8, 0, 0.15, 0)), new Wall(11L, wall(0, 3, 3, 0.10, 0)),
						new Wall(12L, wall(0, 8, 6, 0.25, 0))),
				columns(0));
		PlanView second = new PlanView(2L, 2, false,
				List.of(new Wall(20L, wall(0, 8, 0, 0.15, SHIFT)), new Wall(21L, wall(2, 6, 4.5, 0.15, SHIFT)),
						new Wall(22L, wall(0, 1, 6, 0.25, SHIFT))),
				columns(SHIFT));
		PlanView roof = new PlanView(3L, null, true, List.of(new Wall(30L, wall(0, 8, 0, 0.15, 2 * SHIFT))),
				columns(2 * SHIFT));
		return WallTypes.suggest(List.of(first, second, roof));
	}

	@Test
	void aWallThatGoesOnInTheFloorBelowIsBearingWithTheBondOfItsThickness() {
		Map<Long, Suggestion> s = twoFloors();

		assertThat(s.get(20L).kind()).isEqualTo(Kind.BEARING);
		assertThat(s.get(20L).bond()).isEqualTo(Bond.STRETCHER);
		assertThat(s.get(20L).reason()).startsWith("Portante: 0.15 m (soga), 8.00 m de largo")
			.contains("sigue en el piso de abajo (1)");
		assertThat(s.get(10L).kind()).isEqualTo(Kind.BEARING);
		assertThat(s.get(12L).bond()).isEqualTo(Bond.HEADER);
	}

	@Test
	void aThinWallOrOneWithoutWallBelowIsAPartition() {
		Map<Long, Suggestion> s = twoFloors();

		assertThat(s.get(11L).kind()).isEqualTo(Kind.PARTITION);
		assertThat(s.get(11L).bond()).isEqualTo(Bond.EDGE);
		assertThat(s.get(21L).kind()).isEqualTo(Kind.PARTITION);
		assertThat(s.get(21L).reason()).contains("no tiene muro debajo en el piso de abajo (1)");
	}

	@Test
	void aShortPieceOfABearingWallIsBearingAndTheRoofHasParapets() {
		Map<Long, Suggestion> s = twoFloors();

		assertThat(s.get(22L).kind()).isEqualTo(Kind.BEARING);
		assertThat(s.get(22L).reason()).endsWith("tramo corto de un muro portante");
		assertThat(s.get(30L).kind()).isEqualTo(Kind.PARTITION);
		assertThat(s.get(30L).reason()).startsWith("Parapeto de la azotea");
	}

	@Test
	void aPieceAboutAsLongAsItIsThickIsAColumn() {
		PlanView first = new PlanView(1L, 1, false, List.of(new Wall(1L, wall(0, 0.5, 0, 0.30, 0))), columns(0));
		PlanView second = new PlanView(2L, 2, false, List.of(new Wall(2L, wall(0, 0.5, 0, 0.30, SHIFT))),
				columns(SHIFT));
		Map<Long, Suggestion> s = WallTypes.suggest(List.of(first, second));

		assertThat(s.get(2L).kind()).isNull();
		assertThat(s.get(2L).reason()).startsWith("Sin datos para decidir: parece una columna");
	}

	@Test
	void aWallDrawnAsALineTakesTheTypeOfTheWallAboveIt() {
		PlanView first = new PlanView(1L, 1, false,
				List.of(new Wall(10L, new double[][] { { 0, 0.07 }, { 8, 0.07 } }),
						new Wall(11L, new double[][] { { 0, 3 }, { 5, 3 } })),
				columns(0));
		PlanView second = new PlanView(2L, 2, false, List.of(new Wall(20L, wall(0, 8, 0, 0.15, SHIFT))),
				columns(SHIFT));
		Map<Long, Suggestion> s = WallTypes.suggest(List.of(first, second));

		assertThat(s.get(20L).kind()).isEqualTo(Kind.BEARING);
		assertThat(s.get(10L).kind()).isEqualTo(Kind.BEARING);
		assertThat(s.get(10L).bond()).isEqualTo(Bond.STRETCHER);
		assertThat(s.get(10L).reason())
			.isEqualTo("Portante: dibujado como una línea, 8.00 m de largo; toma 0.15 m (soga) del muro del piso de"
					+ " arriba (2)");
		assertThat(s.get(11L).kind()).isNull();
		assertThat(s.get(11L).reason()).endsWith("dibujado como una línea, sin espesor");
	}

	@Test
	void inAOneFloorProjectTheLongWallsAreBearing() {
		PlanView only = new PlanView(1L, 1, false,
				List.of(new Wall(1L, wall(0, 5, 0, 0.15, 0)), new Wall(2L, wall(0, 1, 2, 0.15, 0))), List.of());
		Map<Long, Suggestion> s = WallTypes.suggest(List.of(only));

		assertThat(s.get(1L).kind()).isEqualTo(Kind.BEARING);
		assertThat(s.get(1L).reason()).endsWith("un solo piso");
		assertThat(s.get(2L).kind()).isNull();
	}

	@Test
	void theFloorsAreAlignedByTheirColumns() {
		PlanView a = new PlanView(1L, 1, false, List.of(new Wall(1L, wall(0, 8, 0, 0.15, 0))), columns(0));
		PlanView b = new PlanView(2L, 2, false, List.of(new Wall(2L, wall(0, 8, 0, 0.15, SHIFT))), columns(SHIFT));

		assertThat(WallTypes.offset(a, b)).containsExactly(-SHIFT, 0.0);
	}

}
