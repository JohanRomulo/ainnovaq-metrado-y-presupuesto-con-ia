import json
from typing import Annotated

from fastapi import APIRouter, File, Form, HTTPException, Request, Response, UploadFile
from pydantic import BaseModel

from app.pipeline.compare import compare as compare_elements
from app.pipeline.drawing_file import UNIT_FACTORS, read_document, stored_upload
from app.pipeline.feedback import record_corrections
from app.pipeline.jobs import analyze_file, inspect_file
from app.pipeline.render import render_svg

router = APIRouter(prefix="/v1/drawings", tags=["drawings"])

DrawingFile = Annotated[UploadFile, File(description="DXF drawing, plain or gzip-compressed (.dxf.gz)")]
UnitField = Annotated[str | None, Form(description="Unit confirmed by the architect: m, cm, mm, dm, in or ft")]


@router.post("/inspect")
def inspect(request: Request, file: DrawingFile,
            render: Annotated[bool, Form(description="Also draw the model space (render-svg) with the unit the "
                                                     "inspection settled on, so the file is read once")] = False):
    with stored_upload(file.file) as path:
        return inspect_file(path, request.app.state.view_model, render)


@router.post("/analyze")
def analyze(request: Request, file: DrawingFile, unit: UnitField = None,
            mappings: Annotated[str | None, Form(description="JSON list of layer-block mappings "
                                                             "[{name, elementType, appliesTo}]")] = None,
            views: Annotated[str | None, Form(description="JSON list of the confirmed view roles, in the order "
                                                          "of inspect: [\"PLAN\", \"DETAIL\", ...]")] = None,
            disciplines: Annotated[str | None, Form(description="JSON list of the specialties with sheets in the "
                                                                "whole drawing set")] = None,
            sheets: Annotated[str | None, Form(description="JSON list of the confirmed specialty of each sheet, in "
                                                           "the order of inspect")] = None,
            layout: Annotated[str | None, Form(description="JSON list of the sheets and views as the architect "
                                                           "confirmed them, with their outlines in metres: [{code, "
                                                           "discipline, views: [{title, role, discipline, "
                                                           "outline}]}]; "
                                                           "replaces views and sheets")] = None,
            onlyKeptViews: Annotated[bool, Form(description="With layout: what is outside its views is neither "
                                                            "classified nor returned (C-37)")] = False):
    factor = unit_factor(unit)
    parsed = parse_mappings(mappings)
    view_roles = parse_view_roles(views)
    set_disciplines = parse_string_list(disciplines, "INVALID_DISCIPLINES", "disciplines")
    sheet_disciplines = parse_string_list(sheets, "INVALID_SHEETS", "sheets")
    confirmed_layout = parse_layout(layout)
    with stored_upload(file.file) as path:
        return analyze_file(path, request.app.state.model, request.app.state.view_model, factor, parsed, view_roles,
                            set_disciplines, sheet_disciplines, confirmed_layout, onlyKeptViews)


@router.post("/render-svg", response_class=Response,
             responses={200: {"content": {"image/svg+xml": {}}}})
def svg(file: DrawingFile, unit: UnitField = None):
    factor = unit_factor(unit)
    with stored_upload(file.file) as path:
        return Response(render_svg(read_document(path), factor), media_type="image/svg+xml")


@router.post("/feedback")
def feedback(request: Request, file: DrawingFile, unit: UnitField = None,
             mappings: Annotated[str | None, Form(description="JSON list of layer-block mappings")] = None,
             corrections: Annotated[str, Form(description="JSON list [{handles, elementClass, proposedClass}]")] = "[]",
             source: Annotated[str, Form(description="Where the corrections come from, for the dataset")] = ""):
    factor = unit_factor(unit)
    parsed = parse_mappings(mappings)
    try:
        items = json.loads(corrections)
        if not isinstance(items, list) or not all("handles" in c and "elementClass" in c for c in items):
            raise ValueError
    except (ValueError, TypeError):
        raise HTTPException(422, detail={"code": "INVALID_CORRECTIONS",
                                         "detail": "corrections must be a JSON list of {handles, elementClass}"})
    with stored_upload(file.file) as path:
        return record_corrections(read_document(path), request.app.state.model, factor, parsed, items,
                                  request.app.state.corrections_path, source)


class ComparedElement(BaseModel):
    id: str
    elementClass: str | None = None
    handles: list[str] = []
    geometryHash: str | None = None
    outline: list[list[float]] = []


class CompareRequest(BaseModel):
    previous: list[ComparedElement]
    current: list[ComparedElement]


@router.post("/compare")
def compare(request: CompareRequest):
    return compare_elements([e.model_dump() for e in request.previous], [e.model_dump() for e in request.current])


def unit_factor(unit):
    if unit is None or unit == "":
        return None
    if unit not in UNIT_FACTORS:
        raise HTTPException(422, detail={"code": "INVALID_UNIT",
                                         "detail": f"Unit must be one of {', '.join(UNIT_FACTORS)}"})
    return UNIT_FACTORS[unit]


def parse_view_roles(raw):
    return parse_string_list(raw, "INVALID_VIEWS", "views")


def parse_string_list(raw, code, name):
    if raw is None or raw == "":
        return None
    try:
        values = json.loads(raw)
        if not isinstance(values, list) or not all(v is None or isinstance(v, str) for v in values):
            raise ValueError
        return values
    except (ValueError, TypeError):
        raise HTTPException(422, detail={"code": code, "detail": f"{name} must be a JSON list of strings"})


def parse_layout(raw):
    if raw is None or raw == "":
        return None
    try:
        layout = json.loads(raw)
        if not isinstance(layout, list):
            raise ValueError
        for sheet in layout:
            if not isinstance(sheet, dict) or not isinstance(sheet.get("views", []), list):
                raise ValueError
            for view in sheet.get("views", []):
                outline = view.get("outline") or []
                if not isinstance(outline, list) or not all(
                        isinstance(p, list) and len(p) == 2 and all(isinstance(c, (int, float)) for c in p)
                        for p in outline):
                    raise ValueError
        return layout
    except (ValueError, TypeError, AttributeError):
        raise HTTPException(422, detail={"code": "INVALID_LAYOUT",
                                         "detail": "layout must be a JSON list of sheets with their views and "
                                                   "outlines"})


def parse_mappings(raw):
    if raw is None or raw == "":
        return None
    try:
        mappings = json.loads(raw)
        if not isinstance(mappings, list) or not all({"name", "elementType", "appliesTo"} <= set(m)
                                                      for m in mappings):
            raise ValueError
        return mappings
    except (ValueError, TypeError):
        raise HTTPException(422, detail={"code": "INVALID_MAPPINGS",
                                         "detail": "mappings must be a JSON list of {name, elementType, appliesTo}"})
