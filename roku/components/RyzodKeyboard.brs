sub init()
    m.body = m.top.findNode("body")
end sub

sub openKeyboard()
    if not m.top.opened then return
    m.original = m.top.value
    m.row = 1
    m.column = 0
    m.page = 0
    m.upper = false
    m.top.visible = true
    m.top.setFocus(true)
    buildKeyboard()
end sub

sub buildKeyboard()
    m.rows = KeyboardRows(m.page,m.upper,m.top.context="login")
    ClearGroup(m.body)
    UiBox(m.body,0,0,1280,720,"0x00000099")
    UiBox(m.body,240,146,800,536,"0xCE752AFF")
    UiBox(m.body,243,149,794,530,"0x101C2DFF")
    UiLabel(m.body,m.top.title,260,156,760,38,25)
    UiBox(m.body,260,201,760,46,"0xF5B944FF")
    UiBox(m.body,263,204,754,40,"0x16263AFF")
    m.input = UiLabel(m.body,"",275,205,728,38,22)
    displayValue()
    m.buttons = []
    for r = 0 to m.rows.count()-1
        buttons = []
        width = 760 / m.rows[r].count()
        for c = 0 to m.rows[r].count()-1
            button = UiButton(m.body,m.rows[r][c],260+c*width,260+r*51,width-4,47,r=m.row and c=m.column)
            buttons.push(button)
        end for
        m.buttons.push(buttons)
    end for
    hint = "* changes page    •    Replay deletes    •    Back cancels"
    if m.top.context = "search" then hint = "Down below Done opens results    •    Back cancels"
    UiLabel(m.body,hint,260,628,760,36,18,"0xDDF8FFFF")
end sub

sub displayValue()
    displayed = m.top.value
    if m.top.password then displayed = string(len(displayed),"*")
    m.input.text = right(displayed,56)
end sub

sub highlight(enabled as boolean)
    button = m.buttons[m.row][m.column]
    color = "0x29445FFF"
    if enabled then color = "0xFF2FB9FF"
    button.getChild(0).blendColor = color
    fill = "0x16263AFF"
    if enabled then fill = "0x94005AFF"
    button.getChild(1).blendColor = fill
    labelColor = "0xF2F3F5FF"
    if enabled then labelColor = "0xFFFFFFFF"
    button.getChild(2).color = labelColor
end sub

sub closeKeyboard(action as string)
    m.top.opened = false
    if action = "Cancel"
        m.top.value = m.original
        m.top.cancelled = true
    else
        m.top.done = action
    end if
end sub

sub switchPage(page as integer)
    m.page = page
    m.row = 0
    m.column = 0
    buildKeyboard()
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press or not m.top.visible or not m.top.opened then return false
    if key = "back"
        closeKeyboard("Cancel")
    else if key = "options"
        switchPage(WrapIndex(m.page+1,3))
    else if key = "up" or key = "down" or key = "right" or key = "left"
        if key = "down" and m.top.context = "search" and m.row = m.rows.count()-1
            closeKeyboard("Results")
            return true
        end if
        highlight(false)
        if key = "up" then m.row = WrapIndex(m.row-1,m.rows.count())
        if key = "down" then m.row = WrapIndex(m.row+1,m.rows.count())
        if m.column >= m.rows[m.row].count() then m.column = m.rows[m.row].count()-1
        if key = "left" then m.column = WrapIndex(m.column-1,m.rows[m.row].count())
        if key = "right" then m.column = WrapIndex(m.column+1,m.rows[m.row].count())
        highlight(true)
    else
        if key = "OK"
            action = m.rows[m.row][m.column]
        else if key = "replay"
            action = "Delete"
        else if left(key,4) = "Lit_"
            if len(m.top.value)+len(mid(key,5)) <= 2048 then m.top.value = m.top.value + mid(key,5)
            displayValue()
            return true
        else
            return false
        end if
        if action = "Done" or action = "Cancel" or action = "Next" or action = "Previous"
            closeKeyboard(action)
        else if action = "Shift"
            m.upper = not m.upper
            buildKeyboard()
        else if action = "ABC"
            switchPage(0)
        else if action = "#$%"
            switchPage(1)
        else if action = "ÁÇÉ"
            switchPage(2)
        else
            if action = "Delete"
                if len(m.top.value) > 0 then m.top.value = left(m.top.value,len(m.top.value)-1)
            else if action = "Clear"
                m.top.value = ""
            else
                if action = "Space" then action = " "
                if len(m.top.value)+len(action) <= 2048 then m.top.value = m.top.value + action
            end if
            displayValue()
        end if
    end if
    return true
end function
