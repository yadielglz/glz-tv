-- 033_web_viewers.sql
-- GLZ Hub-managed Web Viewers & Sessions for tv.glztech.com (iOS PWA & Desktop Web TV)

create table if not exists public.web_viewers (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null,
  display_name text not null,
  username text not null,
  pin_hash text not null,
  pin_salt text not null,
  invite_token text not null unique,
  site_id uuid references public.sites(id) on delete set null,
  playlist_id uuid references public.playlists(id) on delete set null,
  box_group_id uuid references public.box_groups(id) on delete set null,
  allow_live_tv boolean not null default true,
  allow_movies boolean not null default true,
  allow_radio boolean not null default true,
  allow_multiview boolean not null default true,
  max_streams integer not null default 1 check (max_streams >= 1 and max_streams <= 4),
  status text not null default 'active' check (status in ('active', 'paused', 'revoked')),
  expires_at timestamptz,
  last_seen_at timestamptz,
  current_activity text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create unique index if not exists web_viewers_username_lower_idx
  on public.web_viewers (lower(username));

create index if not exists web_viewers_owner_idx
  on public.web_viewers (owner_id, created_at desc);

create table if not exists public.web_sessions (
  id uuid primary key default gen_random_uuid(),
  viewer_id uuid not null references public.web_viewers(id) on delete cascade,
  token_hash text not null unique,
  device_label text,
  created_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  expires_at timestamptz not null,
  revoked_at timestamptz
);

create index if not exists web_sessions_viewer_active_idx
  on public.web_sessions (viewer_id, created_at asc)
  where revoked_at is null;

alter table public.web_viewers enable row level security;
alter table public.web_sessions enable row level security;
