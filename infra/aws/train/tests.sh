source /opt/train/infra/aws/train/common.sh
image
docker run --rm -v /opt/train:/work -w /work/ai-service -e AINNOVAQ_THREADS=2 -e OMP_NUM_THREADS=2 "$IMAGE" \
  sh -c "pip install -q -r requirements-dev.txt && python -m pytest -q -p no:cacheprovider 2>&1 | tail -25"
say "STAGE tests DONE"
