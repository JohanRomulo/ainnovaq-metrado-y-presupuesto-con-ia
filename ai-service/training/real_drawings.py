import argparse
import os
import re
import time
from collections import Counter

import joblib
import pandas as pd

from app.pipeline.drawing_file import UNIT_FACTORS, read_document
from core.features import FeatureExtractor, normalize
from core.inference import predict
from core.sheets import block_attribute_texts, detect, frames_unit, insert_text_reader
from core.inference import LINEAR, OPENINGS, PIPES, PLAN_AREA
from core.taxonomy import CLASSES
from core.taxonomy import MODEL_CLASSES as CLASS_LIST

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ELEMENT_MODEL = os.path.join(HERE, "models", "v2", "element_model.joblib")
ELEMENT_MODEL_V3 = os.path.join(HERE, "models", "v3", "element_model.joblib")
VIEW_MODEL = os.path.join(HERE, "models", "v2", "view_model.joblib")

KINDS = {"BLOCK": "Bloque", "LINE_PAIR": "Par de líneas", "LINE": "Línea o polilínea", "OPEN_POLYLINE": "Línea o polilínea",
         "CLOSED_POLYLINE": "Polilínea cerrada", "HATCH": "Achurado", "ARC": "Círculo o arco", "CIRCLE": "Círculo o arco",
         "ELLIPSE": "Línea o polilínea"}

PROPOSALS = [
    (r"PUERTAS? Y VENTANAS?", None),
    (r"\bMUROS?\b|ALBANIL|TABIQU", "WALL"), (r"COLUMNA", "COLUMN"), (r"\bPLACAS?\b", "SHEAR_WALL"),
    (r"\bVIGAS?\b", "BEAM"), (r"ZAPATA", "FOOTING"), (r"CIMIENTO", "STRIP_FOUNDATION"), (r"CONTENCION", "RETAINING_WALL"),
    (r"PUERTA", "DOOR"), (r"VENTANA", "WINDOW"),
    (r"AGUA[ -]*FRIA|\bAF\b", "COLD_WATER_PIPE"), (r"CALIENTE|\bAC\b", "HOT_WATER_PIPE"),
    (r"DESAG.*ACCESORIO|SUMIDERO|REGISTRO", "DRAIN_OR_CLEANOUT"), (r"DESAG", "DRAIN_PIPE"),
    (r"TOMACORRIENTE", "OUTLET"), (r"INTERRUPTOR", "SWITCH"), (r"TABLERO", "PANEL_BOARD"),
    (r"INODORO", "TOILET"), (r"LAVATORIO|LAVADERO", "SINK"), (r"DUCHA", "SHOWER"),
    (r"COTA|\bDIMS?\b|TEXT|MOBILIARIO|MUEBLE|ROTULO|MEMBRETE|DETALLE|TEXTURA|\bEJES?\b|ACHURADO|LEYENDA|SIMBOLOGIA|"
     r"DEFPOINTS", "OTHER"),
]


PROPOSALS_V4 = [
    (r"PUERTAS? Y VENTANAS?", None), (r"DESAG.*ACCESORIO", None),
    (r"\bMUROS?\b|ALBANIL|TABIQU", "WALL"), (r"COLUMNA", "COLUMN"), (r"\bPLACAS?\b", "SHEAR_WALL"),
    (r"VIGAS? DE CIMENT|\bVC\b", "FOUNDATION_BEAM"), (r"\bVIGAS?\b", "BEAM"), (r"ZAPATA", "FOOTING"),
    (r"SOBRECIMIENTO", "PLINTH"), (r"CIMIENTO", "STRIP_FOUNDATION"), (r"CONTENCION", "RETAINING_WALL"),
    (r"\bLOSAS?\b|ALIGERAD", "SLAB"), (r"ESCALERA", "STAIRS"), (r"CISTERNA|TANQUE", "WATER_TANK"),
    (r"BARANDA|PASAMANO", "RAILING"), (r"PUERTA", "DOOR"), (r"VENTANA", "WINDOW"),
    (r"AGUA[ -]*FRIA|\bAF\b", "COLD_WATER_PIPE"), (r"CALIENTE|\bAC\b", "HOT_WATER_PIPE"),
    (r"VENTILACION", "VENT_PIPE"), (r"SUMIDERO", "FLOOR_DRAIN"), (r"REGISTRO ROSCADO", "THREADED_CLEANOUT"),
    (r"REGISTRO", "CLEANOUT_BOX"), (r"VALVULA", "VALVE"), (r"TERMA|CALENTADOR", "WATER_HEATER"),
    (r"DESAG", "DRAIN_PIPE"), (r"\bGAS\b", "GAS_PIPE"),
    (r"COMUNICACION|\bTV\b|\bDATA\b|TELEF|INTERCOM", "COMMUNICATIONS"), (r"TIMBRE", "DOORBELL"),
    (r"POZO.*TIERRA|PUESTA A TIERRA", "GROUNDING"), (r"TOMACORRIENTE", "OUTLET"), (r"INTERRUPTOR", "SWITCH"),
    (r"TABLERO", "PANEL_BOARD"), (r"ALUMBRADO|LUMINARIA|CENTROS? DE LUZ", "LIGHT_POINT"),
    (r"CIRCUITO|CANALIZACION", "ELECTRICAL_CONDUIT"),
    (r"INODORO", "TOILET"), (r"BIDET", "BIDET"), (r"URINARIO", "URINAL"), (r"LAVADERO|TARJA", "KITCHEN_SINK"),
    (r"LAVATORIO", "SINK"), (r"DUCHA", "SHOWER"),
    (r"COTA|\bDIMS?\b|TEXT|MOBILIARIO|MUEBLE|ROTULO|MEMBRETE|DETALLE|TEXTURA|\bEJES?\b|ACHURADO|LEYENDA|SIMBOLOGIA|"
     r"DEFPOINTS", "OTHER"),
]
UNIT_CLASSES = {c for c in CLASSES if c not in PLAN_AREA | LINEAR | PIPES | OPENINGS | {"OTHER"}}
LINE_KINDS = {"Línea o polilínea", "Par de líneas", "Círculo o arco"}


def proposal_v4(layer, kind):
    name = normalize(layer)
    element_class = next((c for rx, c in PROPOSALS_V4 if re.search(rx, name)), None)
    if element_class in UNIT_CLASSES and kind in LINE_KINDS:
        return "ELECTRICAL_CONDUIT" if CLASSES[element_class][0] == "ELECTRICAL" else None
    if element_class in PIPES and kind == "Bloque":
        return None
    return element_class


def proposal(layer):
    name = normalize(layer)
    for rx, element_class in PROPOSALS:
        if re.search(rx, name):
            return element_class
    return None


def read(path, model, view_model):
    t0 = time.time()
    doc = read_document(path)
    declared = doc.header.get("$INSUNITS", 0)
    unit = frames_unit(doc, UNIT_FACTORS)
    factor = UNIT_FACTORS[unit] if unit else None
    df, meta = predict(doc, model, FeatureExtractor(unit_factor=factor))
    sheets, view_of = detect(df, meta.get("texts", []), view_model, block_attribute_texts(doc, meta["unit_factor"]),
                             insert_texts=insert_text_reader(doc, meta["unit_factor"]))
    flat = [(sheet, view) for sheet in sheets for view in sheet["views"]]
    df["sheet_code"] = [flat[v][0]["code"] if v >= 0 else None for v in view_of]
    df["sheet_discipline"] = [flat[v][0]["discipline"] if v >= 0 else None for v in view_of]
    df["view_type"] = [flat[v][1]["viewType"] if v >= 0 else None for v in view_of]
    df["file"] = os.path.basename(path)
    print(f"{os.path.basename(path)}: {len(df)} candidates, unit {unit or 'declared'} "
          f"($INSUNITS {declared}), {len(sheets)} sheets, {time.time() - t0:.0f} s", flush=True)
    return df


def layers(paths, out):
    model, view_model = joblib.load(ELEMENT_MODEL), joblib.load(VIEW_MODEL)
    rows = []
    for path in paths:
        df = read(path, model, view_model)
        df["kind"] = df["candidate_type"].map(KINDS)
        for (layer, kind), part in df.groupby(["layer", "kind"]):
            said = Counter(part["element_class"]).most_common(3)
            blocks = Counter(b for b in part["block"] if b).most_common(3)
            rows.append({"archivo": os.path.basename(path), "capa": layer, "tipo": kind, "candidatos": len(part),
                         "laminas": ", ".join(sorted({c for c in part["sheet_code"] if c})[:6]),
                         "modelo_dice": ", ".join(f"{c} {n}" for c, n in said),
                         "bloques": ", ".join(f"{b} ({n})" for b, n in blocks),
                         "propuesta": proposal(layer), "clase": proposal(layer)})
    table = pd.DataFrame(rows).sort_values(["archivo", "candidatos"], ascending=[True, False])
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with pd.ExcelWriter(out, engine="openpyxl") as writer:
        table.to_excel(writer, sheet_name="capas", index=False)
        pd.DataFrame({"clase": CLASS_LIST}).to_excel(writer, sheet_name="clases", index=False)
        sheet = writer.sheets["capas"]
        from openpyxl.worksheet.datavalidation import DataValidation
        rule = DataValidation(type="list", formula1=f"=clases!$A$2:$A${len(CLASS_LIST) + 1}", allow_blank=True)
        sheet.add_data_validation(rule)
        rule.add(f"I2:I{len(table) + 1}")
        for column, width in zip("ABCDEFGHI", (28, 30, 18, 11, 22, 40, 34, 18, 18)):
            sheet.column_dimensions[column].width = width
    print(f"{len(table)} rows -> {out}")


def dataset(paths, labels, out):
    model, view_model = joblib.load(ELEMENT_MODEL), joblib.load(VIEW_MODEL)
    table = pd.read_excel(labels, sheet_name="capas")
    table = table[table["clase"].isin(CLASS_LIST)]
    label = {(r.archivo, r.capa, r.tipo): r.clase for r in table.itertuples()}
    parts = []
    for path in paths:
        df = read(path, model, view_model)
        df["kind"] = df["candidate_type"].map(KINDS)
        df["label"] = [label.get((os.path.basename(path), layer, kind))
                       for layer, kind in zip(df["layer"], df["kind"])]
        df["label_is_pure"] = 1
        parts.append(df[df["label"].notna()])
    data = pd.concat(parts, ignore_index=True)
    keep = [c for c in data.columns if c not in ("outline",) and not c.startswith("alternative")]
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    data[keep].to_parquet(out, index=False)
    print(f"{len(data)} labelled candidates of {data['file'].nunique()} drawings -> {out}")
    print(data.groupby(["file", "label"]).size().unstack(fill_value=0).T.to_string())


def dataset_v4(path, out_dir):
    from app.pipeline.analyze import FROM_LEGEND, analyze_document
    from training.symbol_library import project_of
    model, view_model = joblib.load(ELEMENT_MODEL_V3), joblib.load(VIEW_MODEL)
    df = read(path, model, view_model)
    df["kind"] = df["candidate_type"].map(KINDS)
    df["label"] = [proposal_v4(layer, kind) for layer, kind in zip(df["layer"], df["kind"])]
    df["label_source"] = df["label"].map(lambda c: "layer" if c else None)
    doc = read_document(path)
    unit = frames_unit(doc, UNIT_FACTORS)
    result = analyze_document(doc, model, UNIT_FACTORS[unit] if unit else None, view_model=view_model)
    by_legend = {}
    for e in result["elements"]:
        if (e.get("warning") or "").startswith(FROM_LEGEND) and e["handles"]:
            by_legend[e["handles"][0]] = e["elementClass"]
    first = df["handles"].str.split(";").str[0]
    legend = first.map(by_legend)
    df.loc[legend.notna(), "label"] = legend[legend.notna()]
    df.loc[legend.notna(), "label_source"] = "legend"
    df["label_is_pure"] = 1
    df["project"] = project_of(path)
    data = df[df["label"].notna()]
    keep = [c for c in data.columns if c not in ("outline",) and not c.startswith("alternative")]
    os.makedirs(out_dir, exist_ok=True)
    out = os.path.join(out_dir, os.path.splitext(os.path.basename(path))[0] + ".parquet")
    data[keep].to_parquet(out, index=False)
    print(f"{os.path.basename(path)}: {len(data)} labelled of {len(df)} ({(data['label_source'] == 'legend').sum()} "
          f"by the legend) -> {out}", flush=True)
    print(data.groupby(["label", "label_source"]).size().unstack(fill_value=0).to_string(), flush=True)


def repair(path_in, path_out):
    with open(path_in, encoding="utf-8", errors="replace", newline="") as fh:
        lines = fh.read().splitlines()
    out, joined, i = [], 0, 0
    while i < len(lines):
        if not re.fullmatch(r"\s*-?\d+\s*", lines[i]) and out:
            out[-1] += "\\P" + lines[i]
            joined += 1
            i += 1
            continue
        out.append(lines[i])
        if i + 1 < len(lines):
            out.append(lines[i + 1])
        i += 2
    with open(path_out, "w", encoding="utf-8", newline="\r\n") as fh:
        fh.write("\n".join(out) + "\n")
    print(f"{os.path.basename(path_in)}: {joined} broken text lines joined -> {os.path.basename(path_out)}")


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="step", required=True)
    a = sub.add_parser("layers")
    a.add_argument("paths", nargs="+")
    a.add_argument("--out", required=True)
    b = sub.add_parser("dataset")
    b.add_argument("paths", nargs="+")
    b.add_argument("--labels", required=True)
    b.add_argument("--out", required=True)
    d = sub.add_parser("dataset_v4")
    d.add_argument("path")
    d.add_argument("--out-dir", required=True)
    c = sub.add_parser("repair")
    c.add_argument("path_in")
    c.add_argument("path_out")
    args = parser.parse_args()
    if args.step == "repair":
        repair(args.path_in, args.path_out)
    elif args.step == "dataset_v4":
        dataset_v4(args.path, args.out_dir)
    elif args.step == "layers":
        layers(args.paths, args.out)
    else:
        dataset(args.paths, args.labels, args.out)


if __name__ == "__main__":
    main()
