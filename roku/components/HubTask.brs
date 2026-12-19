sub init()
    m.top.functionName = "runSync"
end sub


function HubHeaders() as Object
    return { Authorization: "Bearer " + m.token }
end function

sub ReportHeartbeat(config as Object, syncState as String, message as String)
    progress = 100
    if syncState = "failed" then progress = 0
    payload = {
        "appVersion": m.version
        "lastError": m.top.lastError
        "activity": { "type": m.top.activityType, "label": m.top.activityLabel }
        "sync": { "status": syncState, "progress": progress, "message": message, "refreshToken": Text(config.forceRefreshToken) }
    }
    ' Roku plays one live stream at a time (multi-view shows guide info, not a second video).
    ' GLZ Hub uses this to share the provider's concurrent stream limit with web viewers.
    if m.top.activityType = "channel" then payload.activity["streams"] = 1
    Http(m.hub + "/api/v1/devices/heartbeat", "POST", HubHeaders(), FormatJson(payload))
end sub

sub RunSyncStateAction()
    m.token = Text(m.registry.Read("token")).Trim()
    paired = m.registry.Read("paired") = "true"
    if m.token = "" or not paired
        m.top.syncStateResult = { ok: false, action: m.top.action, error: "Not paired" }
        return
    end if
    if m.top.action = "syncState"
        response = Http(m.hub + "/api/v1/devices/sync-state", "GET", HubHeaders())
        if response.code = 200
            data = ParseJson(response.body)
            if type(data) = "roAssociativeArray" and type(data.syncState) = "roAssociativeArray"
                m.top.syncStateResult = { ok: true, action: "syncState", syncState: data.syncState }
                return
            end if
            m.top.syncStateResult = { ok: false, action: "syncState", error: "Unreadable sync state" }
            return
        end if
        m.top.syncStateResult = { ok: false, action: "syncState", code: response.code, error: HttpFailure(response, "Sync state failed") }
        return
    end if
    if m.top.action = "pushSyncState"
        body = Text(m.top.syncPayload).Trim()
        if body = "" then body = "{}"
        response = Http(m.hub + "/api/v1/devices/sync-state", "PUT", HubHeaders(), body)
        if response.code = 200
            data = ParseJson(response.body)
            if type(data) = "roAssociativeArray" and type(data.syncState) = "roAssociativeArray"
                m.top.syncStateResult = { ok: true, action: "pushSyncState", syncState: data.syncState }
                return
            end if
            m.top.syncStateResult = { ok: true, action: "pushSyncState", syncState: invalid }
            return
        end if
        m.top.syncStateResult = { ok: false, action: "pushSyncState", code: response.code, error: HttpFailure(response, "Push sync state failed") }
        return
    end if
end sub

sub runSync()
    m.hub = "https://glzhub.glztech.com"
    m.version = CreateObject("roAppInfo").GetValue("glz_version")
    m.registry = CreateObject("roRegistrySection", "GlzTV")
    if m.top.action = "syncState" or m.top.action = "pushSyncState"
        RunSyncStateAction()
        return
    end if
    if m.top.action = "repair"
        m.registry.Delete("token")
        m.registry.Delete("paired")
        m.registry.Delete("code")
        m.registry.Flush()
    end if
    m.installationId = Text(m.registry.Read("installation")).Trim()
    if Len(m.installationId) < 6 or Len(m.installationId) > 128
        m.installationId = "roku-" + CreateObject("roDeviceInfo").GetRandomUUID()
        if Len(m.installationId) < 6 or Len(m.installationId) > 128
            m.top.result = { status: "error", message: "The Roku could not create an installation ID. Restart the TV and try again." }
            return
        end if
        m.registry.Write("installation", m.installationId)
        saved = m.registry.Flush()
        if not saved or m.registry.Read("installation") <> m.installationId
            m.top.result = { status: "error", message: "The Roku could not save its device identity. Restart the TV and try again." }
            return
        end if
    end if
    m.token = m.registry.Read("token")
    expiry = m.registry.Read("expiry").ToInt()
    now = CreateObject("roDateTime").AsSeconds()
    paired = m.registry.Read("paired") = "true"
    if m.token = "" or (not paired and now >= expiry)
        BeginEnrollment()
        return
    end if
    response = Http(m.hub + "/api/v1/devices/config", "GET", HubHeaders())
    if response.code = 401 or response.code = 403
        if paired
            m.registry.Delete("token")
            m.registry.Delete("paired")
            m.registry.Flush()
            BeginEnrollment()
        else
            m.top.result = { status: "pending", code: m.registry.Read("code"), expires: expiry }
        end if
        return
    end if
    if response.code <> 200
        m.top.result = { status: "error", message: HttpFailure(response, "Hub sync failed") }
        return
    end if
    config = ParseJson(response.body)
    if type(config) <> "roAssociativeArray"
        m.top.result = { status: "error", message: "GlzHub returned an unreadable configuration." }
        return
    end if
    m.registry.Write("paired", "true")
    m.registry.Delete("code")
    m.registry.Flush()
    if m.top.lastChannel <> ""
        m.registry.Write("lastChannel", m.top.lastChannel)
        m.registry.Flush()
    end if
    version = FormatJson(config.version)
    refresh = Text(config.forceRefreshToken)
    result = { status: "ready", config: config, version: version, refresh: refresh, lastChannel: m.registry.Read("lastChannel") }
    if m.top.force or m.top.knownVersion <> version or m.top.knownRefresh <> refresh
        playlistUrl = Text(config.playlistUrl)
        response = Http(playlistUrl, "GET", PlaylistHeaders(playlistUrl, m.token, config.requestHeaders))
        if response.code <> 200
            ReportHeartbeat(config, "failed", "Roku could not download its playlist")
            m.top.result = { status: "error", message: "Playlist could not load. Check the assigned lineup in GlzHub, then try Refresh." }
            return
        end if
        if Instr(1, response.body, "#EXTM3U") = 0
            ReportHeartbeat(config, "failed", "Roku playlist response was not M3U")
            m.top.result = { status: "error", message: "This playlist is not an M3U channel list. Check its URL in GlzHub." }
            return
        end if
        catalog = ParseCatalog(response.body, config.requestHeaders)
        result.channels = catalog.channels
        result.omitted = catalog.omitted
    end if
    ReportHeartbeat(config, "complete", "Roku configuration applied")
    m.top.result = result
end sub

sub BeginEnrollment()
    payload = {
        "installationId": m.installationId
        "platform": "Roku TV"
        "model": CreateObject("roDeviceInfo").GetModel()
        "appVersion": m.version
    }
    response = Http(m.hub + "/api/v1/enrollment", "POST", {}, FormatJson(payload))
    if response.code <> 201 and response.code <> 200
        retry = 15
        if response.code = 429 or response.code >= 500 then retry = 60
        m.top.result = { status: "error", message: HttpFailure(response, "Pairing failed"), retryAfter: retry }
        return
    end if
    data = ParseJson(response.body)
    if type(data) <> "roAssociativeArray"
        m.top.result = { status: "error", message: "GlzHub returned an unreadable pairing response." }
        return
    end if
    if Text(data.deviceToken) = "" or Text(data.pairingCode) = ""
        m.top.result = { status: "error", message: "GlzHub did not return a pairing code. Try again." }
        return
    end if
    expiry = CreateObject("roDateTime").AsSeconds() + 3600
    m.registry.Write("token", data.deviceToken)
    m.registry.Write("code", data.pairingCode)
    m.registry.Write("expiry", expiry.ToStr())
    m.registry.Flush()
    m.top.result = { status: "pending", code: data.pairingCode, expires: expiry }
end sub
