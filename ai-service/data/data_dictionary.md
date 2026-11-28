# Diccionario de datos del dataset v2

`elements_v2.parquet`: 612,162 filas (candidatos) de 1,500 planos sintéticos, 142 columnas. Generado con `python -m training.build_dataset`.

**Roles:** *rasgo* entra al modelo; *etiqueta* es lo que se predice; *peso* ajusta la importancia de la fila al entrenar; *descartado / identificador* no entra al modelo (y el cuaderno 00 explica por qué). Los nulos significan «no aplica» (por ejemplo, el radio de algo que no es un arco).

| Columna | Rol | Tipo | Nulos % | Mínimo | Máximo | Descripción |
|---|---|---|---|---|---|---|
| `candidate_type` | rasgo (codificado 0/1) | texto | 0.0 |  |  | Cómo está dibujado el candidato: bloque, polilínea cerrada o abierta, achurado, par de líneas paralelas, línea, arco, círculo o elipse. Entra al modelo como columnas 0/1 (type_*) |
| `entity_count` | rasgo | número | 0.0 | 1.0 | 2.0 | Cantidad de entidades del DXF que forman el candidato |
| `layer` | descartado / identificador | texto | 0.0 |  |  | Nombre de la capa (texto). No entra al modelo: lo que importa de él va en layer_hint_* y layer_disc_* |
| `block` | descartado / identificador | texto | 0.0 |  |  | Nombre del bloque (texto). No entra al modelo: lo que importa de él va en block_hint_* |
| `cx` | descartado / identificador | número | 0.0 | -73.186 | 897928.998 | Centro X en metros. No entra al modelo: la posición absoluta depende de dónde se dibujó |
| `cy` | descartado / identificador | número | 0.0 | -58.313 | 8896351.363 | Centro Y en metros. No entra al modelo, por la misma razón |
| `length` | rasgo | número | 0.0 | 0.0 | 105.125 | Lado mayor de la caja orientada mínima, en metros |
| `width` | rasgo | número | 0.0 | 0.0 | 74.25 | Lado menor de la caja orientada mínima, en metros |
| `angle` | descartado / identificador | número | 0.0 | -178.039 | 180.0 | Orientación en grados. No entra al modelo: un muro es muro en cualquier dirección |
| `area` | rasgo | número | 0.0 | 0.0 | 7805.531 | Área en m² (polígonos, achurados, círculos y bloques) |
| `perimeter` | rasgo | número | 0.0 | 0.0 | 358.75 | Perímetro o longitud recorrida, en metros |
| `vertex_count` | rasgo | número | 0.0 | 2.0 | 129.0 | Cantidad de vértices |
| `closed` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si la figura es cerrada |
| `has_curves` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si tiene arcos o curvas |
| `linetype_class` | rasgo | número | 0.0 | 0.0 | 2.0 | Tipo de línea: 0 continua, 1 discontinua u oculta, 2 de eje, 3 otra |
| `color` | rasgo | número | 0.0 | 1.0 | 256.0 | Color ACI de la entidad o de su capa |
| `is_gray` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el color es gris (lo usual para el fondo de otras especialidades) |
| `lineweight` | rasgo | número | 0.0 | 0.0 | 50.0 | Grosor de línea en centésimas de mm |
| `solid_fill` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si tiene relleno sólido |
| `pattern_fill` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si tiene achurado con patrón |
| `pair_overlap` | rasgo | número | 73.5 | 0.05 | 29.03 | Solo pares de líneas: largo en que las dos líneas se superponen, en metros |
| `pair_gap` | rasgo | número | 73.5 | 0.03 | 0.7 | Solo pares de líneas: separación entre las dos líneas (el espesor del muro o viga), en metros |
| `pair_linetype_class` | rasgo | número | 73.5 | 0.0 | 2.0 | Solo pares de líneas: tipo de línea de la segunda línea |
| `hatch_pattern_grid` | rasgo | número | 86.0 | 0.0 | 1.0 | Solo achurados: 1 si el patrón es de cuadrícula (usual en pisos) |
| `hatch_pattern_lines` | rasgo | número | 86.0 | 0.0 | 1.0 | Solo achurados: 1 si el patrón es de líneas (cortes, albañilería) |
| `hatch_pattern_material` | rasgo | número | 86.0 | 0.0 | 1.0 | Solo achurados: 1 si el patrón es de material (concreto, tierra, ladrillo) |
| `radius` | rasgo | número | 93.5 | 0.002 | 1.6 | Solo arcos y círculos: radio en metros |
| `arc_span` | rasgo | número | 93.5 | 90.0 | 360.0 | Solo arcos y círculos: ángulo abarcado en grados |
| `blk_lines` | rasgo | número | 84.2 | 0.0 | 6.0 | Solo bloques: cantidad de líneas en su definición (incluye bloques anidados) |
| `blk_arcs` | rasgo | número | 84.2 | 0.0 | 2.0 | Solo bloques: cantidad de arcos |
| `blk_circles` | rasgo | número | 84.2 | 0.0 | 5.0 | Solo bloques: cantidad de círculos |
| `blk_polylines` | rasgo | número | 84.2 | 0.0 | 5.0 | Solo bloques: cantidad de polilíneas |
| `blk_hatches` | rasgo | número | 84.2 | 0.0 | 1.0 | Solo bloques: cantidad de achurados |
| `blk_texts` | rasgo | número | 84.2 | 0.0 | 1.0 | Solo bloques: cantidad de textos |
| `blk_ellipses` | rasgo | número | 84.2 | 0.0 | 2.0 | Solo bloques: cantidad de elipses |
| `blk_inserts` | rasgo | número | 84.2 | 0.0 | 1.0 | Solo bloques: cantidad de bloques anidados |
| `blk_quarter_arcs` | rasgo | número | 84.2 | 0.0 | 2.0 | Solo bloques: arcos de cerca de 90° (el barrido de una puerta) |
| `blk_non_uniform_scale` | rasgo | número | 84.2 | 0.0 | 1.0 | Solo bloques: 1 si está insertado con escala distinta en X e Y |
| `blk_mirrored` | rasgo | número | 84.2 | 0.0 | 1.0 | Solo bloques: 1 si está insertado en espejo |
| `segment_count` | rasgo | número | 93.6 | 2.0 | 128.0 | Solo polilíneas abiertas: cantidad de tramos |
| `aspect_ratio` | rasgo | número | 0.0 | 0.012 | 34176.084 | Largo / ancho |
| `log_length` | rasgo | número | 0.0 | -4.0 | 2.022 | Logaritmo del largo (las medidas van de centímetros a decenas de metros) |
| `log_width` | rasgo | número | 0.0 | -4.0 | 1.871 | Logaritmo del ancho |
| `log_area` | rasgo | número | 0.0 | -6.0 | 3.892 | Logaritmo del área |
| `wall_thickness` | rasgo | número | 0.0 | 0.0 | 74.25 | Espesor probable: la separación del par de líneas o el ancho |
| `layer_hint_COLUMN` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase COLUMN |
| `layer_hint_SHEAR_WALL` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SHEAR_WALL |
| `layer_hint_BEAM` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase BEAM |
| `layer_hint_FOOTING` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase FOOTING |
| `layer_hint_STRIP_FOUNDATION` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase STRIP_FOUNDATION |
| `layer_hint_RETAINING_WALL` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase RETAINING_WALL |
| `layer_hint_WALL` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase WALL |
| `layer_hint_DOOR` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase DOOR |
| `layer_hint_WINDOW` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase WINDOW |
| `layer_hint_FLOOR` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase FLOOR |
| `layer_hint_OUTLET` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase OUTLET |
| `layer_hint_SWITCH` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SWITCH |
| `layer_hint_LIGHT_POINT` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase LIGHT_POINT |
| `layer_hint_PANEL_BOARD` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase PANEL_BOARD |
| `layer_hint_ELECTRICAL_CONDUIT` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase ELECTRICAL_CONDUIT |
| `layer_hint_TOILET` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase TOILET |
| `layer_hint_SINK` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SINK |
| `layer_hint_SHOWER` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SHOWER |
| `layer_hint_DRAIN_OR_CLEANOUT` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase DRAIN_OR_CLEANOUT |
| `layer_hint_COLD_WATER_PIPE` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase COLD_WATER_PIPE |
| `layer_hint_HOT_WATER_PIPE` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase HOT_WATER_PIPE |
| `layer_hint_DRAIN_PIPE` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase DRAIN_PIPE |
| `layer_hint_OTHER` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase OTHER |
| `block_hint_COLUMN` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase COLUMN |
| `block_hint_SHEAR_WALL` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SHEAR_WALL |
| `block_hint_BEAM` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase BEAM |
| `block_hint_FOOTING` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase FOOTING |
| `block_hint_STRIP_FOUNDATION` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase STRIP_FOUNDATION |
| `block_hint_RETAINING_WALL` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase RETAINING_WALL |
| `block_hint_WALL` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase WALL |
| `block_hint_DOOR` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase DOOR |
| `block_hint_WINDOW` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase WINDOW |
| `block_hint_FLOOR` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase FLOOR |
| `block_hint_OUTLET` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase OUTLET |
| `block_hint_SWITCH` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SWITCH |
| `block_hint_LIGHT_POINT` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase LIGHT_POINT |
| `block_hint_PANEL_BOARD` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase PANEL_BOARD |
| `block_hint_ELECTRICAL_CONDUIT` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase ELECTRICAL_CONDUIT |
| `block_hint_TOILET` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase TOILET |
| `block_hint_SINK` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SINK |
| `block_hint_SHOWER` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase SHOWER |
| `block_hint_DRAIN_OR_CLEANOUT` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase DRAIN_OR_CLEANOUT |
| `block_hint_COLD_WATER_PIPE` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase COLD_WATER_PIPE |
| `block_hint_HOT_WATER_PIPE` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase HOT_WATER_PIPE |
| `block_hint_DRAIN_PIPE` | rasgo | número | 0.0 | 0.0 | 0.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase DRAIN_PIPE |
| `block_hint_OTHER` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre del bloque coincide con un patrón de la tabla de capas y bloques (RF-09) para la clase OTHER |
| `layer_disc_arch` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa indica la especialidad arch |
| `layer_disc_struct` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa indica la especialidad struct |
| `layer_disc_elec` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa indica la especialidad elec |
| `layer_disc_plumb` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si el nombre de la capa indica la especialidad plumb |
| `layer_is_zero` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si está en la capa 0 |
| `region` | descartado / identificador | número | 0.0 | 0.0 | 6.0 | Número de grupo de candidatos cercanos (lámina o dibujo). No entra al modelo: es un identificador |
| `dist_to_wall` | rasgo | número | 0.0 | 0.0 | 20.0 | Distancia al muro probable más cercano, en metros (máximo 20) |
| `dist_outside_building` | rasgo | número | 0.0 | 0.0 | 50.0 | Distancia fuera del contorno del edificio, en metros (0 si está dentro) |
| `rel_pos_x` | descartado / identificador | número | 0.0 | -6.31 | 5.205 | Posición relativa dentro del edificio (0 a 1). No entra al modelo |
| `rel_pos_y` | descartado / identificador | número | 0.0 | -1.329 | 3.088 | Posición relativa dentro del edificio (0 a 1). No entra al modelo |
| `neighbors_1m` | rasgo | número | 0.0 | 0.0 | 236.0 | Candidatos a menos de 1 m |
| `neighbors_3m` | rasgo | número | 0.0 | 0.0 | 370.0 | Candidatos a menos de 3 m |
| `log_repetitions` | rasgo | número | 0.0 | 0.0 | 4.585 | Cuántas veces se repite la misma forma en la lámina (símbolos repetidos) |
| `txt_column` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «column» |
| `txt_shear_wall` | rasgo | número | 0.0 | 0.0 | 4.0 | Cantidad de textos cercanos (hasta 5) del tipo «shear_wall» |
| `txt_beam` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «beam» |
| `txt_footing` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «footing» |
| `txt_strip_foundation` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «strip_foundation» |
| `txt_retaining_wall` | rasgo | número | 0.0 | 0.0 | 2.0 | Cantidad de textos cercanos (hasta 5) del tipo «retaining_wall» |
| `txt_diameter` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «diameter» |
| `txt_hot_water` | rasgo | número | 0.0 | 0.0 | 3.0 | Cantidad de textos cercanos (hasta 5) del tipo «hot_water» |
| `txt_cold_water` | rasgo | número | 0.0 | 0.0 | 1.0 | Cantidad de textos cercanos (hasta 5) del tipo «cold_water» |
| `txt_panel_board` | rasgo | número | 0.0 | 0.0 | 2.0 | Cantidad de textos cercanos (hasta 5) del tipo «panel_board» |
| `txt_room_name` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «room_name» |
| `txt_slab` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «slab» |
| `txt_legend` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «legend» |
| `txt_floor_level` | rasgo | número | 0.0 | 0.0 | 5.0 | Cantidad de textos cercanos (hasta 5) del tipo «floor_level» |
| `sheet_arch` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «arch» |
| `sheet_formwork` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «formwork» |
| `sheet_foundation` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «foundation» |
| `sheet_elec` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «elec» |
| `sheet_plumb` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «plumb» |
| `sheet_section` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «section» |
| `sheet_elevation` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «elevation» |
| `sheet_detail` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «detail» |
| `sheet_schedule` | rasgo | número | 0.0 | 0.0 | 1.0 | 1 si los textos de su lámina o dibujo mencionan «schedule» |
| `sheet_frac_dashed` | rasgo | número | 0.0 | 0.0 | 0.593 | Fracción de los candidatos de su lámina o dibujo que son «dashed» |
| `sheet_frac_blocks` | rasgo | número | 0.0 | 0.0 | 0.507 | Fracción de los candidatos de su lámina o dibujo que son «blocks» |
| `sheet_frac_filled` | rasgo | número | 0.0 | 0.0 | 0.495 | Fracción de los candidatos de su lámina o dibujo que son «filled» |
| `sheet_frac_colored` | rasgo | número | 0.0 | 0.0 | 1.0 | Fracción de los candidatos de su lámina o dibujo que son «colored» |
| `sheet_log_count` | rasgo | número | 0.0 | 1.505 | 3.077 | 1 si los textos de su lámina o dibujo mencionan «log_count» |
| `label` | etiqueta | texto | 0.0 |  |  | ETIQUETA: la clase real del elemento (lo que el modelo aprende a predecir) |
| `label_is_pure` | peso | número | 0.0 | 0.0 | 1.0 | 1 si todas las entidades del candidato tienen la misma clase; 0 si se mezclan (peso menor al entrenar) |
| `view_index` | descartado / identificador | número | 2.3 | 0.0 | 22.0 | Número de la vista a la que pertenece. No entra al modelo de elementos |
| `view_type` | descartado / identificador | texto | 2.3 |  |  | Tipo real de la vista (planta, corte, detalle...). Es la etiqueta del modelo de tipo de vista, no un rasgo |
| `file_kind` | descartado / identificador | texto | 0.0 |  |  | Tipo de archivo generado: una lámina, varias plantas o proyecto con láminas |
| `drawing` | descartado / identificador | texto | 0.0 |  |  | Nombre del plano generado. Sirve para separar entrenamiento y prueba por plano |
| `seed` | descartado / identificador | número | 0.0 | 0.0 | 1499.0 | Semilla con la que se generó el plano (permite regenerarlo igual) |
| `sheet_kind` | descartado / identificador | texto | 0.0 |  |  | Especialidad de la lámina generada (o MULTI / SHEET_SET) |
| `layer_style` | descartado / identificador | texto | 0.0 |  |  | Estilo de nombres de capa con que se generó (descriptivo, AIA, por especialidad, sin sentido, todo en 0...) |
| `scale` | descartado / identificador | número | 0.0 | 1.0 | 1.0 | Factor de escala aplicado al dibujo (solo en las pruebas de robustez) |

## `views_v2.parquet`

6,770 vistas. Una fila por vista con los rasgos de `core/view_features.py` (tamaño, tipos de candidato, líneas horizontales y verticales, achurados, pistas de capa y palabras clave de sus textos) y su tipo real (`view_type`), la etiqueta del cuaderno 08.

