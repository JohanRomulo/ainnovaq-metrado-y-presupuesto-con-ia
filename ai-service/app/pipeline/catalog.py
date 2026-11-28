import re
from dataclasses import dataclass, field

import pdfplumber

SECTION_TITLE = "Precios de Partidas"

CODE = re.compile(r"^[A-Z]{2}(\.[0-9]+)+$")
ZERO_FOR_O = re.compile(r"^0([A-Z])\.")
MISSING_DOT = re.compile(r"^([A-Z]{2})([0-9])")
NUMERIC_HEADER = re.compile(r"^[0-9]{2}(\.[0-9]{2})+$")

BREAKDOWN_TOLERANCE = 0.05


class InvalidCatalog(Exception):
    pass


@dataclass
class RawRow:
    page: int
    cells: list


@dataclass
class Row:
    row_number: int
    page: int
    raw_code: str
    code: str | None
    starred: bool
    name: str
    unit: str | None
    costs: dict
    kind: str = "WORK_ITEM"
    issues: list = field(default_factory=list)

    def issue(self, level, code, message):
        self.issues.append({"level": level, "code": code, "message": message})

    def as_json(self):
        return {
            "rowNumber": self.row_number,
            "page": self.page,
            "rawCode": self.raw_code,
            "code": self.code,
            "kind": self.kind,
            "level": self.code.count(".") if self.code else None,
            "parentCode": self.code.rsplit(".", 1)[0] if self.code and self.code.count(".") > 1 else None,
            "family": self.code.split(".", 1)[0] if self.code else None,
            "name": self.name,
            "unit": self.unit,
            "totalCost": self.costs.get("total"),
            "laborCost": self.costs.get("labor"),
            "materialsCost": self.costs.get("materials"),
            "equipmentCost": self.costs.get("equipment"),
            "issues": self.issues,
        }


def extract_catalog(path: str) -> dict:
    try:
        with pdfplumber.open(path) as pdf:
            page_count = len(pdf.pages)
            raw, pages = read_tables(pdf)
    except InvalidCatalog:
        raise
    except Exception as ex:
        raise InvalidCatalog("The file is not a readable PDF") from ex
    if not raw:
        raise InvalidCatalog(f"The PDF has no '{SECTION_TITLE}' section")
    rows = build_rows(raw)
    return {
        "pageCount": page_count,
        "sectionPages": pages,
        "rowCount": len(rows),
        "errorCount": sum(any(i["level"] == "ERROR" for i in r["issues"]) for r in rows),
        "rows": rows,
    }


def read_tables(pdf):
    raw, pages = [], []
    for index, page in enumerate(pdf.pages):
        if SECTION_TITLE not in (page.extract_text() or ""):
            continue
        pages.append(index + 1)
        width = page.width
        for x0, x1 in ((0, width / 2), (width / 2, width)):
            for table in page.crop((x0, 0, x1, page.height)).extract_tables():
                for cells in table:
                    if cells and len(cells) >= 7:
                        raw.append(RawRow(index + 1, cells))
    return raw, pages


def build_rows(raw_rows) -> list:
    rows = []
    family = None
    for raw in raw_rows:
        cells = [clean(c) for c in raw.cells]
        raw_code, name = cells[0], cells[1]
        if name == "PARTIDA":
            continue
        if not raw_code and not name:
            continue
        row = Row(len(rows) + 1, raw.page, raw_code, None, raw_code.endswith("*"), name, cells[2] or None,
                  costs_of(cells))
        row.code, family = normalize_code(row, family)
        rows.append(row)
    classify(rows)
    return [r.as_json() for r in rows]


def normalize_code(row, family):
    code = row.raw_code.rstrip("*").replace(" ", "")
    if not code:
        row.issue("ERROR", "MISSING_CODE", "The row has no code; enter it before importing")
        return None, family
    fixed = MISSING_DOT.sub(r"\1.\2", ZERO_FOR_O.sub(r"O\1.", code))
    if NUMERIC_HEADER.match(fixed) and family:
        fixed = family + "." + ".".join(str(int(p)) for p in fixed.split("."))
    if not CODE.match(fixed):
        row.issue("ERROR", "INVALID_CODE", f"'{row.raw_code}' is not a catalog code")
        return None, family
    if fixed != code:
        row.issue("WARNING", "CODE_FIXED", f"Code '{row.raw_code}' read as '{fixed}'")
    return fixed, fixed.split(".", 1)[0]


def classify(rows):
    seen = set()
    parents = {r.code.rsplit(".", 1)[0] for r in rows if r.code and r.code.count(".") > 1}
    for row in rows:
        priced = row.costs.get("total") is not None
        if not row.starred and not (row.unit and priced):
            row.kind = "GROUP"
        elif not row.unit and not priced and row.code in parents:
            row.kind = "GROUP"
            row.issue("WARNING", "GROUP_MARKED_AS_ITEM", "Marked as a work item but it has no unit nor price "
                                                         "and holds other items: imported as a group")
        if row.code:
            if row.code in seen:
                row.issue("ERROR", "DUPLICATE_CODE", f"Code {row.code} appears earlier in the file")
            seen.add(row.code)
        if row.kind == "GROUP":
            row.unit = None
            row.costs = {}
            if not row.name:
                row.issue("ERROR", "MISSING_NAME", "The group has no name")
            continue
        validate_item(row)


def validate_item(row):
    if not row.name:
        row.issue("ERROR", "MISSING_NAME", "The work item has no name")
    if not row.unit:
        row.issue("ERROR", "MISSING_UNIT", "The work item has no unit")
    costs = row.costs
    if any(costs.get(k) == "INVALID" for k in ("total", "labor", "materials", "equipment")):
        row.issue("ERROR", "INVALID_COST", "A cost is not a number")
        for k in list(costs):
            if costs[k] == "INVALID":
                costs[k] = None
        return
    if costs.get("total") is None:
        row.issue("ERROR", "MISSING_COST", "The work item has no unit cost")
        return
    parts = [costs.get(k) for k in ("labor", "materials", "equipment")]
    if all(p is not None for p in parts) and abs(sum(parts) - costs["total"]) > BREAKDOWN_TOLERANCE:
        row.issue("WARNING", "COST_BREAKDOWN_MISMATCH",
                  f"Labor + materials + equipment = {sum(parts):.2f}, the unit cost is {costs['total']:.2f}")


def costs_of(cells):
    keys = ("total", "labor", "materials", "equipment")
    return {k: number(cells[3 + i]) for i, k in enumerate(keys)}


def number(text):
    if not text:
        return None
    try:
        return round(float(text.replace(",", "")), 2)
    except ValueError:
        return "INVALID"


def clean(cell):
    return re.sub(r"\s+", " ", (cell or "").replace("\n", " ")).strip()
