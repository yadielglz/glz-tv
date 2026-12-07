// Authenticated Hub UI; receivers receive only the selected media URL, never Hub credentials.
export const LIVE_EVENTS_GROUP = "Live Events";

function resolveLiveEventStreamUrl(event) {
  const primary = typeof event?.stream_url === "string" ? event.stream_url.trim() : "";
  const backup = typeof event?.backup_stream_url === "string" && /^https?:\/\//i.test(event.backup_stream_url.trim())
    ? event.backup_stream_url.trim()
    : (typeof event?.metadata?.backup_stream_url === "string" && /^https?:\/\//i.test(event.metadata.backup_stream_url.trim())
      ? event.metadata.backup_stream_url.trim()
      : "");
  const primaryOffline = event?.is_online === false || String(event?.is_online) === "false";
  if (primaryOffline) {
    const bothOffline = String(event?.health_status || "").toLowerCase().includes("primary + backup");
    if (!backup || bothOffline) return "";
    return backup;
  }
  return primary || backup;
}

export function liveEventChannels(events = [], now = Date.now()) {
  if (!Array.isArray(events)) return [];
  return events
    .filter(event => {
      if (!event || event.status === "disabled" || event.status === "expired") return false;
      const streamUrl = resolveLiveEventStreamUrl(event);
      if (!streamUrl) return false;
      const start = new Date(event.start_time).getTime();
      const rawEnd = new Date(event.end_time).getTime();
      if (Number.isFinite(start) && Number.isFinite(rawEnd)) {
        const rawDuration = rawEnd - start;
        const end = (rawDuration > 0 && rawDuration <= 12 * 3600_000) ? rawEnd : start + 3 * 3600_000;
        const preHours = Number.isFinite(Number(event.pre_buffer_hours)) ? Math.min(Math.max(Number(event.pre_buffer_hours), 0), 6) : 0.5;
        const postHours = Number.isFinite(Number(event.post_buffer_hours)) ? Math.min(Math.max(Number(event.post_buffer_hours), 0), 6) : 0.5;
        if (now < (start - preHours * 3600_000) || now > (end + postHours * 3600_000)) return false;
      }
      return true;
    })
    .map(event => {
      const id = String(event.id || event.tvg_id || event.title || "event");
      return {
        id,
        key: `event:${id}`,
        title: event.title || "Live Event",
        media_url: resolveLiveEventStreamUrl(event),
        group: LIVE_EVENTS_GROUP,
        logo: event.logo_url || "",
        isLiveEvent: true,
        sportLeague: event.sport_league || "",
        metadata: {
          tvg_chno: event.channel_number || "",
          tvg_id: event.tvg_id || "",
          group: LIVE_EVENTS_GROUP,
          sport_league: event.sport_league || "",
          original_group: event.group_title || ""
        }
      };
    });
}

function parseChannelNumberSortKey(raw) {
  const str = String(raw ?? "").trim();
  if (!str) return null;
  const match = str.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?/);
  if (!match) return null;
  return [parseInt(match[1], 10), match[2] !== undefined ? parseInt(match[2], 10) : -1];
}

function compareLivePlaylistItems(a, b) {
  const metaA = a?.metadata && typeof a.metadata === "object" ? a.metadata : {};
  const metaB = b?.metadata && typeof b.metadata === "object" ? b.metadata : {};
  const keyA = parseChannelNumberSortKey(metaA.tvg_chno ?? metaA.tvgChno);
  const keyB = parseChannelNumberSortKey(metaB.tvg_chno ?? metaB.tvgChno);
  if (keyA && keyB) {
    if (keyA[0] !== keyB[0]) return keyA[0] - keyB[0];
    if (keyA[1] !== keyB[1]) return keyA[1] - keyB[1];
  } else if (keyA) {
    return -1;
  } else if (keyB) {
    return 1;
  }
  const posDiff = Number(a?.position || 0) - Number(b?.position || 0);
  if (posDiff !== 0) return posDiff;
  return String(a?.title || "").localeCompare(String(b?.title || ""), undefined, { numeric: true, sensitivity: "base" });
}

export function liveChannels(playlists, playlistId = "", events = [], now = Date.now()) {
  const activeEvents = !playlistId || playlistId === "__live_events__" ? liveEventChannels(events, now) : [];
  if (playlistId === "__live_events__") return activeEvents;
  const playlistItems = (playlists || []).filter(p => playlistId ? p.id === playlistId : p.is_published !== false)
    .flatMap(p => [...(p.playlist_items || [])].sort(compareLivePlaylistItems)
      .filter(item => item.metadata?.hidden !== true && item.metadata?.hidden !== "true" && item.metadata?.radio !== true && item.metadata?.radio !== "true")
      .map(item => ({ ...item, key: `${p.id}:${item.id}`, group: item.metadata?.group || p.title || "TV", logo: item.metadata?.tvg_logo || item.metadata?.tvgLogo || p.artwork_url || "" })));
  return [...activeEvents, ...playlistItems];
}

export function mediaType(url) {
  const path = new URL(url).pathname.toLowerCase();
  if (path.endsWith(".mpd")) return "application/dash+xml";
  if (path.endsWith(".mp4") || path.endsWith(".m4v")) return "video/mp4";
  if (path.endsWith(".webm")) return "video/webm";
  return "application/x-mpegURL";
}

export function createLiveTV({ api, stopPreview }) {
  const $ = id => document.getElementById(id);
  const video = $("liveVideo");
  let playlists = [], events = [], channels = [], selected = null, hls = null, generation = 0, catalogGeneration = 0;
  let context = null, remote = null, controller = null, castLoading = null, visible = false;
  let castBusy = false;
  let captionBusy = false, captionRenderKey = "", captionMedia = null;
  const status = message => { $("liveStatus").textContent = message; };
  const session = () => context?.getCurrentSession();
  const connected = () => Boolean(session());
  const option = (value, label) => new Option(label, value);

  const captionLabel = (track, index) => track.name || track.label || track.language || track.lang || `Track ${index + 1}`;
  const isText = track => track.type === "TEXT";
  const onMediaUpdate = () => syncCaptions();

  function syncCaptions() {
    const media = connected() ? session()?.getMediaSession?.() : null;
    if (media !== captionMedia) {
      captionMedia?.removeUpdateListener?.(onMediaUpdate);
      captionMedia = media;
      captionMedia?.addUpdateListener?.(onMediaUpdate);
    }
    let tracks = [], active = "off";
    if (connected()) {
      const all = media?.media?.tracks || remote?.mediaInfo?.tracks || [];
      tracks = castBusy || remote?.isMediaLoaded === false || media?.playerState === "IDLE" ? [] : all.filter(isText).map((track, index) => ({ value: `cast:${track.trackId}`, label: captionLabel(track, index) }));
      const activeIds = media?.activeTrackIds || [];
      active = tracks.find(track => activeIds.includes(Number(track.value.slice(5))))?.value || "off";
    } else if (selected && visible) {
      tracks = (hls?.subtitleTracks || []).map((track, index) => ({ value: `hls:${index}`, label: captionLabel(track, index) }));
      // Native tracks include in-band CEA captions discovered while HLS plays.
      Array.from(video.textTracks || []).forEach((track, index) => {
        if (!["captions", "subtitles"].includes(track.kind)) return;
        // HLS manifest subtitles use HLS.js selection so their segments are loaded.
        if (hls?.subtitleTracks?.length && track.kind === "subtitles") return;
        tracks.push({ value: `native:${index}`, label: captionLabel(track, index) });
        if (track.mode === "showing") active = `native:${index}`;
      });
      if (hls?.subtitleDisplay !== false && hls?.subtitleTrack >= 0 && tracks.some(t => t.value === `hls:${hls.subtitleTrack}`)) active = `hls:${hls.subtitleTrack}`;
    }
    $("liveCaptionLabel").textContent = connected() ? "CC · Captions on TV" : "CC · Captions on this device";
    const key = JSON.stringify([tracks, active, castBusy, captionBusy]);
    if (key !== captionRenderKey) {
      captionRenderKey = key;
      $("liveCaptions").replaceChildren(option("off", "Off"), ...tracks.map(t => option(t.value, t.label)));
      $("liveCaptions").value = active;
      $("liveCaptions").disabled = !tracks.length || castBusy || captionBusy;
    }
    $("liveCaptionHelp").textContent = castBusy ? "Loading caption tracks from TV…" : tracks.length
      ? "Choose a language or Off. Available captions depend on the channel."
      : "No caption tracks reported. Captions may appear after the channel starts playing.";
  }

  async function changeCaptions() {
    const value = $("liveCaptions").value;
    if (connected()) {
      const media = session()?.getMediaSession?.();
      if (!media) { syncCaptions(); return; }
      const token = generation;
      // Preserve any active audio/video track IDs while replacing only text tracks.
      const textIds = (media.media?.tracks || []).filter(isText).map(t => t.trackId);
      const activeIds = (media.activeTrackIds || []).filter(id => !textIds.includes(id));
      if (value !== "off") {
        const id = Number(value.slice(5));
        if (!textIds.includes(id)) { syncCaptions(); return; }
        activeIds.push(id);
      }
      captionBusy = true; syncCaptions();
      try {
        await new Promise((resolve, reject) => media.editTracksInfo(new chrome.cast.media.EditTracksInfoRequest(activeIds), resolve, reject));
      } catch {
        if (token === generation && media === session()?.getMediaSession?.()) status("Could not change TV captions. Please try again; this channel or TV may not support that track.");
      } finally { captionBusy = false; syncCaptions(); }
    } else {
      if (hls) { hls.subtitleTrack = value.startsWith("hls:") ? Number(value.slice(4)) : -1; hls.subtitleDisplay = value.startsWith("hls:"); }
      Array.from(video.textTracks || []).forEach((track, index) => {
        if (value.startsWith("hls:") && track.kind === "subtitles") return;
        if (["captions", "subtitles"].includes(track.kind)) track.mode = value === `native:${index}` ? "showing" : "disabled";
      });
      syncCaptions();
    }
  }

  function stopLocal() {
    generation++;
    hls?.destroy(); hls = null;
    video.pause(); video.removeAttribute("src"); video.load();
    syncCaptions();
  }

  function render() {
    const query = $("liveSearch").value.trim().toLowerCase();
    const group = $("liveGroup").value;
    const shown = channels.filter(c => (!group || c.group === group) &&
      `${c.title} ${c.metadata?.callsign || ""} ${c.metadata?.tvg_chno || ""} ${c.group} ${c.sportLeague || ""} ${c.metadata?.original_group || ""}`.toLowerCase().includes(query));
    const list = $("liveChannels"); list.replaceChildren();
    $("liveCount").textContent = `${shown.length} channels`;
    $("liveEmpty").hidden = shown.length > 0;
    for (const channel of shown) {
      const button = document.createElement("button");
      button.type = "button"; button.className = channel.isLiveEvent ? "live-channel live-event-channel" : "live-channel";
      button.setAttribute("aria-pressed", String(selected?.key === channel.key));
      const artwork = document.createElement("span"); artwork.className = "live-artwork";
      artwork.textContent = String(channel.metadata?.callsign || channel.title || "TV").slice(0, 2).toUpperCase();
      try {
        if (channel.logo && new URL(channel.logo).protocol === "https:") {
          const img = document.createElement("img"); img.src = channel.logo; img.alt = ""; img.loading = "lazy"; img.referrerPolicy = "no-referrer";
          img.addEventListener("error", () => img.remove()); artwork.append(img);
        }
      } catch { /* Keep initials for invalid artwork URLs. */ }
      const text = document.createElement("span"); text.className = "live-channel-label";
      const displayName = channel.metadata?.callsign ? `${channel.metadata.callsign}${channel.title && channel.title.toLowerCase() !== channel.metadata.callsign.toLowerCase() ? ` · ${channel.title}` : ""}` : (channel.title || "Untitled channel");
      const title = document.createElement("strong"); title.textContent = `${channel.metadata?.tvg_chno ? `${channel.metadata.tvg_chno} · ` : ""}${displayName}`;
      const detail = document.createElement("small");
      if (channel.isLiveEvent) {
        const badge = document.createElement("span");
        badge.className = "live-event-badge";
        badge.textContent = "LIVE EVENT";
        detail.append(badge, document.createTextNode(channel.sportLeague ? ` ${channel.sportLeague} · ${channel.group}` : ` ${channel.group}`));
      } else {
        detail.textContent = channel.group;
      }
      text.append(title, detail); button.append(artwork, text);
      button.addEventListener("click", () => selectChannel(channel)); list.append(button);
    }
  }

  function filterPlaylist() {
    channels = liveChannels(playlists, $("livePlaylist").value, events);
    const groups = [...new Set(channels.map(c => c.group))].sort((a, b) => {
      if (a === LIVE_EVENTS_GROUP) return -1;
      if (b === LIVE_EVENTS_GROUP) return 1;
      return a.localeCompare(b);
    });
    $("liveGroup").replaceChildren(option("", "All groups"), ...groups.map(g => option(g, g)));
    render();
  }

  async function load() {
    const request = ++catalogGeneration;
    $("liveReload").disabled = true; status("Loading your published TV playlists…");
    try {
      const [result, eventResult] = await Promise.all([
        api("/api/v1/admin/playlists"),
        api("/api/v1/admin/event-channels").catch(() => ({ events: [] }))
      ]);
      if (request !== catalogGeneration) return;
      playlists = result.playlists || [];
      events = Array.isArray(eventResult?.events) ? eventResult.events : [];
      const previous = $("livePlaylist").value;
      const published = playlists.filter(p => p.is_published !== false);
      const activeEventCount = liveEventChannels(events).length;
      const playlistOptions = [option("", "All published playlists")];
      if (activeEventCount > 0) {
        playlistOptions.push(option("__live_events__", `Live Events (${activeEventCount})`));
      }
      playlistOptions.push(...published.map(p => option(p.id, p.title)));
      $("livePlaylist").replaceChildren(...playlistOptions);
      if (published.some(p => p.id === previous) || (previous === "__live_events__" && activeEventCount > 0)) {
        $("livePlaylist").value = previous;
      }
      filterPlaylist();
      if (!selected) status(channels.length ? "Choose a channel to watch or cast." : "Publish a TV playlist in Playlist Studio to start watching.");
      else updateCast();
    } catch { if (request === catalogGeneration) status("Could not load channels. Check your sign-in and tap Refresh."); }
    finally { if (request === catalogGeneration) $("liveReload").disabled = false; }
  }

  async function playLocal() {
    stopLocal();
    if (!selected || !visible) return;
    const token = generation;
    let url, type;
    try {
      url = new URL(selected.media_url);
      if (!["http:", "https:"].includes(url.protocol) || url.username || url.password) throw new Error();
      type = mediaType(url.href);
    } catch { status("This channel has an invalid or unsupported stream URL."); return; }
    if (location.protocol === "https:" && url.protocol === "http:") {
      status("This channel uses HTTP. Phone playback needs an HTTPS stream; you can try Cast to play it on the TV."); return;
    }
    if (type === "application/dash+xml") { status("This DASH channel can be tried using Cast. Phone playback supports HLS and direct video."); return; }
    status("Connecting…");
    const play = () => video.play().catch(() => { if (token === generation) status("Tap Play on the video to start."); });
    if (type === "application/x-mpegURL" && !video.canPlayType(type) && window.Hls?.isSupported()) {
      hls = new window.Hls();
      for (const event of [window.Hls.Events.SUBTITLE_TRACKS_UPDATED, window.Hls.Events.SUBTITLE_TRACK_SWITCH]) {
        if (event) hls.on(event, () => { if (token === generation) syncCaptions(); });
      }
      hls.on(window.Hls.Events.MANIFEST_PARSED, () => { if (token === generation) play(); });
      hls.on(window.Hls.Events.ERROR, (_event, data) => {
        if (data.fatal && token === generation) { stopLocal(); status("Unable to play this channel. The stream may be offline, require special headers, or block browser playback (CORS)."); }
      });
      hls.loadSource(url.href); hls.attachMedia(video);
    } else if (type === "application/x-mpegURL" && !video.canPlayType(type)) {
      status("HLS playback could not load. Refresh or try Cast.");
    } else { video.src = url.href; play(); }
  }

  async function selectChannel(channel) {
    selected = channel; stopPreview();
    $("liveNow").textContent = channel.title || "Untitled channel";
    $("liveStop").disabled = false; render();
    if (connected()) await castSelected(); else await playLocal();
  }

  async function castSelected() {
    if (!selected || !session()) return;
    stopLocal(); const token = generation;
    try {
      const url = new URL(selected.media_url);
      if (!["https:", "http:"].includes(url.protocol) || url.username || url.password) throw new Error();
      const media = new chrome.cast.media.MediaInfo(url.href, mediaType(url.href));
      media.streamType = chrome.cast.media.StreamType.LIVE;
      media.metadata = new chrome.cast.media.GenericMediaMetadata();
      media.metadata.title = selected.title || "Glz TV";
      media.metadata.subtitle = selected.group;
      try {
        if (selected.logo && new URL(selected.logo).protocol === "https:") media.metadata.images = [new chrome.cast.Image(selected.logo)];
      } catch { /* Optional artwork must never prevent a valid stream from casting. */ }
      const request = new chrome.cast.media.LoadRequest(media); request.autoplay = true;
      castBusy = true; $("liveChannels").inert = true; updateCast(); status("Loading channel on TV…");
      await session().loadMedia(request);
      if (token === generation) status(`Casting to ${session()?.getCastDevice().friendlyName || "TV"}. Choose another channel here to switch.`);
    } catch { if (token === generation) status("TV could not load this stream. Check that the TV can reach it and that its format, CORS, and authentication support casting."); }
    finally { castBusy = false; $("liveChannels").inert = false; updateCast(); }
  }

  function updateCast() {
    const isConnected = connected();
    $("liveCast").disabled = !context || castBusy;
    $("liveCast").textContent = isConnected ? `Casting · ${session().getCastDevice().friendlyName}` : "Cast to TV";
    $("liveDisconnect").hidden = !isConnected;
    $("liveRemotePause").hidden = !isConnected;
    $("liveRemotePause").disabled = castBusy || !remote?.isMediaLoaded || !remote?.canPause;
    $("liveRemotePause").textContent = remote?.isPaused ? "Resume TV" : "Pause TV";
    syncCaptions();
  }

  function initCast() {
    if (context || !window.cast?.framework || !window.chrome?.cast) return;
    context = cast.framework.CastContext.getInstance();
    context.setOptions({ receiverApplicationId: chrome.cast.media.DEFAULT_MEDIA_RECEIVER_APP_ID, autoJoinPolicy: chrome.cast.AutoJoinPolicy.ORIGIN_SCOPED });
    remote = new cast.framework.RemotePlayer(); controller = new cast.framework.RemotePlayerController(remote);
    controller.addEventListener(cast.framework.RemotePlayerEventType.ANY_CHANGE, updateCast);
    context.addEventListener(cast.framework.CastContextEventType.SESSION_STATE_CHANGED, event => {
      if (event.sessionState === cast.framework.SessionState.SESSION_STARTED || event.sessionState === cast.framework.SessionState.SESSION_RESUMED) {
        stopLocal(); status(`Connected to ${session()?.getCastDevice().friendlyName || "TV"}. Choose a channel to cast.`);
      } else if (event.sessionState === cast.framework.SessionState.SESSION_ENDED) status("Disconnected from TV. Choose a channel to watch on your phone.");
      updateCast();
    });
    $("liveCast").disabled = false; $("liveCastHelp").textContent = "On Android, open GlzHub in Chrome. Connect your phone and TV to the same Wi-Fi, choose a channel, then tap Cast to TV.";
    updateCast();
  }

  function loadCast() {
    if (castLoading) return;
    window.__onGCastApiAvailable = available => {
      if (available) initCast();
      else $("liveCastHelp").textContent = "Casting is unavailable in this browser. Try Chrome on Android or desktop. iPhone browsers do not support this Cast sender.";
    };
    if (window.cast?.framework) { initCast(); return; }
    const script = document.createElement("script"); script.src = "https://www.gstatic.com/cv/js/sender/v1/cast_sender.js?loadCastFramework=1"; script.async = true;
    script.onerror = () => { castLoading = null; script.remove(); $("liveCastHelp").textContent = "Google Cast could not load. Reopen Live TV to retry; check your connection or content blocker."; };
    castLoading = script; document.head.append(script);
    setTimeout(() => { if (!context) $("liveCastHelp").textContent = "Cast is unavailable. Try Chrome on Android or desktop with your TV on the same Wi-Fi. iPhone browsers do not support this Cast sender."; }, 12000);
  }

  $("liveCast").addEventListener("click", async () => {
    try { if (!connected()) await context.requestSession(); if (selected) await castSelected(); }
    catch (error) { if (error !== "cancel" && error?.code !== "cancel") status("Cast connection did not complete. Check the TV is online and on the same Wi-Fi, then try again."); }
  });
  $("liveDisconnect").addEventListener("click", () => context?.endCurrentSession(true));
  $("liveRemotePause").addEventListener("click", () => controller?.playOrPause());
  $("liveStop").addEventListener("click", () => {
    stopLocal(); if (connected()) controller?.stop();
    selected = null; $("liveNow").textContent = "Choose a channel"; $("liveStop").disabled = true; render(); syncCaptions(); status("Playback stopped.");
  });
  $("livePlaylist").addEventListener("change", filterPlaylist);
  $("liveGroup").addEventListener("change", render);
  $("liveSearch").addEventListener("input", render);
  $("liveReload").addEventListener("click", load);
  $("liveCaptions").addEventListener("change", changeCaptions);
  for (const event of ["addtrack", "removetrack", "change"]) video.textTracks?.addEventListener?.(event, syncCaptions);
  video.addEventListener("loadedmetadata", syncCaptions);
  video.addEventListener("playing", () => { if (!connected()) status("Playing on this device."); });
  video.addEventListener("error", () => { if (video.hasAttribute("src")) status("Stream unavailable or unsupported. Try another channel or Cast to TV."); });
  return {
    open() { visible = true; loadCast(); load(); },
    leave() { visible = false; stopLocal(); if (selected && !connected()) status("Phone playback stopped. Choose a channel to play again."); },
    reset() {
      visible = false; catalogGeneration++; stopLocal();
      if (connected()) context.endCurrentSession(true);
      selected = null; playlists = []; events = []; channels = [];
      $("livePlaylist").replaceChildren(option("", "All published playlists"));
      $("liveGroup").replaceChildren(option("", "All groups"));
      $("liveSearch").value = ""; $("liveNow").textContent = "Choose a channel";
      $("liveStop").disabled = true; $("liveReload").disabled = false; render(); status("Choose a channel to watch or cast.");
      syncCaptions();
    }
  };
}
