# Shared settings for every step. Each script does: source scripts/config.sh
# Region comes from your AWS CLI config (your project's selected Region).
export AWS_REGION="${AWS_REGION:-$(aws configure get region)}"
export TABLE_NAME="notes-lab"
export ROLE_NAME="notes-lab-lambda-role"
export FUNCTION_NAME="notes-lab-api"
export API_NAME="notes-lab-http-api"
export ACCOUNT_ID="$(aws sts get-caller-identity --query Account --output text)"
