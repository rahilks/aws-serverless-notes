#!/usr/bin/env bash
# STEP 2 — Permissions (IAM): create the role the Lambda function runs as.
# Nothing in AWS can call anything else unless IAM allows it.
#   - Trust policy  : WHO may use the role  -> the Lambda service
#   - Permissions   : WHAT the role may do  -> write logs + touch ONE table
# "Least privilege": only the 4 DynamoDB actions we use, on only our table.
set -euo pipefail
source "$(dirname "$0")/config.sh"
cd "$(dirname "$0")/.."

aws iam create-role \
  --role-name "$ROLE_NAME" \
  --assume-role-policy-document file://iam/trust-policy.json \
  --tags Key=project,Value=notes-lab \
  --query 'Role.Arn' --output text

# AWS-managed policy that lets the function write to CloudWatch Logs.
aws iam attach-role-policy \
  --role-name "$ROLE_NAME" \
  --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole

# Our own inline policy, scoped to exactly one table ARN.
TABLE_ARN="arn:aws:dynamodb:${AWS_REGION}:${ACCOUNT_ID}:table/${TABLE_NAME}"
aws iam put-role-policy \
  --role-name "$ROLE_NAME" \
  --policy-name notes-table-access \
  --policy-document "{
    \"Version\": \"2012-10-17\",
    \"Statement\": [{
      \"Effect\": \"Allow\",
      \"Action\": [\"dynamodb:PutItem\",\"dynamodb:GetItem\",\"dynamodb:Scan\",\"dynamodb:DeleteItem\"],
      \"Resource\": \"${TABLE_ARN}\"
    }]
  }"

echo "Waiting 10s for IAM to propagate (new roles take a moment to be usable)..."
sleep 10
echo "✅ Role $ROLE_NAME is ready."
