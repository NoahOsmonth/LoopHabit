# LoopHabit Supabase Setup

Apply `migrations/0001_loophabit_schema.sql` to the Supabase project before testing sync.

The Android app uses Supabase Auth for passwords and the public publishable key for client access. That public key cannot create tables; run the migration from the Supabase SQL editor or with the Supabase CLI while authenticated to the project.

Useful local checks:

```bash
./scripts/check_supabase_schema_contract.sh
./scripts/verify_supabase_public_api.sh
SUPABASE_DB_URL='postgresql://...' ./scripts/apply_supabase_migration.sh
SUPABASE_TEST_EMAIL='person@example.com' SUPABASE_TEST_PASSWORD='...' ./scripts/verify_supabase_public_api.sh
SUPABASE_TEST_EMAIL='person@example.com' SUPABASE_TEST_PASSWORD='...' ./scripts/smoke_supabase_crud.sh
```

`verify_supabase_public_api.sh` checks that Auth is reachable, the app tables exist in PostgREST, anonymous table access is denied, and authenticated reads can decode the expected columns when test credentials are supplied. `smoke_supabase_crud.sh` uses the same publishable key as the app plus a confirmed test user to upsert, read, and delete one habit and completion through RLS.

Tables:

- `profiles`: one row per `auth.users.id`, with email, username, and optional security-question label.
- `habits`: one row per habit, owned by `user_id = auth.uid()`, with the UUID `id` stored locally as `Habit.remoteId`; includes numerical goal metadata and the active/rest-day pattern.
- `habit_completions`: one row per habit/date completion, owned by `user_id = auth.uid()`, with the UUID `id` stored locally as `HabitCompletion.remoteId`; includes optional notes and numeric progress value.

Security:

- Row level security is enabled on every public table.
- `anon` has no table grants.
- `authenticated` can only select/insert/update/delete rows where the row owner matches `auth.uid()`.
- Local passwords and security-answer hashes are not synced. Supabase Auth stores credentials and sends password reset emails.
- Android cloud backup is disabled for this app, and backup rule files exclude the local Room database and shared preferences.
