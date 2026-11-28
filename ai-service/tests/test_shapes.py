import math

import ezdxf
import pytest

from core.features import FeatureExtractor
from core.inference import geometric_warning, impossible_shape


def row(element_class, **values):
    base = {"element_class": element_class, "length": 5.0, "width": 0.15, "wall_thickness": 0.15, "area": 0.75,
            "closed": 1, "has_curves": 0, "vertex_count": 4, "shape_thickness": 0.146, "dist_outside_building": 0}
    base.update(values)
    return base


def test_a_straight_wall_of_fifteen_centimetres_is_possible():
    assert geometric_warning(row("WALL")) == ""


def test_an_l_shaped_wall_keeps_its_thickness_and_is_possible():
    area = 0.15 * (3 + 2 - 0.15)
    perimeter = 2 * (3 + 2)
    assert geometric_warning(row("WALL", length=3.0, width=2.0, wall_thickness=2.0, area=area, vertex_count=6,
                                 shape_thickness=2 * area / perimeter)) == ""


def test_a_triangle_is_never_a_wall():
    warning = geometric_warning(row("WALL", length=3.6, width=1.66, area=3.0, vertex_count=3, shape_thickness=0.7))
    assert warning == "Forma imposible para un muro: es un triángulo"


def test_a_piece_the_size_of_a_room_is_not_a_wall():
    warning = geometric_warning(row("WALL", length=4.0, width=3.0, area=11.0, vertex_count=8,
                                    shape_thickness=2 * 11 / 15))
    assert warning == "Forma imposible para un muro: no es una franja de espesor parejo"


def test_a_wall_of_three_centimetres_is_too_thin():
    assert geometric_warning(row("WALL", closed=0, area=0.0, shape_thickness=float("nan"), wall_thickness=0.03,
                                 width=0.03)) == "Muy delgado para muro"


def test_a_pair_of_lines_keeps_the_old_check_of_thickness():
    assert geometric_warning(row("WALL", closed=0, area=0.0, shape_thickness=float("nan"),
                                 wall_thickness=0.6)) == "Espesor de muro fuera de lo habitual"


@pytest.mark.parametrize("element_class, article", [("COLUMN", "una columna"), ("FOOTING", "una zapata")])
def test_a_triangle_is_not_a_column_or_a_footing(element_class, article):
    assert impossible_shape(row(element_class, length=1.0, width=0.8, area=0.4, vertex_count=3,
                                shape_thickness=0.3)) == f"Forma imposible para {article}: es un triángulo"


def test_a_column_of_eight_centimetres_is_too_thin():
    assert geometric_warning(row("COLUMN", length=0.3, width=0.08, area=0.024, shape_thickness=0.06)) \
        == "Muy delgada para columna"


def test_other_classes_are_not_checked_for_shape():
    assert impossible_shape(row("FLOOR", length=3.6, width=1.66, area=3.0, vertex_count=3)) == ""


def test_the_extractor_gives_the_mean_thickness_of_hatches_and_closed_polylines():
    doc = ezdxf.new()
    doc.layers.add("MUROS")
    msp = doc.modelspace()
    msp.add_lwpolyline([(0, 0), (5, 0), (5, 0.15), (0, 0.15)], close=True, dxfattribs={"layer": "MUROS"})
    hatch = msp.add_hatch(dxfattribs={"layer": "MUROS"})
    hatch.paths.add_polyline_path([(10, 0), (13, 0), (10, 2)], is_closed=True)
    df, _ = FeatureExtractor(unit_factor=1.0).extract(doc)
    strip = df[df["candidate_type"] == "CLOSED_POLYLINE"].iloc[0]
    assert strip["shape_thickness"] == pytest.approx(2 * 0.75 / 10.3, rel=1e-3)
    triangle = df[df["candidate_type"] == "HATCH"].iloc[0]
    assert triangle["shape_thickness"] == pytest.approx(2 * 3 / (3 + 2 + math.hypot(3, 2)), rel=1e-3)
