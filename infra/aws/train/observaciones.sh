source /opt/train/infra/aws/train/common.sh
bash infra/aws/train/tests.sh > /opt/train/tests.log 2>&1
tail -3 /opt/train/tests.log
if grep -q " failed" /opt/train/tests.log; then say "TESTS FAILED: not retraining"; say "STAGE observaciones DONE"; exit 1; fi
bash infra/aws/train/heights.sh > /opt/train/heights.log 2>&1
say "heights done"
bash infra/aws/train/model.sh
say "STAGE observaciones DONE"
