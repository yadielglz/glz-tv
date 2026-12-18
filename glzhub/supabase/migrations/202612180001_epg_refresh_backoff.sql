-- Additive: lets the 15-minute auto EPG sweep back off playlists whose rebuild keeps failing,
-- so one failing playlist can no longer be re-selected every tick and starve all the others.
alter table public.epg_guides
  add column if not exists refresh_attempted_at timestamptz,
  add column if not exists refresh_failure_count integer not null default 0;
