-- The release flag can be enabled after this additive migration is applied.
alter table public.playlists
  add column if not exists epg_write_token uuid,
  add column if not exists epg_write_expires_at timestamptz;

alter table public.epg_guides
  add column if not exists previous_object_key text;

create or replace function public.commit_managed_guide(
  p_playlist_id uuid, p_owner_id uuid, p_token uuid, p_public_url text,
  p_name text, p_source_url text, p_object_key text,
  p_channel_count integer, p_programme_count integer, p_refresh_error text
) returns jsonb
language plpgsql
set search_path = public
as $$
declare
  v_guide public.epg_guides;
  v_obsolete text;
  v_published_at timestamptz := clock_timestamp();
begin
  perform 1 from public.playlists
    where id = p_playlist_id and owner_id = p_owner_id
      and epg_write_token = p_token and epg_write_expires_at > v_published_at
    for update;
  if not found then
    raise exception using errcode = '40001', message = 'Guide refresh lease expired';
  end if;

  if p_programme_count < 1 or p_object_key is null then
    raise exception using errcode = '22023', message = 'A published guide must have programmes';
  end if;

  select previous_object_key into v_obsolete from public.epg_guides where playlist_id = p_playlist_id;
  insert into public.epg_guides (
    owner_id, playlist_id, name, source_url, object_key, channel_count, programme_count,
    updated_at, refresh_started_at, refresh_error
  ) values (
    p_owner_id, p_playlist_id, p_name, p_source_url, p_object_key, p_channel_count, p_programme_count,
    v_published_at, null, p_refresh_error
  )
  on conflict (playlist_id) do update set
    name = excluded.name, source_url = excluded.source_url, object_key = excluded.object_key,
    previous_object_key = epg_guides.object_key, xml_content = null,
    channel_count = excluded.channel_count, programme_count = excluded.programme_count,
    updated_at = excluded.updated_at, refresh_started_at = null, refresh_error = excluded.refresh_error
  returning * into v_guide;

  update public.playlists set epg_url = p_public_url, is_published = true,
    updated_at = greatest(updated_at, v_published_at)
  where id = p_playlist_id and owner_id = p_owner_id;

  return jsonb_build_object(
    'guide', jsonb_build_object('id', v_guide.id, 'name', v_guide.name, 'source_url', v_guide.source_url,
      'channel_count', v_guide.channel_count, 'programme_count', v_guide.programme_count,
      'updated_at', v_guide.updated_at, 'refresh_error', v_guide.refresh_error),
    'obsolete', v_obsolete
  );
end;
$$;

revoke all on function public.commit_managed_guide(uuid, uuid, uuid, text, text, text, text, integer, integer, text)
  from public, anon, authenticated;
grant execute on function public.commit_managed_guide(uuid, uuid, uuid, text, text, text, text, integer, integer, text)
  to service_role;

create or replace function public.apply_guide_mappings(
  p_playlist_id uuid, p_owner_id uuid, p_matches jsonb
) returns integer
language plpgsql
set search_path = public
as $$
declare
  v_updated integer;
begin
  update public.playlist_items i
  set metadata = jsonb_set(coalesce(i.metadata, '{}'::jsonb), '{tvg_id}', to_jsonb(m.tvg_id))
  from jsonb_to_recordset(p_matches) as m(id uuid, previous jsonb, tvg_id text)
  join public.playlists p on p.id = p_playlist_id and p.owner_id = p_owner_id
  where i.playlist_id = p.id and i.id = m.id
    and i.metadata is not distinct from m.previous
    and nullif(btrim(i.metadata->>'tvg_id'), '') is null
    and nullif(btrim(m.tvg_id), '') is not null;
  get diagnostics v_updated = row_count;
  return v_updated;
end;
$$;

revoke all on function public.apply_guide_mappings(uuid, uuid, jsonb) from public, anon, authenticated;
grant execute on function public.apply_guide_mappings(uuid, uuid, jsonb) to service_role;
