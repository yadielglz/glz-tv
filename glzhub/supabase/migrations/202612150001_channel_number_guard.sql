-- Preserve historical duplicates; reject new collisions, including concurrent writes.
-- Scope uniqueness to each playlist (different lineups may share numbers).
create or replace function public.playlist_channel_number_key(m jsonb)
returns text language plpgsql immutable set search_path = pg_catalog as $$
declare
  raw text := btrim(coalesce(m->>'tvg_chno', m->>'tvgChno', ''));
  parts text[];
begin
  if raw = '' then return null; end if;
  parts := regexp_match(raw, '^([0-9]+)([[:space:]]*[-._:][[:space:]]*([0-9]+))?$');
  if parts is null then return lower(raw); end if;
  return coalesce(nullif(ltrim(parts[1], '0'), ''), '0') ||
    case when parts[3] is null then '' else '.' || coalesce(nullif(ltrim(parts[3], '0'), ''), '0') end;
end;
$$;
create index if not exists playlist_channel_number_lookup_idx
  on public.playlist_items (playlist_id, public.playlist_channel_number_key(metadata))
  where public.playlist_channel_number_key(metadata) is not null;

create or replace function public.guard_playlist_channel_number()
returns trigger language plpgsql set search_path = pg_catalog, public as $$
declare
  number_key text := public.playlist_channel_number_key(new.metadata);
begin
  if number_key is null then return new; end if;
  if tg_op = 'UPDATE' then
    if new.playlist_id = old.playlist_id and number_key is not distinct from public.playlist_channel_number_key(old.metadata) then
      return new;
    end if;
  end if;
  -- Serialize writes for this lineup. Volatile trigger queries observe preceding
  -- committed changes under the normal PostgREST READ COMMITTED isolation level.
  perform pg_advisory_xact_lock(hashtextextended(new.playlist_id::text, 0));
  if exists (
    select 1 from public.playlist_items p
    where p.playlist_id = new.playlist_id and p.id is distinct from new.id
      and public.playlist_channel_number_key(p.metadata) = number_key
  ) then
    raise exception 'playlist_channel_number_conflict: %', number_key using errcode = '23505';
  end if;
  return new;
end;
$$;
drop trigger if exists guard_playlist_channel_number on public.playlist_items;
create trigger guard_playlist_channel_number
  before insert or update of playlist_id, metadata on public.playlist_items
  for each row execute function public.guard_playlist_channel_number();
