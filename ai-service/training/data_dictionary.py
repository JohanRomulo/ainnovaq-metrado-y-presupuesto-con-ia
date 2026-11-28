import os
import sys

import pandas as pd

from core.features import NOT_FEATURES, model_columns

DESCRIPTIONS = {
    "candidate_type": "Cómo está dibujado el candidato: bloque, polilínea cerrada o abierta, achurado, par de líneas paralelas, línea, arco, círculo o elipse. Entra al modelo como columnas 0/1 (type_*)",
    "entity_count": "Cantidad de entidades del DXF que forman el candidato",
    "layer": "Nombre de la capa (texto). No entra al modelo: lo que importa de él va en layer_hint_* y layer_disc_*",
    "block": "Nombre del bloque (texto). No entra al modelo: lo que importa de él va en block_hint_*",
    "cx": "Centro X en metros. No entra al modelo: la posición absoluta depende de dónde se dibujó",
    "cy": "Centro Y en metros. No entra al modelo, por la misma razón",
    "length": "Lado mayor de la caja orientada mínima, en metros",
    "width": "Lado menor de la caja orientada mínima, en metros",
    "angle": "Orientación en grados. No entra al modelo: un muro es muro en cualquier dirección",
    "area": "Área en m² (polígonos, achurados, círculos y bloques)",
    "perimeter": "Perímetro o longitud recorrida, en metros",
    "vertex_count": "Cantidad de vértices",
    "closed": "1 si la figura es cerrada",
    "has_curves": "1 si tiene arcos o curvas",
    "linetype_class": "Tipo de línea: 0 continua, 1 discontinua u oculta, 2 de eje, 3 otra",
    "color": "Color ACI de la entidad o de su capa",
    "is_gray": "1 si el color es gris (lo usual para el fondo de otras especialidades)",
    "lineweight": "Grosor de línea en centésimas de mm",
    "solid_fill": "1 si tiene relleno sólido",
    "pattern_fill": "1 si tiene achurado con patrón",
    "pair_overlap": "Solo pares de líneas: largo en que las dos líneas se superponen, en metros",
    "pair_gap": "Solo pares de líneas: separación entre las dos líneas (el espesor del muro o viga), en metros",
    "pair_linetype_class": "Solo pares de líneas: tipo de línea de la segunda línea",
    "radius": "Solo arcos y círculos: radio en metros",
    "arc_span": "Solo arcos y círculos: ángulo abarcado en grados",
    "segment_count": "Solo polilíneas abiertas: cantidad de tramos",
    "blk_lines": "Solo bloques: cantidad de líneas en su definición (incluye bloques anidados)",
    "blk_arcs": "Solo bloques: cantidad de arcos",
    "blk_circles": "Solo bloques: cantidad de círculos",
    "blk_polylines": "Solo bloques: cantidad de polilíneas",
    "blk_hatches": "Solo bloques: cantidad de achurados",
    "blk_texts": "Solo bloques: cantidad de textos",
    "blk_ellipses": "Solo bloques: cantidad de elipses",
    "blk_inserts": "Solo bloques: cantidad de bloques anidados",
    "blk_quarter_arcs": "Solo bloques: arcos de cerca de 90° (el barrido de una puerta)",
    "blk_non_uniform_scale": "Solo bloques: 1 si está insertado con escala distinta en X e Y",
    "blk_mirrored": "Solo bloques: 1 si está insertado en espejo",
    "hatch_pattern_grid": "Solo achurados: 1 si el patrón es de cuadrícula (usual en pisos)",
    "hatch_pattern_lines": "Solo achurados: 1 si el patrón es de líneas (cortes, albañilería)",
    "hatch_pattern_material": "Solo achurados: 1 si el patrón es de material (concreto, tierra, ladrillo)",
    "aspect_ratio": "Largo / ancho",
    "log_length": "Logaritmo del largo (las medidas van de centímetros a decenas de metros)",
    "log_width": "Logaritmo del ancho",
    "log_area": "Logaritmo del área",
    "wall_thickness": "Espesor probable: la separación del par de líneas o el ancho",
    "layer_is_zero": "1 si está en la capa 0",
    "region": "Número de grupo de candidatos cercanos (lámina o dibujo). No entra al modelo: es un identificador",
    "dist_to_wall": "Distancia al muro probable más cercano, en metros (máximo 20)",
    "dist_outside_building": "Distancia fuera del contorno del edificio, en metros (0 si está dentro)",
    "rel_pos_x": "Posición relativa dentro del edificio (0 a 1). No entra al modelo",
    "rel_pos_y": "Posición relativa dentro del edificio (0 a 1). No entra al modelo",
    "neighbors_1m": "Candidatos a menos de 1 m",
    "neighbors_3m": "Candidatos a menos de 3 m",
    "log_repetitions": "Cuántas veces se repite la misma forma en la lámina (símbolos repetidos)",
    "label": "ETIQUETA: la clase real del elemento (lo que el modelo aprende a predecir)",
    "label_is_pure": "1 si todas las entidades del candidato tienen la misma clase; 0 si se mezclan (peso menor al entrenar)",
    "view_index": "Número de la vista a la que pertenece. No entra al modelo de elementos",
    "view_type": "Tipo real de la vista (planta, corte, detalle...). Es la etiqueta del modelo de tipo de vista, no un rasgo",
    "file_kind": "Tipo de archivo generado: una lámina, varias plantas o proyecto con láminas",
    "drawing": "Nombre del plano generado. Sirve para separar entrenamiento y prueba por plano",
    "seed": "Semilla con la que se generó el plano (permite regenerarlo igual)",
    "sheet_kind": "Especialidad de la lámina generada (o MULTI / SHEET_SET)",
    "layer_style": "Estilo de nombres de capa con que se generó (descriptivo, AIA, por especialidad, sin sentido, todo en 0...)",
    "scale": "Factor de escala aplicado al dibujo (solo en las pruebas de robustez)",
    "test_set": "Conjunto de prueba extra al que pertenece la fila",
}
PREFIX_DESCRIPTIONS = {
    "layer_hint_": "1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase {}",
    "block_hint_": "1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase {}",
    "layer_disc_": "1 si el nombre de la capa indica la especialidad {}",
    "txt_": "Cantidad de textos cercanos (hasta 5) del tipo «{}»",
    "sheet_frac_": "Fracción de los candidatos de su lámina o dibujo que son «{}»",
    "sheet_": "1 si los textos de su lámina o dibujo mencionan «{}»",
}


def describe(column):
    if column in DESCRIPTIONS:
        return DESCRIPTIONS[column]
    for prefix, text in PREFIX_DESCRIPTIONS.items():
        if column.startswith(prefix):
            return text.format(column[len(prefix):])
    return ""


def role(column, features):
    if column == "label":
        return "etiqueta"
    if column == "label_is_pure":
        return "peso"
    if column == "candidate_type":
        return "rasgo (codificado 0/1)"
    if column in features:
        return "rasgo"
    if column in NOT_FEATURES:
        return "descartado / identificador"
    return "metadato"


def dictionary(df):
    features = set(model_columns(df))
    rows = []
    for c in df.columns:
        s = df[c]
        numeric = pd.api.types.is_numeric_dtype(s)
        rows.append({"columna": c, "rol": role(c, features), "tipo": "número" if numeric else "texto",
                     "nulos_%": round(100 * s.isna().mean(), 1),
                     "mínimo": round(float(s.min()), 3) if numeric and s.notna().any() else "",
                     "máximo": round(float(s.max()), 3) if numeric and s.notna().any() else "",
                     "descripción": describe(c)})
    return pd.DataFrame(rows)


def write(data_dir):
    elements = pd.read_parquet(os.path.join(data_dir, "elements_v2.parquet"))
    d = dictionary(elements)
    lines = ["# Diccionario de datos del dataset v2", "",
             f"`elements_v2.parquet`: {len(elements):,} filas (candidatos) de {elements['drawing'].nunique():,} "
             f"planos sintéticos, {len(elements.columns)} columnas. Generado con `python -m training.build_dataset`.",
             "", "**Roles:** *rasgo* entra al modelo; *etiqueta* es lo que se predice; *peso* ajusta la importancia "
             "de la fila al entrenar; *descartado / identificador* no entra al modelo (y el cuaderno 00 explica por "
             "qué). Los nulos significan «no aplica» (por ejemplo, el radio de algo que no es un arco).", "",
             "| Columna | Rol | Tipo | Nulos % | Mínimo | Máximo | Descripción |", "|---|---|---|---|---|---|---|"]
    for r in d.itertuples(index=False):
        lines.append(f"| `{r[0]}` | {r[1]} | {r[2]} | {r[3]} | {r[4]} | {r[5]} | {r[6]} |")
    views_path = os.path.join(data_dir, "views_v2.parquet")
    if os.path.exists(views_path):
        views = pd.read_parquet(views_path)
        lines += ["", "## `views_v2.parquet`", "",
                  f"{len(views):,} vistas. Una fila por vista con los rasgos de `core/view_features.py` "
                  "(tamaño, tipos de candidato, líneas horizontales y verticales, achurados, pistas de capa y "
                  "palabras clave de sus textos) y su tipo real (`view_type`), la etiqueta del cuaderno 08.", ""]
    with open(os.path.join(data_dir, "data_dictionary.md"), "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    sample = elements.sample(frac=1, random_state=0).groupby("label").head(60).sort_values("label")
    with pd.ExcelWriter(os.path.join(data_dir, "sample_v2.xlsx"), engine="openpyxl") as w:
        sample.to_excel(w, sheet_name="muestra", index=False)
        d.to_excel(w, sheet_name="diccionario", index=False)
        elements["label"].value_counts().rename_axis("clase").reset_index(name="filas").to_excel(
            w, sheet_name="clases", index=False)
    print(f"{len(d)} columns described; sample of {len(sample)} rows")


if __name__ == "__main__":
    write(sys.argv[1] if len(sys.argv) > 1 else "data")
