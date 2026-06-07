#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MIGRATION="$ROOT_DIR/supabase/migrations/0001_loophabit_schema.sql"
DTO_DIR="$ROOT_DIR/app/src/main/java/com/example/loophabit/data/supabase/dto"

failed=0

require_pattern() {
  local label="$1"
  local file="$2"
  local pattern="$3"

  if grep -Eq "$pattern" "$file"; then
    echo "ok: $label"
  else
    echo "missing: $label" >&2
    failed=1
  fi
}

require_pattern "profiles table" "$MIGRATION" "create table if not exists public\.profiles"
require_pattern "profiles auth user primary key" "$MIGRATION" "id uuid primary key references auth\.users\(id\)"
require_pattern "profiles email" "$MIGRATION" "email text not null"
require_pattern "profiles username" "$MIGRATION" "username text not null"
require_pattern "profiles security_question" "$MIGRATION" "security_question text"
require_pattern "profiles updated_at" "$MIGRATION" "updated_at timestamptz not null default now\(\)"
require_pattern "profiles RLS" "$MIGRATION" "alter table public\.profiles enable row level security"
require_pattern "profiles anon revoked" "$MIGRATION" "revoke all on public\.profiles from anon"
require_pattern "profiles authenticated grant" "$MIGRATION" "grant select, insert, update, delete on public\.profiles to authenticated"
require_pattern "profiles own-row policy" "$MIGRATION" "id = auth\.uid\(\)"

require_pattern "habits table" "$MIGRATION" "create table if not exists public\.habits"
require_pattern "habits user_id owner" "$MIGRATION" "user_id uuid not null references public\.profiles\(id\)"
require_pattern "habits title" "$MIGRATION" "title text not null"
require_pattern "habits color_hex" "$MIGRATION" "color_hex text not null"
require_pattern "habits target_days_per_week" "$MIGRATION" "target_days_per_week integer not null default 7"
require_pattern "habits is_numerical" "$MIGRATION" "is_numerical boolean not null default false"
require_pattern "habits numerical_goal" "$MIGRATION" "numerical_goal double precision not null default 0"
require_pattern "habits numerical_unit" "$MIGRATION" "numerical_unit text not null default ''"
require_pattern "habits days_of_week_pattern" "$MIGRATION" "days_of_week_pattern text not null default '1111111'"
require_pattern "habits updated_at" "$MIGRATION" "updated_at timestamptz not null default now\(\)"
require_pattern "habits RLS" "$MIGRATION" "alter table public\.habits enable row level security"
require_pattern "habits anon revoked" "$MIGRATION" "revoke all on public\.habits from anon"
require_pattern "habits authenticated grant" "$MIGRATION" "grant select, insert, update, delete on public\.habits to authenticated"
require_pattern "habits owner policy" "$MIGRATION" "user_id = auth\.uid\(\)"

require_pattern "habit_completions table" "$MIGRATION" "create table if not exists public\.habit_completions"
require_pattern "habit_completions user_id" "$MIGRATION" "user_id uuid not null"
require_pattern "habit_completions habit_id" "$MIGRATION" "habit_id uuid not null"
require_pattern "habit_completions date" "$MIGRATION" "date date not null"
require_pattern "habit_completions notes" "$MIGRATION" "notes text"
require_pattern "habit_completions value" "$MIGRATION" "value double precision not null default 0"
require_pattern "habit_completions updated_at" "$MIGRATION" "updated_at timestamptz not null default now\(\)"
require_pattern "habit_completions habit/date unique" "$MIGRATION" "unique \(habit_id, date\)"
require_pattern "habit_completions RLS" "$MIGRATION" "alter table public\.habit_completions enable row level security"
require_pattern "habit_completions anon revoked" "$MIGRATION" "revoke all on public\.habit_completions from anon"
require_pattern "habit_completions authenticated grant" "$MIGRATION" "grant select, insert, update, delete on public\.habit_completions to authenticated"
require_pattern "habit_completions owned habit check" "$MIGRATION" "where habits\.id = habit_id"

require_pattern "UserDto id" "$DTO_DIR/UserDto.kt" '@SerialName\("id"\)'
require_pattern "UserDto email" "$DTO_DIR/UserDto.kt" '@SerialName\("email"\)'
require_pattern "UserDto username" "$DTO_DIR/UserDto.kt" '@SerialName\("username"\)'
require_pattern "UserDto security_question" "$DTO_DIR/UserDto.kt" '@SerialName\("security_question"\)'
require_pattern "UserDto created_at" "$DTO_DIR/UserDto.kt" '@SerialName\("created_at"\)'
require_pattern "UserDto updated_at" "$DTO_DIR/UserDto.kt" '@SerialName\("updated_at"\)'
require_pattern "HabitDto id" "$DTO_DIR/HabitDto.kt" '@SerialName\("id"\)'
require_pattern "HabitDto user_id" "$DTO_DIR/HabitDto.kt" '@SerialName\("user_id"\)'
require_pattern "HabitDto color_hex" "$DTO_DIR/HabitDto.kt" '@SerialName\("color_hex"\)'
require_pattern "HabitDto created_at" "$DTO_DIR/HabitDto.kt" '@SerialName\("created_at"\)'
require_pattern "HabitDto target_days_per_week" "$DTO_DIR/HabitDto.kt" '@SerialName\("target_days_per_week"\)'
require_pattern "HabitDto is_numerical" "$DTO_DIR/HabitDto.kt" '@SerialName\("is_numerical"\)'
require_pattern "HabitDto numerical_goal" "$DTO_DIR/HabitDto.kt" '@SerialName\("numerical_goal"\)'
require_pattern "HabitDto numerical_unit" "$DTO_DIR/HabitDto.kt" '@SerialName\("numerical_unit"\)'
require_pattern "HabitDto days_of_week_pattern" "$DTO_DIR/HabitDto.kt" '@SerialName\("days_of_week_pattern"\)'
require_pattern "HabitDto updated_at" "$DTO_DIR/HabitDto.kt" '@SerialName\("updated_at"\)'
require_pattern "HabitCompletionDto id" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("id"\)'
require_pattern "HabitCompletionDto habit_id" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("habit_id"\)'
require_pattern "HabitCompletionDto date" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("date"\)'
require_pattern "HabitCompletionDto notes" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("notes"\)'
require_pattern "HabitCompletionDto value" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("value"\)'
require_pattern "HabitCompletionDto created_at" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("created_at"\)'
require_pattern "HabitCompletionDto updated_at" "$DTO_DIR/HabitCompletionDto.kt" '@SerialName\("updated_at"\)'

if [[ "$failed" -ne 0 ]]; then
  echo "Supabase schema contract check failed." >&2
  exit 1
fi

echo "Supabase schema contract check passed."
