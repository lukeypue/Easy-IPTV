sub ClearGroup(group as object)
    if group.getChildCount() > 0 then group.removeChildrenIndex(group.getChildCount(), 0)
end sub

function UiBox(parent as object, x as float, y as float, width as float, height as float, color as string) as object
    node = createObject("roSGNode","Rectangle")
    node.translation = [x,y]
    node.width = width
    node.height = height
    node.color = color
    parent.appendChild(node)
    return node
end function

function UiLabel(parent as object, text as string, x as float, y as float, width as float, height as float, size = 20 as integer, color = "0xF2F3F5FF" as string) as object
    node = createObject("roSGNode","Label")
    node.text = text
    node.translation = [x,y]
    node.width = width
    node.height = height
    node.color = color
    node.vertAlign = "center"
    node.font = "font:MediumSystemFont"
    node.font.size = size
    parent.appendChild(node)
    return node
end function

function UiButton(parent as object, text as string, x as float, y as float, width as float, height as float, focused as boolean, fill = "0x16263AFF" as string) as object
    group = createObject("roSGNode","Group")
    group.translation = [x,y]
    parent.appendChild(group)
    border = "0x667A8CFF"
    if focused then border = "0xFF2FB9FF"
    if focused then fill = "0x94005AFF"
    UiRoundedBox(group,0,0,width,height,border)
    thickness = 2
    if width > 6 then UiRoundedBox(group,thickness,thickness,width-2*thickness,height-2*thickness,fill)
    color = "0xFFFFFFFF"
    if width > 32
        label = UiLabel(group,text,12,4,width-24,height-8,18,color)
        label.horizAlign = "center"
    end if
    return group
end function

function UiPoster(parent as object, uri as string, x as float, y as float, width as float, height as float) as object
    node = createObject("roSGNode","Poster")
    node.translation = [x,y]
    node.width = width
    node.height = height
    node.loadWidth = int(width)
    node.loadHeight = int(height)
    node.loadDisplayMode = "scaleToFit"
    node.uri = uri
    parent.appendChild(node)
    return node
end function

function NowSeconds() as integer
    return createObject("roDateTime").asSeconds()
end function

function UiRoundedBox(parent as object,x as float,y as float,width as float,height as float,color as string) as object
    node = createObject("roSGNode","Poster")
    node.translation = [x,y]
    node.width = width
    node.height = height
    node.blendColor = color
    node.uri = "pkg:/images/button.9.png"
    parent.appendChild(node)
    return node
end function

sub styleButton(button as object,focused as boolean,fill = "0x16263AFF" as string)
    border = "0x667A8CFF"
    if focused
        border = "0xFF2FB9FF"
        fill = "0x94005AFF"
    end if
    button.getChild(0).blendColor = border
    button.getChild(1).blendColor = fill
end sub
