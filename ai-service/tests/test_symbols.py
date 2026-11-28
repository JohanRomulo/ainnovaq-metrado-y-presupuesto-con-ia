from app.pipeline.symbols import regroup


def unknown(eid, x0, y0, x1, y1, layer="IISS - DESAGUE ACCESORIOS", view=0, guess="THREADED_CLEANOUT", block=None):
    return {"id": eid, "elementClass": "UNKNOWN", "confidence": 0.4, "reviewStatus": "UNKNOWN",
            "alternatives": [{"elementClass": guess, "confidence": 0.4}, {"elementClass": "OTHER", "confidence": 0.3}],
            "warning": "La forma no se parece…", "handles": [eid], "outline": [[x0, y0], [x1, y0], [x1, y1], [x0, y1]],
            "baseQuantity": 0.0, "baseUnit": None, "measurements": {"length": 0, "width": 0, "area": 0, "perimeter": 0,
                                                                     "wallThickness": 0},
            "sourceLayer": layer, "blockName": block, "viewIndex": view, "unknownGroup": f"LINE:{eid}"}


def symbol(prefix, x, y):
    return [unknown(f"{prefix}a", x, y, x + 0.04, y + 0.005), unknown(f"{prefix}b", x + 0.04, y, x + 0.045, y + 0.04),
            unknown(f"{prefix}c", x, y + 0.04, x + 0.04, y + 0.045), unknown(f"{prefix}d", x, y, x + 0.005, y + 0.04)]


def test_the_strokes_of_a_symbol_become_one_element_and_repeated_symbols_share_a_group():
    elements = symbol("s1", 0, 0) + symbol("s2", 5, 5) + symbol("s3", 9, 1)
    out = regroup(elements)

    assert len(out) == 3
    assert all(len(e["handles"]) == 4 and e["elementClass"] == "UNKNOWN" for e in out)
    assert len({e["unknownGroup"] for e in out}) == 1
    assert out[0]["alternatives"][0]["elementClass"] == "THREADED_CLEANOUT"
    assert "sin bloque (4 trazos)" in out[0]["warning"]


def test_a_lone_stroke_is_set_aside_with_its_reason():
    out = regroup([unknown("x", 0, 0, 0.03, 0.002)])

    assert out[0]["elementClass"] == "OTHER" and out[0]["reviewStatus"] == "OK" and out[0]["unknownGroup"] is None
    assert out[0]["warning"].startswith("Trazo suelto de 3 cm")


def test_what_the_model_recognized_blocks_and_big_pieces_are_not_touched():
    wall = dict(unknown("w", 0, 0, 3, 0.15), elementClass="WALL", reviewStatus="OK")
    block = unknown("b", 1, 1, 1.05, 1.05, block="SUMIDERO")
    big = unknown("g", 4, 4, 4.5, 4.02)
    out = regroup([wall, block, big])

    assert [e["elementClass"] for e in out] == ["WALL", "UNKNOWN", "UNKNOWN"] and len(out) == 3
    assert out[1]["handles"] == ["b"] and out[2]["handles"] == ["g"]


def test_pieces_of_other_layers_or_views_stay_apart():
    a = unknown("a", 0, 0, 0.04, 0.005)
    b = unknown("b", 0.04, 0, 0.045, 0.04, layer="OTRA")
    c = unknown("c", 0, 0.04, 0.04, 0.045, view=1)
    out = regroup([a, b, c])

    assert len(out) == 3
