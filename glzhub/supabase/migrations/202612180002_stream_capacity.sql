-- Live stream capacity: device apps report how many live streams they have open (multi-view = 2-4),
-- and web viewers hold short leases while they play live TV, so the Hub can keep the provider
-- account under its concurrent stream limit.

alter table public.devices
  add column if not exists active_stream_count integer
    check (active_stream_count is null or (active_stream_count >= 0 and active_stream_count <= 9));

create table if not exists public.stream_leases (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null,
  viewer_id uuid references public.web_viewers(id) on delete cascade,
  session_id uuid not null unique references public.web_sessions(id) on delete cascade,
  stream_count integer not null default 1 check (stream_count >= 1 and stream_count <= 4),
  label text,
  created_at timestamptz not null default now(),
  renewed_at timestamptz not null default now(),
  expires_at timestamptz not null,
  warn_until timestamptz
);

create index if not exists stream_leases_owner_active_idx
  on public.stream_leases (owner_id, expires_at);

alter table public.stream_leases enable row level security;
