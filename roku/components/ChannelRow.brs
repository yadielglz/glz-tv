sub showItem()
    item = m.top.itemContent
    if item = invalid then return
    numNode = m.top.findNode("channelNumber")
    stripe = m.top.findNode("categoryStripe")
    badge = item.shortDescriptionLine1
    accentColor = item.shortDescriptionLine2
    m.hasCategoryStripe = (accentColor <> "" and Left(accentColor, 2) = "0x")
    if stripe <> invalid
        if m.hasCategoryStripe
            stripe.color = accentColor
            stripe.visible = not (m.top.focusPercent > 0.5)
        else
            stripe.visible = false
        end if
    end if
    numNode.text = badge
    badgeUp = UCase(badge)
    if badgeUp = "LIVE"
        numNode.color = "0xEF4444FF"
    else if badgeUp = "NEW"
        numNode.color = "0x38BDF8FF"
    else if badgeUp = "4K"
        numNode.color = "0xF59E0BFF"
    else if badgeUp = "SERIES"
        numNode.color = "0xA855F7FF"
    else if badgeUp = "RESUME"
        numNode.color = "0x10B981FF"
    else if m.hasCategoryStripe and (badgeUp = "SPORTS" or badgeUp = "MOVIES" or badgeUp = "NEWS" or badgeUp = "KIDS" or badgeUp = "ENT" or badgeUp = "HD")
        numNode.color = accentColor
    else
        numNode.color = "0x4DA8FFFF"
    end if
    logo = item.hdPosterUrl
    icon = m.top.findNode("channelIcon")
    title = m.top.findNode("channelTitle")
    prog = m.top.findNode("programmeTitle")
    if logo <> ""
        icon.uri = logo
        icon.visible = true
        title.translation = [150, 7]
        title.width = 484
        prog.translation = [150, 36]
        prog.width = 484
    else
        icon.uri = ""
        icon.visible = false
        title.translation = [92, 7]
        title.width = 542
        prog.translation = [92, 36]
        prog.width = 542
    end if
    title.text = item.title
    prog.text = item.description
end sub

sub showFocus()
    focused = m.top.focusPercent > 0.5
    m.top.findNode("focusLeft").visible = focused
    m.top.findNode("focusTop").visible = focused
    m.top.findNode("focusBottom").visible = focused
    m.top.findNode("focusRight").visible = focused
    m.top.findNode("rowDivider").visible = not focused
    stripe = m.top.findNode("categoryStripe")
    if stripe <> invalid
        stripe.visible = (m.hasCategoryStripe = true and not focused)
    end if
    bg = "0x12161EFF"
    progColor = "0x94A3B8FF"
    if focused
        bg = "0x000000FF"
        progColor = "0xCBD5E1FF"
    end if
    m.top.findNode("rowBackground").color = bg
    m.top.findNode("programmeTitle").color = progColor
end sub
