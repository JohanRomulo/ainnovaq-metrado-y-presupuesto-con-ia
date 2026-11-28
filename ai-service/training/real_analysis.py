import argparse
import os
import pickle
import re
import time
from collections import Counter

import joblib
import numpy as np
import pandas as pd

from app.pipeline.drawing_file import UNIT_FACTORS, read_document
from core.features import FeatureExtractor, normalize
from core.legends import PLAIN_LINETYPES, SYSTEM_BLOCK, legend_columns, meaning_class, symbol_rows
from core.inference import predict
from core.sheets import block_attribute_texts, detect, frames_unit, insert_text_reader

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ELEMENT_MODEL = os.path.join(HERE, "models", "v3", "element_model.joblib")
VIEW_MODEL = os.path.join(HERE, "models", "v2", "view_model.joblib")

FILE_SPECIALTY = [("ESTRUC", "STRUCTURES"), ("SANITARIA", "PLUMBING"), ("DESAG", "PLUMBING"), ("ELECTRICA", "ELECTRICAL"),
                  ("ARQUI", "ARCHITECTURE")]


def file_specialty(name):
    upper = name.upper()
    return next((s for key, s in FILE_SPECIALTY if key in upper), None)


def effective_style(e, layers):
    layer = layers.get(e.dxf.get("layer", "0"))
    linetype = e.dxf.get("linetype", "BYLAYER")
    if linetype.upper() == "BYLAYER" and layer is not None:
        linetype = layer.dxf.get("linetype", "CONTINUOUS")
    lineweight = e.dxf.get("lineweight", -1)
    if lineweight == -1 and layer is not None:
        lineweight = layer.dxf.get("lineweight", -3)
    color = e.dxf.get("color", 256)
    if color == 256 and layer is not None:
        color = abs(layer.dxf.get("color", 7))
    return linetype, lineweight, color


def inventory(doc, factor):
    layers = {layer.dxf.name: layer for layer in doc.layers}
    rows = []
    for e in doc.modelspace():
        t = e.dxftype()
        linetype, lineweight, color = effective_style(e, layers)
        row = {"handle": e.dxf.handle, "type": t, "layer": e.dxf.get("layer", "0"), "linetype": linetype,
               "lineweight": lineweight, "color": color, "block": None, "pattern": None, "text_height": None}
        if t == "INSERT":
            row["block"] = e.dxf.name
        elif t == "HATCH":
            row["pattern"] = "SOLID" if e.dxf.get("solid_fill", 0) else e.dxf.get("pattern_name", "")
        elif t in ("TEXT", "ATTRIB"):
            row["text_height"] = e.dxf.get("height", 0) * factor
        elif t == "MTEXT":
            row["text_height"] = e.dxf.get("char_height", 0) * factor
        rows.append(row)
    return pd.DataFrame(rows)


def layouts(doc):
    out = []
    for layout in doc.layouts:
        if layout.name.lower() == "model":
            continue
        entities = list(layout)
        viewports = [e for e in entities if e.dxftype() == "VIEWPORT" and e.dxf.get("status", 0) != 1]
        scales = []
        for v in viewports:
            height, view_height = v.dxf.get("height", 0), v.dxf.get("view_height", 0)
            if height and view_height:
                scales.append(round(view_height / height, 2))
        out.append({"layout": layout.name, "entities": len(entities), "viewports": len(viewports),
                    "scales": scales})
    return out


def collect(path, out_dir):
    t0 = time.time()
    name = os.path.basename(path)
    doc = read_document(path)
    unit = frames_unit(doc, UNIT_FACTORS)
    factor = UNIT_FACTORS[unit] if unit else None
    df, meta = predict(doc, joblib.load(ELEMENT_MODEL), FeatureExtractor(unit_factor=factor))
    f = meta["unit_factor"]
    sheets, view_of, view_texts = detect(df, meta.get("texts", []), joblib.load(VIEW_MODEL),
                                         block_attribute_texts(doc, f), return_texts=True,
                                         insert_texts=insert_text_reader(doc, f))
    inv = inventory(doc, f)
    by_handle = inv.set_index("handle")
    first = df["handles"].str.split(";").str[0]
    df["view"] = view_of
    for column in ("linetype", "pattern", "lineweight"):
        df["raw_" + column] = first.map(by_handle[column])
    heights = by_handle["text_height"]
    texts = [dict(t, height=heights.get(t["handle"])) for t in meta.get("texts", [])]
    keep = [c for c in df.columns if c != "outline" and not c.startswith("alternative")]
    data = {"file": name, "specialty": file_specialty(name), "unit": unit, "factor": f,
            "declared_units": doc.header.get("$INSUNITS", 0), "sheets": sheets, "candidates": df[keep],
            "view_texts": view_texts, "texts": texts, "inventory": inv, "layouts": layouts(doc),
            "seconds": round(time.time() - t0)}
    os.makedirs(out_dir, exist_ok=True)
    out = os.path.join(out_dir, os.path.splitext(name)[0] + ".pkl")
    with open(out, "wb") as fh:
        pickle.dump(data, fh)
    views = sum(len(s["views"]) for s in sheets)
    print(f"{name}: {len(inv)} entities, {len(df)} candidates, {len(sheets)} sheets, {views} views, "
          f"{data['seconds']} s -> {out}", flush=True)


TEXT_CLASSES = [
    ("FOOTING", r"ZAPATA", r"^Z ?-? ?\d", "E"), ("STRIP_FOUNDATION", r"CIMIENTO CORRIDO", r"^CC\b", "E"),
    ("FOUNDATION_BEAM", r"VIGA DE CIMENTACION", r"^VC ?-? ?\d", "E"), ("PLINTH", r"SOBRECIMIENTO", r"^SC\b", "E"),
    ("COLUMN", r"COLUMNA", r"^C ?-? ?\d", "E"), ("SHEAR_WALL", r"\bPLACA", r"^PL? ?-? ?\d", "E"),
    ("BEAM", r"\bVIGA", r"^V ?-? ?\d|^VCH|^VS ?-? ?\d", "E"), ("SLAB", r"ALIGERAD|LOSA", None, None),
    ("STAIRS", r"ESCALERA", None, None), ("RETAINING_WALL", r"MURO DE CONTENCION", r"^MC\b", "E"),
    ("WATER_TANK", r"CISTERNA|TANQUE", None, None), ("WALL", r"\bMURO|TABIQUE|LADRILLO|ALBANILERIA", None, None),
    ("DOOR", r"PUERTA", r"^P ?-? ?\d", "A"), ("WINDOW", r"VENTANA|MAMPARA", r"^V ?-? ?\d", "A"),
    ("FLOOR", r"\bNPT\b|PISO TERMINADO|CONTRAPISO|PORCELANATO|CERAMICO", None, None),
    ("RAILING", r"BARANDA|PASAMANO", None, None),
    ("BIDET", r"BIDET", None, None), ("URINAL", r"URINARIO", None, None), ("KITCHEN_SINK", r"LAVADERO", None, None),
    ("WATER_HEATER", r"TERMA|THERMA|CALENTADOR", None, None), ("VENT_PIPE", r"VENTILACION", None, None),
    ("VALVE", r"VALVULA", None, None), ("GROUNDING", r"PUESTA A TIERRA|POZO A TIERRA", None, None),
    ("DOORBELL", r"TIMBRE", None, None), ("GAS_PIPE", r"\bGAS\b", None, None),
    ("SWITCH", r"^INTERRUPTOR", r"^S(?:[23C]|'|P)?$", "IE"),
]
SCHEDULE_TITLE = re.compile(r"^\W*CUADRO")
PLAN_VIEW = re.compile(r"_PLAN$")
LAYER_SHAPES = {"WALL": r"\bMUROS?\b|ALBANIL|TABIQU", "COLUMN": r"COLUMNA", "BEAM": r"\bVIGAS?\b",
                "FOOTING": r"ZAPATA", "DOOR": r"PUERTA"}
AMBIGUOUS_LAYER = re.compile(r"^0$|PLUMA|PLUMILLA|^[\d.]+$|LAYER\d|^CAPA")


def labelled(d):
    c = d["candidates"].copy()
    flat = [(s, v) for s in d["sheets"] for v in s["views"]]
    c["sheet"] = [flat[v][0]["code"] if v >= 0 else None for v in c["view"]]
    c["view_type"] = [flat[v][1]["viewType"] if v >= 0 else "NONE" for v in c["view"]]
    c["in_plan"] = c["view_type"].str.contains(PLAN_VIEW)
    return c, flat


def describe_symbol(part):
    named = part[(part["candidate_type"] == "BLOCK") & ~part["block"].fillna("").str.match(SYSTEM_BLOCK)]
    if len(named):
        return named["block"].mode().iloc[0], "bloque"
    styled = part[~part["raw_linetype"].fillna("").str.upper().isin(PLAIN_LINETYPES)]
    if len(styled) and part["candidate_type"].isin(["LINE", "OPEN_POLYLINE", "LINE_PAIR"]).all():
        return styled["raw_linetype"].mode().iloc[0], "tipo de línea"
    hatches = part[part["candidate_type"] == "HATCH"]
    if len(hatches) and (hatches["area"] > 0.01).any():
        return f"{hatches['raw_pattern'].fillna('en bloque').mode().iloc[0]} ({hatches['layer'].mode().iloc[0]})", \
            "achurado"
    kinds = Counter(part["candidate_type"]).most_common(2)
    return f"{len(part)} trazos ({', '.join(k for k, _ in kinds)}; {part['layer'].mode().iloc[0]})", "dibujo suelto"


def legends(d, c):
    rows = []
    for title, x, column in legend_columns(d["texts"]):
        h = float(np.median([t.get("height") or 0.1 for t in column]))
        used = set()
        for hi, lo, idx in symbol_rows(c, x, column):
            part = c.loc[idx]
            mine = [t for t in column if lo - 1.5 * h <= t["y"] <= hi + 0.5 * h and id(t) not in used]
            if not mine:
                continue
            used.update(id(t) for t in mine)
            text = " ".join(re.sub(r"\s+", " ", t["text"]).strip() for t in mine)
            symbol, kind = describe_symbol(part)
            classes = [meaning_class(t["text"]) for t in mine]
            meaning = next((m for m in classes if m not in (None, "-")), "-" if "-" in classes else None)
            rows.append({"leyenda": title, "descripcion": text[:90], "clase": meaning,
                         "simbolo": symbol, "tipo_simbolo": kind})
        for t in column:
            if id(t) not in used and meaning_class(t["text"]):
                rows.append({"leyenda": title, "descripcion": re.sub(r"\s+", " ", t["text"]).strip()[:90],
                             "clase": meaning_class(t["text"]), "simbolo": None, "tipo_simbolo": "sin símbolo"})
    return pd.DataFrame(rows).drop_duplicates(["leyenda", "descripcion", "simbolo"]) if rows else pd.DataFrame()


def schedules(d, flat):
    out = []
    seen = set()
    for (sheet, view), texts in zip(flat, d["view_texts"]):
        title = view["title"] or ""
        if not SCHEDULE_TITLE.search(normalize(title)) or title in seen or not texts:
            continue
        seen.add(title)
        h = float(np.median([t.get("height") or 0.1 for t in texts]))
        lines = []
        for t in sorted(texts, key=lambda t: -t["y"]):
            if lines and abs(lines[-1][0] - t["y"]) <= 0.6 * h:
                lines[-1][1].append(t)
            else:
                lines.append([t["y"], [t]])
        for k, (_, row) in enumerate(lines):
            out.append({"lamina": sheet["code"], "cuadro": title, "fila": k + 1,
                        "textos": " | ".join(re.sub(r"\s+", " ", t["text"]).strip()
                                             for t in sorted(row, key=lambda t: t["x"]))})
    return pd.DataFrame(out)


def shape_measures(c):
    out = []
    plan = c[c["in_plan"]]
    for element, rx in LAYER_SHAPES.items():
        part = plan[plan["layer"].map(lambda layer: bool(re.search(rx, normalize(layer))))]
        if element in ("WALL", "BEAM"):
            values = part.loc[part["candidate_type"] == "LINE_PAIR", "pair_gap"]
            values = values[(values >= 0.05) & (values <= 0.6)].round(2)
            measure = "espesor (m)"
        elif element == "DOOR":
            values = part.loc[part["candidate_type"] == "ARC", "radius"]
            values = values[(values >= 0.5) & (values <= 1.6)].round(2)
            measure = "radio del abatimiento = ancho de hoja (m)"
        else:
            shapes = part[part["candidate_type"].isin(["CLOSED_POLYLINE", "HATCH"])]
            shapes = shapes[(shapes["width"] >= 0.1) & (shapes["length"] <= 4.0)]
            values = pd.Series([f"{min(w, l):.2f} x {max(w, l):.2f}" for w, l in zip(shapes["width"], shapes["length"])],
                               dtype=object)
            measure = "sección (m)"
        for value, n in Counter(values).most_common(8):
            out.append({"elemento": element, "medida": measure, "valor": value, "veces": n})
    return pd.DataFrame(out)


def text_classes(d, c, flat):
    in_plan_view = {k for k, (_, v) in enumerate(flat) if PLAN_VIEW.search(v["viewType"])}
    plan_texts = [t for k, texts in enumerate(d["view_texts"]) if k in in_plan_view for t in texts]
    plan_ids = {id(t) for t in plan_texts}
    prefix = [re.match(r"[A-Z]*", s["code"] or "").group(0) for s, _ in flat]
    rows = []
    for element, words, codes, where in TEXT_CLASSES:
        hits = [t for k, texts in enumerate(d["view_texts"]) for t in texts
                if re.search(words, normalize(t["text"]).strip())
                or (codes and prefix[k] == where and re.search(codes, normalize(t["text"]).strip()))]
        rows.append({"clase": element, "en_plantas": sum(id(t) in plan_ids for t in hits),
                     "en_otras_vistas": sum(id(t) not in plan_ids for t in hits),
                     "ejemplo": hits[0]["text"][:50] if hits else ""})
    return pd.DataFrame(rows)


def sheet_table(d):
    rows = []
    for s in d["sheets"]:
        prefix = re.match(r"[A-Z]+", s["code"] or "")
        titled = [v for v in s["views"] if v["title"]]
        rows.append({"lamina": s["code"], "prefijo": prefix.group(0) if prefix else None,
                     "especialidad_detectada": s["discipline"], "nombre_en_rotulo": s["name"],
                     "vistas": len(s["views"]), "con_titulo": len(titled),
                     "plantas_con_titulo": sum(1 for v in titled if PLAN_VIEW.search(v["viewType"])),
                     "escalas": ", ".join(sorted({v["scale"] for v in s["views"] if v["scale"]}))})
    return pd.DataFrame(rows)


def md_table(df, limit=None):
    if df is None or df.empty:
        return "_(sin datos)_\n"
    df = df.head(limit) if limit else df
    cells = [[str(x) if x is not None and x == x else "" for x in row] for row in df.itertuples(index=False)]
    return ("| " + " | ".join(df.columns) + " |\n|" + "---|" * len(df.columns) + "\n"
            + "".join("| " + " | ".join(c.replace("|", "/") for c in row) + " |\n" for row in cells))


def report(paths, labels, out):
    label_table = pd.read_excel(labels, sheet_name="capas")
    label_of = {(r.archivo, r.capa, r.tipo): r.clase for r in label_table.itertuples() if isinstance(r.clase, str)}
    from training.real_drawings import KINDS
    sheets_x, legends_x, schedules_x, shapes_x, texts_x, blocks_x, layers_x, linetypes_x = [], [], [], [], [], [], [], []
    drawings = []
    for n, path in enumerate(sorted(paths), 1):
        with open(path, "rb") as fh:
            d = pickle.load(fh)
        plano = f"Plano {n} ({d['specialty']})"
        c, flat = labelled(d)
        c["label"] = [label_of.get((d["file"], layer, KINDS[t])) for layer, t in zip(c["layer"], c["candidate_type"])]
        inv = d["inventory"]
        drawings.append({"plano": plano, "unidad": d["unit"], "INSUNITS": d["declared_units"],
                         "entidades": len(inv), "bloques_insertados": int((inv["type"] == "INSERT").sum()),
                         "candidatos": len(c), "en_plantas": int(c["in_plan"].sum()),
                         "sin_vista": int((c["view"] < 0).sum()),
                         "capa_ambigua_%": round(100 * c["layer"].map(lambda x: bool(AMBIGUOUS_LAYER.search(
                             normalize(x)))).mean(), 1),
                         "etiqueta_por_capa_%": round(100 * c["label"].notna().mean(), 1),
                         "laminas": len(d["sheets"]), "vistas": len(flat),
                         "presentaciones_con_dibujo": sum(1 for lay in d["layouts"] if lay["entities"] > 2)})
        for frame, sink in ((sheet_table(d), sheets_x), (legends(d, c), legends_x), (schedules(d, flat), schedules_x),
                            (shape_measures(c), shapes_x), (text_classes(d, c, flat), texts_x)):
            if not frame.empty:
                frame.insert(0, "plano", plano)
                sink.append(frame)
        blocks = c[c["candidate_type"] == "BLOCK"]
        for (name, in_plan), part in blocks.groupby(["block", "in_plan"]):
            blocks_x.append({"plano": plano, "bloque": name, "en_planta": bool(in_plan), "veces": len(part),
                             "capa": part["layer"].mode()[0], "tamano_m": f"{part['length'].median():.2f}"})
        lines = c[c["in_plan"] & c["candidate_type"].isin(["LINE", "OPEN_POLYLINE", "LINE_PAIR", "ARC"])]
        for linetype, part in lines.groupby(lines["raw_linetype"].fillna("")):
            linetypes_x.append({"plano": plano, "tipo_de_linea": linetype, "metros_en_plantas": part["length"].sum()})
        for (layer, label), part in c.groupby([c["layer"], c["label"].fillna("(sin etiqueta)")]):
            layers_x.append({"plano": plano, "capa": layer, "etiqueta": label, "candidatos": len(part),
                             "en_plantas": int(part["in_plan"].sum())})
    frames = {"planos": pd.DataFrame(drawings), "laminas": pd.concat(sheets_x), "leyendas": pd.concat(legends_x),
              "cuadros": pd.concat(schedules_x), "medidas": pd.concat(shapes_x), "clases_en_textos": pd.concat(texts_x),
              "bloques": pd.DataFrame(blocks_x), "capas": pd.DataFrame(layers_x)}
    legend_blocks = frames["leyendas"][frames["leyendas"]["tipo_simbolo"] == "bloque"].dropna(subset=["clase"])
    meaning = legend_blocks.groupby("simbolo")["clase"].agg(lambda s: s.mode().iloc[0]).to_dict()
    b = frames["bloques"]
    b["clase_por_leyenda"] = b["bloque"].map(meaning)
    frames["bloques"] = b.sort_values(["plano", "veces"], ascending=[True, False])
    counted = b[b["en_planta"] & b["clase_por_leyenda"].notna()]
    frames["simbolos_en_plantas"] = (counted.groupby(["clase_por_leyenda", "plano"])["veces"].sum()
                                     .unstack(fill_value=0).reset_index())
    legend_lines = frames["leyendas"][frames["leyendas"]["tipo_simbolo"] == "tipo de línea"]
    line_meaning = (legend_lines.dropna(subset=["clase"]).groupby("simbolo")["clase"]
                    .agg(lambda s: s.mode().iloc[0]).to_dict())
    lt = pd.DataFrame(linetypes_x)
    lt["clase_por_leyenda"] = lt["tipo_de_linea"].map(line_meaning)
    frames["lineas_en_plantas"] = (lt.dropna(subset=["clase_por_leyenda"])
                                   .pivot_table(index=["clase_por_leyenda", "tipo_de_linea"], columns="plano",
                                                values="metros_en_plantas", aggfunc="sum", fill_value=0)
                                   .round(0).reset_index())
    os.makedirs(out, exist_ok=True)
    with pd.ExcelWriter(os.path.join(out, "etapa_a.xlsx"), engine="openpyxl") as writer:
        for name, frame in frames.items():
            frame.to_excel(writer, sheet_name=name, index=False)
    text_presence = (frames["clases_en_textos"].assign(total=lambda f: f["en_plantas"] + f["en_otras_vistas"])
                     .pivot_table(index="clase", columns="plano", values="total", aggfunc="sum", fill_value=0)
                     .reset_index())
    legend_summary = (frames["leyendas"].groupby(["clase", "tipo_simbolo"]).size().unstack(fill_value=0).reset_index()
                      if len(frames["leyendas"]) else pd.DataFrame())
    with open(os.path.join(out, "informe_etapa_a.md"), "w", encoding="utf-8") as fh:
        fh.write("# Etapa A: análisis de los planos reales (datos)\n\n")
        fh.write("Generado por `training/real_analysis.py report`. Todas las filas están en `etapa_a.xlsx`.\n\n")
        for title, frame, limit in (("Planos", frames["planos"], None), ("Láminas", frames["laminas"], None),
                                    ("Símbolos de las leyendas por clase y forma de dibujo", legend_summary, None),
                                    ("Filas de leyenda", frames["leyendas"], 150),
                                    ("Símbolos de leyenda contados en las plantas (bloques)",
                                     frames["simbolos_en_plantas"], None),
                                    ("Tipos de línea de leyenda en las plantas (metros)", frames["lineas_en_plantas"],
                                     None),
                                    ("Clases nombradas en los textos (plantas + otras vistas)", text_presence, None),
                                    ("Medidas por capa en las plantas", frames["medidas"], 120),
                                    ("Cuadros (primeras filas)", frames["cuadros"], 120)):
            fh.write(f"## {title}\n\n{md_table(frame, limit)}\n")
    print(f"report -> {out}")


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="step", required=True)
    a = sub.add_parser("collect")
    a.add_argument("path")
    a.add_argument("--out", required=True)
    b = sub.add_parser("report")
    b.add_argument("paths", nargs="+")
    b.add_argument("--labels", required=True)
    b.add_argument("--out", required=True)
    args = parser.parse_args()
    if args.step == "collect":
        collect(args.path, args.out)
    else:
        report(args.paths, args.labels, args.out)


if __name__ == "__main__":
    main()
