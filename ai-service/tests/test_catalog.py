import os

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.pipeline.catalog import RawRow, build_rows, extract_catalog


def rows(*cells):
    return build_rows([RawRow(6, list(c)) for c in cells])


def by_code(result):
    return {r["code"]: r for r in result}


def issue_codes(row):
    return [i["code"] for i in row["issues"]]


def test_work_items_carry_their_cost_and_groups_do_not():
    result = by_code(rows(
        ("CÓD.", "PARTIDA", "UND", "P.U.", "M.O.", "MAT.", "EQU."),
        ("OE.2.3.7", "COLUMNAS", None, None, None, None, None),
        ("OE.2.3.7.36*", "CONCRETO F'C 210 KG/CM2\nCOLUMNA", "M3", "670.40", "315.66", "312.48", "42.26")))
    assert set(result) == {"OE.2.3.7", "OE.2.3.7.36"}
    group, item = result["OE.2.3.7"], result["OE.2.3.7.36"]
    assert (group["kind"], group["level"], group["parentCode"], group["unit"]) == ("GROUP", 3, "OE.2.3", None)
    assert item["kind"] == "WORK_ITEM"
    assert item["name"] == "CONCRETO F'C 210 KG/CM2 COLUMNA"
    assert (item["unit"], item["totalCost"], item["laborCost"], item["materialsCost"], item["equipmentCost"]) == \
        ("M3", 670.40, 315.66, 312.48, 42.26)
    assert item["family"] == "OE" and item["issues"] == []


def test_starred_row_without_unit_nor_price_that_holds_items_is_a_group():
    result = by_code(rows(
        ("OE.2.3.81*", "ACERO DE REFUERZO FY=4200 KG/CM2", None, None, None, None, None),
        ("OE.2.3.81.01*", "ACERO FY=4,200 KG/CM2 REND:200 KG/DIA", "KG", "6.08", "2.21", "3.62", "0.25")))
    assert result["OE.2.3.81"]["kind"] == "GROUP"
    assert issue_codes(result["OE.2.3.81"]) == ["GROUP_MARKED_AS_ITEM"]
    assert result["OE.2.3.81.01"]["kind"] == "WORK_ITEM"


def test_starred_row_without_children_nor_unit_is_an_item_with_errors():
    result = by_code(rows(("OE.3.9.1.11*", "BISAGRA", None, None, None, None, None)))
    row = result["OE.3.9.1.11"]
    assert row["kind"] == "WORK_ITEM"
    assert issue_codes(row) == ["MISSING_UNIT", "MISSING_COST"]


def test_typing_slips_of_the_codes_are_fixed_and_reported():
    result = rows(
        ("OE.3.5.2", "CONTRAZOCALOS", None, None, None, None, None),
        ("0E.3.5.2.5", "CONTRAZOCALOS DE MADERA", None, None, None, None, None),
        ("HU2.1.3.21*", "RELLENO COMPACTADO", "M3", "66.14", "5.79", "33.05", "27.30"),
        ("03.01", "MUROS Y TABIQUES DE ALBAÑILERIA", None, None, None, None, None))
    assert [r["code"] for r in result] == ["OE.3.5.2", "OE.3.5.2.5", "HU.2.1.3.21", "HU.3.1"]
    assert all(issue_codes(r) == ["CODE_FIXED"] for r in result[1:])


def test_section_header_takes_the_family_of_the_previous_rows():
    result = rows(("OE.2.3.13.82*", "ENCOFRADO", "M2", "70.39", "44.17", "24.01", "2.21"),
                  ("03.01", "MUROS Y TABIQUES DE ALBAÑILERIA", None, None, None, None, None))
    assert result[1]["code"] == "OE.3.1" and result[1]["kind"] == "GROUP"


def test_rows_without_code_or_repeated_are_errors():
    result = rows(
        ("OE.2.3.8.81*", "ENCOFRADO NORMAL VIGAS RECTAS", "M2", "94.66", "47.16", "45.14", "2.36"),
        ("OE.2.3.8.81*", "ENCOFRADO CARAVISTA VIGAS RECTAS", "M2", "93.82", "55.21", "35.85", "2.76"),
        ("", "PISO DE ALFOMBRA DE NYLON 9 MM", "M2", "199.38", "14.73", "184.65", "0.00"))
    assert result[0]["issues"] == []
    assert issue_codes(result[1]) == ["DUPLICATE_CODE"]
    assert result[2]["kind"] == "WORK_ITEM" and result[2]["totalCost"] == 199.38
    assert issue_codes(result[2]) == ["MISSING_CODE"]


def test_cost_breakdown_that_does_not_add_up_is_a_warning():
    result = rows(("OE.3.2.2.11*", "TARRAJEO", "M2", "40.00", "10.00", "10.00", "10.00"),
                  ("OE.3.2.2.12*", "TARRAJEO", "M2", "30.02", "10.00", "10.00", "10.00"),
                  ("OE.3.2.2.13*", "TARRAJEO", "M2", "3O.00", "10.00", "10.00", "10.00"))
    assert issue_codes(result[0]) == ["COST_BREAKDOWN_MISMATCH"]
    assert result[0]["issues"][0]["level"] == "WARNING"
    assert result[1]["issues"] == []
    assert issue_codes(result[2]) == ["INVALID_COST"]
    assert result[2]["totalCost"] is None


def test_rows_are_numbered_in_file_order():
    result = rows(("OE.3.1.1", "MUROS KK", None, None, None, None, None),
                  ("OE.3.1.1.11*", "MURO DE CABEZA", "M2", "152.86", "57.03", "92.98", "2.85"))
    assert [r["rowNumber"] for r in result] == [1, 2]
    assert result[1]["page"] == 6


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c


def test_a_file_that_is_not_a_pdf_is_rejected(client):
    response = client.post("/v1/catalog/extract", files={"file": ("costos.pdf", b"not a pdf", "application/pdf")})
    assert response.status_code == 422
    assert response.headers["content-type"] == "application/problem+json"
    assert response.json()["code"] == "INVALID_PDF"


@pytest.mark.skipif(not os.getenv("CATALOG_PDF"), reason="CATALOG_PDF is not set (third-party file outside git)")
def test_august_2026_supplement():
    result = extract_catalog(os.environ["CATALOG_PDF"])
    oe = [r for r in result["rows"] if r["family"] == "OE"]
    assert sum(r["kind"] == "WORK_ITEM" for r in oe) == 722
    codes = {r["code"]: r for r in oe}
    assert codes["OE.2.3.81"]["kind"] == "GROUP"
    assert codes["OE.3.1"]["name"].startswith("MUROS Y TABIQUES")
    assert codes["OE.2.3.7.36"]["totalCost"] == 670.40
    assert result["errorCount"] == 2
