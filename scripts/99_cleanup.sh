#!/usr/bin/env bash
# CLEANUP — delete everything the lab created, in reverse order.
# Leaving these running costs ~$0 at rest, but tidy accounts are a good habit.
set -uo pipefail   # no -e: keep going if one piece is already gone
source "$(dirname "$0")/config.sh"
cd "$(dirname "$0")/.."

for API_ID in $(aws apigatewayv2 get-apis \
    --query "Items[?Name=='${API_NAME}'].ApiId" --output text); do
  aws apigatewayv2 delete-api --api-id "$API_ID" && echo "Deleted API $API_ID"
done
aws lambda delete-function --function-name "$FUNCTION_NAME" && echo "Deleted function"
aws logs delete-log-group --log-group-name "/aws/lambda/${FUNCTION_NAME}" 2>/dev/null && echo "Deleted logs"
aws iam delete-role-policy --role-name "$ROLE_NAME" --policy-name notes-table-access
aws iam detach-role-policy --role-name "$ROLE_NAME" \
  --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole
aws iam delete-role --role-name "$ROLE_NAME" && echo "Deleted role"
aws dynamodb delete-table --table-name "$TABLE_NAME" --query 'TableDescription.TableStatus' --output text \
  && echo "Deleting table (data is gone permanently)"
rm -f build.zip .api_url
echo "✅ Cleanup finished."
