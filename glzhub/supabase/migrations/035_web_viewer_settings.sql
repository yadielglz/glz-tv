-- 035_web_viewer_settings.sql
-- Adds viewer_settings JSONB to web_viewers so GLZ Hub can modify or force
-- any and all tv.glztech.com Appearance & Ticker settings per viewer.

ALTER TABLE public.web_viewers
  ADD COLUMN IF NOT EXISTS viewer_settings JSONB NOT NULL DEFAULT '{}'::jsonb;
