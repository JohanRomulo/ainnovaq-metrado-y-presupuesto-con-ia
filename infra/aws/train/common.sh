set -euo pipefail
cd /opt/train
IMAGE=ainnovaq-train

image() {
  if ! docker image inspect "$IMAGE" >/dev/null 2>&1; then
    docker build -q -t ainnovaq-ai-service ai-service
    printf 'FROM ainnovaq-ai-service\nUSER root\nCOPY requirements-train.txt .\nRUN pip install --no-cache-dir -r requirements-train.txt\n' \
      | docker build -q -t "$IMAGE" -f - ai-service
  fi
}

py() {
  docker run --rm -v /opt/train:/work -w /work/ai-service -e AINNOVAQ_BASE=. -e AINNOVAQ_CODE=. \
    -e AINNOVAQ_THREADS="${THREADS:-2}" -e OMP_NUM_THREADS="${THREADS:-2}" ${EXTRA_ENV:-} "$IMAGE" python "$@"
}

say() { echo "$(date +%H:%M:%S) $*"; }
