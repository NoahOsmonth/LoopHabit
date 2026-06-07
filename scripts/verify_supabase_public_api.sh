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

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

curl_status() {
  local url="$1"
  local token="$2"
  local output="$3"

  curl -sS -o "$output" -w '%{http_code}' \
    "$url" \
    -H "apikey: $SUPABASE_ANON_KEY" \
    -H "Authorization: Bearer $token"
}

check_anon_table_denied() {
  local table="$1"
  local columns="$2"
  local status
  local output="$TMP_DIR/${table}_public.json"

  status="$(curl_status "$SUPABASE_URL/rest/v1/$table?select=$columns&limit=1" "$SUPABASE_ANON_KEY" "$output")"

  case "$status" in
    401|403)
      echo "$table: anon access denied with status $status"
      ;;
    200)
      echo "$table: anon access unexpectedly allowed" >&2
      cat "$output" >&2
      echo >&2
      return 1
      ;;
    404)
      echo "$table: missing from PostgREST schema cache" >&2
      cat "$output" >&2
      echo >&2
      return 1
      ;;
    *)
      echo "$table: unexpected status $status" >&2
      cat "$output" >&2
      echo >&2
      return 1
      ;;
  esac
}

check_authenticated_table() {
  local table="$1"
  local columns="$2"
  local access_token="$3"
  local status
  local output="$TMP_DIR/${table}_authenticated.json"

  status="$(curl_status "$SUPABASE_URL/rest/v1/$table?select=$columns&limit=1" "$access_token" "$output")"
  if [[ "$status" == "200" ]]; then
    echo "$table: authenticated column check passed"
    return 0
  fi

  echo "$table: authenticated column check failed with status $status" >&2
  cat "$output" >&2
  echo >&2
  return 1
}

curl -fsS "$SUPABASE_URL/auth/v1/settings" \
  -H "apikey: $SUPABASE_ANON_KEY" \
  | grep -q '"email":true'
echo "auth: email provider enabled"

failed=0
check_anon_table_denied profiles "id,email,username,security_question,created_at,updated_at" || failed=1
check_anon_table_denied habits "id,user_id,title,color_hex,created_at,target_days_per_week,is_numerical,numerical_goal,numerical_unit,days_of_week_pattern,updated_at" || failed=1
check_anon_table_denied habit_completions "id,user_id,habit_id,date,notes,value,created_at,updated_at" || failed=1

if [[ -n "${SUPABASE_TEST_EMAIL:-}" || -n "${SUPABASE_TEST_PASSWORD:-}" ]]; then
  if [[ -z "${SUPABASE_TEST_EMAIL:-}" || -z "${SUPABASE_TEST_PASSWORD:-}" ]]; then
    echo "Set both SUPABASE_TEST_EMAIL and SUPABASE_TEST_PASSWORD for authenticated checks." >&2
    exit 1
  fi
  if ! command -v jq >/dev/null 2>&1; then
    echo "jq is required for authenticated checks." >&2
    exit 1
  fi

  login_body="$(jq -n --arg email "$SUPABASE_TEST_EMAIL" --arg password "$SUPABASE_TEST_PASSWORD" '{email: $email, password: $password}')"
  login_output="$TMP_DIR/login.json"
  login_status="$(curl -sS -o "$login_output" -w '%{http_code}' \
    "$SUPABASE_URL/auth/v1/token?grant_type=password" \
    -H "apikey: $SUPABASE_ANON_KEY" \
    -H "Content-Type: application/json" \
    -d "$login_body")"

  if [[ "$login_status" != "200" ]]; then
    echo "auth: test user login failed with status $login_status" >&2
    cat "$login_output" >&2
    echo >&2
    exit 1
  fi

  access_token="$(jq -r '.access_token // empty' "$login_output")"
  if [[ -z "$access_token" ]]; then
    echo "auth: login response did not include access_token" >&2
    cat "$login_output" >&2
    echo >&2
    exit 1
  fi

  echo "auth: test user login passed"
  check_authenticated_table profiles "id,email,username,security_question,created_at,updated_at" "$access_token" || failed=1
  check_authenticated_table habits "id,user_id,title,color_hex,created_at,target_days_per_week,is_numerical,numerical_goal,numerical_unit,days_of_week_pattern,updated_at" "$access_token" || failed=1
  check_authenticated_table habit_completions "id,user_id,habit_id,date,notes,value,created_at,updated_at" "$access_token" || failed=1
else
  echo "auth: authenticated table checks skipped (set SUPABASE_TEST_EMAIL and SUPABASE_TEST_PASSWORD)"
fi

exit "$failed"
