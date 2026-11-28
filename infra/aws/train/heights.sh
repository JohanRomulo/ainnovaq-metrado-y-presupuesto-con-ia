source /opt/train/infra/aws/train/common.sh
image
for f in planos_reales/dxf/*.dxf; do
  say "$(basename "$f")"
  py -m training.measure_heights "../$f" 2>&1 | grep -vE "^(INFO|DEBUG)" | tail -40 || say "failed"
done
say "STAGE heights DONE"
