#!/usr/bin/env bash
# Smoke-проверка поднятого stand-стенда Spending Tracker.
# Использование: stand/smoke.sh http://127.0.0.1:<port>
set -euo pipefail

BASE_URL="${1:?usage: smoke.sh http://127.0.0.1:<port>}"
BASE_URL="${BASE_URL%/}"

json_get() {
  python3 -c 'import json,sys; d=json.load(sys.stdin); print(d.get(sys.argv[1], ""))' "$1"
}

echo "API root: $BASE_URL"
curl -fsS "$BASE_URL/" >/dev/null
curl -fsS "$BASE_URL/actuator/health" | python3 -c 'import json,sys; d=json.load(sys.stdin); assert d.get("status") == "UP", d'

EMAIL="stand-smoke-$(date +%s)@example.com"
USER_JSON=$(curl -fsS -X POST "$BASE_URL/api/v1/user" \
  -H 'Content-Type: application/json' \
  -d "{\"email\":\"$EMAIL\"}")
USER_ID=$(printf '%s' "$USER_JSON" | json_get id)
echo "created user id=$USER_ID email=$EMAIL"

CAT_JSON=$(curl -fsS -X POST "$BASE_URL/api/v1/categories" \
  -H 'Content-Type: application/json' \
  -H "X-User-Email: $EMAIL" \
  -d '{"name":"Stand Food"}')
CAT_ID=$(printf '%s' "$CAT_JSON" | json_get id)
echo "created category id=$CAT_ID"

SUB_JSON=$(curl -fsS -X POST "$BASE_URL/api/v1/subcategories" \
  -H 'Content-Type: application/json' \
  -H "X-User-Email: $EMAIL" \
  -d "{\"name\":\"Stand Lunch\",\"categoryId\":$CAT_ID}")
SUB_ID=$(printf '%s' "$SUB_JSON" | json_get id)
echo "created subcategory id=$SUB_ID"

SPEND_JSON=$(curl -fsS -X POST "$BASE_URL/api/v1/spending" \
  -H 'Content-Type: application/json' \
  -H "X-User-Email: $EMAIL" \
  -d "{\"amount\":150.00,\"categoryId\":$CAT_ID,\"subcategoryId\":$SUB_ID,\"description\":\"Stand smoke lunch\"}")
SPEND_ID=$(printf '%s' "$SPEND_JSON" | json_get id)
echo "created spending id=$SPEND_ID"

curl -fsS "$BASE_URL/api/v1/categories" -H "X-User-Email: $EMAIL" | python3 -c 'import json,sys; d=json.load(sys.stdin); assert len(d)==1, d'
curl -fsS "$BASE_URL/api/v1/spending" -H "X-User-Email: $EMAIL" | python3 -c 'import json,sys; d=json.load(sys.stdin); assert len(d)==1, d'
echo "stand smoke OK"
