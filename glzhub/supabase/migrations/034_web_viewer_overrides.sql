-- 034_web_viewer_overrides.sql
-- Per-viewer Location, Home Preview Channel, Default Ticker, Language & Notes for tv.glztech.com

alter table public.web_viewers
  add column if not exists weather_location text,
  add column if not exists home_preview_channel_id text,
  add column if not exists default_ticker_enabled boolean not null default true,
  add column if not exists app_language text not null default 'en',
  add column if not exists notes text;
