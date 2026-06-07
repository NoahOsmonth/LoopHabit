#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOCAL_PROPERTIES="$ROOT_DIR/local.properties"

read_property() {
  local key="$1"
  [[ -f "$LOCAL_PROPERTIES" ]] || return 0
  awk -F= -v key="$key" '$1 == key { print substr($0, index($0, "=") + 1) }' "$LOCAL_PROPERTIES" | tail -n 1
}

SUPABASE_URL="${SUPABASE_URL:-$(read_property SUPABASE_URL)}"
SUPABASE_ANON_KEY="${SUPABASE_ANON_KEY:-${SUPABASE_PUBLISHABLE_KEY:-$(read_property SUPABASE_ANON_KEY)}}"

if [[ -z "$SUPABASE_URL" || -z "$SUPABASE_ANON_KEY" ]]; then
  echo "Missing SUPABASE_URL or SUPABASE_ANON_KEY" >&2
  exit 1
fi

if [[ -z "${SUPABASE_TEST_EMAIL:-}" || -z "${SUPABASE_TEST_PASSWORD:-}" ]]; then
  cat >&2 <<'EOF'
Missing SUPABASE_TEST_EMAIL or SUPABASE_TEST_PASSWORD.

Use a confirmed Supabase Auth test user:

  SUPABASE_TEST_EMAIL='person@example.com' SUPABASE_TEST_PASSWORD='...' ./scripts/smoke_supabase_crud.sh
EOF
  exit 1
fi

if ! command -v jq >/dev/null 2>&1; then
  echo "Missing jq. Install jq before running this smoke test." >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
ACCESS_TOKEN=""
USER_ID=""
HABIT_ID=""
COMPLETION_ID=""

cleanup() {
  if [[ -n "$ACCESS_TOKEN" && -n "$COMPLETION_ID" ]]; then
    curl -sS -o /dev/null -w '' \
      "$SUPABASE_URL/rest/v1/habit_completions?id=eq.$COMPLETION_ID" \
      -X DELETE \
      -H "apikey: $SUPABASE_ANON_KEY" \
      -H "Authorization: Bearer $ACCESS_TOKEN" || true
  fi
  if [[ -n "$ACCESS_TOKEN" && -n "$HABIT_ID" ]]; then
    curl -sS -o /dev/null -w '' \
      "$SUPABASE_URL/rest/v1/habits?id=eq.$HABIT_ID" \
      -X DELETE \
      -H "apikey: $SUPABASE_ANON_KEY" \
      -H "Authorization: Bearer $ACCESS_TOKEN" || true
  fi
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

uuid() {
  if [[ -r /proc/sys/kernel/random/uuid ]]; then
    cat /proc/sys/kernel/random/uuid
  elif command -v uuidgen >/dev/null 2>&1; then
    uuidgen | tr '[:upper:]' '[:lower:]'
  else
    openssl rand -hex 16 | sed -E 's/(.{8})(.{4})(.{4})(.{4})(.{12})/\1-\2-\3-\4-\5/'
  fi
}

curl_json() {
  local method="$1"
  local url="$2"
  local token="$3"
  local body="$4"
  local output="$5"

  if [[ -n "$body" ]]; then
    curl -sS -o "$output" -w '%{http_code}' \
      "$url" \
      -X "$method" \
      -H "apikey: $SUPABASE_ANON_KEY" \
      -H "Authorization: Bearer $token" \
      -H "Content-Type: application/json" \
      -H "Prefer: resolution=merge-duplicates,return=representation" \
      -d "$body"
  else
    curl -sS -o "$output" -w '%{http_code}' \
      "$url" \
      -X "$method" \
      -H "apikey: $SUPABASE_ANON_KEY" \
      -H "Authorization: Bearer $token"
  fi
}

expect_status() {
  local label="$1"
  local status="$2"
  local output="$3"
  shift 3

  local allowed
  for allowed in "$@"; do
    if [[ "$status" == "$allowed" ]]; then
      echo "$label: status $status"
      return 0
    fi
  done

  echo "$label: unexpected status $status" >&2
  cat "$output" >&2
  echo >&2
  return 1
}

login_body="$(jq -n --arg email "$SUPABASE_TEST_EMAIL" --arg password "$SUPABASE_TEST_PASSWORD" '{email: $email, password: $password}')"
login_output="$TMP_DIR/login.json"
login_status="$(curl_json POST "$SUPABASE_URL/auth/v1/token?grant_type=password" "$SUPABASE_ANON_KEY" "$login_body" "$login_output")"
expect_status "auth login" "$login_status" "$login_output" 200

ACCESS_TOKEN="$(jq -r '.access_token // empty' "$login_output")"
USER_ID="$(jq -r '.user.id // empty' "$login_output")"
if [[ -z "$ACCESS_TOKEN" || -z "$USER_ID" ]]; then
  echo "auth login did not return access_token and user.id" >&2
  cat "$login_output" >&2
  echo >&2
  exit 1
fi

HABIT_ID="$(uuid)"
COMPLETION_ID="$(uuid)"
NOW="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
TODAY="$(date -u +%F)"
USERNAME="${SUPABASE_TEST_USERNAME:-loophabit-smoke}"

anon_body="$(jq -n --arg id "$(uuid)" --arg user_id "$USER_ID" --arg now "$NOW" '{
  id: $id,
  user_id: $user_id,
  title: "Anon must fail",
  color_hex: "#EF476F",
  created_at: $now,
  target_days_per_week: 1,
  is_numerical: false,
  numerical_goal: 0,
  numerical_unit: "",
  days_of_week_pattern: "1111111",
  updated_at: $now
}')"
anon_output="$TMP_DIR/anon_habit.json"
anon_status="$(curl_json POST "$SUPABASE_URL/rest/v1/habits?on_conflict=id" "$SUPABASE_ANON_KEY" "$anon_body" "$anon_output")"
expect_status "anon habit insert denied" "$anon_status" "$anon_output" 401 403

profile_body="$(jq -n \
  --arg id "$USER_ID" \
  --arg email "$SUPABASE_TEST_EMAIL" \
  --arg username "$USERNAME" \
  --arg now "$NOW" '{
    id: $id,
    email: $email,
    username: $username,
    security_question: "Smoke test question",
    created_at: $now,
    updated_at: $now
  }')"
profile_output="$TMP_DIR/profile_upsert.json"
profile_status="$(curl_json POST "$SUPABASE_URL/rest/v1/profiles?on_conflict=id" "$ACCESS_TOKEN" "$profile_body" "$profile_output")"
expect_status "profile upsert" "$profile_status" "$profile_output" 200 201
jq -e --arg id "$USER_ID" '.[0].id == $id' "$profile_output" >/dev/null
echo "profile upsert: owner row returned"

habit_body="$(jq -n \
  --arg id "$HABIT_ID" \
  --arg user_id "$USER_ID" \
  --arg now "$NOW" '{
    id: $id,
    user_id: $user_id,
    title: "LoopHabit Supabase smoke",
    color_hex: "#06D6A0",
    created_at: $now,
    target_days_per_week: 5,
    is_numerical: true,
    numerical_goal: 20,
    numerical_unit: "pages",
    days_of_week_pattern: "1111100",
    updated_at: $now
  }')"
habit_output="$TMP_DIR/habit_upsert.json"
habit_status="$(curl_json POST "$SUPABASE_URL/rest/v1/habits?on_conflict=id" "$ACCESS_TOKEN" "$habit_body" "$habit_output")"
expect_status "habit upsert" "$habit_status" "$habit_output" 200 201
jq -e --arg id "$HABIT_ID" --arg user_id "$USER_ID" '.[0].id == $id and .[0].user_id == $user_id and .[0].target_days_per_week == 5 and .[0].is_numerical == true and .[0].numerical_goal == 20 and .[0].numerical_unit == "pages" and .[0].days_of_week_pattern == "1111100"' "$habit_output" >/dev/null
echo "habit upsert: owner row returned"

completion_body="$(jq -n \
  --arg id "$COMPLETION_ID" \
  --arg user_id "$USER_ID" \
  --arg habit_id "$HABIT_ID" \
  --arg date "$TODAY" \
  --arg now "$NOW" '{
    id: $id,
    user_id: $user_id,
    habit_id: $habit_id,
    date: $date,
    notes: "Smoke test completion",
    value: 24,
    created_at: $now,
    updated_at: $now
  }')"
completion_output="$TMP_DIR/completion_upsert.json"
completion_status="$(curl_json POST "$SUPABASE_URL/rest/v1/habit_completions?on_conflict=id" "$ACCESS_TOKEN" "$completion_body" "$completion_output")"
expect_status "completion upsert" "$completion_status" "$completion_output" 200 201
jq -e --arg id "$COMPLETION_ID" --arg habit_id "$HABIT_ID" '.[0].id == $id and .[0].habit_id == $habit_id and .[0].value == 24' "$completion_output" >/dev/null
echo "completion upsert: owner row returned"

habit_read_output="$TMP_DIR/habit_read.json"
habit_read_status="$(curl_json GET "$SUPABASE_URL/rest/v1/habits?id=eq.$HABIT_ID&select=id,user_id,title,color_hex,created_at,target_days_per_week,is_numerical,numerical_goal,numerical_unit,days_of_week_pattern,updated_at" "$ACCESS_TOKEN" "" "$habit_read_output")"
expect_status "habit read" "$habit_read_status" "$habit_read_output" 200
jq -e --arg id "$HABIT_ID" 'length == 1 and .[0].id == $id' "$habit_read_output" >/dev/null
echo "habit read: inserted row visible to owner"

completion_read_output="$TMP_DIR/completion_read.json"
completion_read_status="$(curl_json GET "$SUPABASE_URL/rest/v1/habit_completions?id=eq.$COMPLETION_ID&select=id,user_id,habit_id,date,notes,value,created_at,updated_at" "$ACCESS_TOKEN" "" "$completion_read_output")"
expect_status "completion read" "$completion_read_status" "$completion_read_output" 200
jq -e --arg id "$COMPLETION_ID" 'length == 1 and .[0].id == $id' "$completion_read_output" >/dev/null
echo "completion read: inserted row visible to owner"

completion_delete_output="$TMP_DIR/completion_delete.json"
completion_delete_status="$(curl_json DELETE "$SUPABASE_URL/rest/v1/habit_completions?id=eq.$COMPLETION_ID" "$ACCESS_TOKEN" "" "$completion_delete_output")"
expect_status "completion delete" "$completion_delete_status" "$completion_delete_output" 200 204
COMPLETION_ID=""

habit_delete_output="$TMP_DIR/habit_delete.json"
habit_delete_status="$(curl_json DELETE "$SUPABASE_URL/rest/v1/habits?id=eq.$HABIT_ID" "$ACCESS_TOKEN" "" "$habit_delete_output")"
expect_status "habit delete" "$habit_delete_status" "$habit_delete_output" 200 204
HABIT_ID=""

echo "Supabase authenticated CRUD smoke test passed."
