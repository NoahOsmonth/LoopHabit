# LoopHabit Database Map

Apply `migrations/0001_loophabit_schema.sql` to create the remote database.

## `profiles`

One row per Supabase Auth user.

| column | type | saved value |
| --- | --- | --- |
| `id` | `uuid` | Supabase `auth.users.id`; primary key and row owner |
| `email` | `text` | User email from Supabase Auth |
| `username` | `text` | Display username; not used as a global security boundary |
| `security_question` | `text` | Optional legacy question label only |
| `created_at` | `timestamptz` | Server creation timestamp |
| `updated_at` | `timestamptz` | Server update timestamp |

Example row:

| id | email | username | security_question |
| --- | --- | --- | --- |
| `00000000-0000-0000-0000-000000000123` | `user@example.com` | `sarino` | `Favorite color?` |

## `habits`

One row per habit for the signed-in user.

| column | type | saved value |
| --- | --- | --- |
| `id` | `uuid` | Remote habit id, stored in Room as `Habit.remoteId`; generated as a UUID before sync |
| `user_id` | `uuid` | Supabase Auth user id; RLS owner |
| `title` | `text` | Habit title |
| `color_hex` | `text` | Six-digit UI color like `#06D6A0` |
| `created_at` | `timestamptz` | Local creation time converted to ISO timestamp |
| `target_days_per_week` | `integer` | Target days, constrained to `1..7` |
| `is_numerical` | `boolean` | Whether completion uses a numeric progress value |
| `numerical_goal` | `double precision` | Daily numeric goal; non-negative |
| `numerical_unit` | `text` | Short display unit such as `pages` or `minutes` |
| `days_of_week_pattern` | `text` | Seven-character active/rest-day pattern, Monday first |
| `updated_at` | `timestamptz` | Server update timestamp |

Example row:

| id | user_id | title | color_hex | target_days_per_week | is_numerical | numerical_goal | numerical_unit | days_of_week_pattern |
| --- | --- | --- | --- | ---: | --- | ---: | --- | --- |
| `7b9b1f6c-742b-5c52-8d3d-e7b2f2a6a111` | `00000000-0000-0000-0000-000000000123` | `Read` | `#06D6A0` | `5` | `true` | `20` | `pages` | `1111100` |

## `habit_completions`

One row per completed habit date.

| column | type | saved value |
| --- | --- | --- |
| `id` | `uuid` | Remote completion id, stored in Room as `HabitCompletion.remoteId` |
| `user_id` | `uuid` | Supabase Auth user id; RLS owner |
| `habit_id` | `uuid` | Parent remote habit id |
| `date` | `date` | Completion date, `YYYY-MM-DD` |
| `notes` | `text` | Optional note, constrained to 1000 characters |
| `value` | `double precision` | Optional numeric progress value; non-negative |
| `created_at` | `timestamptz` | Server creation timestamp |
| `updated_at` | `timestamptz` | Server update timestamp |

Example row:

| id | user_id | habit_id | date | notes | value |
| --- | --- | --- | --- | --- | ---: |
| `3cf86f8a-8e63-5ce9-91f3-66dd8e40a222` | `00000000-0000-0000-0000-000000000123` | `7b9b1f6c-742b-5c52-8d3d-e7b2f2a6a111` | `2026-06-06` | `Done after breakfast` | `24` |
