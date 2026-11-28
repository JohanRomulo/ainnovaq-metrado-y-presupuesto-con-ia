import argparse
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

TEXT_ENTITIES = {"TEXT", "MTEXT", "ATTRIB", "ATTDEF"}

FORMAT = re.compile(r"\\[ACcFfHhQqTtWwp][^;]*;|\\S[^;]*;|\\[LlOoKkPNn~]|[{}]")


def texts(path):
    kind = None
    parts = []
    with open(path, "rb") as f:
        while True:
            code = f.readline()
            value = f.readline()
            if not value:
                break
            code = code.strip()
            value = value.rstrip(b"\r\n")
            if code == b"0":
                if kind and parts:
                    yield kind, clean("".join(parts))
                name = value.strip().decode("ascii", "replace")
                kind = name if name in TEXT_ENTITIES else None
                parts = []
            elif kind and code in (b"1", b"3"):
                parts.append(decode(value))
    if kind and parts:
        yield kind, clean("".join(parts))


def decode(raw):
    for encoding in ("utf-8", "cp1252"):
        try:
            return raw.decode(encoding)
        except UnicodeDecodeError:
            continue
    return raw.decode("latin-1")


def clean(text):
    text = FORMAT.sub(" ", text)
    text = re.sub(r"%%[cC]", "Ø", text)
    text = re.sub(r"%%[pP]", "±", text)
    text = re.sub(r"%%[dD]", "°", text)
    text = text.replace("\\U+00B1", "±").replace("\\U+00B0", "°")
    return re.sub(r"\s+", " ", text).strip()


LEVEL = re.compile(r"\b(N\.?\s?P\.?\s?T\.?|N\.?\s?F\.?\s?P\.?|N\.?\s?T\.?\s?T\.?|N\.?\s?T\.?\s?N\.?|NIVEL|NV\.?)\s*[:=]?\s*"
                   r"([+\-±]?\s?\d+[.,]\d{1,3})", re.I)
BARE_LEVEL = re.compile(r"^\s*([+\-±]\s?\d+[.,]\d{2,3})\s*$")
HEIGHT = re.compile(r"\b(h|H|ALT\.?|ALTURA)\s*[=:]\s*(\d+[.,]\d{1,3})")
CENTIMETRES = re.compile(r"^\s*([+\-±]?\s?\d{3,4})\s*$")

ROOF = {
    "cobertura liviana": re.compile(r"CALAMINA|TEJA|POLICARBONATO|ETERNIT|FIBROCEMENTO|THERMOTECHO|ALUZINC|ZINC|"
                                    r"COBERTURA|TECHO LIVIANO|TERMOACUSTIC", re.I),
    "losa / aligerado": re.compile(r"ALIGERAD|LOSA MACIZA|LOSA DE TECHO|LOSA ALIG", re.I),
    "ladrillo pastelero": re.compile(r"PASTELERO", re.I),
    "parapeto": re.compile(r"PARAPETO", re.I),
    "canaleta / bajada": re.compile(r"CANALETA|BAJADA PLUVIAL|MONTANTE PLUVIAL|DRENAJE PLUVIAL|SUMIDERO", re.I),
    "pendiente": re.compile(r"PENDIENTE|PEND\.?\s*\d|\d+\s*%", re.I),
    "techo / azotea": re.compile(r"PLANTA DE TECHOS?|PLANO DE TECHOS?|AZOTEA|TECHO", re.I),
    "impermeabilización": re.compile(r"IMPERMEABILI|MANTO ASF", re.I),
}

TITLE = re.compile(r"^(PLANTA|PLANO|INSTALACI|RED|DISTRIBUCI)", re.I)
FLOOR = re.compile(r"(\d+)\s*(?:°|º|ER|RO|DO|TO|VO|NO|MO)?\s*(?:PISO|NIVEL)|PRIMER|SEGUND|TERCER|CUART|AZOTEA|"
                   r"SOTANO|SÓTANO|TECHO|TIPICA|TÍPICA", re.I)
SYSTEMS = {
    "alumbrado": re.compile(r"ALUMBRADO|ILUMINACI", re.I),
    "tomacorrientes": re.compile(r"TOMACORRIENTE|FUERZA", re.I),
    "comunicaciones": re.compile(r"COMUNICACI|DATA|TELEF|CABLE|INTERCOM|TV\b", re.I),
    "eléctricas (todo)": re.compile(r"ELECTRIC|ELÉCTRIC|IIEE|I\.E\.", re.I),
    "agua fría / caliente": re.compile(r"AGUA FR|AGUA CAL|AGUA\b|RED DE AGUA|I\.S\.? AGUA", re.I),
    "desagüe / ventilación": re.compile(r"DESAG|VENTILACI|DRENAJE", re.I),
    "gas": re.compile(r"\bGAS\b|GLP", re.I),
}


def analyse(path):
    found = list(texts(path))
    levels, bare, heights, cm = Counter(), Counter(), Counter(), 0
    roof = defaultdict(Counter)
    titles = Counter()
    for _, t in found:
        for m in LEVEL.finditer(t):
            levels[re.sub(r"[.\s]", "", m.group(1).upper())] += 1
        if BARE_LEVEL.match(t):
            bare[t.replace(" ", "")] += 1
        for m in HEIGHT.finditer(t):
            heights[m.group(0)] += 1
        if CENTIMETRES.match(t):
            cm += 1
        for k, rx in ROOF.items():
            if rx.search(t) and len(t) < 120:
                roof[k][t] += 1
        if TITLE.match(t) and len(t) < 90:
            titles[t.upper()] += 1
    by_floor = defaultdict(set)
    for title in titles:
        systems = [k for k, rx in SYSTEMS.items() if rx.search(title)]
        if not systems:
            continue
        floor = FLOOR.search(title)
        by_floor[floor.group(0).upper() if floor else "?"].update(systems)
    return {"texts": len(found), "levels": levels, "bare": bare, "heights": heights, "centimetres": cm,
            "roof": roof, "titles": titles, "systems_by_floor": by_floor}


def report(results):
    out = ["# Textos de los 14 planos reales (parte 6 de docs/OBSERVACIONES_PRUEBA.md)", "",
           "Generado por `python -m training.drawing_texts`. Cuenta los textos del espacio modelo y de los bloques.", ""]
    out += ["## O8 · Marcas de nivel y alturas en los cortes", "",
            "| Plano | Textos | NPT / NFP / NTT… | «+2.80» sueltos | «h = …» | Cifras de 3–4 dígitos (cm) |",
            "|---|---|---|---|---|---|"]
    for name, r in results:
        marks = ", ".join(f"{k} {v}" for k, v in r["levels"].most_common(5)) or "—"
        out.append(f"| {name} | {r['texts']} | {marks} | {sum(r['bare'].values())} | {sum(r['heights'].values())} "
                   f"| {r['centimetres']} |")
    out += ["", "## O3 · Cómo se escribe el techo", "",
            "| Plano | " + " | ".join(ROOF) + " |", "|---|" + "---|" * len(ROOF)]
    for name, r in results:
        out.append(f"| {name} | " + " | ".join(str(sum(r["roof"][k].values())) for k in ROOF) + " |")
    out += ["", "Ejemplos (los más repetidos de cada plano):", ""]
    for name, r in results:
        examples = [t for k in ("cobertura liviana", "losa / aligerado", "ladrillo pastelero", "parapeto",
                                "canaleta / bajada", "impermeabilización") for t, _ in r["roof"][k].most_common(2)]
        if examples:
            out.append(f"- **{name}:** " + " · ".join(f"«{t}»" for t in examples[:8]))
    out += ["", "## O5 · Planos de instalaciones por piso", "",
            "Qué sistemas nombran los títulos de cada piso. Si un piso tiene un título por sistema, las instalaciones "
            "van en plantas separadas.", ""]
    for name, r in results:
        if not r["systems_by_floor"]:
            continue
        out.append(f"- **{name}:** " + "; ".join(f"{floor}: {', '.join(sorted(s))}"
                                                  for floor, s in sorted(r["systems_by_floor"].items())))
    out += ["", "Títulos de instalaciones leídos:", ""]
    for name, r in results:
        names = [t for t in r["titles"] if any(rx.search(t) for rx in SYSTEMS.values())]
        if names:
            out.append(f"- **{name}:** " + " · ".join(f"«{t}»" for t in sorted(names)[:14]))
    return "\n".join(out) + "\n"


def main(argv=None):
    p = argparse.ArgumentParser()
    p.add_argument("dxf", nargs="+")
    p.add_argument("--out", required=True)
    a = p.parse_args(argv)
    results = []
    for f in a.dxf:
        print("reading", Path(f).name, file=sys.stderr)
        results.append((Path(f).stem, analyse(f)))
    Path(a.out).write_text(report(results), encoding="utf-8")


if __name__ == "__main__":
    main()
