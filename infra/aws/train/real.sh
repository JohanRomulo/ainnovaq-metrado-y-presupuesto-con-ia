source /opt/train/infra/aws/train/common.sh
R=planos_reales
image
say "image ready"

new=()
for dwg in "$R"/nuevos_dxf/*.dwg; do
  base="$(basename "$dwg" .dwg)"
  case "$base" in *[Ll][Ii][Zz][Aa][Rr][Rr][Aa][Gg][Aa]*) say "skip copy: $base"; continue ;; esac
  name="$(echo "$base" | sed -E 's/ \(1\)$//')"
  raw="/tmp/$name.raw.dxf"
  out="$R/dxf/$name.dxf"
  if [ ! -f "$out" ]; then
    say "dwg2dxf: $name"
    if ! dwg2dxf -y -o "$raw" "$dwg" > "/tmp/$name.dwg2dxf.log" 2>&1; then
      tail -3 "/tmp/$name.dwg2dxf.log"
      [ -s "$raw" ] || { say "FAILED: $name"; continue; }
    fi
    cp "$raw" "$R/dxf/$name.raw.dxf"
    py -m training.real_drawings repair "../$R/dxf/$name.raw.dxf" "../$out"
    rm -f "$R/dxf/$name.raw.dxf" "$raw"
  fi
  if py -c "import sys; from app.pipeline.drawing_file import read_document; d = read_document(sys.argv[1]); print(len(d.modelspace()), 'entities')" "../$out"; then
    new+=("$out")
  else
    say "UNREADABLE: $name"
  fi
done
say "${#new[@]} new drawings readable"

for out in "${new[@]}"; do
  name="$(basename "$out" .dxf)"
  say "symbols: $name"
  py -m training.symbol_library collect "../$out" "../$R/simbolos" 1 || say "symbols failed: $name"
  say "analysis: $name"
  py -m training.real_analysis collect "../$out" --out "../$R/analisis" || say "analysis failed: $name"
  say "labels: $name"
  py -m training.real_drawings dataset_v4 "../$out" --out-dir "../$R/dataset/v4" || say "labels failed: $name"
done

say "library of symbols"
py -m training.symbol_library merge "../$R/simbolos" "../$R/simbolos/simbolos.json"
say "report"
pickles=()
for p in "$R"/analisis/*.pkl; do pickles+=("../$p"); done
py -m training.real_analysis report "${pickles[@]}" --labels "../$R/etiquetas_por_capa.xlsx" \
  --out "../$R/analisis" || say "report failed"
say "STAGE real DONE"
