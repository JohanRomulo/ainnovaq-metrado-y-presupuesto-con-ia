source /opt/train/infra/aws/train/common.sh
image
for f in planos_reales/dxf/*PROYECTO_C*.dxf planos_reales/dxf/*PROYECTO_E*.dxf planos_reales/dxf/*PROYECTO_D*.dxf; do
  say "$(basename "$f")"
  py -m training.measure_unknowns "../$f" 2>&1 | grep -E "^(antes|después)|Error|Traceback" || say "failed"
done
say "STAGE unknowns DONE"
