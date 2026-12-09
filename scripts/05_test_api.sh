#!/usr/bin/env bash
# STEP 5 — Try it: call each route with curl and watch the HTTP status codes.
set -euo pipefail
cd "$(dirname "$0")/.."
URL=$(cat .api_url)

echo "--- POST /notes (create)"
CREATED=$(curl -s -X POST "$URL/notes" -H 'Content-Type: application/json' \
  -d '{"text":"My first serverless note"}')
echo "$CREATED"
ID=$(echo "$CREATED" | python3 -c 'import sys,json; print(json.load(sys.stdin)["id"])')

echo; echo "--- GET /notes (list)"
curl -s "$URL/notes"; echo

echo; echo "--- GET /notes/$ID (read one)"
curl -s "$URL/notes/$ID"; echo

echo; echo "--- POST /notes with bad input (expect 400)"
curl -s -w '  [HTTP %{http_code}]' -X POST "$URL/notes" -d '{}'; echo

echo; echo "--- DELETE /notes/$ID (expect 204)"
curl -s -o /dev/null -w '[HTTP %{http_code}]' -X DELETE "$URL/notes/$ID"; echo

echo; echo "--- GET /notes/$ID again (expect 404)"
curl -s -w '  [HTTP %{http_code}]' "$URL/notes/$ID"; echo
