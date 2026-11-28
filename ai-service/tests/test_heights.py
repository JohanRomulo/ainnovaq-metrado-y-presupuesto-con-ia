from core.heights import floor_levels, section_heights


def texts(*raw):
    return [{"raw": r, "x": 0.0, "y": float(k)} for k, r in enumerate(raw)]


def heights(found):
    return {(s["elementClass"], s["floorLevel"]): s["value"] for s in found if s["parameter"] == "HEIGHT"}


def test_marks_with_npt_are_read_as_before():
    found = heights(section_heights(texts("NPT +0.15", "NPT +2.95", "NPT +5.75")))
    assert found[("COLUMN", "1")] == 2.8
    assert found[("COLUMN", "2")] == 2.8


def test_the_dotted_marks_are_levels_too():
    found = heights(section_heights(texts("N.P.T. +0.15", "N.P.T.+2.95")))
    assert found[("COLUMN", "1")] == 2.8


def test_signed_numbers_alone_are_the_levels_of_a_section():
    found = heights(section_heights(texts("%%p0.00", "+2.80", "+ 5.60", "2.60")))
    assert found[("COLUMN", "1")] == 2.8
    assert found[("COLUMN", "2")] == 2.8
    assert found[("WALL", None)] == 2.6


def test_the_bottom_of_a_slab_does_not_make_a_floor():
    assert floor_levels({0.0, 2.6, 2.8, 5.4, 5.6}) == [0.0, 2.8, 5.6]
    found = heights(section_heights(texts("±0.00", "+2.60", "+2.80", "+5.40", "+5.60")))
    assert found[("COLUMN", "1")] == 2.8


def test_a_signed_mark_beside_an_npt_mark_is_not_another_floor():
    found = heights(section_heights(texts("NPT +0.15", "+0.00", "NPT +2.95")))
    assert found[("COLUMN", "1")] == 2.8


def test_a_view_with_the_levels_of_every_floor_is_a_section():
    from core.sheets import looks_like_section
    section = [{"text": t} for t in ("NPT+ 010", "NPT+ 300", "NPT+ 580", "SEGUNDO NIVEL")]
    plan = [{"text": t} for t in ("NPT +010", "NPT +010", "NPT -015", "NPT +030")]
    assert looks_like_section(section)
    assert not looks_like_section(plan)


def test_a_section_drawn_by_hand_in_step_3_gives_its_heights():
    import ezdxf
    from app.pipeline.analyze import layout_heights
    doc = ezdxf.new()
    msp = doc.modelspace()
    texts = []
    for k, level in enumerate(("NPT +0.15", "NPT +2.95", "NPT +5.75")):
        e = msp.add_text(level, dxfattribs={"insert": (2, 1 + 3 * k)})
        texts.append({"x": 2.0, "y": 1.0 + 3 * k, "text": level.replace(".", ""), "handle": e.dxf.handle})
    outside = msp.add_text("NPT +9.99", dxfattribs={"insert": (50, 50)})
    texts.append({"x": 50.0, "y": 50.0, "text": "NPT +999", "handle": outside.dxf.handle})
    views = [{"sheetCode": None, "title": "Corte A-A", "role": "SECTION",
              "outline": [[0, 0], [10, 0], [10, 10], [0, 10]]},
             {"sheetCode": None, "title": "Planta", "role": "PLAN", "outline": [[20, 0], [30, 0], [30, 10], [20, 10]]}]
    found = heights(layout_heights(doc, texts, views))
    assert found[("COLUMN", "1")] == 2.8 and found[("COLUMN", "2")] == 2.8
