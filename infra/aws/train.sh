#!/bin/bash
set -euo pipefail

export MSYS_NO_PATHCONV=1
export AWS_REGION="${AWS_REGION:-us-east-1}"
HERE="$(cd "$(dirname "$0")" && pwd -W)"
ROOT="$(cd "$HERE/../.." && pwd -W)"
TYPE="${TYPE:-m7i-flex.large}"
NAME=ainnovaq-train
STATE="$HERE/.train-instance"

bucket() {
  aws cloudformation describe-stacks --stack-name ainnovaq-test \
    --query "Stacks[0].Outputs[?OutputKey=='BucketName'].OutputValue" --output text
}

instance() {
  [ -f "$STATE" ] || { echo "No training instance: train.sh start" >&2; exit 1; }
  cat "$STATE"
}

run_on() {
  local id status
  id="$(aws ssm send-command --instance-ids "$(instance)" --document-name AWS-RunShellScript \
    --parameters "$(python -c 'import json,sys; print(json.dumps({"commands": [sys.argv[1]], "executionTimeout": [sys.argv[2]]}))' "$1" "${2:-600}")" \
    --query Command.CommandId --output text)"
  while true; do
    status="$(aws ssm list-commands --command-id "$id" --query 'Commands[0].Status' --output text)"
    case "$status" in Pending | InProgress | Delayed) sleep 5 ;; *) break ;; esac
  done
  aws ssm get-command-invocation --command-id "$id" --instance-id "$(instance)" \
    --query '[StandardOutputContent, StandardErrorContent]' --output text
  [ "$status" = Success ]
}

case "${1:-}" in
  start)
    if [ -f "$STATE" ]; then echo "Already running: $(cat "$STATE")"; exit 0; fi
    ami="$(aws ssm get-parameter --name /aws/service/canonical/ubuntu/server/noble/stable/current/amd64/hvm/ebs-gp3/ami-id \
      --query Parameter.Value --output text)"
    profile="$(aws cloudformation describe-stack-resource --stack-name ainnovaq-test --logical-resource-id InstanceProfile \
      --query StackResourceDetail.PhysicalResourceId --output text)"
    vpc="$(aws ec2 describe-vpcs --filters Name=isDefault,Values=true --query 'Vpcs[0].VpcId' --output text)"
    sg="$(aws ec2 describe-security-groups --filters Name=vpc-id,Values="$vpc" Name=group-name,Values="$NAME" \
      --query 'SecurityGroups[0].GroupId' --output text)"
    if [ "$sg" = None ]; then
      sg="$(aws ec2 create-security-group --group-name "$NAME" --description "AINNOVAQ training, no inbound" \
        --vpc-id "$vpc" --query GroupId --output text)"
    fi
    userdata="$(cat <<'EOF'
#!/bin/bash
set -e
shutdown -h +720
fallocate -l 8G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
apt-get update
DEBIAN_FRONTEND=noninteractive apt-get install -y docker.io build-essential pkg-config
snap install aws-cli --classic
cd /tmp && curl -fsSL https://ftp.gnu.org/gnu/libredwg/libredwg-0.13.3.tar.xz | tar -xJ
cd libredwg-0.13.3 && ./configure --disable-bindings >/dev/null && make -j2 >/dev/null && make install >/dev/null && ldconfig
mkdir -p /opt/train
touch /var/lib/train-ready
EOF
)"
    id="$(aws ec2 run-instances --image-id "$ami" --instance-type "$TYPE" --security-group-ids "$sg" \
      --iam-instance-profile Name="$profile" --instance-initiated-shutdown-behavior terminate \
      --block-device-mappings 'DeviceName=/dev/sda1,Ebs={VolumeSize=40,VolumeType=gp3,DeleteOnTermination=true}' \
      --metadata-options HttpTokens=required --user-data "$userdata" \
      --tag-specifications "ResourceType=instance,Tags=[{Key=Name,Value=$NAME}]" \
      --query 'Instances[0].InstanceId' --output text)"
    echo "$id" > "$STATE"
    echo "Launched $id ($TYPE); waiting for Session Manager and the packages..."
    aws ec2 wait instance-running --instance-ids "$id"
    until [ "$(aws ssm describe-instance-information --filters "Key=InstanceIds,Values=$id" \
      --query 'InstanceInformationList[0].PingStatus' --output text)" = Online ]; do sleep 10; done
    run_on 'until [ -f /var/lib/train-ready ]; do sleep 5; if cloud-init status | grep -q error; then echo "user data failed"; exit 1; fi; done; docker --version; dwg2dxf --version | head -1' 1200
    ;;
  push)
    b="$(bucket)"
    tmp="$(mktemp -d)"
    win="$(cd "$tmp" && pwd -W)"
    tar -czf "$tmp/code.tgz" -C "$(cd "$ROOT" && pwd)" --exclude='ai-service/data/*.parquet' --exclude='ai-service/data/v4' \
      --exclude='ai-service/ia_planos_AINNOVAQ.zip' --exclude='ai-service/legacy' --exclude='__pycache__' \
      --exclude='ai-service/notebooks/executed' ai-service infra/aws/train docs/clases.json
    tar -czf "$tmp/real.tgz" -C "$(cd "$ROOT" && pwd)" planos_reales/dxf planos_reales/simbolos planos_reales/analisis \
      planos_reales/dataset/v4 planos_reales/etiquetas_por_capa.xlsx planos_reales/nuevos_dxf
    aws s3 cp "$win/code.tgz" "s3://$b/train/code.tgz" --only-show-errors
    aws s3 cp "$win/real.tgz" "s3://$b/train/real.tgz" --only-show-errors
    rm -rf "$tmp"
    run_on "set -e; cd /opt/train; rm -rf ai-service infra docs; aws s3 cp s3://$b/train/code.tgz - | tar -xz
[ -d planos_reales ] || aws s3 cp s3://$b/train/real.tgz - | tar -xz
du -sh ai-service planos_reales" 1800
    ;;
  run)
    stage="${2:?stage: train.sh run <stage>}"
    run_on "cd /opt/train && BUCKET=$(bucket) nohup bash infra/aws/train/$stage.sh > /opt/train/$stage.log 2>&1 &
echo $stage > /opt/train/current; echo started $stage"
    ;;
  exec)
    run_on "${2:?command}" "${3:-600}"
    ;;
  log)
    run_on 'cd /opt/train; s=$(cat current 2>/dev/null); echo "== $s =="; tail -n ${LINES:-40} "$s.log"; echo; free -m | head -2; pgrep -fa "python|dwg2dxf" | cut -c1-120 | head -5' 120
    ;;
  fetch)
    b="$(bucket)"
    run_on "set -e; cd /opt/train; tar -czf /tmp/out.tgz planos_reales/dxf planos_reales/simbolos planos_reales/analisis \
planos_reales/dataset/v4 ai-service/models ai-service/results ai-service/notebooks/executed 2>/dev/null || true
aws s3 cp /tmp/out.tgz s3://$b/results/train/out.tgz --only-show-errors; ls -la /tmp/out.tgz" 1800
    out="$ROOT/planos_reales/entrenamiento_aws"
    mkdir -p "$out"
    aws s3 cp "s3://$b/results/train/out.tgz" "$out/out.tgz" --only-show-errors
    tar -xzf "$(cd "$out" && pwd)/out.tgz" -C "$(cd "$out" && pwd)"
    echo "Results in planos_reales/entrenamiento_aws/ (outside git); copy the models to ai-service/models/ by hand"
    ;;
  stop)
    aws ec2 terminate-instances --instance-ids "$(instance)" --query 'TerminatingInstances[0].CurrentState.Name' --output text
    rm -f "$STATE"
    ;;
  *)
    sed -n '2,12p' "$0"
    exit 1
    ;;
esac
