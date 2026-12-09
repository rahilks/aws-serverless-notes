#!/usr/bin/env bash
# STEP 1 — Database: create a DynamoDB table.
# DynamoDB is a NoSQL key-value database. Every item needs a primary key;
# ours is "id" (a String = "S"). PAY_PER_REQUEST = no servers or capacity
# to size; you pay per read/write (fractions of a cent in this lab).
set -euo pipefail
source "$(dirname "$0")/config.sh"

aws dynamodb create-table \
  --table-name "$TABLE_NAME" \
  --attribute-definitions AttributeName=id,AttributeType=S \
  --key-schema AttributeName=id,KeyType=HASH \
  --billing-mode PAY_PER_REQUEST \
  --tags Key=project,Value=notes-lab \
  --query 'TableDescription.TableStatus' --output text

echo "Waiting for table to become ACTIVE..."
aws dynamodb wait table-exists --table-name "$TABLE_NAME"
echo "✅ Table $TABLE_NAME is ready."
