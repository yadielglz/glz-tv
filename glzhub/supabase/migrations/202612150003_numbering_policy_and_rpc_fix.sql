-- Forward migration 202612150003:
-- 1. Fix empty-string tvg_chno masking tvgChno in playlist_channel_number_key.
-- 2. Add persistent playlists.numbering_policy ('regional' | 'curated' | 'manual') and backfill Main Playlist to 'curated'.
-- 3. Upgrade apply_playlist_channel_numbers to drop global LOCK TABLE on playlist_items, enforce curated policy in SQL,
--    support compact v2 snapshot verification (alongside legacy v1 array), and persist inferred station metadata.

create or replace function public.playlist_channel_number_key(m jsonb)
returns text language plpgsql immutable set search_path = pg_catalog as $$
declare
  raw text := btrim(coalesce(nullif(btrim(m->>'tvg_chno'), ''), nullif(btrim(m->>'tvgChno'), ''), ''));
  parts text[];
begin
  if raw = '' then return null; end if;
  parts := regexp_match(raw, '^([0-9]+)([[:space:]]*[-._:][[:space:]]*([0-9]+))?$');
  if parts is null then return lower(raw); end if;
  return coalesce(nullif(ltrim(parts[1], '0'), ''), '0') ||
    case when parts[3] is null then '' else '.' || coalesce(nullif(ltrim(parts[3], '0'), ''), '0') end;
end;
$$;

alter table public.playlists
  add column if not exists numbering_policy text not null default 'regional';

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'playlists_numbering_policy_check'
      and conrelid = 'public.playlists'::regclass
  ) then
    alter table public.playlists
      add constraint playlists_numbering_policy_check
      check (numbering_policy in ('regional', 'curated', 'manual'));
  end if;
end;
$$;

-- Backfill curated policy onto any Main Playlist lineup so renaming it later preserves protection.
update public.playlists
set numbering_policy = 'curated'
where numbering_policy = 'regional'
  and btrim(regexp_replace(
        lower(regexp_replace(btrim(coalesce(title, '')), '\.m3u8?$', '', 'i')),
        '[^a-z0-9]+', ' ', 'g'
      )) in (
    'main',
    'main playlist',
    'main list',
    'glz main',
    'glz main list',
    'glz main playlist',
    'glz tv main',
    'glz tv main playlist',
    'glz tv main list'
  );

create or replace function public.apply_playlist_channel_numbers(
  p_owner_id uuid, p_playlist_id uuid, p_snapshot jsonb, p_updates jsonb
) returns integer language plpgsql security definer set search_path = pg_catalog, public as $$
declare
  v_policy text;
  actual jsonb;
  changed integer;
begin
  -- Per-playlist transactional serialization without locking unrelated playlists across playlist_items.
  perform pg_advisory_xact_lock(hashtextextended(p_playlist_id::text, 0));

  select numbering_policy into v_policy
  from public.playlists
  where id = p_playlist_id and owner_id = p_owner_id
  for update;

  if not found then
    raise exception 'Playlist not found';
  end if;

  if v_policy = 'curated' then
    raise exception 'Curated playlist numbering is protected' using errcode = '42501';
  end if;

  -- Support compact v2 snapshot (immune to concurrent background EPG tvg_id enrichment) and legacy v1 array snapshot.
  if jsonb_typeof(p_snapshot) = 'object' and coalesce(p_snapshot->>'kind', '') = 'v2' then
    select coalesce(
      jsonb_agg(
        jsonb_build_object(
          'id', id::text,
          'chno', coalesce(public.playlist_channel_number_key(metadata), ''),
          'locked', coalesce((metadata->>'number_locked')::boolean, false),
          'title', title
        ) order by id::text
      ),
      '[]'::jsonb
    )
    into actual
    from public.playlist_items
    where playlist_id = p_playlist_id;

    if actual is distinct from coalesce(p_snapshot->'items', '[]'::jsonb) then
      raise exception 'Playlist changed since preview; preview again' using errcode = '40001';
    end if;
  else
    select coalesce(
      jsonb_agg(jsonb_build_object('id', id::text, 'metadata', metadata, 'title', title) order by id::text),
      '[]'::jsonb
    )
    into actual
    from public.playlist_items
    where playlist_id = p_playlist_id;

    if actual is distinct from p_snapshot then
      raise exception 'Playlist changed since preview; preview again' using errcode = '40001';
    end if;
  end if;

  if jsonb_typeof(p_updates) is distinct from 'array' or jsonb_array_length(p_updates) > 2000 then
    raise exception 'Invalid numbering update';
  end if;

  if exists (
    select 1 from jsonb_array_elements(p_updates) u
    where (coalesce(u->>'number', '') <> '' and coalesce(u->>'number', '') !~ '^[1-9][0-9]{3}$')
      or coalesce(u->>'mode', '') not in ('auto', 'manual')
      or (coalesce(u->>'number', '') = '' and coalesce(u->>'keep_unnumbered', 'false') <> 'true')
      or not exists (
        select 1 from public.playlist_items i
        where i.playlist_id = p_playlist_id and i.id::text = u->>'id'
      )
  ) or (
    select count(distinct u->>'id') from jsonb_array_elements(p_updates) u
  ) <> jsonb_array_length(p_updates) then
    raise exception 'Invalid numbering update';
  end if;

  -- Validate the entire final state before mutating any row.
  if exists (
    select 1
    from public.playlist_items i
    left join jsonb_array_elements(p_updates) u on i.id::text = u->>'id'
    where i.playlist_id = p_playlist_id
    group by coalesce(nullif(u->>'number', ''), public.playlist_channel_number_key(i.metadata))
    having count(*) > 1
       and coalesce(nullif(u->>'number', ''), public.playlist_channel_number_key(i.metadata)) is not null
  ) then
    raise exception 'playlist_channel_number_conflict' using errcode = '23505';
  end if;

  -- Clear approved rows temporarily to permit atomic swaps without tripping the per-row trigger.
  update public.playlist_items i
  set metadata = coalesce(i.metadata, '{}'::jsonb) - 'tvg_chno' - 'tvgChno'
  from jsonb_array_elements(p_updates) u
  where i.playlist_id = p_playlist_id and i.id::text = u->>'id';

  -- Apply approved numbers, lock state, and inferred station/category provenance while stripping transient keys.
  update public.playlist_items i
  set metadata = (
    (coalesce(i.metadata, '{}'::jsonb) - 'tvgChno' - 'numbering_reset' - 'numbering_expected' - 'numbering_title')
    || case when jsonb_typeof(u->'meta') = 'object' then (u->'meta') else '{}'::jsonb end
    || case
         when coalesce(u->>'number', '') <> '' then
           jsonb_build_object(
             'tvg_chno', u->>'number',
             'numbering_mode', u->>'mode',
             'number_locked', coalesce((u->>'locked')::boolean, (u->>'mode') = 'manual')
           )
         else
           jsonb_build_object(
             'numbering_mode', u->>'mode',
             'number_locked', coalesce((u->>'locked')::boolean, false)
           )
       end
  )
  from jsonb_array_elements(p_updates) u
  where i.playlist_id = p_playlist_id and i.id::text = u->>'id';

  get diagnostics changed = row_count;

  -- Reorder playlist positions to match final numeric channel order.
  with ranked as (
    select id, row_number() over (order by
      case when public.playlist_channel_number_key(metadata) ~ '^[0-9]{1,12}(\.[0-9]{1,12})?$'
        then split_part(public.playlist_channel_number_key(metadata), '.', 1)::numeric end nulls last,
      case when public.playlist_channel_number_key(metadata) ~ '^[0-9]{1,12}\.[0-9]{1,12}$'
        then split_part(public.playlist_channel_number_key(metadata), '.', 2)::numeric else -1 end,
      position, id) as n
    from public.playlist_items
    where playlist_id = p_playlist_id
  )
  update public.playlist_items i
  set position = ranked.n::integer
  from ranked
  where i.id = ranked.id;

  update public.playlists set updated_at = now() where id = p_playlist_id;
  return changed;
end;
$$;

revoke all on function public.apply_playlist_channel_numbers(uuid, uuid, jsonb, jsonb) from public, anon, authenticated;
grant execute on function public.apply_playlist_channel_numbers(uuid, uuid, jsonb, jsonb) to service_role;
