#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MIGRATION="$ROOT_DIR/supabase/migrations/0001_loophabit_schema.sql"
DB_URL="${SUPABASE_DB_URL:-${DATABASE_URL:-}}"

if [[ -z "$DB_URL" ]]; then
  cat >&2 <<'EOF'
Missing SUPABASE_DB_URL.

Set it to the Supabase Postgres connection string for the project, then rerun:

  SUPABASE_DB_URL='postgresql://postgres.<project-ref>:<password>@aws-0-...pooler.supabase.com:5432/postgres' ./scripts/apply_supabase_migration.sh

The Android publishable key cannot create tables. Use an owner/service database connection from Supabase Project Settings.
EOF
  exit 1
fi

if ! command -v psql >/dev/null 2>&1; then
  echo "Missing psql. Install PostgreSQL client tools, then rerun this script." >&2
  exit 1
fi

psql "$DB_URL" -v ON_ERROR_STOP=1 -f "$MIGRATION"
echo "Applied $MIGRATION"
