-- 036_subscriber_sync.sql
-- Cross-device cloud sync for subscriber Favorites, Continue Watching (VOD resume),
-- and EPG Show Reminders across Android TV, Roku, and Web TV (tv.glztech.com).
-- Also updates default column values away from legacy hospitality copy without
-- renaming or dropping any existing columns.

create table if not exists public.subscriber_sync_state (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null,
  sync_key text not null,
  favorites jsonb not null default '[]'::jsonb,
  vod_progress jsonb not null default '{}'::jsonb,
  reminders jsonb not null default '[]'::jsonb,
  updated_at timestamptz not null default now(),
  unique (owner_id, sync_key)
);

create index if not exists subscriber_sync_state_owner_key_idx
  on public.subscriber_sync_state (owner_id, sync_key);

alter table public.subscriber_sync_state enable row level security;

-- Update default display strings for newly created records (existing rows & API keys untouched)
alter table if exists public.devices
  alter column guest_name set default 'Viewer';

alter table if exists public.guest_experience_profiles
  alter column property_name set default 'GLZ TV',
  alter column welcome_message set default 'Live TV, Movies, Sports & Radio.';
