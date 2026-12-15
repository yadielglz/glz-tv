-- Atomic approval of a previously previewed lineup. Preserve item IDs and all unrelated metadata.
create or replace function public.apply_playlist_channel_numbers(
  p_owner_id uuid, p_playlist_id uuid, p_snapshot jsonb, p_updates jsonb
) returns integer language plpgsql security definer set search_path = pg_catalog, public as $$
declare
  actual jsonb;
  changed integer;
begin
  -- Use the same lock as the numbering collision guard, and lock the table
  -- against concurrent writes for the short duration of the approved batch.
  lock table public.playlist_items in share row exclusive mode;
  perform pg_advisory_xact_lock(hashtextextended(p_playlist_id::text, 0));
  if not exists (select 1 from public.playlists where id=p_playlist_id and owner_id=p_owner_id) then
    raise exception 'Playlist not found';
  end if;
  select coalesce(jsonb_agg(jsonb_build_object('id',id::text,'metadata',metadata,'title',title) order by id::text), '[]'::jsonb)
    into actual from public.playlist_items where playlist_id=p_playlist_id;
  if actual is distinct from p_snapshot then
    raise exception 'Playlist changed since preview; preview again' using errcode='40001';
  end if;
  if jsonb_typeof(p_updates) is distinct from 'array' or jsonb_array_length(p_updates)>2000 then
    raise exception 'Invalid numbering update';
  end if;
  if exists (select 1 from jsonb_array_elements(p_updates) u
    where coalesce(u->>'number','') !~ '^[1-9][0-9]{3}$'
      or coalesce(u->>'mode','') not in ('auto','manual')
      or not exists(select 1 from public.playlist_items i where i.playlist_id=p_playlist_id and i.id::text=u->>'id'))
    or (select count(distinct u->>'id') from jsonb_array_elements(p_updates) u) <> jsonb_array_length(p_updates) then
    raise exception 'Invalid numbering update';
  end if;
  -- Validate the entire final state before changing any row.
  if exists (
    select 1 from public.playlist_items i
    left join jsonb_array_elements(p_updates) u on i.id::text=u->>'id'
    where i.playlist_id=p_playlist_id
    group by coalesce(u->>'number',public.playlist_channel_number_key(i.metadata))
    having count(*)>1 and coalesce(u->>'number',public.playlist_channel_number_key(i.metadata)) is not null
  ) then raise exception 'playlist_channel_number_conflict' using errcode='23505'; end if;
  -- Clear only the approved rows temporarily to allow swaps; transaction rollback
  -- restores original assignments on any failure.
  update public.playlist_items i set metadata=coalesce(i.metadata,'{}'::jsonb)-'tvg_chno'-'tvgChno'
    from jsonb_array_elements(p_updates) u where i.playlist_id=p_playlist_id and i.id::text=u->>'id';
  update public.playlist_items i set metadata=coalesce(i.metadata,'{}'::jsonb) ||
    jsonb_build_object('tvg_chno',u->>'number','numbering_mode',u->>'mode','number_locked',u->>'mode'='manual')
    from jsonb_array_elements(p_updates) u where i.playlist_id=p_playlist_id and i.id::text=u->>'id';
  get diagnostics changed = row_count;
  -- Match guide order to final numbers without replacing rows.
  with ranked as (
    select id, row_number() over (order by
      case when public.playlist_channel_number_key(metadata) ~ '^[0-9]{1,12}(\.[0-9]{1,12})?$'
        then split_part(public.playlist_channel_number_key(metadata),'.',1)::numeric end nulls last,
      case when public.playlist_channel_number_key(metadata) ~ '^[0-9]{1,12}\.[0-9]{1,12}$'
        then split_part(public.playlist_channel_number_key(metadata),'.',2)::numeric else -1 end,
      position,id) as n
    from public.playlist_items where playlist_id=p_playlist_id
  )
  update public.playlist_items i set position=ranked.n::integer from ranked where i.id=ranked.id;
  update public.playlists set updated_at=now() where id=p_playlist_id;
  return changed;
end;
$$;
revoke all on function public.apply_playlist_channel_numbers(uuid,uuid,jsonb,jsonb) from public, anon, authenticated;
grant execute on function public.apply_playlist_channel_numbers(uuid,uuid,jsonb,jsonb) to service_role;
