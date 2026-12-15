function KeyboardRows(page as integer, upper as boolean, login as boolean) as object
    if page = 0
        rows = [
            ["1","2","3","4","5","6","7","8","9","0"],
            ["q","w","e","r","t","y","u","i","o","p"],
            ["a","s","d","f","g","h","j","k","l","@"],
            ["z","x","c","v","b","n","m","!",",","."]
        ]
    else if page = 1
        rows = [
            ["~","`","·","™","©","°","¢","®","«","»"],
            ["&","*",chr(34),"'","=","_","(",")","[","]"],
            [":",";","^","/","|","\","{","}","<",">"],
            ["+","-","#","$","%","?","¿","¡","£","€"]
        ]
    else if page = 2
        rows = [
            ["à","á","â","ã","ä","å","æ","ç","ć","ĉ"],
            ["è","é","ê","ë","ì","í","î","ï","ĳ","ĥ"],
            ["ñ","ń","ò","ó","ô","õ","ö","œ","ø","ş"],
            ["ś","š","ß","þ","ù","ú","û","ü","ỳ","ý"],
            ["ÿ","ð",chr(34),"'",".","@","!","%","(",")"]
        ]
    end if
    if upper
        for each keys in rows
            for i = 0 to keys.count()-1
                keys[i] = ucase(keys[i])
            end for
        end for
    end if
    switchKey = "#$%"
    if page = 1 then switchKey = "ABC"
    accentKey = "ÁÇÉ"
    if page = 2 then accentKey = "ABC"
    rows.push(["Shift",switchKey,accentKey,"Space","Delete","Clear"])
    if login
        rows.push(["Previous","Next","Done","Cancel"])
    else
        rows.push(["Done","Cancel"])
    end if
    return rows
end function
