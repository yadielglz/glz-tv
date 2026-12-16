alter table public.devices
  add column if not exists applied_refresh_token text;

alter table public.playlists
  add column if not exists last_guide_delivery jsonb;

create or replace function public.queue_playlist_delivery(
  p_playlist_id uuid, p_owner_id uuid, p_guide_time timestamptz, p_device_ids uuid[], p_token text
) returns jsonb
language plpgsql
set search_path = public
as $$
declare
  v_ids uuid[];
  v_queued jsonb;
begin
  perform 1 from public.playlists where id = p_playlist_id and owner_id = p_owner_id for update;
  if not found then
    return jsonb_build_object('changed', true);
  end if;

  perform 1 from public.epg_guides where playlist_id = p_playlist_id and owner_id = p_owner_id
    and updated_at = p_guide_time and programme_count > 0 for share;
  if not found then
    return jsonb_build_object('changed', true);
  end if;

  select coalesce(array_agg(d.id order by d.id), '{}'::uuid[]) into v_ids
  from public.devices d
  left join public.box_groups g on g.id = d.box_group_id and g.owner_id = d.owner_id
  where d.owner_id = p_owner_id and coalesce(d.assigned_playlist_id, g.playlist_id) = p_playlist_id;

  if v_ids <> p_device_ids then
    return jsonb_build_object('changed', true);
  end if;

  with queued as (
    update public.devices d set config_version = d.config_version + 1,
      force_refresh_token = p_token, sync_status = 'queued', sync_progress = 0,
      sync_message = case when d.last_seen_at >= now() - interval '10 minutes'
        then 'Waiting for device' else 'Queued (device offline)' end, sync_updated_at = now()
    where d.owner_id = p_owner_id and d.id = any(v_ids)
      and coalesce(d.assigned_playlist_id, (
        select g.playlist_id from public.box_groups g where g.id = d.box_group_id and g.owner_id = d.owner_id
      )) = p_playlist_id
    returning d.id, d.name, d.platform, d.config_version, d.sync_updated_at
  )
  select coalesce(jsonb_agg(to_jsonb(queued) order by queued.id), '[]'::jsonb) into v_queued from queued;
  if jsonb_array_length(v_queued) <> cardinality(v_ids) then
    raise exception using errcode = '40001', message = 'Playlist delivery assignments changed';
  end if;
  update public.playlists set last_guide_delivery = jsonb_build_object(
    'token', p_token, 'deviceIds', v_ids, 'queuedAt', now(), 'guideTime', p_guide_time
  ) where id = p_playlist_id and owner_id = p_owner_id;
  return jsonb_build_object('devices', v_queued);
end;
$$;

revoke all on function public.queue_playlist_delivery(uuid, uuid, timestamptz, uuid[], text)
  from public, anon, authenticated;
grant execute on function public.queue_playlist_delivery(uuid, uuid, timestamptz, uuid[], text)
  to service_role;
