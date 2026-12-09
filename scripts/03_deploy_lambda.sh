#!/usr/bin/env bash
# STEP 3 — Compute: package handler.py into a zip and create the Lambda function.
# Lambda runs your code only when a request arrives — no server to manage,
# and it scales to zero when idle. Re-run this script after editing the code:
# it updates the existing function instead of creating a new one.
set -euo pipefail
source "$(dirname "$0")/config.sh"
cd "$(dirname "$0")/.."

rm -f build.zip && (cd app && zip -q ../build.zip handler.py)
ROLE_ARN="arn:aws:iam::${ACCOUNT_ID}:role/${ROLE_NAME}"

if aws lambda get-function --function-name "$FUNCTION_NAME" >/dev/null 2>&1; then
  echo "Function exists — uploading new code..."
  aws lambda update-function-code --function-name "$FUNCTION_NAME" \
    --zip-file fileb://build.zip --query 'LastModified' --output text
else
  aws lambda create-function \
    --function-name "$FUNCTION_NAME" \
    --runtime python3.13 \
    --architectures arm64 \
    --handler handler.lambda_handler \
    --role "$ROLE_ARN" \
    --zip-file fileb://build.zip \
    --memory-size 256 \
    --timeout 10 \
    --environment "Variables={TABLE_NAME=${TABLE_NAME}}" \
    --tags project=notes-lab \
    --query 'FunctionArn' --output text
fi

aws lambda wait function-updated-v2 --function-name "$FUNCTION_NAME"
echo "✅ Lambda $FUNCTION_NAME deployed."
