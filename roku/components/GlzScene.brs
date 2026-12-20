sub init()
    m.top.backgroundURI = ""
    m.top.backgroundColor = "0x06080BFF"
    m.underVideoHost = m.top.findNode("underVideoHost")
    m.overVideoHost = m.top.findNode("overVideoHost")
    m.browser = m.top.findNode("browser")
    m.browserBg = m.top.findNode("browserBg")
    m.topBarBg = m.top.findNode("topBarBg")
    m.pipOverlay = m.top.findNode("pipOverlay")
    m.pipChannelLabel = m.top.findNode("pipChannelLabel")
    m.pipHintLabel = m.top.findNode("pipHintLabel")
    m.moviesHero = m.top.findNode("moviesHero")
    m.moviesFilterBar = m.top.findNode("moviesFilterBar")
    m.moviesFilterFocus = m.top.findNode("moviesFilterFocus")
    m.moviesFilterSummary = m.top.findNode("moviesFilterSummary")
    m.moviesChipBgs = []
    m.moviesChipLabels = []
    m.moviesChipLines = []
    for i = 0 to 6
        m.moviesChipBgs.Push(m.top.findNode("moviesChipBg" + i.ToStr()))
        m.moviesChipLabels.Push(m.top.findNode("moviesChipLabel" + i.ToStr()))
        m.moviesChipLines.Push(m.top.findNode("moviesChipLine" + i.ToStr()))
    end for
    m.detailAccentBar = m.top.findNode("detailAccentBar")
    m.detailDivider = m.top.findNode("detailDivider")
    m.epgBadgeBar = m.top.findNode("epgBadgeBar")
    m.epgPillBgs = []
    m.epgPillTexts = []
    for i = 0 to 3
        m.epgPillBgs.Push(m.top.findNode("epgPillBg" + i.ToStr()))
        m.epgPillTexts.Push(m.top.findNode("epgPillText" + i.ToStr()))
    end for
    m.list = m.top.findNode("channelList")
    m.appsView = m.top.findNode("appsView")
    m.appsGrid = m.top.findNode("appsGrid")
    m.sportsView = m.top.findNode("sportsView")
    m.sportsGrid = m.top.findNode("sportsGrid")
    m.sportsFilterFocus = m.top.findNode("sportsFilterFocus")
    m.sportsFilterSummary = m.top.findNode("sportsFilterSummary")
    m.sportsEmptyGroup = m.top.findNode("sportsEmptyGroup")
    m.sportsEmptyLabel = m.top.findNode("sportsEmptyLabel")
    m.sportsChips = SportsFilterChips()
    m.sportsChipBgs = []
    m.sportsChipLabels = []
    m.sportsChipLines = []
    for i = 0 to m.sportsChips.Count() - 1
        m.sportsChipBgs.Push(m.top.findNode("sportsChipBg" + i.ToStr()))
        m.sportsChipLabels.Push(m.top.findNode("sportsChipLabel" + i.ToStr()))
        m.sportsChipLines.Push(m.top.findNode("sportsChipLine" + i.ToStr()))
    end for
    m.sportsFilterIndex = 0
    m.sportsActiveFilter = 0
    m.sportsFilteredCards = []
    m.topNavGroup = m.top.findNode("topNavGroup")
    m.topNavFocus = m.top.findNode("topNavFocus")
    m.views = TopNavViews()
    m.navTabBgs = []
    m.navTabLabels = []
    m.navTabLines = []
    for i = 0 to m.views.Count() - 1
        m.navTabBgs.Push(m.top.findNode("navTabBg" + i.ToStr()))
        m.navTabLabels.Push(m.top.findNode("navTabLabel" + i.ToStr()))
        m.navTabLines.Push(m.top.findNode("navTabLine" + i.ToStr()))
    end for
    m.navIndex = 0
    m.navFocused = false
    m.video = m.top.findNode("player")
    m.video.enableUI = false : m.video.enableTrickPlay = false
    m.playerFocus = m.top.findNode("playerFocus")
    m.audio = m.top.findNode("radioPlayer")
    m.task = m.top.findNode("hubTask")
    m.syncTask = m.top.findNode("syncStateTask")
    m.extra = m.top.findNode("extrasTask")
    m.timer = m.top.findNode("syncTimer")
    m.syncStateTimer = m.top.findNode("syncStateTimer")
    m.extraTimer = m.top.findNode("extrasTimer")
    m.toastBanner = m.top.findNode("toastBanner")
    m.toastText = m.top.findNode("toastText")
    m.toastTimer = m.top.findNode("toastTimer")
    m.osd = m.top.findNode("osd")
    m.osdTimer = m.top.findNode("osdTimer")
    m.osdButtons = OsdButtonOrder()
    m.osdBtnBgs = []
    m.osdBtnLabels = []
    m.osdBtnLines = []
    for i = 0 to 7
        m.osdBtnBgs.Push(m.top.findNode("osdBtnBg" + i.ToStr()))
        m.osdBtnLabels.Push(m.top.findNode("osdBtnLabel" + i.ToStr()))
        m.osdBtnLines.Push(m.top.findNode("osdBtnLine" + i.ToStr()))
    end for
    m.osdInfoBox = m.top.findNode("osdInfoBox")
    m.osdInfoText = m.top.findNode("osdInfoText")
    m.osdFocusIndex = 0
    m.osdInfoExpanded = false
    m.ccEnabled = false
    m.sleepMinutes = 0
    m.miniGuide = m.top.findNode("miniGuide")
    m.miniList = m.top.findNode("miniList")
    m.miniTimer = m.top.findNode("miniTimer")
    m.audioPanel = m.top.findNode("audioPanel")
    m.audioPanelFocus = m.top.findNode("audioPanelFocus")
    m.audioRowIndex = 0
    m.audioTrackIndex = 0
    m.appDrawer = m.top.findNode("appDrawer")
    m.appDrawerGrid = m.top.findNode("appDrawerGrid")
    m.appDrawerStatus = m.top.findNode("appDrawerStatus")
    m.multiViewOverlay = m.top.findNode("multiViewOverlay")
    m.multiViewFocus = m.top.findNode("multiViewFocus")
    m.mvRightIndex = 0
    m.surfBar = m.top.findNode("surfBar")
    m.surfTimer = m.top.findNode("surfTimer")
    m.surfTimer.duration = ChannelSurfDwellSeconds()
    m.surfActive = false
    m.surfIndex = 0
    m.sleepTimer = m.top.findNode("sleepTimer")
    m.osdSlideIn = m.top.findNode("osdSlideIn")
    m.audioPanelSlideIn = m.top.findNode("audioPanelSlideIn")
    m.appDrawerSlideIn = m.top.findNode("appDrawerSlideIn")
    m.surfBarSlideIn = m.top.findNode("surfBarSlideIn")
    m.clockTimer = m.top.findNode("clockTimer")
    m.footer = m.top.findNode("footer")
    m.radioMiniBar = m.top.findNode("radioMiniBar")
    m.radioEqTimer = m.top.findNode("radioEqTimer")
    m.radioEqBars = [
        m.top.findNode("eqBar0")
        m.top.findNode("eqBar1")
        m.top.findNode("eqBar2")
        m.top.findNode("eqBar3")
    ]
    m.radioPillBg = m.top.findNode("radioPillBg")
    m.radioPillText = m.top.findNode("radioPillText")
    m.radioMiniTitle = m.top.findNode("radioMiniTitle")
    m.radioMiniGenre = m.top.findNode("radioMiniGenre")
    m.status = m.top.findNode("status")
    m.pairing = m.top.findNode("pairing")
    m.catalog = m.top.findNode("catalog")
    m.welcomeOverlay = m.top.findNode("welcomeOverlay")
    m.welcomeFocus = m.top.findNode("welcomeFocus")
    m.welcomeStep1Group = m.top.findNode("welcomeStep1Group")
    m.welcomeStep2Group = m.top.findNode("welcomeStep2Group")
    m.welcomeStep3Group = m.top.findNode("welcomeStep3Group")
    m.welcomeStepLabels = [
        m.top.findNode("welcomeStep1")
        m.top.findNode("welcomeStep2")
        m.top.findNode("welcomeStep3")
    ]
    m.welcomePairingCode = m.top.findNode("welcomePairingCode")
    m.welcomePairingStatus = m.top.findNode("welcomePairingStatus")
    m.welcomeReadyDevice = m.top.findNode("welcomeReadyDevice")
    m.welcomeReadyCounts = m.top.findNode("welcomeReadyCounts")
    m.welcomeFooterHint = m.top.findNode("welcomeFooterHint")
    m.appVersion = CreateObject("roAppInfo").GetValue("glz_version")
    m.registry = CreateObject("roRegistrySection", "GlzTV")
    m.stateRegistry = CreateObject("roRegistrySection", "GlzTvState")
    m.firstRunDone = Text(m.stateRegistry.Read("first_run_done")).Trim()
    m.token = ""
    if Text(m.registry.Read("paired")).Trim() = "true"
        m.token = Text(m.registry.Read("token")).Trim()
    end if
    m.welcomeVisible = false : m.welcomeStep = 1 : m.welcomeButtonIndex = 0 : m.welcomeOpenedFromSettings = false
    m.pairingCodeValue = "" : m.pairingErrorMessage = ""
    m.favoriteIds = ParseIdList(m.stateRegistry.Read("favorites"))
    m.recentIds = ParseIdList(m.stateRegistry.Read("recents"))
    m.vodProgress = ParseVodProgress(m.stateRegistry.Read("vodProgress"))
    m.reminders = [] : m.firedReminderIds = {}
    m.syncStateQueue = [] : m.syncStateBusy = false
    m.lastMoviePos = 0 : m.lastMovieDur = 0 : m.lastVodSavePos = -1 : m.vodCompletedSaved = false
    m.osdTimeout = 5
    savedOsd = m.registry.Read("osdTimeout").ToInt()
    if savedOsd >= 3 and savedOsd <= 15 then m.osdTimeout = savedOsd
    m.osdTimer.duration = m.osdTimeout
    m.startView = m.registry.Read("startView")
    if m.startView = "live" then m.startView = "guide"
    if m.startView <> "guide" and m.startView <> "home" then m.startView = "home"
    m.autoResumePref = m.registry.Read("autoResume")
    m.channels = [] : m.movies = [] : m.rows = [] : m.stations = [] : m.summaries = {} : m.schedule = [] : m.sportsGames = []
    m.moviesCatalog = GroupMoviesCatalog([], m.vodProgress)
    m.movieFilters = [] : m.movieFilterIndex = 0 : m.movieActiveFilter = 0
    m.activeSeries = invalid : m.seriesSeasonFilters = [] : m.seriesSeasonIndex = 0 : m.seriesActiveSeason = 0 : m.moviesReturnFocusIndex = 0
    m.apps = DefaultEntertainmentApps()
    m.config = {} : m.lastChannelUrl = ""
    m.weatherError = "" : m.weather = invalid : m.weatherLocation = "" : m.weatherAge = 15
    m.extraQueue = [] : m.extraId = 0 : m.extraBusy = false : m.guideChannel = invalid : m.focusedIndex = 0
    m.view = m.startView : m.renderedView = "" : m.guideError = "Loading programme guide…"
    m.version = "" : m.refresh = "" : m.playingUrl = "" : m.playingTitle = "" : m.playingChannel = invalid : m.retriedPlayback = false
    m.liveChannel = invalid : m.playerMode = "off" : m.browserOverVideo = false
    m.radioRow = invalid : m.radioTitle = "" : m.radioFormats = [] : m.radioFormatIndex = 0 : m.radioState = "idle"
    m.radioEqFrame = 0 : m.radioEqRunning = false
    m.optionActions = [] : m.optionFavoriteChannel = invalid
    m.lastError = "" : m.autoStarted = false : m.pending = true
    m.syncsSinceCatalog = 0 : m.queuedForce = false : m.queuedAction = "sync"
    m.task.ObserveField("result", "onHubResult")
    m.syncTask.ObserveField("syncStateResult", "onSyncStateResult")
    m.syncStateTimer.ObserveField("fire", "runNextCloudSync")
    m.toastTimer.ObserveField("fire", "hideToast")
    m.extra.ObserveField("result", "onExtraResult")
    m.extraTimer.ObserveField("fire", "runNextExtra")
    m.timer.ObserveField("fire", "syncTick")
    m.list.ObserveField("itemSelected", "selectRow")
    m.list.ObserveField("itemFocused", "showDetails")
    m.appsGrid.ObserveField("itemSelected", "onHomeAppSelected")
    m.sportsGrid.ObserveField("itemSelected", "onSportsCardSelected")
    m.appDrawerGrid.ObserveField("itemSelected", "onDrawerAppSelected")
    m.miniList.ObserveField("itemSelected", "onMiniSelected")
    m.miniList.ObserveField("itemFocused", "onMiniFocused")
    m.osdTimer.ObserveField("fire", "hideOsd")
    m.miniTimer.ObserveField("fire", "hideMiniGuide")
    m.surfTimer.ObserveField("fire", "onSurfTimerFired")
    m.sleepTimer.ObserveField("fire", "onSleepTimerFired")
    m.radioEqTimer.ObserveField("fire", "tickRadioEq")
    m.clockTimer.ObserveField("fire", "onClockTick")
    m.clockTimer.control = "start"
    m.video.ObserveField("state", "videoStateChanged")
    m.video.ObserveField("position", "onVideoPositionChanged")
    m.audio.ObserveField("state", "audioStateChanged")
    updateHeaderBar()
    renderTopNav()
    if ShouldShowFirstRun(m.firstRunDone, m.token)
        openWelcomeFlow(false)
    else
        m.top.SetFocus(true)
    end if
    startSync(true)
end sub

function activeSectionIndex() as Integer
    target = m.view
    if target = "schedule" then target = "guide"
    if target = "series" then target = "movies"
    for i = 0 to m.views.Count() - 1
        if m.views[i] = target then return i
    end for
    return 0
end function

sub renderTopNav()
    activeIdx = activeSectionIndex()
    for i = 0 to m.views.Count() - 1
        isFocused = (m.navFocused and i = m.navIndex)
        isActive = (i = activeIdx)
        bg = m.navTabBgs[i]
        lbl = m.navTabLabels[i]
        line = m.navTabLines[i]
        if bg <> invalid
            if isFocused
                bg.color = "0x000000FF"
            else
                bg.color = "0x0D111800"
            end if
        end if
        if lbl <> invalid
            if isFocused or isActive
                lbl.color = "0xFFFFFFFF"
            else
                lbl.color = "0x94A3B8FF"
            end if
        end if
        if line <> invalid
            line.visible = (isFocused or isActive)
        end if
    end for
end sub

sub focusTopNav()
    m.navFocused = true
    m.navIndex = activeSectionIndex()
    renderTopNav()
    m.topNavFocus.SetFocus(true)
end sub

sub showToast(message as String, durationSec = 5 as Integer)
    msg = Text(message).Trim()
    if msg = "" or m.toastBanner = invalid or m.toastText = invalid then return
    m.toastText.text = msg
    m.toastBanner.visible = true
    if m.toastTimer <> invalid
        if durationSec < 2 then durationSec = 2
        m.toastTimer.duration = durationSec
        m.toastTimer.control = "stop"
        m.toastTimer.control = "start"
    end if
end sub

sub hideToast()
    if m.toastTimer <> invalid then m.toastTimer.control = "stop"
    if m.toastBanner <> invalid then m.toastBanner.visible = false
end sub

sub checkDueReminders()
    if m.pending or type(m.reminders) <> "roArray" or m.reminders.Count() = 0 then return
    nowMs = ToDouble(CreateObject("roDateTime").AsSeconds()) * 1000.0#
    due = FindDueReminders(m.reminders, m.firedReminderIds, nowMs)
    if due.Count() > 0
        reminder = due[0]
        m.firedReminderIds[reminder.id] = true
        toastMsg = FormatReminderToast(reminder)
        if toastMsg <> "" then showToast(toastMsg, 7)
    end if
end sub

sub onClockTick()
    updateHeaderBar()
    now = CreateObject("roDateTime").AsSeconds()
    if m.osd.visible then refreshOsdContent()
    if m.miniGuide.visible
        miniClock = m.top.findNode("miniClock")
        if miniClock <> invalid then miniClock.text = ClockLabel(now)
    end if
    if m.surfActive
        surfClock = m.top.findNode("surfClock")
        if surfClock <> invalid then surfClock.text = ClockLabel(now)
    end if
    if m.multiViewOverlay.visible
        mvClock = m.top.findNode("mvClock")
        if mvClock <> invalid then mvClock.text = ClockLabel(now)
    end if
    checkDueReminders()
end sub

sub openWelcomeFlow(fromSettings = false as Boolean)
    closePlayer()
    m.welcomeOpenedFromSettings = fromSettings
    m.welcomeVisible = true
    m.welcomeOverlay.visible = true
    showWelcomeStep(1)
    m.welcomeFocus.SetFocus(true)
end sub

sub showWelcomeStep(stepIndex as Integer)
    if stepIndex < 1 then stepIndex = 1
    if stepIndex > 3 then stepIndex = 3
    m.welcomeStep = stepIndex
    m.welcomeButtonIndex = 0
    m.welcomeStep1Group.visible = (stepIndex = 1)
    m.welcomeStep2Group.visible = (stepIndex = 2)
    m.welcomeStep3Group.visible = (stepIndex = 3)
    for i = 0 to m.welcomeStepLabels.Count() - 1
        lbl = m.welcomeStepLabels[i]
        if lbl <> invalid
            if i + 1 = stepIndex
                lbl.color = "0x1990FFFF"
            else if i + 1 < stepIndex
                lbl.color = "0xCBD5E1FF"
            else
                lbl.color = "0x64748BFF"
            end if
        end if
    end for
    if stepIndex = 1
        if m.welcomeOpenedFromSettings
            m.welcomeFooterHint.text = "Left / Right  Choose button   •   OK  Select   •   Back  Close"
        else
            m.welcomeFooterHint.text = "Left / Right  Choose button   •   OK  Select"
        end if
    else if stepIndex = 2
        m.welcomeFooterHint.text = "Left / Right  Choose button   •   OK  Select   •   Back  Welcome"
        updateWelcomePairingView()
        if m.token = "" and m.pairingCodeValue = "" then startSync(true)
    else
        m.welcomeFooterHint.text = "OK  Start Watching   •   Welcome to GLZ TV"
        updateWelcomeReadyView()
    end if
    updateWelcomeButtonFocus()
    if m.welcomeVisible then m.welcomeFocus.SetFocus(true)
end sub

sub setWelcomeButtonStyle(bgId as String, labelId as String, focused as Boolean)
    bg = m.top.findNode(bgId)
    lbl = m.top.findNode(labelId)
    if bg = invalid or lbl = invalid then return
    if focused
        bg.color = "0x1990FFFF"
        lbl.color = "0xFFFFFFFF"
    else
        bg.color = "0x2B3038FF"
        lbl.color = "0xCBD5E1FF"
    end if
end sub

sub updateWelcomeButtonFocus()
    if m.welcomeStep = 1
        setWelcomeButtonStyle("welcomeBtn1PrimaryBg", "welcomeBtn1PrimaryLabel", m.welcomeButtonIndex = 0)
        setWelcomeButtonStyle("welcomeBtn1SecondaryBg", "welcomeBtn1SecondaryLabel", m.welcomeButtonIndex = 1)
    else if m.welcomeStep = 2
        setWelcomeButtonStyle("welcomeBtn2PrimaryBg", "welcomeBtn2PrimaryLabel", m.welcomeButtonIndex = 0)
        setWelcomeButtonStyle("welcomeBtn2SecondaryBg", "welcomeBtn2SecondaryLabel", m.welcomeButtonIndex = 1)
    else
        setWelcomeButtonStyle("welcomeBtn3PrimaryBg", "welcomeBtn3PrimaryLabel", true)
    end if
end sub

sub updateWelcomePairingView()
    info = FirstRunPairingStatus(m.pairingCodeValue, m.pairingErrorMessage, m.token <> "", m.config.deviceName)
    m.welcomePairingCode.text = info.codeText
    m.welcomePairingStatus.text = info.statusText
end sub

sub updateWelcomeReadyView()
    info = FirstRunReadySummary(m.config.deviceName, m.channels.Count(), m.stations.Count(), m.token <> "")
    m.welcomeReadyDevice.text = info.deviceLine
    m.welcomeReadyCounts.text = info.countsLine
end sub

sub markFirstRunDone()
    m.firstRunDone = "1"
    m.stateRegistry.Write("first_run_done", "1")
    m.stateRegistry.Flush()
end sub

sub closeWelcomeFlow(goHome = true as Boolean)
    m.welcomeVisible = false
    m.welcomeOverlay.visible = false
    if not m.pending
        if goHome
            openSectionByName("home")
        else
            restoreFocus()
        end if
    else
        m.top.SetFocus(true)
    end if
end sub

function handleWelcomeKey(key as String) as Boolean
    if m.welcomeStep = 1
        if key = "left" or key = "right"
            if m.welcomeButtonIndex = 0 then m.welcomeButtonIndex = 1 else m.welcomeButtonIndex = 0
            updateWelcomeButtonFocus()
            return true
        else if LCase(key) = "ok"
            if m.welcomeButtonIndex = 0
                showWelcomeStep(2)
            else
                markFirstRunDone()
                closeWelcomeFlow(not m.welcomeOpenedFromSettings)
            end if
            return true
        else if key = "back"
            if m.welcomeOpenedFromSettings then closeWelcomeFlow(false)
            return true
        end if
        return true
    else if m.welcomeStep = 2
        if key = "left" or key = "right"
            if m.welcomeButtonIndex = 0 then m.welcomeButtonIndex = 1 else m.welcomeButtonIndex = 0
            updateWelcomeButtonFocus()
            return true
        else if LCase(key) = "ok"
            if m.welcomeButtonIndex = 0
                m.token = "" : m.pairingCodeValue = "" : m.pairingErrorMessage = ""
                m.version = "" : m.autoStarted = false
                updateWelcomePairingView()
                startSync(true, "repair")
            else
                if m.token <> ""
                    showWelcomeStep(3)
                else
                    markFirstRunDone()
                    closeWelcomeFlow(not m.welcomeOpenedFromSettings)
                end if
            end if
            return true
        else if key = "back"
            showWelcomeStep(1)
            return true
        end if
        return true
    else
        if LCase(key) = "ok" or key = "back"
            markFirstRunDone()
            closeWelcomeFlow(true)
            return true
        end if
        return true
    end if
end function

sub startSync(force = false as Boolean, action = "sync" as String)
    if m.task.state = "run"
        if force then m.queuedForce = true
        if action = "repair" then m.queuedAction = "repair"
        return
    end if
    if m.queuedForce then force = true
    if m.queuedAction = "repair" then action = "repair"
    m.queuedForce = false : m.queuedAction = "sync"
    m.timer.control = "stop"
    m.task.action = action : m.task.force = force
    m.task.knownVersion = m.version : m.task.knownRefresh = m.refresh
    m.task.activityType = "idle" : m.task.activityLabel = "Roku " + m.view
    if m.radioTitle <> ""
        m.task.activityType = "radio" : m.task.activityLabel = m.radioTitle
    end if
    if m.playerMode <> "off" and m.playingChannel <> invalid
        m.task.activityType = "channel"
        if m.playingChannel.isMovie = true then m.task.activityType = "movie"
        m.task.activityLabel = m.playingTitle
    end if
    m.task.lastChannel = m.playingUrl : m.task.lastError = m.lastError
    m.task.control = "RUN"
end sub

sub syncTick()
    m.syncsSinceCatalog++ : m.weatherAge++
    startSync(m.syncsSinceCatalog >= 5)
end sub

sub scheduleSync(seconds as Integer)
    if m.queuedForce or m.queuedAction = "repair" then seconds = 1
    m.timer.duration = seconds : m.timer.control = "start"
end sub

sub updateHeaderBar()
    now = CreateObject("roDateTime").AsSeconds()
    clock = ClockLabel(now)
    meta = clock
    welcome = GuestWelcomeSummary(m.config, m.weather)
    if welcome.weatherPill <> ""
        meta = welcome.weatherPill + "   •   " + clock
    end if
    m.top.findNode("headerMeta").text = meta
    devLabel = Text(m.config.deviceName, "Roku TV")
    viewerName = NormalizeViewerName(m.config.guestName)
    if viewerName <> "" then devLabel += " · " + viewerName
    m.top.findNode("deviceName").text = devLabel
end sub

sub updateHomeHero()
    welcome = GuestWelcomeSummary(m.config, m.weather)
    backdrop = m.top.findNode("homeHeroBackdrop")
    scrim = m.top.findNode("homeHeroScrim")
    heroLogo = m.top.findNode("homeHeroLogo")
    heroTitle = m.top.findNode("homeHeroTitle")
    heroSub = m.top.findNode("homeHeroSub")
    heroBody = m.top.findNode("homeHeroBody")
    badgeBg = m.top.findNode("homeHeroBadgeBg")
    badgeText = m.top.findNode("homeHeroBadgeText")
    progressTrack = m.top.findNode("homeHeroProgressTrack")
    progressFill = m.top.findNode("homeHeroProgressFill")

    ' Check if GlzHub explicitly configured a Home Preview channel
    previewId = Text(m.config.homePreviewChannelId)
    previewCh = invalid
    if previewId <> ""
        previewLower = LCase(previewId)
        for each ch in m.channels
            if LCase(Text(ch.id)) = previewLower or LCase(Text(ch.number)) = previewLower or LCase(Text(ch.name)) = previewLower
                previewCh = ch
                exit for
            end if
        end for
    end if

    pill = welcome.weatherPill
    if pill = "" then pill = m.channels.Count().ToStr() + " Live  •  " + m.movies.Count().ToStr() + " Movies"

    heroIsStillImage = IsWebUrl(welcome.heroImage) and Instr(1, LCase(welcome.heroImage), ".mp4") = 0 and Instr(1, LCase(welcome.heroImage), ".webm") = 0 and Instr(1, LCase(welcome.heroImage), ".m3u8") = 0

    if previewCh <> invalid
        ' GlzHub Preview Channel mode
        if heroIsStillImage
            backdrop.uri = welcome.heroImage
            backdrop.visible = true
            scrim.visible = true
        else
            backdrop.uri = "pkg:/images/splash_hd.jpg"
            backdrop.visible = true
            scrim.visible = true
        end if
        if IsWebUrl(Text(previewCh.logo))
            heroLogo.uri = Text(previewCh.logo)
        else
            heroLogo.uri = "pkg:/images/glztv_logo_emblem.png"
        end if
        heroLogo.visible = true
        if badgeBg <> invalid then badgeBg.color = "0xEF4444FF"
        if badgeText <> invalid then badgeText.text = "ON NOW"

        now = CreateObject("roDateTime").AsSeconds()
        prog = CurrentProgramme(ChannelSummary(m.summaries, previewCh.id), now)
        chNum = Text(previewCh.number)
        chLabel = Text(previewCh.name, "Live Channel")
        if chNum <> "" then chLabel = chNum + "  " + chLabel
        if prog <> invalid and Text(prog.title) <> ""
            heroTitle.text = Text(prog.title)
            heroBody.text = chLabel + "  •  " + Text(prog.description, Text(previewCh.group, "Live Broadcast"))
        else
            heroTitle.text = chLabel
            heroBody.text = Text(previewCh.group, "Live Broadcast")
        end if
        heroSub.text = pill

        if progressTrack <> invalid then progressTrack.visible = true
        if progressFill <> invalid
            progressFill.visible = true
            pct = 0.30
            if prog <> invalid then pct = ProgrammeProgress(prog, now)
            if pct <= 0.0 then pct = 0.30
            barWidth = Int(pct * 1048)
            if barWidth < 24 then barWidth = 24
            if barWidth > 1048 then barWidth = 1048
            progressFill.width = barWidth
        end if
    else
        ' No GlzHub preview channel set: Home Backdrop (or GlzTV orbital wallpaper) + Home Welcome
        if heroIsStillImage
            backdrop.uri = welcome.heroImage
        else
            backdrop.uri = "pkg:/images/splash_hd.jpg"
        end if
        backdrop.visible = true
        scrim.visible = true

        logo = welcome.logo
        if IsWebUrl(logo)
            heroLogo.uri = logo
        else
            heroLogo.uri = "pkg:/images/glztv_logo_emblem.png"
        end if
        heroLogo.visible = true
        if badgeBg <> invalid then badgeBg.color = "0x1990FFFF"
        if badgeText <> invalid then badgeText.text = "WELCOME"
        heroTitle.text = welcome.headline
        heroSub.text = pill
        body = welcome.body
        if body = "Select a destination on the left or choose a quick action to start watching."
            body = "Stream live channels, on-demand movies, PPV sports events, and local radio below. Press D-Pad Right during live playback to open the Channel Guide."
        end if
        heroBody.text = body
        if progressTrack <> invalid then progressTrack.visible = false
        if progressFill <> invalid then progressFill.visible = false
    end if
end sub

sub onHubResult()
    result = m.task.result
    if result = invalid then return
    if result.status = "pending"
        closePlayer() : stopRadio(false)
        m.token = "" : m.pairingCodeValue = Text(result.code) : m.pairingErrorMessage = ""
        m.pending = true : m.channels = [] : m.movies = [] : m.rows = [] : m.stations = [] : m.summaries = {} : m.schedule = [] : m.weather = invalid
        m.reminders = [] : m.firedReminderIds = {}
        m.syncStateQueue = [] : m.syncStateBusy = false : m.syncTask.control = "STOP"
        m.extraQueue = [] : m.extraBusy = false : m.extraId++ : m.extra.control = "STOP"
        m.catalog.visible = false : m.topNavGroup.visible = false : m.pairing.visible = true
        m.top.findNode("pairingCode").text = result.code
        m.status.text = "Ready to pair. Each Roku gets its own channel assignment in GlzHub."
        if m.welcomeVisible
            updateWelcomePairingView()
            m.welcomeFocus.SetFocus(true)
        else
            m.top.SetFocus(true)
        end if
        scheduleSync(5)
    else if result.status = "ready"
        m.token = Text(m.registry.Read("token")).Trim()
        if m.token = "" then m.token = "paired"
        m.pairingCodeValue = "" : m.pairingErrorMessage = ""
        m.pending = false : m.pairing.visible = false : m.catalog.visible = true : m.topNavGroup.visible = true
        config = result.config
        m.config = config
        m.lastChannelUrl = Text(result.lastChannel)
        if m.registry.Read("osdTimeout") = "" and type(config.osdTimeoutSeconds) = "Integer"
            if config.osdTimeoutSeconds >= 3 and config.osdTimeoutSeconds <= 15
                m.osdTimeout = config.osdTimeoutSeconds
                m.osdTimer.duration = m.osdTimeout
            end if
        end if
        m.movies = ParseMovies(config.movies, config.requestHeaders)
        rebuildMoviesCatalog()
        m.apps = ResolveEntertainmentApps(config)
        m.version = result.version : m.refresh = result.refresh
        if result.channels <> invalid
            m.channels = result.channels : m.syncsSinceCatalog = 0
            foundPlaying = m.playingUrl = ""
            if m.playingChannel <> invalid and m.playingChannel.isMovie = true then foundPlaying = true
            for each channel in m.channels
                if channel.url = m.playingUrl then foundPlaying = true
            end for
            if not foundPlaying and m.playerMode <> "off" then closePlayer()
            queueExtra("summary") : queueExtra("radio") : queueExtra("scores")
            if m.view = "schedule" and m.guideChannel <> invalid then queueExtra("guide", m.guideChannel.id)
        else
            if m.summaries.Count() = 0 or m.guideError <> "" then queueExtra("summary")
            if m.stations.Count() = 0 then queueExtra("radio")
            if m.sportsGames.Count() = 0 then queueExtra("scores")
        end if
        location = Text(config.weatherLocation)
        if location <> m.weatherLocation or m.weatherAge >= 15
            if location <> m.weatherLocation then m.weather = invalid
            m.weatherError = "" : m.weatherLocation = location : m.weatherAge = 0
            queueExtra("weather")
        end if
        queueCloudSync("syncState")
        welcome = GuestWelcomeSummary(m.config, m.weather)
        m.status.text = welcome.headline
        if result.omitted <> invalid
            if result.omitted > 0 then m.status.text = "Showing the first 1,500 channels. Assign a smaller lineup in GlzHub."
        end if
        updateHeaderBar()
        updateRadioMiniBar()
        renderTopNav()
        renderRows()
        if m.welcomeVisible
            if m.welcomeStep < 3
                showWelcomeStep(3)
            else
                updateWelcomeReadyView()
            end if
            m.welcomeFocus.SetFocus(true)
        else if not m.autoStarted
            m.autoStarted = true
            if m.registry.Read("startView") = "" and LCase(Text(config.startDestination)) = "live_tv"
                openSectionByName("guide")
            else
                m.navFocused = false
                renderTopNav()
                m.list.SetFocus(true)
            end if
            shouldResume = config.resumeLastChannel = true
            if m.autoResumePref = "true" then shouldResume = true
            if m.autoResumePref = "false" then shouldResume = false
            if shouldResume and m.lastChannelUrl <> ""
                for each channel in m.channels
                    if channel.url = m.lastChannelUrl
                        playItem(channel) : exit for
                    end if
                end for
            end if
        end if
        scheduleSync(60)
    else
        m.pairingErrorMessage = Text(result.message, "Network error. Retrying shortly.")
        m.status.text = m.pairingErrorMessage
        if m.welcomeVisible and m.welcomeStep = 2 then updateWelcomePairingView()
        retry = 15
        if result.retryAfter <> invalid then retry = result.retryAfter
        scheduleSync(retry)
    end if
end sub

sub queueCloudSync(action as String, payload = "" as String)
    if m.pending or m.token = "" or m.syncTask = invalid then return
    if action = "syncState"
        for each queued in m.syncStateQueue
            if queued.action = "syncState" then return
        end for
    end if
    m.syncStateQueue.Push({ action: action, payload: payload })
    if not m.syncStateBusy then m.syncStateTimer.control = "start"
end sub

sub runNextCloudSync()
    if m.pending or m.syncStateBusy or m.syncStateQueue.Count() = 0 then return
    if m.syncTask.state = "run"
        m.syncStateTimer.control = "start" : return
    end if
    job = m.syncStateQueue.Shift()
    m.syncStateBusy = true
    m.syncTask.control = "STOP"
    m.syncTask.action = job.action
    m.syncTask.syncPayload = job.payload
    m.syncTask.control = "RUN"
end sub

sub onSyncStateResult()
    res = m.syncTask.syncStateResult
    m.syncStateBusy = false
    if res <> invalid and not m.pending and res.ok = true and type(res.syncState) = "roAssociativeArray"
        cloud = res.syncState
        needsRefresh = false
        if res.action = "syncState" and type(cloud.favorites) = "roArray"
            prevFavJson = SerializeIdList(m.favoriteIds)
            mergedFavs = MergeFavoriteLists(m.favoriteIds, cloud.favorites)
            mergedFavJson = SerializeIdList(mergedFavs)
            if mergedFavJson <> prevFavJson
                m.favoriteIds = mergedFavs
                saveFavorites()
                needsRefresh = true
            end if
            cloudOnlyCount = ParseIdList(SerializeIdList(cloud.favorites)).Count()
            if mergedFavs.Count() > cloudOnlyCount
                queueCloudSync("pushSyncState", BuildFavoritesSyncPayload(m.favoriteIds, "merge"))
            end if
        end if
        if type(cloud.vodProgress) = "roAssociativeArray"
            prevVodJson = SerializeVodProgress(m.vodProgress, 40)
            mergedVod = MergeVodProgress(m.vodProgress, cloud.vodProgress, 40)
            if SerializeVodProgress(mergedVod, 40) <> prevVodJson
                m.vodProgress = mergedVod
                saveVodProgress()
                rebuildMoviesCatalog()
                needsRefresh = true
            end if
        end if
        if type(cloud.reminders) = "roArray"
            m.reminders = SanitizeReminders(cloud.reminders)
            checkDueReminders()
        end if
        if needsRefresh
            if m.playerMode <> "fullscreen" then renderRows()
            if m.osd.visible then refreshOsdContent()
            if m.miniGuide.visible then renderMiniGuide()
        end if
    end if
    if m.syncStateQueue.Count() > 0 then m.syncStateTimer.control = "start"
end sub

sub queueExtra(mode as String, channel = "" as String)
    if m.pending then return
    for each queued in m.extraQueue
        if queued.mode = mode
            queued.channel = channel : return
        end if
    end for
    m.extraQueue.Push({ mode: mode, channel: channel })
    if not m.extraBusy then m.extraTimer.control = "start"
end sub

sub runNextExtra()
    if m.pending or m.extraBusy or m.extraQueue.Count() = 0 then return
    if m.extra.state = "run"
        m.extraTimer.control = "start" : return
    end if
    job = m.extraQueue.Shift() : m.extraId++ : m.extraBusy = true
    m.extra.control = "STOP"
    m.extra.mode = job.mode : m.extra.channel = job.channel
    m.extra.location = m.weatherLocation : m.extra.requestId = m.extraId
    m.extra.control = "RUN"
end sub

sub onExtraResult()
    result = m.extra.result
    if result = invalid or m.pending then return
    if result.requestId <> m.extraId then return
    m.extraBusy = false
    if Text(result.error) <> ""
        if result.mode = "summary" or result.mode = "guide"
            m.guideError = result.error
            renderRows()
        else if result.mode = "weather"
            if result.location = m.weatherLocation
                m.weatherError = result.error
                if m.view = "weather" then m.top.findNode("weatherText").text = result.error
            end if
        else if result.mode = "radio"
            if m.view = "radio" then m.status.text = result.error
        end if
    else
        data = result.data
        if result.mode = "radio"
            m.stations = []
            if type(data.stations) = "roArray"
                for each station in data.stations
                    if type(station) = "roAssociativeArray"
                        streamUrl = Text(station.streamUrl).Trim()
                        if IsWebUrl(streamUrl) and Instr(1, streamUrl, "|") = 0
                            m.stations.Push({ title: Text(station.name), number: Text(station.code), url: streamUrl, logo: Text(station.logoUrl), group: Text(station.genre), headers: CopyHeaders(station.requestHeaders), id: Text(station.code) })
                        end if
                    end if
                end for
            end if
            if m.welcomeVisible and m.welcomeStep = 3 then updateWelcomeReadyView()
        else if result.mode = "weather"
            if result.location = m.weatherLocation
                m.weather = data : m.weatherError = ""
                updateHeaderBar()
                if m.view = "home" then updateHomeHero()
            end if
        else if result.mode = "scores"
            if type(data.games) = "roArray"
                m.sportsGames = data.games
            end if
        else
            if type(data.summaries) = "roAssociativeArray" then m.summaries = data.summaries
            m.guideError = Text(data.guideError)
            if result.mode = "guide" and m.guideChannel <> invalid
                if result.channel = m.guideChannel.id
                    m.schedule = []
                    if type(data.programmes) = "roArray" then m.schedule = data.programmes
                end if
            end if
            if m.osd.visible then refreshOsdContent()
            if m.miniGuide.visible then renderMiniGuide()
        end if
        renderRows()
    end if
    if m.extraQueue.Count() > 0 then m.extraTimer.control = "start"
end sub

sub openSection(index as Integer)
    if index < 0 or index >= m.views.Count() then return
    m.navIndex = index
    m.view = m.views[index] : m.guideChannel = invalid : m.activeSeries = invalid : m.focusedIndex = 0
    syncBrowsePlayerMode()
    renderRows()
    if m.view = "radio" or (m.view = "home" and m.stations.Count() = 0) then queueExtra("radio")
    if m.view = "guide" or m.view = "home" or m.view = "sports" then queueExtra("summary")
    if m.view = "home" or m.view = "sports" then queueExtra("scores")
    if m.view = "weather" and m.weather = invalid then queueExtra("weather")
    if m.view = "apps"
        m.navFocused = false
        m.appsGrid.SetFocus(true)
    else if m.view = "sports"
        m.navFocused = false
        if m.sportsFilteredCards.Count() > 0
            m.sportsGrid.SetFocus(true)
        else
            m.sportsFilterFocus.SetFocus(true)
        end if
        renderSportsChips()
    else if m.view = "movies"
        m.navFocused = false
        if m.rows.Count() > 0
            m.list.SetFocus(true)
        else if m.movieFilters.Count() > 0
            m.moviesFilterFocus.SetFocus(true)
        else
            m.navFocused = true
            m.topNavFocus.SetFocus(true)
        end if
        renderMoviesChips()
    else if m.view <> "weather" and m.rows.Count() > 0
        m.navFocused = false
        m.list.SetFocus(true)
    else
        m.navFocused = true
        m.topNavFocus.SetFocus(true)
    end if
    renderTopNav()
end sub

sub openSectionByName(name as String)
    target = name
    if target = "live" then target = "guide"
    for i = 0 to m.views.Count() - 1
        if m.views[i] = target
            openSection(i) : return
        end if
    end for
end sub

sub saveFavorites()
    m.stateRegistry.Write("favorites", SerializeIdList(m.favoriteIds))
    m.stateRegistry.Flush()
end sub

sub saveRecents()
    m.stateRegistry.Write("recents", SerializeIdList(m.recentIds))
    m.stateRegistry.Flush()
end sub

sub saveVodProgress()
    m.stateRegistry.Write("vodProgress", SerializeVodProgress(m.vodProgress, 40))
    m.stateRegistry.Flush()
end sub

sub trackRecentChannel(channel as Dynamic)
    if type(channel) <> "roAssociativeArray" or channel.isMovie = true then return
    key = ChannelKey(channel)
    if key = "" then return
    m.recentIds = RecordRecentChannel(m.recentIds, key, 10)
    saveRecents()
end sub

function channelTitleWithStar(channel as Dynamic, baseTitle = "" as String) as String
    label = baseTitle
    if label = "" and type(channel) = "roAssociativeArray"
        label = Text(channel.callsign)
        if label = "" then label = Text(channel.title)
    end if
    if type(channel) = "roAssociativeArray" and channel.isMovie <> true
        if IsFavoriteChannel(m.favoriteIds, ChannelKey(channel)) then return "★ " + label
    end if
    return label
end function

function focusedLiveChannel() as Dynamic
    if m.pending or m.playerMode = "fullscreen" then return invalid
    if m.view = "schedule" then return m.guideChannel
    if m.view = "movies" or m.view = "series" or m.view = "apps" or m.view = "sports" or m.view = "radio" or m.view = "weather" or m.view = "settings" then return invalid
    index = m.list.itemFocused
    if index < 0 then index = m.focusedIndex
    if index < 0 or index >= m.rows.Count() then return invalid
    row = m.rows[index]
    if type(row) <> "roAssociativeArray" then return invalid
    if m.view = "home"
        if row.kind = "play" and type(row.target) = "roAssociativeArray" and row.target.isMovie <> true
            return row.target
        end if
        return invalid
    end if
    if row.isMovie = true then return invalid
    return row
end function

sub toggleFavoriteForChannel(channel as Dynamic)
    if type(channel) <> "roAssociativeArray" or channel.isMovie = true then return
    key = ChannelKey(channel)
    if key = "" then return
    wasFav = IsFavoriteChannel(m.favoriteIds, key)
    m.favoriteIds = ToggleFavoriteChannel(m.favoriteIds, key)
    saveFavorites()
    queueCloudSync("pushSyncState", BuildFavoritesSyncPayload(m.favoriteIds, "replace"))
    if wasFav
        m.status.text = "Removed " + Text(channel.title, "channel") + " from Favorites"
    else
        m.status.text = "Added ★ " + Text(channel.title, "channel") + " to Favorites"
    end if
    if m.playerMode <> "fullscreen" then renderRows()
    if m.osd.visible then refreshOsdContent()
    if m.miniGuide.visible then renderMiniGuide()
    restoreFocus()
end sub

function buildHomeRows(now as Integer) as Object
    rows = []
    seenUrls = {}
    seenMovieIds = {}
    ' 1. Continue Watching (last watched live channel + in-progress VOD movies)
    if m.lastChannelUrl <> ""
        for each channel in m.channels
            if channel.url = m.lastChannelUrl
                prog = ResolveChannelShowLine(channel, m.summaries, m.sportsGames, now)
                rows.Push({ kind: "play", target: channel, number: "LAST", title: "Continue · " + channelTitleWithStar(channel), description: prog, logo: Text(channel.logo) })
                seenUrls[channel.url] = true
                exit for
            end if
        end for
    end if
    if type(m.vodProgress) = "roAssociativeArray" and m.vodProgress.Count() > 0 and m.movies.Count() > 0
        resumeAdded = 0
        for each mv in m.movies
            if resumeAdded >= 3 then exit for
            resumePrefix = MovieResumePrefix(m.vodProgress, mv)
            if resumePrefix <> ""
                mvId = MovieIdFromChannel(mv)
                rows.Push({ kind: "movie", target: mv, number: "RESUME", title: mv.title, description: resumePrefix + Text(mv.group), logo: Text(mv.logo) })
                if mvId <> "" then seenMovieIds[LCase(mvId)] = true
                resumeAdded++
            end if
        end for
    end if
    ' 2. Favorites (when populated, up to 6)
    favChannels = ResolveChannelsByKeys(m.channels, m.favoriteIds, 6)
    for each channel in favChannels
        if not seenUrls.DoesExist(channel.url)
            prog = ResolveChannelShowLine(channel, m.summaries, m.sportsGames, now)
            rows.Push({ kind: "play", target: channel, number: "★ FAV", title: "★ " + channel.title, description: "Favorites · " + prog, logo: Text(channel.logo) })
            seenUrls[channel.url] = true
        end if
    end for
    ' 3. Recent Channels (when populated, up to 5)
    recentChannels = ResolveChannelsByKeys(m.channels, m.recentIds, 6)
    recentsAdded = 0
    for each channel in recentChannels
        if not seenUrls.DoesExist(channel.url) and recentsAdded < 5
            prog = ResolveChannelShowLine(channel, m.summaries, m.sportsGames, now)
            rows.Push({ kind: "play", target: channel, number: "RECENT", title: channelTitleWithStar(channel), description: "Recent Channels · " + prog, logo: Text(channel.logo) })
            seenUrls[channel.url] = true
            recentsAdded++
        end if
    end for
    ' 4. Live Sports Scoreboard (NBA, NFL, MLB, NHL, NCAA) with Direct Watchable Channel Tuning
    scoresAdded = 0
    freshGames = FilterFreshSportsGames(m.sportsGames, now)
    if freshGames.Count() > 0
        for each game in freshGames
            if scoresAdded >= 6 then exit for
            directCh = MatchScoreboardChannel(game, m.channels, m.summaries, now)
            badge = Text(game.subLeague, "SCORE")
            if Text(game.state) = "in" then badge = "● " + badge
            scoreTitle = FormatScoreboardLine(game)
            chBadge = FormatScoreboardChannelBadge(game, directCh)
            if directCh <> invalid
                logoUrl = Text(directCh.logo)
                if logoUrl = "" then logoUrl = Text(game.homeLogo, Text(game.awayLogo))
                rows.Push({ kind: "play", target: directCh, game: game, number: badge, title: scoreTitle, description: chBadge, logo: logoUrl })
            else
                logoUrl = Text(game.homeLogo, Text(game.awayLogo))
                rows.Push({ kind: "sports", target: invalid, game: game, number: badge, title: scoreTitle, description: chBadge, logo: logoUrl })
            end if
            scoresAdded++
        end for
    end if
    ' Fallback to verified Live Events only when no scoreboard games are loaded
    if scoresAdded = 0
        eventsAdded = 0
        for each channel in m.channels
            if IsValidLiveEventChannel(channel, now) and eventsAdded < 4
                window = Text(channel.league, "LIVE") + " · " + ClockLabel(channel.eventStart) + " – " + ClockLabel(channel.eventEnd)
                rows.Push({ kind: "play", target: channel, number: "LIVE", title: channelTitleWithStar(channel, Text(channel.eventTitle, channel.title)), description: window, logo: Text(channel.logo) })
                seenUrls[channel.url] = true
                eventsAdded++
            end if
        end for
    end if
    ' 5. On Now: Channels currently airing a live EPG programme (up to 6)
    onNowAdded = 0
    for each channel in m.channels
        if not seenUrls.DoesExist(channel.url) and not IsLiveEventChannel(channel) and onNowAdded < 6
            current = CurrentProgramme(ChannelSummary(m.summaries, channel.id), now)
            if current <> invalid
                badge = Text(channel.number, "ON")
                rows.Push({ kind: "play", target: channel, number: badge, title: channelTitleWithStar(channel), description: ResolveChannelShowLine(channel, m.summaries, freshGames, now), logo: Text(channel.logo) })
                seenUrls[channel.url] = true
                onNowAdded++
            end if
        end if
    end for
    ' 6. Featured Movies On Demand (up to 6)
    featuredMoviesAdded = 0
    for each mv in m.movies
        if featuredMoviesAdded >= 6 then exit for
        mvId = LCase(MovieIdFromChannel(mv))
        if mvId = "" or not seenMovieIds.DoesExist(mvId)
            resumePrefix = MovieResumePrefix(m.vodProgress, mv)
            rows.Push({ kind: "movie", target: mv, number: "FILM", title: mv.title, description: resumePrefix + Text(mv.group), logo: Text(mv.logo) })
            featuredMoviesAdded++
        end if
    end for
    ' 7. Top Live Channels fallback (if EPG hasn't populated 6 channels yet)
    for each channel in m.channels
        if not seenUrls.DoesExist(channel.url) and not IsLiveEventChannel(channel) and onNowAdded < 6
            badge = Text(channel.number, "TV")
            prog = ResolveChannelShowLine(channel, m.summaries, freshGames, now)
            rows.Push({ kind: "play", target: channel, number: badge, title: channelTitleWithStar(channel), description: prog, logo: Text(channel.logo) })
            seenUrls[channel.url] = true
            onNowAdded++
        end if
    end for
    ' 8. Featured Radio Picks (up to 3)
    maxRadio = m.stations.Count() - 1
    if maxRadio > 2 then maxRadio = 2
    for i = 0 to maxRadio
        st = m.stations[i]
        rows.Push({ kind: "radio", target: st, number: "RADIO", title: st.title, description: "Live Radio · " + Text(st.group), logo: Text(st.logo) })
    end for
    return rows
end function

function buildSettingsRows() as Object
    startLabel = "Home Screen"
    if m.startView = "guide" then startLabel = "Channel Guide"
    resumeEnabled = m.config.resumeLastChannel = true
    if m.autoResumePref = "true" then resumeEnabled = true
    if m.autoResumePref = "false" then resumeEnabled = false
    resumeLabel = "Off"
    if resumeEnabled then resumeLabel = "On"
    radioLabel = "No station playing"
    if m.radioTitle <> "" then radioLabel = "Playing: " + m.radioTitle + " (OK to stop)"
    return [
        { setting: "sync", number: "SYNC", title: "Sync & Refresh Content Now", description: "Reload channels, movies, EPG guide, radio & weather from GlzHub" }
        { setting: "osd", number: m.osdTimeout.ToStr() + "s", title: "Player OSD Banner Timeout", description: "Display duration: " + m.osdTimeout.ToStr() + " seconds · Press OK to cycle (3s / 5s / 8s / 12s)" }
        { setting: "start", number: "BOOT", title: "Default Startup Screen", description: "Opens to: " + startLabel + " · Press OK to toggle" }
        { setting: "resume", number: resumeLabel, title: "Auto-Resume Last Channel", description: "Automatically tune last watched channel on launch: " + resumeLabel }
        { setting: "radio", number: "AUDIO", title: "Background Radio Control", description: radioLabel }
        { setting: "welcome", number: "SETUP", title: "Welcome & Setup Wizard", description: "Re-open the 3-step GLZ TV welcome and GlzHub pairing guide" }
        { setting: "repair", number: "PAIR", title: "Re-pair Roku with GlzHub", description: "Unlink current device token and generate a new pairing code" }
    ]
end function

function buildAppsContent(apps as Object, mode = "grid" as String) as Object
    root = CreateObject("roSGNode", "ContentNode")
    if type(apps) <> "roArray" then return root
    for each entry in apps
        if type(entry) = "roAssociativeArray"
            item = root.CreateChild("ContentNode")
            item.title = Text(entry.name, "App")
            item.description = Text(entry.subtitle, "Entertainment")
            item.shortDescriptionLine1 = Text(entry.badge, "APP")
            item.shortDescriptionLine2 = Text(entry.accent, "0x1E293BFF")
            art = Text(entry.artwork).Trim()
            if IsWebUrl(art) then item.hdPosterUrl = art
            item.rating = mode
        end if
    end for
    return root
end function

sub launchEntertainmentApp(app as Dynamic, fromPlayer = false as Boolean)
    if type(app) <> "roAssociativeArray" then return
    streamUrl = Text(app.streamUrl).Trim()
    if IsWebUrl(streamUrl) and Instr(1, streamUrl, "|") = 0
        if fromPlayer then hideAppDrawer()
        playItem({
            id: "app:" + Text(app.id)
            title: Text(app.name, "App")
            url: streamUrl
            logo: Text(app.artwork)
            group: Text(app.subtitle, "Entertainment App")
            number: Text(app.badge, "APP")
            headers: {}
            isMovie: false
            eventTitle: ""
            league: ""
            eventStart: 0
            eventEnd: 0
        })
        return
    end if
    chId = Text(app.channelId).Trim()
    msg = Text(app.name, "App") + " — Press Home on your Roku remote to launch"
    if chId <> "" then msg = Text(app.name, "App") + " (Roku Channel " + chId + ") — Press Home to launch"
    if fromPlayer
        if m.appDrawerStatus <> invalid then m.appDrawerStatus.text = msg
    else
        m.status.text = msg
    end if
end sub

sub showYouTubeHandOff(movie as Object)
    dialog = CreateObject("roSGNode", "Dialog")
    dialog.title = "Watch on YouTube"
    dialog.message = Chr(34) + Text(movie.title) + Chr(34) + " plays in the YouTube channel." + Chr(10) + "Press Home, open YouTube and search for the title."
    dialog.buttons = ["OK"]
    dialog.ObserveField("buttonSelected", "onYouTubeDialogClosed")
    m.top.dialog = dialog
end sub

sub onYouTubeDialogClosed()
    if m.top.dialog <> invalid then m.top.dialog.close = true
end sub

sub onHomeAppSelected()
    if m.apps = invalid or m.apps.Count() = 0 then return
    idx = m.appsGrid.itemSelected
    if idx < 0 or idx >= m.apps.Count() then return
    launchEntertainmentApp(m.apps[idx], false)
end sub

sub onDrawerAppSelected()
    if m.apps = invalid or m.apps.Count() = 0 then return
    idx = m.appDrawerGrid.itemSelected
    if idx < 0 or idx >= m.apps.Count() then return
    launchEntertainmentApp(m.apps[idx], true)
end sub

sub renderSportsChips()
    chipsFocused = (m.sportsFilterFocus <> invalid and m.sportsFilterFocus.HasFocus())
    for i = 0 to m.sportsChips.Count() - 1
        bg = m.sportsChipBgs[i]
        lbl = m.sportsChipLabels[i]
        line = m.sportsChipLines[i]
        isFocused = (chipsFocused and i = m.sportsFilterIndex)
        isActive = (i = m.sportsActiveFilter)
        if bg <> invalid
            if isFocused
                bg.color = "0x1990FFFF"
            else if isActive
                bg.color = "0x1A2638FF"
            else
                bg.color = "0x12161EFF"
            end if
        end if
        if lbl <> invalid
            if isFocused or isActive
                lbl.color = "0xFFFFFFFF"
            else
                lbl.color = "0x94A3B8FF"
            end if
        end if
        if line <> invalid
            line.visible = (isFocused or isActive)
        end if
    end for
end sub

sub buildSportsCards(now as Integer)
    freshGames = FilterFreshSportsGames(m.sportsGames, now)
    chip = "ALL"
    if m.sportsActiveFilter >= 0 and m.sportsActiveFilter < m.sportsChips.Count()
        chip = m.sportsChips[m.sportsActiveFilter]
    end if
    filtered = FilterSportsGamesByChip(freshGames, chip)
    m.sportsFilteredCards = []
    root = CreateObject("roSGNode", "ContentNode")
    liveCount = 0
    matchedCount = 0
    for each game in filtered
        if LCase(Text(game.state)) = "in" then liveCount++
        directCh = MatchScoreboardChannel(game, m.channels, m.summaries, now)
        if directCh <> invalid then matchedCount++
        m.sportsFilteredCards.Push({ game: game, channel: directCh })
        item = root.CreateChild("ContentNode")
        item.title = FormatScoreboardLine(game)
        st = LCase(Text(game.state))
        lgLabel = Text(game.subLeague, Text(game.league, "SPORTS"))
        if st = "in"
            item.shortDescriptionLine1 = "● LIVE · " + lgLabel
        else if st = "post"
            item.shortDescriptionLine1 = "FINAL · " + lgLabel
        else
            item.shortDescriptionLine1 = "UPCOMING · " + lgLabel
        end if
        item.shortDescriptionLine2 = FormatScoreboardChannelBadge(game, directCh)
        awayName = SportsTeamDisplay(game.awayRank, Text(game.awayName, Text(game.awayAbbr)))
        homeName = SportsTeamDisplay(game.homeRank, Text(game.homeName, Text(game.homeAbbr)))
        item.description = awayName + " @ " + homeName
        matchedFlag = "0"
        if directCh <> invalid then matchedFlag = "1"
        item.rating = st + "|" + matchedFlag
        awayLogo = Text(game.awayLogo).Trim()
        homeLogo = Text(game.homeLogo).Trim()
        if IsWebUrl(awayLogo) then item.hdPosterUrl = awayLogo
        if IsWebUrl(homeLogo) then item.sdPosterUrl = homeLogo
    end for
    m.sportsGrid.content = root
    hasCards = (m.sportsFilteredCards.Count() > 0)
    m.sportsGrid.visible = hasCards
    if m.sportsEmptyGroup <> invalid then m.sportsEmptyGroup.visible = not hasCards
    if not hasCards and m.sportsEmptyLabel <> invalid
        if freshGames.Count() = 0
            m.sportsEmptyLabel.text = "No games scheduled right now. Press * to Refresh scoreboards."
        else
            m.sportsEmptyLabel.text = "No " + chip + " games right now. Choose ALL or another league chip above."
        end if
    end if
    if m.sportsFilterSummary <> invalid
        m.sportsFilterSummary.text = liveCount.ToStr() + " Live · " + m.sportsFilteredCards.Count().ToStr() + " Games · " + matchedCount.ToStr() + " Watchable"
    end if
    m.top.findNode("channelCount").text = m.sportsFilteredCards.Count().ToStr() + " games · OK Tunes Channel"
end sub

sub onSportsCardSelected()
    if m.playerMode = "fullscreen" then return
    idx = m.sportsGrid.itemSelected
    if idx < 0 or idx >= m.sportsFilteredCards.Count() then return
    card = m.sportsFilteredCards[idx]
    if type(card) <> "roAssociativeArray" then return
    if card.channel <> invalid
        playItem(card.channel)
    else
        openSectionByName("guide")
    end if
end sub

function handleSportsFilterKey(key as String) as Boolean
    total = m.sportsChips.Count()
    if key = "left"
        m.sportsFilterIndex = (m.sportsFilterIndex - 1 + total) mod total
        m.sportsActiveFilter = m.sportsFilterIndex
        buildSportsCards(CreateObject("roDateTime").AsSeconds())
        renderSportsChips()
        return true
    else if key = "right"
        m.sportsFilterIndex = (m.sportsFilterIndex + 1) mod total
        m.sportsActiveFilter = m.sportsFilterIndex
        buildSportsCards(CreateObject("roDateTime").AsSeconds())
        renderSportsChips()
        return true
    else if LCase(key) = "ok" or key = "down"
        m.sportsActiveFilter = m.sportsFilterIndex
        buildSportsCards(CreateObject("roDateTime").AsSeconds())
        if m.sportsFilteredCards.Count() > 0
            m.sportsGrid.SetFocus(true)
        end if
        renderSportsChips()
        return true
    else if key = "up" or key = "back"
        focusTopNav()
        renderSportsChips()
        return true
    end if
    return true
end function

sub rebuildMoviesCatalog()
    m.moviesCatalog = GroupMoviesCatalog(m.movies, m.vodProgress)
    filters = []
    if type(m.moviesCatalog) = "roAssociativeArray" and type(m.moviesCatalog.sections) = "roArray"
        for each sec in m.moviesCatalog.sections
            if filters.Count() >= 7 then exit for
            filters.Push(sec)
        end for
    end if
    m.movieFilters = filters
    if m.movieActiveFilter >= m.movieFilters.Count() then m.movieActiveFilter = 0
    if m.movieFilterIndex >= m.movieFilters.Count() then m.movieFilterIndex = 0
end sub

sub openSeriesDetail(seriesCard as Object)
    if type(seriesCard) <> "roAssociativeArray" or type(seriesCard.episodes) <> "roArray" then return
    m.moviesReturnFocusIndex = m.focusedIndex
    m.activeSeries = seriesCard
    seasonFilters = [{ id: "all", title: "All Seasons", season: 0, items: seriesCard.episodes }]
    seasonMap = {}
    seasonNums = []
    for each ep in seriesCard.episodes
        sn = 1
        if ep.seasonNumber <> invalid and (type(ep.seasonNumber) = "Integer" or type(ep.seasonNumber) = "roInt") and ep.seasonNumber > 0
            sn = ep.seasonNumber
        end if
        sKey = sn.ToStr()
        if not seasonMap.DoesExist(sKey)
            seasonMap[sKey] = []
            seasonNums.Push(sn)
        end if
        seasonMap[sKey].Push(ep)
    end for
    for i = 1 to seasonNums.Count() - 1
        cur = seasonNums[i]
        j = i - 1
        while j >= 0 and seasonNums[j] > cur
            seasonNums[j + 1] = seasonNums[j]
            j--
        end while
        seasonNums[j + 1] = cur
    end for
    for each sn in seasonNums
        if seasonFilters.Count() >= 7 then exit for
        seasonFilters.Push({ id: "season:" + sn.ToStr(), title: "Season " + sn.ToStr(), season: sn, items: seasonMap[sn.ToStr()] })
    end for
    m.seriesSeasonFilters = seasonFilters
    m.seriesActiveSeason = 0
    m.seriesSeasonIndex = 0
    m.view = "series"
    m.focusedIndex = 0
    syncBrowsePlayerMode()
    renderRows()
    renderTopNav()
    restoreFocus()
end sub

sub openChannelSchedule(channel as Object)
    if type(channel) <> "roAssociativeArray" then return
    m.guideChannel = channel
    m.schedule = []
    m.view = "schedule"
    m.focusedIndex = 0
    syncBrowsePlayerMode()
    queueExtra("guide", Text(channel.id))
    renderRows()
    renderTopNav()
    restoreFocus()
end sub

function activeMoviesFilterList() as Object
    if m.view = "series" then return m.seriesSeasonFilters
    return m.movieFilters
end function

sub renderMoviesChips()
    filters = activeMoviesFilterList()
    chipsFocused = (m.moviesFilterFocus <> invalid and m.moviesFilterFocus.HasFocus())
    activeIdx = m.movieActiveFilter
    focusIdx = m.movieFilterIndex
    if m.view = "series"
        activeIdx = m.seriesActiveSeason
        focusIdx = m.seriesSeasonIndex
    end if
    for i = 0 to 6
        bg = m.moviesChipBgs[i]
        lbl = m.moviesChipLabels[i]
        line = m.moviesChipLines[i]
        hasChip = (i < filters.Count())
        if bg <> invalid then bg.visible = hasChip
        if lbl <> invalid then lbl.visible = hasChip
        if line <> invalid then line.visible = false
        if hasChip
            chipTitle = Text(filters[i].title)
            if Len(chipTitle) > 15 then chipTitle = Left(chipTitle, 14) + "…"
            if lbl <> invalid then lbl.text = chipTitle
            isFocused = (chipsFocused and i = focusIdx)
            isActive = (i = activeIdx)
            if bg <> invalid
                if isFocused
                    bg.color = "0x1990FFFF"
                else if isActive
                    bg.color = "0x1A2638FF"
                else
                    bg.color = "0x12161EFF"
                end if
            end if
            if lbl <> invalid
                if isFocused or isActive
                    lbl.color = "0xFFFFFFFF"
                else
                    lbl.color = "0x94A3B8FF"
                end if
            end if
            if line <> invalid then line.visible = (isFocused or isActive)
        end if
    end for
    if m.moviesFilterSummary <> invalid
        if m.view = "series" and m.activeSeries <> invalid
            m.moviesFilterSummary.text = "Back ← Movies"
        else
            m.moviesFilterSummary.text = m.rows.Count().ToStr() + " titles"
        end if
    end if
end sub

function handleMoviesFilterKey(key as String) as Boolean
    filters = activeMoviesFilterList()
    total = filters.Count()
    if total <= 0
        if key = "up" or key = "back"
            if m.view = "series"
                m.view = "movies" : m.activeSeries = invalid : m.focusedIndex = m.moviesReturnFocusIndex : renderRows() : restoreFocus() : return true
            end if
            focusTopNav()
        end if
        return true
    end if
    if key = "left"
        if m.view = "series"
            m.seriesSeasonIndex = (m.seriesSeasonIndex - 1 + total) mod total
            m.seriesActiveSeason = m.seriesSeasonIndex
        else
            m.movieFilterIndex = (m.movieFilterIndex - 1 + total) mod total
            m.movieActiveFilter = m.movieFilterIndex
        end if
        m.focusedIndex = 0
        renderRows()
        m.moviesFilterFocus.SetFocus(true)
        renderMoviesChips()
        return true
    else if key = "right"
        if m.view = "series"
            m.seriesSeasonIndex = (m.seriesSeasonIndex + 1) mod total
            m.seriesActiveSeason = m.seriesSeasonIndex
        else
            m.movieFilterIndex = (m.movieFilterIndex + 1) mod total
            m.movieActiveFilter = m.movieFilterIndex
        end if
        m.focusedIndex = 0
        renderRows()
        m.moviesFilterFocus.SetFocus(true)
        renderMoviesChips()
        return true
    else if LCase(key) = "ok" or key = "down"
        if m.rows.Count() > 0
            m.list.SetFocus(true)
            renderMoviesChips()
        end if
        return true
    else if key = "back"
        if m.view = "series"
            m.view = "movies" : m.activeSeries = invalid : m.focusedIndex = m.moviesReturnFocusIndex : renderRows() : restoreFocus() : return true
        end if
        focusTopNav()
        renderMoviesChips()
        return true
    else if key = "up"
        focusTopNav()
        renderMoviesChips()
        return true
    end if
    return true
end function

sub updateMoviesHero(item as Dynamic)
    backdrop = m.top.findNode("moviesHeroBackdrop")
    poster = m.top.findNode("moviesHeroPoster")
    badgeBg = m.top.findNode("moviesHeroBadgeBg")
    badgeTxt = m.top.findNode("moviesHeroBadgeText")
    metaPills = m.top.findNode("moviesHeroMetaPills")
    hintLbl = m.top.findNode("moviesHeroHint")
    titleLbl = m.top.findNode("moviesHeroTitle")
    synopsisLbl = m.top.findNode("moviesHeroSynopsis")
    progTrack = m.top.findNode("moviesHeroProgressTrack")
    progFill = m.top.findNode("moviesHeroProgressFill")
    if type(item) <> "roAssociativeArray"
        if backdrop <> invalid then backdrop.visible = false
        if poster <> invalid then poster.uri = "pkg:/images/glztv_logo_emblem.png"
        if badgeBg <> invalid then badgeBg.color = "0x1990FFFF"
        if badgeTxt <> invalid then badgeTxt.text = "CINEMA"
        if metaPills <> invalid then metaPills.text = "On-Demand Movies & Series"
        if hintLbl <> invalid then hintLbl.text = ""
        if titleLbl <> invalid then titleLbl.text = "Movies On Demand"
        if synopsisLbl <> invalid then synopsisLbl.text = "Publish movies or TV episodes in GlzHub Movie Studio to stream on demand here."
        if progTrack <> invalid then progTrack.visible = false
        if progFill <> invalid then progFill.visible = false
        return
    end if
    artBackdrop = Text(item.backdropUrl).Trim()
    artPoster = Text(item.logo).Trim()
    if not IsWebUrl(artBackdrop) and IsWebUrl(artPoster) then artBackdrop = artPoster
    if backdrop <> invalid
        if IsWebUrl(artBackdrop)
            backdrop.uri = artBackdrop
            backdrop.visible = true
        else
            backdrop.uri = "pkg:/images/splash_hd.jpg"
            backdrop.visible = true
        end if
    end if
    if poster <> invalid
        if IsWebUrl(artPoster)
            poster.uri = artPoster
        else if IsWebUrl(artBackdrop)
            poster.uri = artBackdrop
        else
            poster.uri = "pkg:/images/glztv_logo_emblem.png"
        end if
    end if
    if titleLbl <> invalid then titleLbl.text = Text(item.title, "Movie")
    if item.isSeriesGroup = true
        if badgeBg <> invalid then badgeBg.color = "0xA855F7FF"
        if badgeTxt <> invalid then badgeTxt.text = "TV SERIES"
        metaParts = []
        if Text(item.countLabel) <> "" then metaParts.Push(Text(item.countLabel))
        if item.releaseYear <> invalid and item.releaseYear > 0 then metaParts.Push(item.releaseYear.ToStr())
        gLbl = MovieGenresLabel(item.genres)
        if gLbl <> "" then metaParts.Push(gLbl)
        if metaPills <> invalid then metaPills.text = metaParts.Join("  •  ")
        if hintLbl <> invalid then hintLbl.text = "OK View Episodes →"
        if synopsisLbl <> invalid then synopsisLbl.text = Text(item.description, "Select to browse seasons and episodes with per-episode resume.")
        if progTrack <> invalid then progTrack.visible = false
        if progFill <> invalid then progFill.visible = false
        return
    end if
    resumePos = VodResumePosition(m.vodProgress, item)
    epCode = ""
    if item.seasonNumber <> invalid and item.episodeNumber <> invalid
        epCode = FormatEpisodeCode(item.seasonNumber, item.episodeNumber)
    end if
    if resumePos >= 10
        if badgeBg <> invalid then badgeBg.color = "0x10B981FF"
        if badgeTxt <> invalid
            if epCode <> "" then badgeTxt.text = epCode else badgeTxt.text = "RESUME"
        end if
        if hintLbl <> invalid then hintLbl.text = "▶ Resume " + FormatResumeTime(resumePos)
    else if epCode <> ""
        if badgeBg <> invalid then badgeBg.color = "0xA855F7FF"
        if badgeTxt <> invalid then badgeTxt.text = epCode
        if hintLbl <> invalid then hintLbl.text = "▶ OK Play Episode"
    else
        if badgeBg <> invalid then badgeBg.color = "0x1990FFFF"
        if badgeTxt <> invalid then badgeTxt.text = "MOVIE"
        if hintLbl <> invalid then hintLbl.text = "▶ OK Play Now"
    end if
    metaParts = []
    if item.releaseYear <> invalid and item.releaseYear > 0 then metaParts.Push(item.releaseYear.ToStr())
    if item.runtimeMinutes <> invalid and item.runtimeMinutes > 0 then metaParts.Push(item.runtimeMinutes.ToStr() + " min")
    gLbl = MovieGenresLabel(item.genres)
    if gLbl <> "" then metaParts.Push(gLbl)
    if metaParts.Count() = 0 then metaParts.Push(Text(item.group, "On Demand"))
    if metaPills <> invalid then metaPills.text = metaParts.Join("  •  ")
    if synopsisLbl <> invalid then synopsisLbl.text = Text(item.description, "Streaming on demand from GlzHub.")
    if progTrack <> invalid and progFill <> invalid
        if resumePos >= 10
            dur = 0
            mvId = MovieIdFromChannel(item)
            if mvId <> "" and type(m.vodProgress) = "roAssociativeArray" and m.vodProgress.DoesExist(mvId)
                dur = ToIntSafe(m.vodProgress[mvId]["durationSec"])
            end if
            if dur <= 0 and item.runtimeMinutes <> invalid and item.runtimeMinutes > 0 then dur = item.runtimeMinutes * 60
            pct = 0.25
            if dur > 0 then pct = resumePos * 1.0 / dur
            if pct < 0.05 then pct = 0.05
            if pct > 1.0 then pct = 1.0
            progTrack.visible = true
            progFill.visible = true
            progFill.width = Int(pct * 420)
        else
            progTrack.visible = false
            progFill.visible = false
        end if
    end if
end sub

sub resetEpgDetailBadges()
    if m.detailAccentBar <> invalid then m.detailAccentBar.color = "0x1990FFFF"
    if m.epgBadgeBar <> invalid then m.epgBadgeBar.visible = false
    for i = 0 to 3
        if m.epgPillBgs[i] <> invalid then m.epgPillBgs[i].visible = false
        if m.epgPillTexts[i] <> invalid then m.epgPillTexts[i].visible = false
    end for
    detailTitle = m.top.findNode("detailTitle")
    detailMeta = m.top.findNode("detailMeta")
    detailGroup = m.top.findNode("detailGroup")
    if detailTitle <> invalid then detailTitle.translation = [24, 148]
    if detailMeta <> invalid then detailMeta.translation = [24, 206]
    if m.detailDivider <> invalid then m.detailDivider.translation = [24, 238]
    if detailGroup <> invalid then detailGroup.translation = [24, 248]
end sub

sub renderEpgDetailBadges(programme as Dynamic, channel as Dynamic)
    info = FormatEpgBadges(programme, channel)
    accentColor = NormalizeRokuHexColor(info.accentHex, "0x1990FFFF")
    if m.detailAccentBar <> invalid then m.detailAccentBar.color = accentColor
    if m.epgBadgeBar = invalid then return
    badges = info.badges
    if type(badges) <> "roArray" or badges.Count() = 0
        resetEpgDetailBadges()
        if m.detailAccentBar <> invalid then m.detailAccentBar.color = accentColor
        return
    end if
    m.epgBadgeBar.visible = true
    xPos = 0
    for i = 0 to 3
        bg = m.epgPillBgs[i]
        lbl = m.epgPillTexts[i]
        if i < badges.Count()
            tag = Text(badges[i])
            pillW = Len(tag) * 9 + 20
            if pillW < 54 then pillW = 54
            if pillW > 170 then pillW = 170
            if xPos + pillW > 490 then pillW = 490 - xPos
            if pillW >= 36
                pillColor = accentColor
                if tag = "LIVE"
                    pillColor = "0xEF4444FF"
                else if tag = "NEW"
                    pillColor = "0x1990FFFF"
                else if tag = "4K"
                    pillColor = "0xF59E0BFF"
                else if tag = "HD"
                    pillColor = "0x334155FF"
                end if
                if bg <> invalid
                    bg.translation = [xPos, 0] : bg.width = pillW : bg.color = pillColor : bg.visible = true
                end if
                if lbl <> invalid
                    lbl.translation = [xPos, 0] : lbl.width = pillW : lbl.text = tag : lbl.visible = true
                end if
                xPos += pillW + 8
            else
                if bg <> invalid then bg.visible = false
                if lbl <> invalid then lbl.visible = false
            end if
        else
            if bg <> invalid then bg.visible = false
            if lbl <> invalid then lbl.visible = false
        end if
    end for
    detailTitle = m.top.findNode("detailTitle")
    detailMeta = m.top.findNode("detailMeta")
    detailGroup = m.top.findNode("detailGroup")
    if detailTitle <> invalid then detailTitle.translation = [24, 166]
    if detailMeta <> invalid then detailMeta.translation = [24, 224]
    if m.detailDivider <> invalid then m.detailDivider.translation = [24, 254]
    if detailGroup <> invalid
        detailGroup.translation = [24, 264]
        detailGroup.height = 248
    end if
end sub

sub applyViewLayout()
    isHome = m.view = "home"
    isMovies = (m.view = "movies" or m.view = "series")
    isWeather = m.view = "weather"
    isApps = m.view = "apps"
    isSports = m.view = "sports"
    isFullWidth = isWeather or isApps or isSports
    m.top.findNode("homeHero").visible = isHome
    if m.moviesHero <> invalid then m.moviesHero.visible = isMovies
    if m.moviesFilterBar <> invalid then m.moviesFilterBar.visible = isMovies
    m.list.visible = not isFullWidth
    m.top.findNode("detailPanel").visible = not isFullWidth
    m.top.findNode("weatherCard").visible = isWeather
    m.appsView.visible = isApps
    m.sportsView.visible = isSports
    titleNode = m.top.findNode("sectionTitle")
    divNode = m.top.findNode("sectionDivider")
    divAccent = m.top.findNode("sectionDividerAccent")
    detailPanel = m.top.findNode("detailPanel")
    detailBorder = m.top.findNode("detailBorder")
    detailBg = m.top.findNode("detailBg")
    detailGroup = m.top.findNode("detailGroup")
    if isHome
        updateHomeHero()
        titleNode.translation = [36, 276]
        titleNode.width = 650
        divNode.translation = [36, 310]
        divNode.width = 650
        divAccent.translation = [36, 310]
        divAccent.width = 140
        m.list.translation = [36, 318]
        m.list.numRows = 4
        detailPanel.translation = [706, 276]
        detailBorder.height = 364
        detailBg.height = 362
        detailGroup.height = 102
    else if isMovies
        titleNode.translation = [36, 336]
        titleNode.width = 650
        divNode.translation = [36, 368]
        divNode.width = 650
        divAccent.translation = [36, 368]
        divAccent.width = 140
        m.list.translation = [36, 376]
        m.list.numRows = 4
        detailPanel.translation = [706, 336]
        detailBorder.height = 308
        detailBg.height = 306
        detailGroup.height = 50
    else
        titleNode.translation = [36, 110]
        if isFullWidth then titleNode.width = 1208 else titleNode.width = 650
        divNode.translation = [36, 146]
        if isFullWidth then divNode.width = 1208 else divNode.width = 650
        divAccent.translation = [36, 146]
        if isFullWidth then divAccent.width = 220 else divAccent.width = 140
        m.list.translation = [36, 154]
        m.list.numRows = 6
        detailPanel.translation = [706, 110]
        detailBorder.height = 530
        detailBg.height = 528
        detailGroup.height = 264
    end if
end sub

sub renderRows()
    sameView = (m.renderedView = m.view)
    m.renderedView = m.view
    index = m.focusedIndex
    if sameView and m.browser.visible and m.list.itemFocused >= 0 then index = m.list.itemFocused
    if index < 0 then index = 0
    m.rows = []
    applyViewLayout()
    isWeather = m.view = "weather"
    isApps = m.view = "apps"
    isSports = m.view = "sports"
    titles = {
        home: "On Now & Featured · OK Plays Immediately"
        guide: "Live Channels · OK tunes · Right 24h Schedule"
        sports: "Live Sports Scoreboards · OK Tunes Direct to Channel"
        apps: "Entertainment Apps · Full-Bleed Quick Launch"
        movies: "Movies & TV Series · Instant Cinema"
        series: "Episodes · Press Back for Movies"
        radio: "Live Radio · Audio continues while browsing"
        weather: "Weather · Forecast location from GlzHub"
        settings: "Settings & Device Diagnostics"
        schedule: "Channel Schedule · Next 24 Hours"
    }
    sectionText = Text(titles[m.view], "Glz TV")
    if m.view = "schedule" and m.guideChannel <> invalid
        sectionText = Text(m.guideChannel.title, "Channel") + " · Next 24 Hours"
    end if
    if isWeather
        m.top.findNode("sectionTitle").text = sectionText
        m.top.findNode("weatherText").text = WeatherLines(m.weather)
        if m.weather = invalid and m.weatherError <> "" then m.top.findNode("weatherText").text = m.weatherError
        m.top.findNode("channelCount").text = "Forecast updates every 15 minutes · Open-Meteo.com"
        updateFooter() : return
    end if
    if isApps
        m.top.findNode("sectionTitle").text = sectionText
        m.appsGrid.content = buildAppsContent(m.apps, "grid")
        m.top.findNode("channelCount").text = m.apps.Count().ToStr() + " apps · OK Open"
        updateFooter() : return
    end if
    now = CreateObject("roDateTime").AsSeconds()
    if isSports
        m.top.findNode("sectionTitle").text = sectionText
        buildSportsCards(now)
        renderSportsChips()
        updateFooter() : return
    end if
    if m.view = "home"
        m.rows = buildHomeRows(now)
    else if m.view = "favorites"
        m.rows = ResolveChannelsByKeys(m.channels, m.favoriteIds)
    else if m.view = "movies"
        if m.movieFilters.Count() > 0 and m.movieActiveFilter >= 0 and m.movieActiveFilter < m.movieFilters.Count()
            activeSec = m.movieFilters[m.movieActiveFilter]
            m.rows = activeSec.items
            sectionText = Text(activeSec.title, "Movies") + " · " + m.rows.Count().ToStr() + " titles"
        else
            m.rows = m.movies
        end if
    else if m.view = "series"
        if m.activeSeries <> invalid
            if m.seriesSeasonFilters.Count() > 0 and m.seriesActiveSeason >= 0 and m.seriesActiveSeason < m.seriesSeasonFilters.Count()
                activeSeason = m.seriesSeasonFilters[m.seriesActiveSeason]
                m.rows = activeSeason.items
                sectionText = Text(m.activeSeries.title, "Series") + " · " + Text(activeSeason.title)
            else
                m.rows = m.activeSeries.episodes
                sectionText = Text(m.activeSeries.title, "Series") + " · Episodes"
            end if
        end if
    else if m.view = "settings"
        m.rows = buildSettingsRows()
    else if m.view = "schedule"
        m.rows = m.schedule
    else if m.view = "radio"
        m.rows = m.stations
    else
        for each channel in m.channels
            if m.view = "events"
                if IsValidLiveEventChannel(channel, now) then m.rows.Push(channel)
            else
                if not IsLiveEventChannel(channel) or IsValidLiveEventChannel(channel, now) then m.rows.Push(channel)
            end if
        end for
    end if
    m.top.findNode("sectionTitle").text = sectionText
    root = CreateObject("roSGNode", "ContentNode")
    for i = 0 to m.rows.Count() - 1
        row = m.rows[i] : item = root.CreateChild("ContentNode")
        rowLogo = Text(row.logo)
        if IsWebUrl(rowLogo) then item.hdPosterUrl = rowLogo
        if m.view = "schedule"
            item.title = Text(row.title)
            badgeInfo = FormatEpgBadges(row, m.guideChannel)
            item.shortDescriptionLine2 = NormalizeRokuHexColor(badgeInfo.accentHex, "")
            primaryTag = ""
            if badgeInfo.isLive
                primaryTag = "LIVE"
            else if badgeInfo.isNew
                primaryTag = "NEW"
            else if badgeInfo.quality <> ""
                primaryTag = badgeInfo.quality
            else if badgeInfo.bucket = "ENTERTAINMENT"
                primaryTag = "ENT"
            else if badgeInfo.bucket <> "GENERAL"
                primaryTag = badgeInfo.bucket
            end if
            item.shortDescriptionLine1 = primaryTag
            schedLine = ClockLabel(row.start) + " – " + ClockLabel(row.end)
            if badgeInfo.text <> "" then schedLine += " · " + badgeInfo.text
            item.description = schedLine
            progIcon = Text(row.icon).Trim()
            if IsWebUrl(progIcon)
                item.hdPosterUrl = progIcon
            else if m.guideChannel <> invalid and IsWebUrl(Text(m.guideChannel.logo))
                item.hdPosterUrl = Text(m.guideChannel.logo)
            end if
        else if m.view = "series"
            epCode = FormatEpisodeCode(row.seasonNumber, row.episodeNumber)
            item.shortDescriptionLine1 = epCode
            if item.shortDescriptionLine1 = "" then item.shortDescriptionLine1 = "E" + (i + 1).ToStr()
            epTitle = Text(row.episodeTitle).Trim()
            if epTitle <> "" then item.title = epTitle else item.title = Text(row.title)
            item.description = FormatEpisodeResumeHint(m.vodProgress, row)
        else if m.view = "home" or m.view = "settings" or m.view = "movies"
            item.title = Text(row.title)
            item.shortDescriptionLine1 = Text(row.number, (i + 1).ToStr())
            if m.view = "movies"
                if row.isSeriesGroup = true
                    item.shortDescriptionLine1 = "SERIES"
                    item.description = Text(row.group, Text(row.countLabel))
                else
                    if VodResumePosition(m.vodProgress, row) >= 10 then item.shortDescriptionLine1 = "RESUME"
                    item.description = MovieResumePrefix(m.vodProgress, row) + Text(row.group)
                end if
            else
                item.description = Text(row.description)
            end if
        else
            item.title = row.title : item.shortDescriptionLine1 = Text(row.number)
            if item.shortDescriptionLine1 = "" then item.shortDescriptionLine1 = (i + 1).ToStr()
            if m.view = "events"
                item.title = channelTitleWithStar(row, Text(row.eventTitle, row.title))
                item.description = Text(row.league, "LIVE") + " · " + ClockLabel(row.eventStart) + " – " + ClockLabel(row.eventEnd)
            else if m.view = "radio"
                item.description = row.group
            else
                item.title = channelTitleWithStar(row)
                current = CurrentProgramme(ChannelSummary(m.summaries, row.id), now)
                badgeInfo = FormatEpgBadges(current, row)
                item.shortDescriptionLine2 = NormalizeRokuHexColor(badgeInfo.accentHex, "")
                showLine = ResolveChannelShowLine(row, m.summaries, m.sportsGames, now)
                if badgeInfo.isLive and Instr(1, UCase(showLine), "LIVE") = 0
                    showLine = "LIVE · " + showLine
                else if badgeInfo.isNew
                    showLine = "NEW · " + showLine
                end if
                item.description = showLine
            end if
        end if
    end for
    m.list.content = root
    if index >= m.rows.Count() then index = 0
    m.focusedIndex = index
    if m.rows.Count() > 0 then m.list.jumpToItem = index
    if m.view = "movies" or m.view = "series" then renderMoviesChips()
    m.top.findNode("channelCount").text = m.rows.Count().ToStr() + " items · * Options"
    if m.rows.Count() = 0
        if m.view = "schedule" or m.view = "guide" then m.status.text = "No programme data yet. " + m.guideError
        if m.view = "favorites" then m.status.text = "No favorites yet. Press * on any channel to add ★."
        if m.view = "movies" then m.status.text = "No movies published in GlzHub yet."
        if m.view = "series" then m.status.text = "No episodes available for this season."
        if m.view = "events" then m.status.text = "No active PPV events in the current lineup."
        if m.view = "radio" then m.status.text = "No radio stations loaded. Manage stations in GlzHub or choose Refresh."
    end if
    if m.view = "guide" or m.view = "schedule"
        if m.guideError <> ""
            m.status.text = m.guideError
        else if m.playerMode = "guide_backdrop" and m.liveChannel <> invalid
            m.status.text = "Playing " + Text(m.liveChannel.title) + " · Back or ▶ for Fullscreen · Right for 24h Schedule"
        else
            m.status.text = "Guide loaded · OK tunes live · Right opens 24h Schedule"
        end if
    end if
    showDetailsForIndex(index) : updateFooter()
end sub

function radioStatusBadge(row as Dynamic) as String
    if m.radioRow = invalid or row = invalid then return ""
    if Text(row.url) <> Text(m.radioRow.url) then return ""
    if m.radioState = "playing" then return "LIVE"
    if m.radioState = "buffering" then return "BUFFERING"
    if m.radioState = "paused" then return "PAUSED"
    return ""
end function

sub showDetails()
    index = m.list.itemFocused
    if index < 0 then index = m.focusedIndex
    if m.browser.visible and m.list.itemFocused >= 0 then m.focusedIndex = m.list.itemFocused
    showDetailsForIndex(index)
end sub

sub showDetailsForIndex(index as Integer)
    m.top.findNode("detailMeta").text = ""
    resetEpgDetailBadges()
    if index < 0 or index >= m.rows.Count()
        if m.view = "movies" or m.view = "series"
            updateMoviesHero(invalid)
            m.top.findNode("detailTitle").text = "No Movies Available"
            m.top.findNode("detailGroup").text = "Add and publish movies in GlzHub Movie Studio to stream them on demand here."
        else if m.view = "favorites"
            m.top.findNode("detailTitle").text = "No Favorites Yet"
            m.top.findNode("detailGroup").text = "Highlight any live channel in Home, Live TV, or Guide and press * to add it to Favorites."
        else
            m.top.findNode("detailTitle").text = "Nothing to show yet"
            m.top.findNode("detailGroup").text = "Choose a section on the left or press * to Refresh."
        end if
        m.top.findNode("channelLogo").uri = "" : return
    end if
    row = m.rows[index]
    if m.view = "home"
        if type(row.game) = "roAssociativeArray"
            g = row.game
            logo = Text(row.logo)
            if not IsWebUrl(logo) then logo = ""
            m.top.findNode("channelLogo").uri = logo
            m.top.findNode("detailTitle").text = FormatScoreboardLine(g)
            awayFull = SportsTeamDisplay(g.awayRank, Text(g.awayFull, Text(g.awayName)))
            homeFull = SportsTeamDisplay(g.homeRank, Text(g.homeFull, Text(g.homeName)))
            m.top.findNode("detailMeta").text = Text(g.subLeague, Text(g.league, "SPORTS")) + " · " + FormatScoreboardClockPeriod(g)
            infoText = awayFull + " @ " + homeFull + Chr(10) + FormatScoreboardChannelBadge(g, row.target)
            if row.target <> invalid
                infoText += Chr(10) + "Press OK to tune directly to this channel."
            else
                infoText += Chr(10) + "Press OK to open the Sports tab."
            end if
            m.top.findNode("detailGroup").text = infoText
            return
        else if row.kind = "movie" and row.target <> invalid
            mv = row.target
            logo = Text(mv.logo)
            if not IsWebUrl(logo) then logo = ""
            m.top.findNode("channelLogo").uri = logo
            m.top.findNode("detailTitle").text = mv.title
            m.top.findNode("detailMeta").text = MovieResumePrefix(m.vodProgress, mv) + Text(mv.group)
            resumePos = VodResumePosition(m.vodProgress, mv)
            mvBody = Text(mv.description, "Press OK to watch this movie on demand.")
            if resumePos >= 10 then mvBody = "Press OK to resume at " + FormatResumeTime(resumePos) + "." + Chr(10) + mvBody
            m.top.findNode("detailGroup").text = mvBody
            return
        else if row.kind = "radio" and row.target <> invalid
            st = row.target
            logo = Text(st.logo)
            if not IsWebUrl(logo) then logo = ""
            m.top.findNode("channelLogo").uri = logo
            m.top.findNode("detailTitle").text = st.title
            badge = radioStatusBadge(st)
            meta = "Radio · " + Text(st.group)
            if badge <> "" then meta = badge + " · " + meta
            m.top.findNode("detailMeta").text = meta
            if badge <> ""
                m.top.findNode("detailGroup").text = "Status: " + badge + Chr(10) + "Press Play/Pause to pause or reconnect, or * to stop radio."
            else
                m.top.findNode("detailGroup").text = "Press OK to listen. Audio continues while browsing."
            end if
            return
        else if row.target <> invalid
            row = row.target
        end if
    else if m.view = "settings"
        m.top.findNode("channelLogo").uri = ""
        m.top.findNode("detailTitle").text = Text(m.config.deviceName, "Roku TV")
        m.top.findNode("detailMeta").text = "Version " + m.appVersion + " · Hub v" + Text(m.version, "1")
        epgState = "Active (" + m.summaries.Count().ToStr() + " channels mapped)"
        if m.guideError <> "" then epgState = m.guideError
        diag = "Live Channels: " + m.channels.Count().ToStr() + Chr(10)
        diag += "Favorites: " + m.favoriteIds.Count().ToStr() + " · Recents: " + m.recentIds.Count().ToStr() + Chr(10)
        diag += "Movies On Demand: " + m.movies.Count().ToStr() + Chr(10)
        diag += "Radio Stations: " + m.stations.Count().ToStr() + Chr(10)
        diag += "Weather City: " + Text(m.weatherLocation, "San Juan") + Chr(10)
        diag += "EPG Guide: " + epgState
        m.top.findNode("detailGroup").text = diag
        return
    else if m.view = "movies" or m.view = "series"
        updateMoviesHero(row)
        logo = Text(row.logo)
        if not IsWebUrl(logo) then logo = Text(row.backdropUrl)
        if not IsWebUrl(logo) then logo = ""
        m.top.findNode("channelLogo").uri = logo
        if row.isSeriesGroup = true
            m.top.findNode("detailTitle").text = Text(row.title)
            m.top.findNode("detailMeta").text = Text(row.group, Text(row.countLabel))
            m.top.findNode("detailGroup").text = "Press OK to view seasons & episodes."
        else if m.view = "series"
            epTitle = Text(row.episodeTitle).Trim()
            if epTitle = "" then epTitle = Text(row.title)
            m.top.findNode("detailTitle").text = epTitle
            m.top.findNode("detailMeta").text = FormatEpisodeResumeHint(m.vodProgress, row)
            resumePos = VodResumePosition(m.vodProgress, row)
            if resumePos >= 10
                m.top.findNode("detailGroup").text = "Press OK to resume at " + FormatResumeTime(resumePos) + " · Back for Movies"
            else
                m.top.findNode("detailGroup").text = "Press OK to play episode · Back for Movies"
            end if
        else
            m.top.findNode("detailTitle").text = row.title
            m.top.findNode("detailMeta").text = MovieResumePrefix(m.vodProgress, row) + Text(row.group)
            resumePos = VodResumePosition(m.vodProgress, row)
            if resumePos >= 10
                m.top.findNode("detailGroup").text = "Press OK to resume at " + FormatResumeTime(resumePos) + "."
            else
                m.top.findNode("detailGroup").text = "Press OK to play movie."
            end if
        end if
        return
    end if
    m.top.findNode("detailTitle").text = row.title
    logo = Text(row.logo)
    if not IsWebUrl(logo) then logo = ""
    m.top.findNode("channelLogo").uri = logo
    if m.view = "schedule"
        progIcon = Text(row.icon).Trim()
        if IsWebUrl(progIcon)
            m.top.findNode("channelLogo").uri = progIcon
        else if m.guideChannel <> invalid and IsWebUrl(Text(m.guideChannel.logo))
            m.top.findNode("channelLogo").uri = Text(m.guideChannel.logo)
        end if
        renderEpgDetailBadges(row, m.guideChannel)
        m.top.findNode("detailMeta").text = ClockLabel(row.start) + " – " + ClockLabel(row.end)
        m.top.findNode("detailGroup").text = Text(row.description, "Press OK to watch this channel live.")
    else if m.view = "events"
        m.top.findNode("detailTitle").text = channelTitleWithStar(row, row.eventTitle)
        m.top.findNode("detailMeta").text = row.league + " · " + ClockLabel(row.eventStart) + " – " + ClockLabel(row.eventEnd)
        m.top.findNode("detailGroup").text = "Press OK to watch live · SPORTS PPV" + Chr(10) + "Press * to toggle Favorite."
    else if m.view = "radio"
        badge = radioStatusBadge(row)
        meta = Text(row.group)
        if badge <> ""
            if meta <> "" then meta = badge + " · " + meta else meta = badge
        end if
        m.top.findNode("detailMeta").text = meta
        if badge <> ""
            m.top.findNode("detailGroup").text = "Status: " + badge + Chr(10) + "Press Play/Pause to pause or reconnect, or * to stop radio."
        else
            m.top.findNode("detailGroup").text = "Press OK to listen. Audio continues while browsing other sections."
        end if
    else
        m.top.findNode("detailTitle").text = channelTitleWithStar(row)
        now = CreateObject("roDateTime").AsSeconds()
        summary = ChannelSummary(m.summaries, row.id)
        current = CurrentProgramme(summary, now)
        upcoming = NextProgramme(summary, now)
        if current <> invalid and IsWebUrl(Text(current.icon))
            m.top.findNode("channelLogo").uri = Text(current.icon)
        end if
        if m.view = "guide" then renderEpgDetailBadges(current, row)
        meta = Text(row.group)
        if IsFavoriteChannel(m.favoriteIds, ChannelKey(row))
            if meta <> "" then meta = "★ Favorite · " + meta else meta = "★ Favorite"
        end if
        m.top.findNode("detailMeta").text = meta
        description = "Now: " + ProgrammeLine(current)
        if current = invalid and m.guideError <> "" then description = m.guideError
        if upcoming <> invalid then description += Chr(10) + "Next: " + ProgrammeLine(upcoming)
        if Text(row.eventTitle) <> "" then description = row.eventTitle + Chr(10) + row.league + " · " + ClockLabel(row.eventStart)
        m.top.findNode("detailGroup").text = description
    end if
end sub

sub handleSettingSelection(row as Object)
    key = Text(row.setting)
    if key = "sync"
        m.status.text = "Refreshing all content from GlzHub…"
        startSync(true) : queueExtra("summary") : queueExtra("radio") : queueExtra("weather") : queueExtra("scores")
    else if key = "osd"
        if m.osdTimeout = 3 then m.osdTimeout = 5 else if m.osdTimeout = 5 then m.osdTimeout = 8 else if m.osdTimeout = 8 then m.osdTimeout = 12 else m.osdTimeout = 3
        m.osdTimer.duration = m.osdTimeout
        m.registry.Write("osdTimeout", m.osdTimeout.ToStr()) : m.registry.Flush()
        renderRows()
    else if key = "start"
        if m.startView = "home" then m.startView = "guide" else m.startView = "home"
        m.registry.Write("startView", m.startView) : m.registry.Flush()
        renderRows()
    else if key = "resume"
        current = m.config.resumeLastChannel = true
        if m.autoResumePref = "true" then current = true
        if m.autoResumePref = "false" then current = false
        if current then m.autoResumePref = "false" else m.autoResumePref = "true"
        m.registry.Write("autoResume", m.autoResumePref) : m.registry.Flush()
        renderRows()
    else if key = "radio"
        if m.radioTitle <> "" then stopRadio() : renderRows() else openSectionByName("radio")
    else if key = "welcome"
        openWelcomeFlow(true)
    else if key = "repair"
        promptRepair()
    end if
end sub

sub selectRow()
    if m.playerMode = "fullscreen" then return
    index = m.list.itemSelected
    if index < 0 or index >= m.rows.Count() then return
    m.focusedIndex = index
    row = m.rows[index]
    if m.view = "home"
        if row.kind = "radio" and row.target <> invalid
            playRadio(row.target)
        else if row.kind = "sports"
            openSectionByName("sports")
        else if row.kind = "guide"
            openSectionByName("guide")
        else if row.target <> invalid
            playItem(row.target)
        end if
    else if m.view = "movies"
        if row.isSeriesGroup = true
            openSeriesDetail(row)
        else
            playItem(row)
        end if
    else if m.view = "series"
        playItem(row)
    else if m.view = "settings"
        handleSettingSelection(row)
    else if m.view = "guide"
        playItem(row)
    else if m.view = "schedule"
        dialog = CreateObject("roSGNode", "Dialog")
        dialog.title = row.title
        dialog.message = ClockLabel(row.start) + " – " + ClockLabel(row.end) + Chr(10) + Text(row.description)
        dialog.buttons = ["Watch this channel live", "Back"]
        dialog.ObserveField("buttonSelected", "watchGuideChannel") : m.top.dialog = dialog
    else if m.view = "radio"
        playRadio(row)
    else
        playItem(row)
    end if
end sub

sub watchGuideChannel()
    selected = m.top.dialog.buttonSelected : m.top.dialog.close = true
    if selected = 0 and m.guideChannel <> invalid then playItem(m.guideChannel)
end sub

function PlayerContent(row as Object, format as String) as Object
    content = CreateObject("roSGNode", "ContentNode")
    content.url = row.url : content.title = row.title : content.streamFormat = format
    content.HttpCertificatesFile = "common:/certs/ca-bundle.crt"
    headers = []
    for each key in row.headers
        headers.Push(key + ": " + row.headers[key])
    end for
    content.HttpHeaders = headers
    return content
end function

sub dismissAllPlayerOverlays()
    hideOsd()
    hideMiniGuide()
    hideAudioPanel()
    hideAppDrawer()
    hideMultiView()
    cancelChannelSurf()
end sub

sub applyVideoLayout()
    isMovie = (m.playingChannel <> invalid and m.playingChannel.isMovie = true)
    layout = ResolveVideoLayout(m.playerMode, isMovie, 1280, 720)
    m.video.visible = layout.visible
    if layout.visible
        m.video.translation = [layout.x, layout.y]
        m.video.width = layout.width
        m.video.height = layout.height
    end if
    wantBrowserVisible = (m.playerMode <> "fullscreen")
    m.browser.visible = wantBrowserVisible
    wantBrowserOverVideo = (m.playerMode = "guide_backdrop" and layout.visible)
    if wantBrowserOverVideo <> m.browserOverVideo
        m.browserOverVideo = wantBrowserOverVideo
        if wantBrowserOverVideo and m.overVideoHost <> invalid
            m.overVideoHost.appendChild(m.browser)
        else if m.underVideoHost <> invalid
            m.underVideoHost.appendChild(m.browser)
        end if
    end if
    if m.browserBg <> invalid
        if layout.scrimOpacity > 0.0
            m.browserBg.opacity = layout.scrimOpacity
        else
            m.browserBg.opacity = 1.0
        end if
    end if
    if m.topBarBg <> invalid
        if wantBrowserOverVideo
            m.topBarBg.color = "0x0D1118E6"
        else
            m.topBarBg.color = "0x0D1118FF"
        end if
    end if
    detailBg = m.top.findNode("detailBg")
    if detailBg <> invalid
        if wantBrowserOverVideo
            detailBg.color = "0x12161EE0"
        else
            detailBg.color = "0x12161EFF"
        end if
    end if
    if m.pipOverlay <> invalid
        showPip = (layout.showPipBadge and layout.visible and m.liveChannel <> invalid)
        m.pipOverlay.visible = showPip
        if showPip and m.pipChannelLabel <> invalid
            chText = Text(m.liveChannel.title, "Live TV")
            chNum = Text(m.liveChannel.number).Trim()
            if chNum <> "" then chText = chNum + " · " + chText
            m.pipChannelLabel.text = chText
        end if
    end if
end sub

sub enterFullscreenLive()
    if m.liveChannel = invalid or m.playerMode = "off" then return
    dismissAllPlayerOverlays()
    m.playingChannel = m.liveChannel
    m.playingUrl = m.liveChannel.url
    m.playingTitle = m.liveChannel.title
    m.playerMode = "fullscreen"
    applyVideoLayout()
    updateRadioMiniBar()
    m.playerFocus.SetFocus(true)
    showOsd()
end sub

sub minimizePlayerToBrowse(targetView = "" as String)
    if m.liveChannel = invalid or m.playerMode = "off"
        closePlayer()
        if targetView <> "" then openSectionByName(targetView)
        return
    end if
    dismissAllPlayerOverlays()
    if targetView <> "" and targetView <> m.view
        m.playerMode = ResolveBrowsePlayerMode(targetView, true)
        applyVideoLayout()
        openSectionByName(targetView)
        return
    end if
    m.playerMode = ResolveBrowsePlayerMode(m.view, true)
    applyVideoLayout()
    updateRadioMiniBar()
    if m.view = "guide" or m.view = "schedule" then renderRows()
    updateFooter()
    restoreFocus()
end sub

sub syncBrowsePlayerMode()
    if m.playerMode = "fullscreen" then return
    if m.liveChannel <> invalid and m.playerMode <> "off"
        nextMode = ResolveBrowsePlayerMode(m.view, true)
        if nextMode <> m.playerMode
            m.playerMode = nextMode
            applyVideoLayout()
            updateFooter()
        end if
    end if
end sub

sub playItem(row as Object, forceReload = false as Boolean)
    if row.isMovie = true and IsYouTubeMovie(row)
        showYouTubeHandOff(row)
        return
    end if
    ' Zero-reload fullscreen resume if already playing this exact live channel
    if not forceReload and row.isMovie <> true and m.liveChannel <> invalid and m.playerMode <> "off" and Text(m.liveChannel.url) = Text(row.url) and m.video.state <> "error"
        enterFullscreenLive()
        return
    end if
    if m.playerMode <> "off" and m.playingChannel <> invalid and m.playingChannel.isMovie = true
        saveCurrentMovieProgress(false)
    end if
    stopRadio(false)
    dismissAllPlayerOverlays()
    for i = 0 to m.rows.Count() - 1
        if Text(m.rows[i].url) = Text(row.url)
            m.focusedIndex = i : exit for
        end if
    end for
    content = PlayerContent(row, StreamFormat(row.url))
    content.live = not (row.isMovie = true)
    m.lastMoviePos = 0 : m.lastMovieDur = 0 : m.lastVodSavePos = -1 : m.vodCompletedSaved = false
    resumePos = 0
    if row.isMovie = true
        m.liveChannel = invalid
        resumePos = VodResumePosition(m.vodProgress, row)
        if resumePos >= 10
            content.PlayStart = resumePos
            m.lastMoviePos = resumePos
            m.lastVodSavePos = resumePos
        end if
    else
        m.liveChannel = row
    end if
    m.playingChannel = row : m.retriedPlayback = false
    m.playingUrl = row.url : m.playingTitle = row.title : m.lastError = ""
    if row.isMovie <> true
        m.lastChannelUrl = row.url
        trackRecentChannel(row)
    end if
    m.playerMode = "fullscreen"
    applyVideoLayout()
    updateRadioMiniBar()
    m.video.content = content : m.playerFocus.SetFocus(true) : m.video.control = "play"
    showOsd()
    if resumePos >= 10 then showToast("Resuming at " + FormatResumeTime(resumePos), 4)
    startSync(false)
end sub

sub stepChannel(delta as Integer)
    if m.playerMode <> "fullscreen" or m.playingChannel = invalid or m.playingChannel.isMovie = true then return
    if m.channels.Count() <= 1
        showOsd() : return
    end if
    nextIndex = AdjacentChannelIndex(m.channels, m.playingUrl, delta)
    if nextIndex < 0 then return
    playItem(m.channels[nextIndex])
end sub

function currentPlayingChannelIndex() as Integer
    if m.channels.Count() = 0 then return -1
    for i = 0 to m.channels.Count() - 1
        if Text(m.channels[i].url) = m.playingUrl then return i
    end for
    return 0
end function

sub stepChannelSurf(delta as Integer)
    if m.playerMode <> "fullscreen" or m.playingChannel = invalid or m.playingChannel.isMovie = true then return
    total = m.channels.Count()
    if total <= 1
        showOsd() : return
    end if
    wasActive = m.surfActive
    if not wasActive
        hideOsd()
        hideAudioPanel()
        hideAppDrawer()
        hideMultiView()
        hideMiniGuide()
        baseIdx = currentPlayingChannelIndex()
        if baseIdx < 0 then baseIdx = 0
        m.surfIndex = baseIdx
        m.surfActive = true
        m.surfBar.visible = true
        if m.surfBarSlideIn <> invalid then m.surfBarSlideIn.control = "start"
    else
        m.surfIndex = WrapChannelIndex(m.surfIndex, delta, total)
    end if
    renderSurfBar()
    m.surfTimer.duration = ChannelSurfDwellSeconds()
    m.surfTimer.control = "stop"
    m.surfTimer.control = "start"
end sub

sub renderSurfBar()
    total = m.channels.Count()
    if not m.surfActive or total = 0 or m.surfIndex < 0 or m.surfIndex >= total then return
    ch = m.channels[m.surfIndex]
    prevIdx = WrapChannelIndex(m.surfIndex, -1, total)
    nextIdx = WrapChannelIndex(m.surfIndex, 1, total)
    prevCh = m.channels[prevIdx]
    nextCh = m.channels[nextIdx]
    now = CreateObject("roDateTime").AsSeconds()
    info = OsdDetails(ch, m.summaries, m.guideError, now)

    prevHint = m.top.findNode("surfPrevHint")
    nextHint = m.top.findNode("surfNextHint")
    if prevHint <> invalid
        pNum = Text(prevCh.number)
        if pNum <> "" then pNum = pNum + " "
        prevHint.text = "▲ " + pNum + Text(prevCh.title)
    end if
    if nextHint <> invalid
        nNum = Text(nextCh.number)
        if nNum <> "" then nNum = nNum + " "
        nextHint.text = "▼ " + nNum + Text(nextCh.title)
    end if

    logo = Text(ch.logo)
    if not IsWebUrl(logo) then logo = ""
    m.top.findNode("surfLogo").uri = logo
    m.top.findNode("surfNumber").text = info.number
    m.top.findNode("surfTitle").text = channelTitleWithStar(ch, info.title)
    m.top.findNode("surfNow").text = info.nowLine
    m.top.findNode("surfNext").text = info.nextLine
    m.top.findNode("surfClock").text = ClockLabel(now)

    pct = 0.0
    if Text(ch.eventTitle) <> "" and ch.eventStart <> invalid and ch.eventEnd <> invalid
        pct = ProgrammeProgress({ start: ch.eventStart, end: ch.eventEnd }, now)
    else
        pct = ProgrammeProgress(CurrentProgramme(ChannelSummary(m.summaries, Text(ch.id)), now), now)
    end if
    fill = m.top.findNode("surfProgressFill")
    if fill <> invalid
        barW = Int(pct * 740)
        if barW < 0 then barW = 0
        if barW > 740 then barW = 740
        fill.width = barW
    end if
end sub

sub commitChannelSurf()
    if not m.surfActive then return
    targetIdx = m.surfIndex
    cancelChannelSurf()
    if targetIdx >= 0 and targetIdx < m.channels.Count()
        target = m.channels[targetIdx]
        if Text(target.url) <> m.playingUrl
            playItem(target)
        end if
    end if
end sub

sub cancelChannelSurf()
    m.surfTimer.control = "stop"
    m.surfActive = false
    if m.surfBar <> invalid then m.surfBar.visible = false
end sub

sub onSurfTimerFired()
    commitChannelSurf()
end sub

sub renderOsdButtons()
    if m.osdButtons = invalid then return
    isFav = false
    if m.playingChannel <> invalid and m.playingChannel.isMovie <> true
        isFav = IsFavoriteChannel(m.favoriteIds, ChannelKey(m.playingChannel))
    end if
    for i = 0 to m.osdButtons.Count() - 1
        bg = m.osdBtnBgs[i]
        lbl = m.osdBtnLabels[i]
        line = m.osdBtnLines[i]
        label = m.osdButtons[i]
        isActive = false
        if i = 1 and m.osdInfoExpanded then isActive = true
        if i = 2 and m.ccEnabled
            label = "CC: On"
            isActive = true
        end if
        if i = 6 and isFav
            label = "★ Favorite"
            isActive = true
        end if
        if i = 7
            label = SleepTimerLabel(m.sleepMinutes)
            if m.sleepMinutes > 0 then isActive = true
        end if
        isFocused = (i = m.osdFocusIndex)
        if bg <> invalid
            if isFocused
                bg.color = "0x1990FFFF"
            else if isActive
                bg.color = "0x1A2638FF"
            else
                bg.color = "0x12161EFF"
            end if
        end if
        if lbl <> invalid
            lbl.text = label
            if isFocused or isActive
                lbl.color = "0xFFFFFFFF"
            else
                lbl.color = "0xCBD5E1FF"
            end if
        end if
        if line <> invalid
            line.visible = (isFocused or isActive)
        end if
    end for
end sub

sub refreshOsdInfoBox()
    if m.osdInfoBox = invalid then return
    m.osdInfoBox.visible = m.osdInfoExpanded
    if not m.osdInfoExpanded or m.playingChannel = invalid then return
    now = CreateObject("roDateTime").AsSeconds()
    info = OsdDetails(m.playingChannel, m.summaries, m.guideError, now)
    details = info.title
    if info.number <> "" then details = info.number + " · " + details
    grp = Text(m.playingChannel.group).Trim()
    if grp <> "" then details += "  •  " + grp
    details += "  •  Stream: " + UCase(StreamFormat(Text(m.playingChannel.url)))
    if m.ccEnabled then details += "  •  CC: On" else details += "  •  CC: Off"
    if m.sleepMinutes > 0 then details += "  •  Sleep: " + m.sleepMinutes.ToStr() + "m"
    prog = CurrentProgramme(ChannelSummary(m.summaries, Text(m.playingChannel.id)), now)
    desc = ""
    if prog <> invalid then desc = Text(prog.description).Trim()
    if desc = "" then desc = Text(m.playingChannel.description).Trim()
    if desc <> "" then details += Chr(10) + desc
    m.osdInfoText.text = details
end sub

sub refreshOsdContent()
    if m.playingChannel = invalid then return
    now = CreateObject("roDateTime").AsSeconds()
    info = OsdDetails(m.playingChannel, m.summaries, m.guideError, now)
    logo = Text(m.playingChannel.logo)
    if not IsWebUrl(logo) then logo = ""
    m.top.findNode("osdLogo").uri = logo
    m.top.findNode("osdNumber").text = info.number
    m.top.findNode("osdTitle").text = channelTitleWithStar(m.playingChannel, info.title)
    m.top.findNode("osdNow").text = info.nowLine
    m.top.findNode("osdNext").text = info.nextLine
    m.top.findNode("osdClock").text = ClockLabel(now)
    pillBg = m.top.findNode("osdLivePillBg")
    pillTxt = m.top.findNode("osdLivePillText")
    progressFill = m.top.findNode("osdProgressFill")
    if m.playingChannel.isMovie = true
        if pillBg <> invalid then pillBg.color = "0x1990FFFF"
        if pillTxt <> invalid then pillTxt.text = "VOD"
        if progressFill <> invalid then progressFill.width = 0
        m.top.findNode("osdHint").text = "Left/Right: OSD  •  OK: Select  •  Back: Close"
    else
        if pillBg <> invalid then pillBg.color = "0xEF4444FF"
        if pillTxt <> invalid then pillTxt.text = "LIVE"
        pct = 0.0
        if Text(m.playingChannel.eventTitle) <> "" and m.playingChannel.eventStart <> invalid and m.playingChannel.eventEnd <> invalid
            pct = ProgrammeProgress({ start: m.playingChannel.eventStart, end: m.playingChannel.eventEnd }, now)
        else
            current = CurrentProgramme(ChannelSummary(m.summaries, Text(m.playingChannel.id)), now)
            pct = ProgrammeProgress(current, now)
        end if
        if progressFill <> invalid
            barW = Int(pct * 740)
            if barW < 0 then barW = 0
            if barW > 740 then barW = 740
            progressFill.width = barW
        end if
        m.top.findNode("osdHint").text = "Left/Right: OSD  •  OK: Select  •  Up/Down: Surf"
    end if
    renderOsdButtons()
    refreshOsdInfoBox()
end sub

sub showOsd()
    if m.playerMode <> "fullscreen" or m.miniGuide.visible or m.audioPanel.visible or m.appDrawer.visible or m.multiViewOverlay.visible or m.playingChannel = invalid then return
    cancelChannelSurf()
    wasVisible = m.osd.visible
    refreshOsdContent()
    m.osdTimer.duration = m.osdTimeout
    m.osd.visible = true
    if not wasVisible and m.osdSlideIn <> invalid then m.osdSlideIn.control = "start"
    m.osdTimer.control = "stop" : m.osdTimer.control = "start"
end sub

sub hideOsd()
    m.osdTimer.control = "stop"
    m.osdInfoExpanded = false
    if m.osdInfoBox <> invalid then m.osdInfoBox.visible = false
    m.osd.visible = false
end sub

sub toggleClosedCaptions()
    m.ccEnabled = not m.ccEnabled
    if m.ccEnabled
        m.video.globalCaptionMode = "On"
    else
        m.video.globalCaptionMode = "Off"
    end if
end sub

sub cycleSleepTimer()
    m.sleepMinutes = NextSleepTimerMinutes(m.sleepMinutes)
    m.sleepTimer.control = "stop"
    if m.sleepMinutes > 0
        m.sleepTimer.duration = m.sleepMinutes * 60
        m.sleepTimer.control = "start"
    end if
end sub

sub onSleepTimerFired()
    m.sleepMinutes = 0
    m.sleepTimer.control = "stop"
    if m.playerMode <> "off"
        closePlayer()
        m.status.text = "Sleep timer finished · Playback stopped."
        startSync(false)
    else if m.radioRow <> invalid
        stopRadio(true)
        m.status.text = "Sleep timer finished · Radio stopped."
    end if
end sub

sub activateOsdButton(index as Integer)
    if index < 0 or index >= m.osdButtons.Count() then return
    btn = m.osdButtons[index]
    if btn = "Guide"
        ' Smooth transition directly to EPG Guide while live stream continues behind translucent scrim
        hideOsd()
        if m.playingChannel <> invalid and m.playingChannel.isMovie <> true
            minimizePlayerToBrowse("guide")
        else
            closePlayer()
            openSectionByName("guide")
        end if
    else if btn = "Info"
        m.osdInfoExpanded = not m.osdInfoExpanded
        refreshOsdContent()
        m.osdTimer.control = "stop" : m.osdTimer.control = "start"
    else if btn = "CC"
        toggleClosedCaptions()
        refreshOsdContent()
        m.osdTimer.control = "stop" : m.osdTimer.control = "start"
    else if btn = "Audio"
        ' Smooth transition to Right Panel (Audio / Subtitles / Playback ONLY)
        hideOsd()
        showAudioPanel()
    else if btn = "Apps"
        ' Smooth transition to Bottom App Drawer bar with full-bleed tiles
        hideOsd()
        showAppDrawer()
    else if btn = "Multi-View"
        ' Smooth transition to DirecTV-styled equal split Multi-View overlay
        hideOsd()
        showMultiView()
    else if btn = "Favorite"
        if m.playingChannel <> invalid and m.playingChannel.isMovie <> true
            toggleFavoriteForChannel(m.playingChannel)
        end if
        refreshOsdContent()
        m.osdTimer.control = "stop" : m.osdTimer.control = "start"
    else if btn = "Sleep"
        cycleSleepTimer()
        refreshOsdContent()
        m.osdTimer.control = "stop" : m.osdTimer.control = "start"
    end if
end sub

sub showAudioPanel()
    if m.playerMode <> "fullscreen" or m.playingChannel = invalid then return
    cancelChannelSurf()
    hideOsd()
    hideMiniGuide()
    hideAppDrawer()
    hideMultiView()
    m.audioRowIndex = 0
    m.audioPanel.visible = true
    renderAudioPanel()
    if m.audioPanelSlideIn <> invalid then m.audioPanelSlideIn.control = "start"
    m.audioPanelFocus.SetFocus(true)
end sub

sub hideAudioPanel()
    if not m.audioPanel.visible then return
    m.audioPanel.visible = false
    if m.playerMode = "fullscreen" then m.playerFocus.SetFocus(true)
end sub

sub renderAudioPanel()
    for i = 0 to 3
        bg = m.top.findNode("audioRowBg" + i.ToStr())
        accent = m.top.findNode("audioRowAccent" + i.ToStr())
        focused = (i = m.audioRowIndex)
        if bg <> invalid
            if focused then bg.color = "0x1A2638FF" else bg.color = "0x12161EFF"
        end if
        if accent <> invalid then accent.visible = focused
    end for
    trackLabel = "Default Stereo"
    tracks = m.video.availableAudioTracks
    if type(tracks) = "roArray" and tracks.Count() > 0
        if m.audioTrackIndex >= tracks.Count() then m.audioTrackIndex = 0
        tr = tracks[m.audioTrackIndex]
        if type(tr) = "roAssociativeArray"
            trackName = Text(tr.Name, Text(tr.Language, "Track " + (m.audioTrackIndex + 1).ToStr()))
            trackLabel = trackName + " (" + (m.audioTrackIndex + 1).ToStr() + "/" + tracks.Count().ToStr() + ")"
        end if
    end if
    m.top.findNode("audioTrackValue").text = trackLabel
    if m.ccEnabled
        m.top.findNode("audioCcValue").text = "On · OK to turn Off"
    else
        m.top.findNode("audioCcValue").text = "Off · OK to turn On"
    end if
    if m.video.state = "paused"
        m.top.findNode("audioPlayValue").text = "Paused · OK to Resume"
    else
        m.top.findNode("audioPlayValue").text = "Playing · OK to Pause"
    end if
    meta = "Channel: " + Text(m.playingTitle, "Live TV")
    if m.playingChannel <> invalid
        meta += Chr(10) + "Format: " + UCase(StreamFormat(Text(m.playingChannel.url)))
    end if
    meta += Chr(10) + "Sleep Timer: " + SleepTimerLabel(m.sleepMinutes)
    m.top.findNode("audioPanelMeta").text = meta
end sub

function handleAudioPanelKey(key as String) as Boolean
    if key = "up"
        m.audioRowIndex = (m.audioRowIndex - 1 + 4) mod 4
        renderAudioPanel()
        return true
    else if key = "down"
        m.audioRowIndex = (m.audioRowIndex + 1) mod 4
        renderAudioPanel()
        return true
    else if LCase(key) = "ok"
        if m.audioRowIndex = 0
            tracks = m.video.availableAudioTracks
            if type(tracks) = "roArray" and tracks.Count() > 0
                m.audioTrackIndex = (m.audioTrackIndex + 1) mod tracks.Count()
                tr = tracks[m.audioTrackIndex]
                if type(tr) = "roAssociativeArray" and Text(tr.Track) <> ""
                    m.video.audioTrack = Text(tr.Track)
                end if
            end if
            renderAudioPanel()
        else if m.audioRowIndex = 1
            toggleClosedCaptions()
            renderAudioPanel()
        else if m.audioRowIndex = 2
            if m.video.state = "paused"
                m.video.control = "resume"
            else
                m.video.control = "pause"
            end if
            renderAudioPanel()
        else if m.audioRowIndex = 3
            if m.playingChannel <> invalid
                hideAudioPanel()
                playItem(m.playingChannel, true)
            end if
        end if
        return true
    else if key = "left" or key = "back" or key = "right"
        hideAudioPanel()
        return true
    end if
    return true
end function

sub showAppDrawer()
    if m.playerMode <> "fullscreen" then return
    cancelChannelSurf()
    hideOsd()
    hideMiniGuide()
    hideAudioPanel()
    hideMultiView()
    if m.apps = invalid or m.apps.Count() = 0 then m.apps = DefaultEntertainmentApps()
    m.appDrawerGrid.content = buildAppsContent(m.apps, "compact")
    if m.appDrawerStatus <> invalid then m.appDrawerStatus.text = ""
    m.appDrawer.visible = true
    if m.appDrawerSlideIn <> invalid then m.appDrawerSlideIn.control = "start"
    m.appDrawerGrid.SetFocus(true)
end sub

sub hideAppDrawer()
    if not m.appDrawer.visible then return
    m.appDrawer.visible = false
    if m.playerMode = "fullscreen" then m.playerFocus.SetFocus(true)
end sub

sub showMultiView()
    if m.playerMode <> "fullscreen" or m.playingChannel = invalid then return
    cancelChannelSurf()
    hideOsd()
    hideMiniGuide()
    hideAudioPanel()
    hideAppDrawer()
    curIdx = currentPlayingChannelIndex()
    if m.channels.Count() > 1
        m.mvRightIndex = WrapChannelIndex(curIdx, 1, m.channels.Count())
    else
        m.mvRightIndex = 0
    end if
    m.multiViewOverlay.visible = true
    renderMultiView()
    m.multiViewFocus.SetFocus(true)
end sub

sub hideMultiView()
    if not m.multiViewOverlay.visible then return
    m.multiViewOverlay.visible = false
    if m.playerMode = "fullscreen" then m.playerFocus.SetFocus(true)
end sub

sub renderMultiView()
    if not m.multiViewOverlay.visible or m.playingChannel = invalid then return
    now = CreateObject("roDateTime").AsSeconds()
    m.top.findNode("mvClock").text = ClockLabel(now)
    leftInfo = OsdDetails(m.playingChannel, m.summaries, m.guideError, now)
    leftLogo = Text(m.playingChannel.logo)
    if not IsWebUrl(leftLogo) then leftLogo = ""
    m.top.findNode("mvLeftLogo").uri = leftLogo
    m.top.findNode("mvLeftNumber").text = leftInfo.number
    m.top.findNode("mvLeftTitle").text = channelTitleWithStar(m.playingChannel, leftInfo.title)
    m.top.findNode("mvLeftNow").text = leftInfo.nowLine

    if m.channels.Count() > 0 and m.mvRightIndex >= 0 and m.mvRightIndex < m.channels.Count()
        rightCh = m.channels[m.mvRightIndex]
        rightInfo = OsdDetails(rightCh, m.summaries, m.guideError, now)
        rightLogo = Text(rightCh.logo)
        if not IsWebUrl(rightLogo) then rightLogo = ""
        m.top.findNode("mvRightLogo").uri = rightLogo
        m.top.findNode("mvRightNumber").text = rightInfo.number
        m.top.findNode("mvRightTitle").text = channelTitleWithStar(rightCh, rightInfo.title)
        m.top.findNode("mvRightNow").text = rightInfo.nowLine
    else
        m.top.findNode("mvRightLogo").uri = ""
        m.top.findNode("mvRightNumber").text = ""
        m.top.findNode("mvRightTitle").text = "No Secondary Channel"
        m.top.findNode("mvRightNow").text = "Assign more channels in GlzHub to swap feeds."
    end if
end sub

function handleMultiViewKey(key as String) as Boolean
    if key = "up" or key = "channelup"
        if m.channels.Count() > 1
            m.mvRightIndex = WrapChannelIndex(m.mvRightIndex, -1, m.channels.Count())
            renderMultiView()
        end if
        return true
    else if key = "down" or key = "channeldown"
        if m.channels.Count() > 1
            m.mvRightIndex = WrapChannelIndex(m.mvRightIndex, 1, m.channels.Count())
            renderMultiView()
        end if
        return true
    else if LCase(key) = "ok"
        if m.channels.Count() > 0 and m.mvRightIndex >= 0 and m.mvRightIndex < m.channels.Count()
            target = m.channels[m.mvRightIndex]
            hideMultiView()
            playItem(target)
        else
            hideMultiView()
        end if
        return true
    else if key = "back"
        hideMultiView()
        return true
    end if
    return true
end function

sub renderMiniGuide()
    if m.channels.Count() = 0 then return
    focused = m.miniList.itemFocused
    if focused < 0
        focused = 0
        for i = 0 to m.channels.Count() - 1
            if m.channels[i].url = m.playingUrl
                focused = i : exit for
            end if
        end for
    end if
    now = CreateObject("roDateTime").AsSeconds()
    root = CreateObject("roSGNode", "ContentNode")
    for i = 0 to m.channels.Count() - 1
        channel = m.channels[i] : item = root.CreateChild("ContentNode")
        item.title = channelTitleWithStar(channel)
        logo = Text(channel.logo)
        if IsWebUrl(logo) then item.hdPosterUrl = logo
        item.shortDescriptionLine1 = Text(channel.number)
        if item.shortDescriptionLine1 = "" then item.shortDescriptionLine1 = (i + 1).ToStr()
        if Text(channel.eventTitle) <> ""
            item.description = channel.eventTitle + " (" + Text(channel.league, "SPORTS") + ")"
        else
            item.description = ProgrammeLine(CurrentProgramme(ChannelSummary(m.summaries, channel.id), now))
        end if
    end for
    m.miniList.content = root
    if focused >= m.channels.Count() then focused = 0
    m.miniList.jumpToItem = focused
    onMiniFocused()
end sub

sub showMiniGuide()
    if m.playerMode <> "fullscreen" or m.channels.Count() = 0 then return
    cancelChannelSurf()
    hideOsd()
    hideAudioPanel()
    hideAppDrawer()
    hideMultiView()
    if m.summaries.Count() = 0 then queueExtra("summary")
    m.miniGuide.visible = true
    renderMiniGuide()
    m.miniList.SetFocus(true)
    m.miniTimer.control = "stop" : m.miniTimer.control = "start"
end sub

sub hideMiniGuide()
    m.miniTimer.control = "stop"
    if not m.miniGuide.visible then return
    m.miniGuide.visible = false
    if m.playerMode = "fullscreen" then m.playerFocus.SetFocus(true)
end sub

sub onMiniFocused()
    if not m.miniGuide.visible then return
    m.miniTimer.control = "stop" : m.miniTimer.control = "start"
    index = m.miniList.itemFocused
    if index < 0 or index >= m.channels.Count() then return
    channel = m.channels[index]
    now = CreateObject("roDateTime").AsSeconds()
    miniClock = m.top.findNode("miniClock")
    if miniClock <> invalid then miniClock.text = ClockLabel(now)
    info = OsdDetails(channel, m.summaries, m.guideError, now)
    header = channelTitleWithStar(channel, info.title)
    if info.number <> "" then header = info.number + " · " + header
    logo = Text(channel.logo)
    miniLogo = m.top.findNode("miniDetailLogo")
    miniTitle = m.top.findNode("miniDetailTitle")
    miniInfo = m.top.findNode("miniDetailInfo")
    miniTrack = m.top.findNode("miniProgressTrack")
    miniFill = m.top.findNode("miniProgressFill")
    trackWidth = 618
    if IsWebUrl(logo)
        miniLogo.uri = logo
        miniLogo.visible = true
        miniTitle.translation = [102, 10]
        miniTitle.width = 532
        miniInfo.translation = [102, 40]
        miniInfo.width = 532
        miniTrack.translation = [102, 92]
        miniTrack.width = 532
        miniFill.translation = [102, 92]
        trackWidth = 532
    else
        miniLogo.uri = ""
        miniLogo.visible = false
        miniTitle.translation = [16, 10]
        miniTitle.width = 618
        miniInfo.translation = [16, 40]
        miniInfo.width = 618
        miniTrack.translation = [16, 92]
        miniTrack.width = 618
        miniFill.translation = [16, 92]
        trackWidth = 618
    end if
    miniTitle.text = header
    details = info.nowLine
    if info.nextLine <> "" then details += Chr(10) + info.nextLine
    miniInfo.text = details
    pct = 0.0
    if Text(channel.eventTitle) <> "" and channel.eventStart <> invalid and channel.eventEnd <> invalid
        pct = ProgrammeProgress({ start: channel.eventStart, end: channel.eventEnd }, now)
    else
        pct = ProgrammeProgress(CurrentProgramme(ChannelSummary(m.summaries, Text(channel.id)), now), now)
    end if
    fillW = Int(pct * trackWidth)
    if fillW < 0 then fillW = 0
    if fillW > trackWidth then fillW = trackWidth
    miniFill.width = fillW
end sub

sub onMiniSelected()
    index = m.miniList.itemSelected
    if index < 0 or index >= m.channels.Count() then return
    hideMiniGuide()
    playItem(m.channels[index])
end sub

sub startRadioAttempt()
    if m.radioRow = invalid or m.radioFormatIndex < 0 or m.radioFormatIndex >= m.radioFormats.Count() then return
    fmt = m.radioFormats[m.radioFormatIndex]
    content = PlayerContent(m.radioRow, fmt)
    content.live = true
    m.audio.control = "stop"
    m.audio.content = content
    m.audio.control = "play"
end sub

sub setRadioEqBars(heights as Object, active as Boolean)
    barColor = "0x1990FFFF"
    if not active then barColor = "0x64748BFF"
    for i = 0 to m.radioEqBars.Count() - 1
        bar = m.radioEqBars[i]
        if bar <> invalid and i < heights.Count()
            h = heights[i]
            bar.height = h
            bar.translation = [i * 8, 24 - h]
            bar.color = barColor
        end if
    end for
end sub

sub tickRadioEq()
    if m.radioRow = invalid or m.radioState <> "playing" or m.playerMode = "fullscreen" or m.pending
        m.radioEqTimer.control = "stop"
        m.radioEqRunning = false
        return
    end if
    frames = [
        [8, 22, 12, 18]
        [20, 10, 24, 12]
        [14, 24, 8, 22]
        [22, 14, 20, 8]
    ]
    m.radioEqFrame = (m.radioEqFrame + 1) mod frames.Count()
    setRadioEqBars(frames[m.radioEqFrame], true)
end sub

sub updateRadioMiniBar()
    show = (m.radioRow <> invalid and m.radioState <> "idle" and m.radioState <> "error" and m.playerMode <> "fullscreen" and not m.pending)
    m.radioMiniBar.visible = show
    m.footer.visible = not show
    if not show
        if m.radioEqRunning
            m.radioEqTimer.control = "stop"
            m.radioEqRunning = false
        end if
        return
    end if
    m.radioMiniTitle.text = Text(m.radioRow.title, "Live Radio")
    genre = Text(m.radioRow.group).Trim()
    if genre = "" then genre = "Live Radio"
    m.radioMiniGenre.text = genre
    if m.radioState = "playing"
        m.radioPillText.text = "LIVE"
        m.radioPillBg.color = "0xEF4444FF"
        if not m.radioEqRunning
            setRadioEqBars([14, 22, 10, 18], true)
            m.radioEqTimer.control = "start"
            m.radioEqRunning = true
        end if
    else if m.radioState = "buffering"
        m.radioPillText.text = "BUFFERING"
        m.radioPillBg.color = "0xD97706FF"
        if m.radioEqRunning
            m.radioEqTimer.control = "stop"
            m.radioEqRunning = false
        end if
        setRadioEqBars([8, 12, 8, 10], false)
    else
        m.radioPillText.text = "PAUSED"
        m.radioPillBg.color = "0x475569FF"
        if m.radioEqRunning
            m.radioEqTimer.control = "stop"
            m.radioEqRunning = false
        end if
        setRadioEqBars([6, 8, 6, 6], false)
    end if
end sub

sub playRadio(row as Object)
    url = Text(row.url).Trim()
    if not IsWebUrl(url) or Instr(1, url, "|") > 0
        m.radioState = "error"
        m.lastError = "Invalid radio stream URL"
        m.status.text = "Radio stream URL is invalid. Check the station in GlzHub."
        updateRadioMiniBar() : updateFooter() : showDetails() : return
    end if
    closePlayer()
    headers = CopyHeaders(row.headers)
    hasUa = false
    for each key in headers
        if LCase(key) = "user-agent" then hasUa = true
    end for
    if not hasUa
        ver = Text(m.appVersion)
        if ver = "" then ver = "1.50.5.11"
        headers["User-Agent"] = "GlzTV-Roku/" + ver
    end if
    radioRow = {
        title: Text(row.title, "Live Radio")
        url: url
        headers: headers
        id: Text(row.id)
        group: Text(row.group)
        logo: Text(row.logo)
        number: Text(row.number)
    }
    m.radioRow = radioRow
    m.radioTitle = radioRow.title
    m.radioFormats = RadioFormatFallbacks(url)
    m.radioFormatIndex = 0
    m.radioState = "buffering"
    m.lastError = ""
    startRadioAttempt()
    m.status.text = "Connecting to " + m.radioTitle + "…"
    updateHeaderBar() : updateRadioMiniBar() : updateFooter() : showDetails() : startSync(false)
end sub

sub stopRadio(sync = true as Boolean)
    wasActive = m.radioTitle <> "" or m.radioRow <> invalid
    m.audio.control = "stop"
    m.audio.content = invalid
    m.radioRow = invalid
    m.radioTitle = ""
    m.radioFormats = []
    m.radioFormatIndex = 0
    m.radioState = "idle"
    updateRadioMiniBar() : updateFooter() : showDetails()
    if sync and wasActive then startSync(false)
end sub

sub updateFooter()
    footerText = "Up / Back  Menu   •   OK  Select   •   *  Quick Options / Favorites"
    if m.view = "movies"
        footerText = "Up  Filters & Menu   •   OK  Play / Open Series   •   *  Quick Options"
    else if m.view = "series"
        footerText = "Up  Seasons   •   OK  Play Episode   •   Back  Return to Movies"
    else if m.view = "guide"
        footerText = "OK  Tune Live   •   Right  24h Schedule   •   *  Quick Options / Favorites"
    end if
    if m.playerMode = "pip" and m.liveChannel <> invalid
        footerText = "LIVE PiP: " + Text(m.liveChannel.title) + "   •   ▶ Fullscreen   •   * Stop PiP"
    else if m.playerMode = "guide_backdrop" and m.liveChannel <> invalid
        footerText = "LIVE: " + Text(m.liveChannel.title) + "   •   Back / ▶ Fullscreen   •   Right 24h Schedule   •   * Options"
    else if m.radioTitle <> ""
        stateTag = "Radio"
        if m.radioState = "playing" then stateTag = "LIVE Radio"
        if m.radioState = "buffering" then stateTag = "Buffering"
        if m.radioState = "paused" then stateTag = "Paused"
        footerText = stateTag + ": " + m.radioTitle + "   •   Play/Pause controls audio   •   * → Stop radio"
    end if
    m.footer.text = footerText
end sub

sub onVideoPositionChanged()
    if m.playerMode <> "fullscreen" or m.playingChannel = invalid or m.playingChannel.isMovie <> true then return
    posSec = ToIntSafe(m.video.position)
    dur = ToIntSafe(m.video.duration)
    if posSec > 0 then m.lastMoviePos = posSec
    if dur > 0 then m.lastMovieDur = dur
    if posSec >= 10 and (m.lastVodSavePos < 0 or Abs(posSec - m.lastVodSavePos) >= 30)
        saveCurrentMovieProgress(false)
    end if
end sub

sub saveCurrentMovieProgress(forceCompleted = false as Boolean)
    if m.playingChannel = invalid or m.playingChannel.isMovie <> true then return
    if m.vodCompletedSaved then return
    posSec = ToIntSafe(m.video.position)
    if posSec <= 0 then posSec = m.lastMoviePos
    dur = ToIntSafe(m.video.duration)
    if dur <= 0 then dur = m.lastMovieDur
    nowMs = ToDouble(CreateObject("roDateTime").AsSeconds()) * 1000.0#
    res = UpdateLocalVodProgress(m.vodProgress, m.playingChannel, posSec, dur, nowMs, forceCompleted)
    if res.changed
        m.vodProgress = res.map
        saveVodProgress()
        rebuildMoviesCatalog()
        m.lastVodSavePos = posSec
        if res.completed then m.vodCompletedSaved = true
        if res.payloadJson <> "" then queueCloudSync("pushSyncState", res.payloadJson)
    end if
end sub

sub closePlayer()
    if m.playerMode = "off" and not m.video.visible then return
    if m.playingChannel <> invalid and m.playingChannel.isMovie = true
        saveCurrentMovieProgress(false)
    end if
    dismissAllPlayerOverlays()
    m.video.control = "stop"
    m.playerMode = "off"
    m.liveChannel = invalid
    m.playingUrl = "" : m.playingTitle = "" : m.playingChannel = invalid : m.retriedPlayback = false
    m.lastMoviePos = 0 : m.lastMovieDur = 0 : m.lastVodSavePos = -1 : m.vodCompletedSaved = false
    applyVideoLayout()
    updateRadioMiniBar()
    if m.view = "home" or m.view = "favorites" or m.view = "movies" or m.view = "series" or m.view = "guide" then renderRows()
    updateFooter()
    restoreFocus()
end sub

sub videoStateChanged()
    if m.video.state = "error"
        if not m.retriedPlayback and m.playingChannel <> invalid
            m.retriedPlayback = true
            content = PlayerContent(m.playingChannel, StreamFormat(m.playingChannel.url))
            content.live = not (m.playingChannel.isMovie = true)
            if m.playingChannel.isMovie = true and m.lastMoviePos >= 10
                content.PlayStart = m.lastMoviePos
            end if
            m.video.control = "stop" : m.video.content = content : m.video.control = "play"
            return
        end if
        m.lastError = "Roku playback error " + m.video.errorCode.ToStr()
        closePlayer()
        m.status.text = "Stream could not play. Try another item or Refresh."
        startSync(false)
    else if m.video.state = "playing"
        m.retriedPlayback = false
    else if m.video.state = "paused"
        if m.playingChannel <> invalid and m.playingChannel.isMovie = true
            saveCurrentMovieProgress(false)
        end if
    else if m.video.state = "finished"
        if m.playingChannel <> invalid and m.playingChannel.isMovie = true
            saveCurrentMovieProgress(true)
        end if
        closePlayer() : m.status.text = "Playback finished."
    end if
end sub

sub audioStateChanged()
    if m.radioRow = invalid then return
    state = m.audio.state
    if state = "buffering"
        m.radioState = "buffering"
        m.status.text = "Buffering " + m.radioTitle + "…"
        updateRadioMiniBar() : updateFooter() : showDetails()
    else if state = "playing"
        m.radioState = "playing"
        m.lastError = ""
        m.status.text = "Live Radio: " + m.radioTitle
        updateRadioMiniBar() : updateFooter() : showDetails()
    else if state = "paused"
        m.radioState = "paused"
        m.status.text = "Radio paused: " + m.radioTitle
        updateRadioMiniBar() : updateFooter() : showDetails()
    else if state = "stopped"
        if m.radioState <> "buffering" and m.radioState <> "idle" and m.radioState <> "error"
            m.radioState = "idle"
            updateRadioMiniBar() : updateFooter() : showDetails()
        end if
    else if state = "error"
        if m.radioFormatIndex + 1 < m.radioFormats.Count()
            m.radioFormatIndex++
            m.radioState = "buffering"
            m.status.text = "Retrying " + m.radioTitle + "…"
            startRadioAttempt()
            updateRadioMiniBar() : updateFooter() : showDetails()
            return
        end if
        errCode = m.audio.errorCode.ToStr()
        errMsg = Text(m.audio.errorMsg).Trim()
        if errMsg <> ""
            m.lastError = "Roku radio error " + errCode + ": " + errMsg
        else
            m.lastError = "Roku radio error " + errCode
        end if
        failedTitle = m.radioTitle
        m.audio.control = "stop"
        m.audio.content = invalid
        m.radioRow = invalid : m.radioTitle = "" : m.radioFormats = [] : m.radioFormatIndex = 0 : m.radioState = "error"
        m.status.text = "Radio stream failed (" + errCode + "): " + failedTitle + ". Try another station or Refresh."
        updateRadioMiniBar() : updateFooter() : showDetails() : startSync(false)
    else if state = "finished"
        stopRadio() : m.status.text = "Radio stream ended. Select the station to reconnect."
    end if
end sub

sub showOptions()
    dialog = CreateObject("roSGNode", "Dialog")
    dialog.title = "Glz TV Quick Options"
    dialog.message = "Manage Favorites, schedule, live playback, refresh content, or Settings."
    buttons = []
    actions = []
    if m.liveChannel <> invalid and m.playerMode <> "off"
        buttons.Push("▶ Return to Fullscreen (" + Text(m.liveChannel.title, "Live TV") + ")") : actions.Push("fullscreen_live")
        buttons.Push("Stop Live TV") : actions.Push("stop_live")
    end if
    m.optionFavoriteChannel = focusedLiveChannel()
    if m.optionFavoriteChannel <> invalid
        chName = Text(m.optionFavoriteChannel.title, "Channel")
        if IsFavoriteChannel(m.favoriteIds, ChannelKey(m.optionFavoriteChannel))
            buttons.Push("★ Remove " + chName + " from Favorites")
        else
            buttons.Push("★ Add " + chName + " to Favorites")
        end if
        actions.Push("toggle_favorite")
        if m.view = "guide"
            buttons.Push("View 24-Hour Schedule (" + chName + ")")
            actions.Push("schedule")
        end if
    end if
    buttons.Push("Refresh all sections") : actions.Push("refresh")
    buttons.Push("Open Settings") : actions.Push("settings")
    if m.radioTitle <> ""
        buttons.Push("Stop radio") : actions.Push("stop_radio")
    end if
    buttons.Push("Pair again") : actions.Push("repair")
    buttons.Push("Cancel") : actions.Push("cancel")
    m.optionActions = actions
    dialog.buttons = buttons
    dialog.ObserveField("buttonSelected", "onOption") : m.top.dialog = dialog
end sub

sub promptRepair()
    dialog = CreateObject("roSGNode", "Dialog")
    dialog.title = "Pair this Roku again?"
    dialog.message = "This replaces the saved device pairing on this Roku. Your GlzHub playlists stay saved."
    dialog.buttons = ["Generate new pairing code", "Cancel"]
    dialog.ObserveField("buttonSelected", "onRepair") : m.top.dialog = dialog
end sub

sub onOption()
    index = m.top.dialog.buttonSelected : m.top.dialog.close = true
    action = "cancel"
    if index >= 0 and index < m.optionActions.Count() then action = m.optionActions[index]
    if action = "fullscreen_live"
        enterFullscreenLive()
    else if action = "stop_live"
        closePlayer() : startSync(false)
    else if action = "toggle_favorite"
        toggleFavoriteForChannel(m.optionFavoriteChannel)
    else if action = "schedule"
        if m.optionFavoriteChannel <> invalid then openChannelSchedule(m.optionFavoriteChannel)
    else if action = "refresh"
        m.status.text = "Refreshing from GlzHub…"
        startSync(true) : queueExtra("summary") : queueExtra("radio") : queueExtra("weather") : queueExtra("scores")
        if m.view = "schedule" and m.guideChannel <> invalid then queueExtra("guide", m.guideChannel.id)
    else if action = "settings"
        openSectionByName("settings")
    else if action = "stop_radio"
        stopRadio() : restoreFocus()
    else if action = "repair"
        promptRepair()
    else
        restoreFocus()
    end if
end sub

sub onRepair()
    selected = m.top.dialog.buttonSelected : m.top.dialog.close = true
    if selected = 0
        closePlayer() : stopRadio(false) : m.version = "" : m.autoStarted = false
        startSync(true, "repair")
    end if
    restoreFocus()
end sub

sub restoreFocus()
    if m.welcomeVisible
        m.welcomeFocus.SetFocus(true)
    else if m.pending
        m.top.SetFocus(true)
    else if m.playerMode = "fullscreen"
        if m.multiViewOverlay.visible
            m.multiViewFocus.SetFocus(true)
        else if m.appDrawer.visible
            m.appDrawerGrid.SetFocus(true)
        else if m.audioPanel.visible
            m.audioPanelFocus.SetFocus(true)
        else if m.miniGuide.visible
            m.miniList.SetFocus(true)
        else
            m.playerFocus.SetFocus(true)
        end if
    else if m.view = "apps"
        m.navFocused = false
        renderTopNav()
        m.appsGrid.SetFocus(true)
    else if m.view = "sports"
        m.navFocused = false
        renderTopNav()
        if m.sportsFilteredCards.Count() > 0
            m.sportsGrid.SetFocus(true)
        else
            m.sportsFilterFocus.SetFocus(true)
        end if
        renderSportsChips()
    else if m.view = "movies" or m.view = "series"
        m.navFocused = false
        renderTopNav()
        if m.rows.Count() > 0
            if m.focusedIndex >= 0 and m.focusedIndex < m.rows.Count() then m.list.jumpToItem = m.focusedIndex
            m.list.SetFocus(true)
        else if activeMoviesFilterList().Count() > 0
            m.moviesFilterFocus.SetFocus(true)
        else
            focusTopNav()
        end if
        renderMoviesChips()
    else if m.view = "weather" or m.rows.Count() = 0
        focusTopNav()
    else
        m.navFocused = false
        renderTopNav()
        if m.focusedIndex >= 0 and m.focusedIndex < m.rows.Count() then m.list.jumpToItem = m.focusedIndex
        m.list.SetFocus(true)
    end if
end sub

function onKeyEvent(key as String, press as Boolean) as Boolean
    if not press then return false
    if m.welcomeVisible then return handleWelcomeKey(key)
    if m.playerMode = "fullscreen"
        if m.multiViewOverlay.visible
            return handleMultiViewKey(key)
        end if
        if m.appDrawer.visible
            if key = "back" or key = "up"
                hideAppDrawer() : return true
            end if
            return false
        end if
        if m.audioPanel.visible
            return handleAudioPanelKey(key)
        end if
        if m.miniGuide.visible
            if key = "left" or key = "back" or key = "right"
                hideMiniGuide() : return true
            else if key = "up" or key = "down"
                m.miniTimer.control = "stop" : m.miniTimer.control = "start"
                return false
            end if
            return false
        end if
        if m.surfActive
            if key = "back"
                ' Cancel surf cleanly without switching channels or exiting the player
                cancelChannelSurf() : return true
            else if LCase(key) = "ok"
                commitChannelSurf() : return true
            else if key = "channelup" or key = "up" or key = "rewind"
                stepChannelSurf(-1) : return true
            else if key = "channeldown" or key = "down" or key = "fastforward"
                stepChannelSurf(1) : return true
            else if key = "right"
                cancelChannelSurf() : showMiniGuide() : return true
            else if key = "left"
                cancelChannelSurf() : showAudioPanel() : return true
            end if
            return true
        end if
        if m.osd.visible
            if key = "left"
                m.osdFocusIndex = (m.osdFocusIndex - 1 + m.osdButtons.Count()) mod m.osdButtons.Count()
                renderOsdButtons()
                m.osdTimer.control = "stop" : m.osdTimer.control = "start"
                return true
            else if key = "right"
                m.osdFocusIndex = (m.osdFocusIndex + 1) mod m.osdButtons.Count()
                renderOsdButtons()
                m.osdTimer.control = "stop" : m.osdTimer.control = "start"
                return true
            else if LCase(key) = "ok"
                activateOsdButton(m.osdFocusIndex) : return true
            else if key = "back"
                hideOsd() : return true
            else if key = "channelup" or key = "up" or key = "rewind"
                stepChannelSurf(-1) : return true
            else if key = "channeldown" or key = "down" or key = "fastforward"
                stepChannelSurf(1) : return true
            else if key = "play"
                if m.video.state = "paused"
                    m.video.control = "resume"
                else
                    m.video.control = "pause"
                end if
                m.osdTimer.control = "stop" : m.osdTimer.control = "start"
                return true
            end if
            return true
        end if
        if key = "back"
            if m.playingChannel <> invalid and m.playingChannel.isMovie = true
                closePlayer() : startSync(false) : return true
            end if
            ' Never kill live stream while browsing: minimize to guide_backdrop or PiP
            minimizePlayerToBrowse(m.view) : return true
        else if key = "right"
            showMiniGuide() : return true
        else if key = "left"
            showAudioPanel() : return true
        else if LCase(key) = "ok"
            showOsd() : return true
        else if key = "channelup" or key = "up" or key = "rewind"
            stepChannelSurf(-1) : return true
        else if key = "channeldown" or key = "down" or key = "fastforward"
            stepChannelSurf(1) : return true
        else if key = "play"
            if m.video.state = "paused"
                m.video.control = "resume"
            else
                m.video.control = "pause"
            end if
            showOsd()
            return true
        end if
        return false
    end if
    if key = "options"
        if m.playerMode = "pip" and m.liveChannel <> invalid
            chName = Text(m.liveChannel.title, "Live TV")
            closePlayer() : startSync(false)
            showToast("Stopped " + chName + " · Press * again for Quick Options", 4)
            return true
        end if
        showOptions() : return true
    end if
    if key = "play"
        if m.liveChannel <> invalid and m.playerMode <> "off"
            enterFullscreenLive() : return true
        end if
        if m.radioRow <> invalid
            if m.audio.state = "paused" or m.radioState = "paused" or m.audio.state = "stopped" or m.audio.state = "none" or m.radioState = "error"
                m.radioState = "buffering"
                m.status.text = "Reconnecting to " + m.radioTitle + "…"
                startRadioAttempt()
                updateRadioMiniBar() : updateFooter() : showDetails()
            else
                m.audio.control = "pause"
                m.radioState = "paused"
                m.status.text = "Radio paused: " + m.radioTitle
                updateRadioMiniBar() : updateFooter() : showDetails()
            end if
            return true
        end if
    end if
    if m.pending then return false
    if m.topNavFocus.HasFocus()
        if key = "left"
            m.navIndex = (m.navIndex - 1 + m.views.Count()) mod m.views.Count()
            m.navFocused = true
            renderTopNav()
            return true
        else if key = "right"
            m.navIndex = (m.navIndex + 1) mod m.views.Count()
            m.navFocused = true
            renderTopNav()
            return true
        else if LCase(key) = "ok" or key = "down"
            openSection(m.navIndex)
            return true
        else if key = "back"
            if m.liveChannel <> invalid and m.playerMode <> "off"
                enterFullscreenLive() : return true
            end if
            return false
        end if
        return true
    end if
    if m.view = "sports"
        if m.sportsFilterFocus.HasFocus()
            return handleSportsFilterKey(key)
        end if
        if m.sportsGrid.HasFocus()
            if key = "back"
                m.sportsFilterFocus.SetFocus(true)
                renderSportsChips()
                return true
            else if key = "up" and m.sportsGrid.itemFocused < 2
                m.sportsFilterFocus.SetFocus(true)
                renderSportsChips()
                return true
            end if
            return false
        end if
    end if
    if m.view = "movies" or m.view = "series"
        if m.moviesFilterFocus <> invalid and m.moviesFilterFocus.HasFocus()
            return handleMoviesFilterKey(key)
        end if
        if m.list.HasFocus()
            if key = "up" and m.list.itemFocused <= 0 and activeMoviesFilterList().Count() > 0
                m.moviesFilterFocus.SetFocus(true)
                renderMoviesChips()
                return true
            else if key = "back"
                if m.view = "series"
                    m.view = "movies" : m.activeSeries = invalid : m.focusedIndex = m.moviesReturnFocusIndex
                    renderRows() : renderTopNav() : restoreFocus() : return true
                end if
                focusTopNav() : return true
            end if
        end if
    end if
    if m.view = "apps" and m.appsGrid.HasFocus()
        if key = "back"
            focusTopNav() : return true
        else if key = "up" and m.appsGrid.itemFocused < 5
            focusTopNav() : return true
        end if
        return false
    end if
    if m.view = "guide" and m.list.HasFocus()
        if key = "right"
            idx = m.list.itemFocused
            if idx < 0 then idx = m.focusedIndex
            if idx >= 0 and idx < m.rows.Count()
                openChannelSchedule(m.rows[idx]) : return true
            end if
        else if key = "back"
            if m.playerMode = "guide_backdrop" and m.liveChannel <> invalid
                enterFullscreenLive() : return true
            end if
            focusTopNav() : return true
        end if
    end if
    if key = "up" or key = "left"
        focusTopNav() : return true
    end if
    if key = "back"
        if m.view = "schedule"
            m.view = "guide" : m.guideChannel = invalid : syncBrowsePlayerMode() : renderRows() : restoreFocus() : return true
        end if
        focusTopNav() : return true
    end if
    return false
end function
