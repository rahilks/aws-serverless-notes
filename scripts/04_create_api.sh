#!/usr/bin/env bash
# STEP 4 — Front door: create an API Gateway HTTP API that forwards every
# request to the Lambda function, then give API Gateway permission to invoke it.
# HTTP API (vs REST API) is cheaper and faster; REST API adds extras like
# API keys and WAF that we don't need here.
set -euo pipefail
source "$(dirname "$0")/config.sh"

FUNCTION_ARN=$(aws lambda get-function --function-name "$FUNCTION_NAME" \
  --query 'Configuration.FunctionArn' --output text)

# "Quick create": one call makes the API, a catch-all $default route,
# a Lambda proxy integration, and an auto-deployed $default stage.
API_ID=$(aws apigatewayv2 create-api \
  --name "$API_NAME" \
  --protocol-type HTTP \
  --target "$FUNCTION_ARN" \
  --tags project=notes-lab \
  --query 'ApiId' --output text)

# Rate limit so a leaked URL can't run up your bill: 5 req/s, burst 10.
aws apigatewayv2 update-stage --api-id "$API_ID" --stage-name '$default' \
  --default-route-settings ThrottlingRateLimit=5,ThrottlingBurstLimit=10 >/dev/null

# Resource-based policy on the FUNCTION: "API Gateway (this API only) may call me".
aws lambda add-permission \
  --function-name "$FUNCTION_NAME" \
  --statement-id apigw-invoke \
  --action lambda:InvokeFunction \
  --principal apigateway.amazonaws.com \
  --source-arn "arn:aws:execute-api:${AWS_REGION}:${ACCOUNT_ID}:${API_ID}/*" >/dev/null

URL=$(aws apigatewayv2 get-api --api-id "$API_ID" --query 'ApiEndpoint' --output text)
echo "$URL" > .api_url
echo "✅ API is live: $URL"
