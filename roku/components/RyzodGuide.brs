sub init()
    m.body = m.top.findNode("body")
    m.channels = []
    m.schedule = {}
    m.rowNodes = {}
    m.row = 0
    m.firstRow = 0
    m.cell = 0
    m.toolbar = -1
    m.top.channels = []
    m.top.epg = {}
end sub

sub setChannels()
    if m.body = invalid then return
    setLineup(m.top.channels)
end sub

sub setLineup(channels as object)
    previousId = ""
    if m.row >= 0 and m.row < m.channels.count() then previousId = m.channels[m.row].id
    m.channels = channels
    clearGuideRows()
    m.row = 0
    if previousId <> ""
        for i = 0 to channels.count()-1
            if channels[i].id = previousId
                m.row = i
                exit for
            end if
        end for
    end if
    m.cell = -1
    m.toolbar = -1
    drawGuide()
end sub

sub scheduleChanged()
    incoming = m.top.epg
    for each k in m.rowNodes
        row = m.rowNodes[k]
        before = m.schedule[row.channelId]
        after = incoming[row.channelId]
        if IsList(before) or IsList(after)
            if not IsList(before) or not IsList(after)
                row.dirty = true
            else if formatJson(before) <> formatJson(after)
                row.dirty = true
            end if
        end if
    end for
    m.schedule = incoming
    drawGuide()
end sub

sub restoreSelection()
    m.row = m.top.selectedIndex
    if not IsList(m.channels) then return
    if m.row >= m.channels.count() then m.row = 0
    if m.row < 0 then m.row = 0
    m.toolbar = -1
    m.cell = -1
    drawGuide()
end sub

function visibleChannels() as object
    result = []
    if not IsList(m.channels) then return result
    start = guideFirstRow()
    for i = start to start+7
        if i < m.channels.count() then result.push(m.channels[i])
    end for
    return result
end function

function rowCells(channel as object) as object
    entries = []
    if IsMap(m.schedule)
        if IsList(m.schedule[channel.id]) then entries = m.schedule[channel.id]
    end if
    return BuildGuideCells(entries,m.top.windowStart,m.top.windowStart+7200)
end function

sub clearGuideRows()
    for each k in m.rowNodes
        m.body.removeChild(m.rowNodes[k].group)
    end for
    m.rowNodes = {}
end sub

sub drawGuide()
    if m.body = invalid then return
    width = m.top.gridWidth
    start = m.top.windowStart
    if m.headerWidth <> width or m.headerStart <> start or m.header = invalid
        clearGuideRows()
        ClearGroup(m.body)
        m.headerWidth = width
        m.headerStart = start
        m.header = m.body.createChild("Group")
        m.previewButton = UiButton(m.header,"Preview",0,0,120,38,false)
        m.updateButton = UiButton(m.header,"Guide Update",width/2-85,-110,170,42,false)
        UiLabel(m.header,"CHANNEL",8,42,198,35,18,"0xDDF8FFFF")
        for i = 0 to 3
            UiLabel(m.header,ClockText(start+i*1800),222+i*(width-222)/4,42,(width-222)/4,35,17)
        end for
        UiBox(m.header,0,79,width,2,"0xDDF8FFFF")
        m.empty = UiLabel(m.header,"",10,145,width-20,70,22)
        m.hint = UiLabel(m.header,"Left for categories   •   OK to reload channels",10,214,width-20,42,18,"0x33E1FFFF")
        m.detail = UiLabel(m.header,"",6,493,width-12,42,16,"0xBFEFFFFF")
    end if
    focused = m.top.hasFocus()
    styleButton(m.previewButton,m.toolbar=0 and focused)
    styleButton(m.updateButton,m.toolbar=1 and focused)
    m.empty.visible = m.channels.count() = 0
    m.empty.text = m.top.emptyMessage
    m.hint.visible = m.empty.visible
    m.detail.text = ""
    first = guideFirstRow()
    obsolete = []
    for each k in m.rowNodes
        index = val(k)
        if index < first or index >= first+8 or m.rowNodes[k].dirty then obsolete.push(k)
    end for
    for each k in obsolete
        m.body.removeChild(m.rowNodes[k].group)
        m.rowNodes.delete(k)
    end for
    for i = first to first+7
        if i >= m.channels.count() then exit for
        k = i.toStr()
        if not m.rowNodes.doesExist(k) then m.rowNodes[k] = createGuideRow(m.channels[i],width,start)
        row = m.rowNodes[k]
        row.group.translation = [0,86+(i-first)*50]
        selected = -2
        if focused and m.toolbar = -1 and i = m.row
            if m.cell >= row.cells.count() then m.cell = row.cells.count()-1
            selected = m.cell
        end if
        if row.selected <> selected then styleGuideRow(row,selected)
        if i = m.row and row.cells.count() > 0
            index = selectedProgramIndex()
            if index >= row.cells.count() then index = 0
            cell = row.cells[index]
            m.detail.text = ClockText(cell.start)+"–"+ClockText(cell.end)+"  "+cell.title+"  "+cell.desc
        end if
    end for
end sub

function createGuideRow(channel as object,width as integer,start as integer) as object
    group = m.body.createChild("Group")
    border = UiRoundedBox(group,0,0,219,47,"0xFF2FB9FF")
    border.visible = false
    fill = UiRoundedBox(group,2,2,215,43,"0xA6CBE6FF")
    textX = 8
    icon = FieldText(channel,"icon")
    if icon <> ""
        UiPoster(group,icon,4,5,38,36)
        textX = 46
    end if
    label = UiLabel(group,channel.title,textX,0,216-textX,47,16,"0x4B2F05FF")
    label.wrap = true
    label.numLines = 2
    cells = rowCells(channel)
    bars = []
    now = NowSeconds()
    for each cell in cells
        x = 222+(cell.start-start)/7200*(width-222)
        w = (cell.end-cell.start)/7200*(width-222)-2
        color = "0x16263AFF"
        if not cell.gap and cell.start <= now and cell.end > now then color = "0x154756FF"
        bar = {color:color,border:invalid,fill:invalid}
        if w > 4
            bar.border = UiBox(group,x,0,w,47,"0xFF2FB9FF")
            bar.border.visible = false
            bar.fill = UiBox(group,x+2,2,w-4,43,color)
            if w > 28 then UiLabel(group,cell.title,x+5,0,w-10,26,17)
            if not cell.gap and w > 70 then UiLabel(group,ClockText(cell.programStart)+"–"+ClockText(cell.programEnd),x+5,25,w-10,21,13,"0xDDF8FFFF")
        end if
        bars.push(bar)
    end for
    UiBox(group,0,48,width,1,"0xACC2D6FF")
    return {group:group,channelId:channel.id,label:label,fill:fill,border:border,bars:bars,cells:cells,selected:-2,dirty:false}
end function

sub styleGuideRow(row as object,selected as integer)
    row.border.visible = selected = -1
    if selected = -1
        row.fill.blendColor = "0x94005AFF"
        row.label.color = "0xFFFFFFFF"
    else
        row.fill.blendColor = "0xA6CBE6FF"
        row.label.color = "0x4B2F05FF"
    end if
    for j = 0 to row.bars.count()-1
        bar = row.bars[j]
        if bar.fill <> invalid
            bar.border.visible = selected = j
            if selected = j then bar.fill.color = "0x94005AFF" else bar.fill.color = bar.color
        end if
    end for
    row.selected = selected
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "back"
        m.top.command = "categories"
        return true
    end if
    ' Keep time browsing separate from the Left navigation hierarchy.
    if key = "rewind" or key = "fastforward" or key = "replay"
        if key = "rewind" then m.top.windowStart = m.top.windowStart-7200
        if key = "fastforward" and m.top.windowStart < NowSeconds()+604800-7200 then m.top.windowStart = m.top.windowStart+7200
        if key = "replay" then m.top.windowStart = NowSeconds()-NowSeconds() mod 1800
        drawGuide()
        return true
    end if
    if m.toolbar >= 0
        if key = "left"
            if m.toolbar = 0
                m.top.command = "rail"
                return true
            end if
            m.toolbar = m.toolbar-1
        else if key = "right"
            m.toolbar = WrapIndex(m.toolbar+1,2)
        else if key = "down"
            m.toolbar = -1
        else if key = "OK"
            m.top.command = ["preview","refresh"][m.toolbar]
            return true
        else if key = "up"
            return true
        else
            return false
        end if
    else
        count = m.channels.count()
        if count = 0
            if key = "left" then m.top.command = "categories"
            if key = "OK" or key = "play" then m.top.command = "reload"
            if key = "up" then m.toolbar = 1
        else
            if key = "up"
                if m.row = 0
                    m.toolbar = 0
                else
                    m.row = WrapIndex(m.row-1,count)
                    m.cell = -1
                end if
            else if key = "down"
                m.row = WrapIndex(m.row+1,count)
                m.cell = -1
            else if key = "left"
                if m.cell = -1
                    m.top.command = "categories"
                    return true
                else
                    m.cell = m.cell-1
                end if
            else if key = "right"
                cells = m.rowNodes[m.row.toStr()].cells
                if m.cell >= cells.count()-1
                    if m.top.windowStart < NowSeconds()+604800-7200 then m.top.windowStart = m.top.windowStart+7200
                    m.cell = 0
                else
                    m.cell = m.cell+1
                end if
            else if key = "OK" or key = "options"
                cells = m.rowNodes[m.row.toStr()].cells
                m.top.selected = {channel:m.channels[m.row],program:cells[selectedProgramIndex()],index:m.row}
                return true
            else if key = "play"
                cells = m.rowNodes[m.row.toStr()].cells
                m.top.selected = {channel:m.channels[m.row],program:cells[selectedProgramIndex()],index:m.row,watch:true}
                return true
            else
                return false
            end if
            m.top.selectionChanged = m.row
        end if
    end if
    drawGuide()
    return true
end function

function guideFirstRow() as integer
    if m.firstRow > m.row then m.firstRow = m.row
    if m.firstRow < m.row-7 then m.firstRow = m.row-7
    return m.firstRow
end function

function selectedProgramIndex() as integer
    if m.cell < 0 then return 0
    return m.cell
end function
