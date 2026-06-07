-- LoopHabit Supabase schema.
-- Apply this in the Supabase SQL editor or with the Supabase CLI.
-- The Android app uses the public publishable key only; RLS is the security boundary.

create extension if not exists pgcrypto;

create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  username text not null check (char_length(trim(username)) between 1 and 40),
  security_question text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint profiles_email_key unique (email)
);

alter table public.profiles drop constraint if exists profiles_username_key;

create table if not exists public.habits (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  title text not null check (char_length(trim(title)) between 1 and 120),
  color_hex text not null check (color_hex ~ '^#[0-9A-Fa-f]{6}$'),
  created_at timestamptz not null default now(),
  target_days_per_week integer not null default 7 check (target_days_per_week between 1 and 7),
  is_numerical boolean not null default false,
  numerical_goal double precision not null default 0 check (numerical_goal >= 0),
  numerical_unit text not null default '' check (char_length(numerical_unit) <= 24),
  days_of_week_pattern text not null default '1111111' check (days_of_week_pattern ~ '^[01]{7}$'),
  updated_at timestamptz not null default now(),
  constraint habits_id_user_id_key unique (id, user_id)
);

alter table public.habits
  add column if not exists is_numerical boolean not null default false;

alter table public.habits
  add column if not exists numerical_goal double precision not null default 0;

alter table public.habits
  add column if not exists numerical_unit text not null default '';

alter table public.habits
  add column if not exists days_of_week_pattern text not null default '1111111';

alter table public.habits drop constraint if exists habits_numerical_goal_check;
alter table public.habits
  add constraint habits_numerical_goal_check check (numerical_goal >= 0);

alter table public.habits drop constraint if exists habits_numerical_unit_check;
alter table public.habits
  add constraint habits_numerical_unit_check check (char_length(numerical_unit) <= 24);

alter table public.habits drop constraint if exists habits_days_of_week_pattern_check;
alter table public.habits
  add constraint habits_days_of_week_pattern_check check (days_of_week_pattern ~ '^[01]{7}$');

create table if not exists public.habit_completions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null,
  habit_id uuid not null,
  date date not null,
  notes text check (notes is null or char_length(notes) <= 1000),
  value double precision not null default 0 check (value >= 0),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint habit_completions_habit_id_user_id_fkey
    foreign key (habit_id, user_id) references public.habits(id, user_id) on delete cascade,
  constraint habit_completions_habit_date_key unique (habit_id, date)
);

alter table public.habit_completions
  add column if not exists value double precision not null default 0;

alter table public.habit_completions drop constraint if exists habit_completions_value_check;
alter table public.habit_completions
  add constraint habit_completions_value_check check (value >= 0);

create index if not exists habits_user_id_idx on public.habits(user_id);
create index if not exists habits_updated_at_idx on public.habits(updated_at);
create index if not exists habit_completions_user_id_idx on public.habit_completions(user_id);
create index if not exists habit_completions_habit_id_idx on public.habit_completions(habit_id);
create index if not exists habit_completions_date_idx on public.habit_completions(date);

drop trigger if exists profiles_set_updated_at on public.profiles;
create trigger profiles_set_updated_at
before update on public.profiles
for each row execute function public.set_updated_at();

drop trigger if exists habits_set_updated_at on public.habits;
create trigger habits_set_updated_at
before update on public.habits
for each row execute function public.set_updated_at();

drop trigger if exists habit_completions_set_updated_at on public.habit_completions;
create trigger habit_completions_set_updated_at
before update on public.habit_completions
for each row execute function public.set_updated_at();

alter table public.profiles enable row level security;
alter table public.habits enable row level security;
alter table public.habit_completions enable row level security;

revoke all on public.profiles from anon;
revoke all on public.habits from anon;
revoke all on public.habit_completions from anon;

grant select, insert, update, delete on public.profiles to authenticated;
grant select, insert, update, delete on public.habits to authenticated;
grant select, insert, update, delete on public.habit_completions to authenticated;

drop policy if exists "profiles_select_own" on public.profiles;
create policy "profiles_select_own"
on public.profiles for select
to authenticated
using (id = auth.uid());

drop policy if exists "profiles_insert_own" on public.profiles;
create policy "profiles_insert_own"
on public.profiles for insert
to authenticated
with check (
  id = auth.uid()
  and email = coalesce(auth.jwt() ->> 'email', '')
);

drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_update_own"
on public.profiles for update
to authenticated
using (id = auth.uid())
with check (
  id = auth.uid()
  and email = coalesce(auth.jwt() ->> 'email', '')
);

drop policy if exists "profiles_delete_own" on public.profiles;
create policy "profiles_delete_own"
on public.profiles for delete
to authenticated
using (id = auth.uid());

drop policy if exists "habits_select_own" on public.habits;
create policy "habits_select_own"
on public.habits for select
to authenticated
using (user_id = auth.uid());

drop policy if exists "habits_insert_own" on public.habits;
create policy "habits_insert_own"
on public.habits for insert
to authenticated
with check (user_id = auth.uid());

drop policy if exists "habits_update_own" on public.habits;
create policy "habits_update_own"
on public.habits for update
to authenticated
using (user_id = auth.uid())
with check (user_id = auth.uid());

drop policy if exists "habits_delete_own" on public.habits;
create policy "habits_delete_own"
on public.habits for delete
to authenticated
using (user_id = auth.uid());

drop policy if exists "habit_completions_select_own" on public.habit_completions;
create policy "habit_completions_select_own"
on public.habit_completions for select
to authenticated
using (user_id = auth.uid());

drop policy if exists "habit_completions_insert_own" on public.habit_completions;
create policy "habit_completions_insert_own"
on public.habit_completions for insert
to authenticated
with check (
  user_id = auth.uid()
  and exists (
    select 1 from public.habits
    where habits.id = habit_id
      and habits.user_id = auth.uid()
  )
);

drop policy if exists "habit_completions_update_own" on public.habit_completions;
create policy "habit_completions_update_own"
on public.habit_completions for update
to authenticated
using (user_id = auth.uid())
with check (
  user_id = auth.uid()
  and exists (
    select 1 from public.habits
    where habits.id = habit_id
      and habits.user_id = auth.uid()
  )
);

drop policy if exists "habit_completions_delete_own" on public.habit_completions;
create policy "habit_completions_delete_own"
on public.habit_completions for delete
to authenticated
using (user_id = auth.uid());

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public, auth
as $$
begin
  insert into public.profiles (id, email, username, security_question)
  values (
    new.id,
    new.email,
    coalesce(nullif(trim(new.raw_user_meta_data ->> 'username'), ''), split_part(new.email, '@', 1)),
    nullif(trim(new.raw_user_meta_data ->> 'security_question'), '')
  )
  on conflict (id) do update
    set email = excluded.email,
        username = excluded.username,
        security_question = excluded.security_question,
        updated_at = now();
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
after insert on auth.users
for each row execute function public.handle_new_user();
