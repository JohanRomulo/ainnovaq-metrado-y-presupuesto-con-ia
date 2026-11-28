source /opt/train/infra/aws/train/common.sh
HELD="${HELD:-proyecto_e}"
image
SYMBOLS="-e AINNOVAQ_SYMBOLS=../planos_reales/simbolos/simbolos.json"
if [ ! -f "ai-service/data/v5_sin_$HELD/elements_v4_STRUCTURES.parquet" ]; then
  say "synthetic without $HELD"
  EXTRA_ENV="$SYMBOLS -e AINNOVAQ_SYMBOLS_EXCLUDE=$HELD" py -m training.build_dataset "data/v5_sin_$HELD" --v4 --processes 2
fi
if [ ! -f ai-service/data/v5/elements_v4_STRUCTURES.parquet ]; then
  say "synthetic with every symbol"
  EXTRA_ENV="$SYMBOLS" py -m training.build_dataset data/v5 --v4 --processes 2
fi
say "notebook 11"
py -m training.build_notebooks
EXTRA_ENV="-e AINNOVAQ_HELD_OUT=$HELD" py -m training.run_notebooks 11_modelo_v5
py -c "import json; m = json.load(open('models/v5/metrics.json')); print(json.dumps({k: m[k] for k in ('passes', 'held_out', 'thresholds')}, indent=1)); [print(r) for r in m['comparison_with_v4']]"
say "STAGE model DONE"
