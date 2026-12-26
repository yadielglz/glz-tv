-- What a device says about its own app (Android version, how its last update went), and the problems it reports:
-- crashes and channels that don't play. One row per device and problem, counted.
alter table public.devices add column if not exists app_health jsonb;

create table if not exists public.device_problems (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null,
  device_id uuid not null references public.devices(id) on delete cascade,
  kind text not null check (kind in ('crash', 'channel')),
  problem_key text not null,
  title text not null,
  detail text not null default '',
  app_version text,
  times integer not null default 1,
  first_at timestamptz not null default now(),
  last_at timestamptz not null default now(),
  unique (device_id, kind, problem_key)
);

create index if not exists device_problems_owner_last_idx on public.device_problems (owner_id, last_at desc);

-- Only the Worker reads and writes it.
alter table public.device_problems enable row level security;
revoke all on public.device_problems from anon, authenticated;
