sub showItem()
    item = m.top.itemContent
    if item = invalid then return

    stateBg = m.top.findNode("cardStateBg")
    stateLbl = m.top.findNode("cardStateLabel")
    teamsLbl = m.top.findNode("cardTeamsLabel")
    scoreLine = m.top.findNode("cardScoreLine")
    awayLogo = m.top.findNode("cardAwayLogo")
    homeLogo = m.top.findNode("cardHomeLogo")
    chBadge = m.top.findNode("cardChannelBadge")
    actionHint = m.top.findNode("cardActionHint")

    ' rating encodes "<state>|<matched>" e.g. "in|1", "pre|0", "post|1"
    meta = item.rating
    if meta = invalid then meta = "pre|0"
    parts = meta.Split("|")
    st = "pre"
    matched = false
    if parts.Count() > 0 then st = LCase(parts[0])
    if parts.Count() > 1 and parts[1] = "1" then matched = true

    if st = "in"
        stateBg.color = "0xEF4444FF"
    else if st = "post"
        stateBg.color = "0x2B3038FF"
    else
        stateBg.color = "0x1A2638FF"
    end if
    stateLbl.text = item.shortDescriptionLine1
    teamsLbl.text = item.description
    scoreLine.text = item.title

    awayUrl = item.hdPosterUrl
    if awayUrl <> invalid and awayUrl <> ""
        awayLogo.uri = awayUrl
        awayLogo.visible = true
    else
        awayLogo.uri = ""
        awayLogo.visible = false
    end if

    homeUrl = item.sdPosterUrl
    if homeUrl <> invalid and homeUrl <> ""
        homeLogo.uri = homeUrl
        homeLogo.visible = true
    else
        homeLogo.uri = ""
        homeLogo.visible = false
    end if

    chBadge.text = item.shortDescriptionLine2
    if matched
        chBadge.color = "0x4DA8FFFF"
        actionHint.text = "OK · Watch Live"
        actionHint.color = "0x4DA8FFFF"
    else
        chBadge.color = "0x94A3B8FF"
        actionHint.text = "OK · Guide"
        actionHint.color = "0x64748BFF"
    end if
end sub

sub showFocus()
    focused = m.top.focusPercent > 0.5
    m.top.findNode("focusTop").visible = focused
    m.top.findNode("focusBottom").visible = focused
    m.top.findNode("focusLeft").visible = focused
    m.top.findNode("focusRight").visible = focused
    cardBg = m.top.findNode("cardBg")
    footerBg = m.top.findNode("cardFooterBg")
    if focused
        cardBg.color = "0x0B1220FF"
        footerBg.color = "0x060A12FF"
    else
        cardBg.color = "0x12161EFF"
        footerBg.color = "0x0D1118FF"
    end if
end sub
