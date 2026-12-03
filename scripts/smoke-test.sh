#!/usr/bin/env bash
# Checks a running stack (docker compose up) end to end: the API answers, the seeded menu is
# there, an order can be placed and walked through every stage, a skipped stage is refused,
# and both frontends are being served. CI runs it after starting the containers.
#
#   ./scripts/smoke-test.sh            # against localhost
#   API=http://host:8080 ./scripts/smoke-test.sh
set -euo pipefail

API="${API:-http://localhost:8080}"
STAFF="${STAFF:-http://localhost:5173}"
CUSTOMER="${CUSTOMER:-http://localhost:3000}"

wait_for() {
  local name="$1" url="$2"
  for _ in $(seq 1 90); do
    if curl -sf -o /dev/null "$url"; then
      echo "ok    $name is up"
      return 0
    fi
    sleep 2
  done
  echo "FAIL  $name did not answer at $url" >&2
  return 1
}

check() {
  local description="$1" filter="$2" json="$3"
  if echo "$json" | jq -e "$filter" > /dev/null; then
    echo "ok    $description"
  else
    echo "FAIL  $description" >&2
    echo "$json" | jq . >&2
    exit 1
  fi
}

wait_for "API" "$API/api/menu"

menu="$(curl -sf "$API/api/menu")"
check "menu is seeded" 'length >= 1 and any(.[]; .name == "Latte")' "$menu"
item_id="$(echo "$menu" | jq '.[0].itemId')"
size="$(echo "$menu" | jq -r '.[0].sizePrices[0].size')"

order="$(curl -sf -X POST "$API/api/orders/order" -H 'Content-Type: application/json' \
  -d "{\"guestName\":\"Smoke test\",\"menuItemIds\":[$item_id],\"sizes\":[\"$size\"],\"quantities\":[2]}")"
check "guest order is placed as NEW" '.status == "NEW" and .totalPrice > 0' "$order"
order_id="$(echo "$order" | jq '.id')"

skip_code="$(curl -s -o /dev/null -w '%{http_code}' -X PATCH "$API/api/staff/orders/$order_id/status?status=READY")"
if [ "$skip_code" = "409" ]; then echo "ok    skipping from NEW to READY is refused (409)"; else
  echo "FAIL  skipping a stage returned $skip_code, expected 409" >&2; exit 1; fi

for status in ACCEPTED PREPARING READY COLLECTED; do
  updated="$(curl -sf -X PATCH "$API/api/staff/orders/$order_id/status?status=$status")"
  check "staff moves the order to $status" ".status == \"$status\"" "$updated"
done

final="$(curl -sf "$API/api/orders/$order_id")"
check "collected order is archived and lists its drink" '.archived == true and (.items[0].menuItem.name | length > 0)' "$final"

wait_for "staff dashboard" "$STAFF"
check "staff dashboard reaches the API through its proxy" 'length >= 1' "$(curl -sf "$STAFF/api/menu")"
wait_for "customer app" "$CUSTOMER"

echo "All smoke tests passed."
