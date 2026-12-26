; Evalue chaque ligne de exprs.txt avec le vrai AutoIt.
; Sortie (ref_exprs.txt) : type|valeur|valeur sur 17 chiffres si reel|@error
Local $sDir = @ScriptDir & "\"
Local $sIn = StringReplace(FileRead(FileOpen($sDir & "exprs.txt", 256)), @CR, "")
Local $aLines = StringSplit($sIn, @LF, 2)
Local $hOut = FileOpen($sDir & "ref_exprs.txt", 2 + 256)
For $i = 0 To UBound($aLines) - 1
    If $aLines[$i] = "" Then ContinueLoop
    Local $v = Execute($aLines[$i])
    Local $e = @error
    Local $t = VarGetType($v)
    Local $s = ($t = "Array" ? "[" & UBound($v) & "]" : String($v))
    $s = StringReplace(StringReplace($s, @CR, "\r"), @LF, "\n")
    FileWrite($hOut, $t & "|" & $s & "|" & ($t = "Double" ? StringFormat("%.17g", $v) : "") & "|" & $e & @LF)
Next
FileClose($hOut)
