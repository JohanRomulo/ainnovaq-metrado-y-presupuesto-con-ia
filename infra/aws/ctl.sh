#!/bin/bash
set -euo pipefail

export MSYS_NO_PATHCONV=1
export AWS_REGION="${AWS_REGION:-us-east-1}"
STACK="${STACK:-ainnovaq-test}"
HERE="$(cd "$(dirname "$0")" && pwd -W)"
ROOT="$(cd "$HERE/../.." && pwd -W)"

output() {
  aws cloudformation describe-stacks --stack-name "$STACK" \
    --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue" --output text
}

run_on() {
  local instance="$1" id status
  id="$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript \
    --timeout-seconds 600 --parameters "$(python -c 'import json,sys; print(json.dumps({"commands": [sys.argv[1]], "executionTimeout": [sys.argv[2]]}))' "$2" "${3:-3600}")" \
    --query Command.CommandId --output text)"
  while true; do
    status="$(aws ssm list-commands --command-id "$id" --query 'Commands[0].Status' --output text)"
    case "$status" in Pending | InProgress | Delayed) sleep 5 ;; *) break ;; esac
  done
  aws ssm get-command-invocation --command-id "$id" --instance-id "$instance" \
    --query '[StandardOutputContent, StandardErrorContent]' --output text
  [ "$status" = Success ]
}

wait_for() {
  local instance="$1"
  aws ec2 wait instance-running --instance-ids "$instance"
  until [ "$(aws ssm describe-instance-information --filters "Key=InstanceIds,Values=$instance" \
    --query 'InstanceInformationList[0].PingStatus' --output text)" = Online ]; do
    sleep 5
  done
}

image_of() {
  aws ec2 describe-instances --instance-ids "$1" --query 'Reservations[0].Instances[0].ImageId' --output text
}

READY='until [ -f /var/lib/ainnovaq-ready ]; do sleep 5; if cloud-init status | grep -q error; then echo "user data failed"; exit 1; fi; done'

unpack() {
  echo "set -e
mkdir -p /opt/ainnovaq/app
cd /opt/ainnovaq/app
find . -mindepth 1 -maxdepth 1 ! -name storage -exec rm -rf {} +
aws s3 cp s3://$1/code/app.tar.gz - | tar -xz"
}

case "${1:-}" in
  deploy)
    overrides=()
    [ -n "${2:-}" ] && overrides+=("NotificationEmail=$2")
    if aws cloudformation describe-stacks --stack-name "$STACK" >/dev/null 2>&1; then
      if [ "${NEW_AMI:-0}" != 1 ]; then
        overrides+=("AppAmi=$(image_of "$(output AppInstanceId)")" "AiAmi=$(image_of "$(output AiInstanceId)")")
      fi
      created="$(aws cloudformation deploy --stack-name "$STACK" --template-file "$HERE/template.yaml" \
        --capabilities CAPABILITY_IAM --no-execute-changeset ${overrides[@]:+--parameter-overrides "${overrides[@]}"} 2>&1)" || {
        echo "$created"
        exit 1
      }
      changeset="$(grep -o 'arn:aws:cloudformation:[^ ]*changeSet/[^ ]*' <<<"$created" | head -1 || true)"
      if [ -z "$changeset" ]; then
        echo "No changes to the infrastructure"
      else
        replaced="$(aws cloudformation describe-change-set --change-set-name "$changeset" \
          --query "Changes[?ResourceChange.Replacement!='False' && ResourceChange.Action=='Modify'].ResourceChange.LogicalResourceId" \
          --output text | tr '\t' '\n' | grep -E '^(AppInstance|AiInstance)$' | tr '\n' ' ' || true)"
        if [ -n "$replaced" ] && [ "${REPLACE:-0}" != 1 ]; then
          aws cloudformation delete-change-set --change-set-name "$changeset"
          echo "Stopped: the change replaces $replaced and their data would be lost. Run it again with REPLACE=1 to accept it."
          exit 1
        fi
        aws cloudformation execute-change-set --change-set-name "$changeset"
        aws cloudformation wait stack-update-complete --stack-name "$STACK"
        echo "Infrastructure updated"
      fi
    else
      aws cloudformation deploy --stack-name "$STACK" --template-file "$HERE/template.yaml" \
        --capabilities CAPABILITY_IAM ${overrides[@]:+--parameter-overrides "${overrides[@]}"}
    fi
    app="$(output AppInstanceId)"
    ai="$(output AiInstanceId)"
    bucket="$(output BucketName)"
    echo "Waiting for the instances…"
    wait_for "$app"
    wait_for "$ai"
    run_on "$app" "$READY" 900
    run_on "$ai" "$READY" 900
    [ -n "${CONFIG_SQL:-}" ] && aws s3 cp "$CONFIG_SQL" "s3://$bucket/seed/config.sql"
    echo "Uploading the code of $(git -C "$ROOT" rev-parse --short HEAD)…"
    git -C "$ROOT" archive --format=tar.gz HEAD | aws s3 cp - "s3://$bucket/code/app.tar.gz"
    echo "Building the ai-service…"
    run_on "$ai" "$(unpack "$bucket")
bash infra/aws/on-instance.sh ai 2>&1 | tail -20" 3000
    echo "Building the application; it takes some 15 minutes the first time…"
    run_on "$app" "$(unpack "$bucket")
bash infra/aws/on-instance.sh app $(output AiPrivateIp) $bucket 2>&1 | tail -30" 3000
    echo "Ready: $(output SiteUrl)"
    ;;
  status)
    app="$(output AppInstanceId)"
    ai="$(output AiInstanceId)"
    aws ec2 describe-instances --instance-ids "$app" "$ai" \
      --query 'Reservations[].Instances[].[Tags[?Key==`Name`]|[0].Value,InstanceType,State.Name]' --output text
    echo "Site: $(output SiteUrl)"
    for instance in "$app" "$ai"; do
      state="$(aws ec2 describe-instances --instance-ids "$instance" --query 'Reservations[0].Instances[0].State.Name' --output text)"
      [ "$state" = running ] && run_on "$instance" 'docker ps --format "{{.Names}} {{.Status}}"; free -m' 60
    done
    ;;
  stop)
    aws ec2 stop-instances --instance-ids "$(output AppInstanceId)" "$(output AiInstanceId)" \
      --query 'StoppingInstances[].CurrentState.Name' --output text
    ;;
  start)
    aws ec2 start-instances --instance-ids "$(output AppInstanceId)" "$(output AiInstanceId)" \
      --query 'StartingInstances[].CurrentState.Name' --output text
    wait_for "$(output AppInstanceId)"
    wait_for "$(output AiInstanceId)"
    echo "Site: $(output SiteUrl)"
    ;;
  run)
    run_on "$(output AppInstanceId)" "$2" "${3:-3600}"
    ;;
  run-ai)
    run_on "$(output AiInstanceId)" "$2" "${3:-3600}"
    ;;
  password)
    run_on "$(output AppInstanceId)" 'grep -E "^ADMIN_(EMAIL|PASSWORD)=" /opt/ainnovaq/env' 60
    ;;
  upload)
    aws s3 cp "$2" "s3://$(output BucketName)/$3"
    ;;
  download)
    aws s3 cp "s3://$(output BucketName)/$2" "$3"
    ;;
  destroy)
    [ "${2:-}" = --yes ] || { echo "Deletes the instances, their data and the bucket. Repeat with --yes." >&2; exit 1; }
    aws s3 rm "s3://$(output BucketName)" --recursive
    aws cloudformation delete-stack --stack-name "$STACK"
    aws cloudformation wait stack-delete-complete --stack-name "$STACK"
    echo "Deleted"
    ;;
  *)
    sed -n 2,13p "$0"
    exit 1
    ;;
esac
