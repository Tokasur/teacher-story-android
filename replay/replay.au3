#include-once
; Partie rejouee : horloge a pas fixe, souris et actions du scenario, images et
; etat du jeu enregistres dans replay_out\. Voir patch.py.
#include "scenario.au3"

Global Const $REPLAY_FRAME_MS = 40
Global $g_fReplayClock = 1000000
Global $g_iReplayFrame = 0
Global $g_iReplayMouseX = 5
Global $g_iReplayMouseY = 5
Global $g_iReplayMouseDown = 0
Global $g_iReplayClickEnd = 0
Global $g_sReplayOut = ""
Global Const $REPLAY_MAX_DRAWS = 200000
Global $g_iReplayDraws = 0
Global $g_sReplayDraws = ""

Func Replay_Start()
    $g_sReplayOut = Game_ProjectPath("replay_out")
    DirCreate($g_sReplayOut)
    SRandom($REPLAY_SEED)
    $g_bPerfApChecked = True
    $g_bPerfApForceActive = True
EndFunc

Func Replay_TimerInit()
    Return $g_fReplayClock
EndFunc

Func Replay_TimerDiff($fStart)
    Return $g_fReplayClock - $fStart
EndFunc

; Tirage au sort inchange, note pour comparer les deux versions.
Func Replay_Random($sSite, $fA = 0, $fB = 0, $iFlag = 0)
    Local $v
    Switch @NumParams
        Case 1
            $v = Random()
        Case 2
            $v = Random($fA)
        Case 3
            $v = Random($fA, $fB)
        Case Else
            $v = Random($fA, $fB, $iFlag)
    EndSwitch
    Local $iError = @error
    $g_iReplayDraws += 1
    If $g_iReplayDraws <= $REPLAY_MAX_DRAWS Then $g_sReplayDraws &= $g_iReplayFrame & " " & $sSite & " " & $v & @LF
    Return SetError($iError, 0, $v)
EndFunc

Func Replay_Cursor()
    Local $aCursor[5] = [$g_iReplayMouseX, $g_iReplayMouseY, $g_iReplayMouseDown, 0, 0]
    Return $aCursor
EndFunc

Func Replay_BeforeFrame()
    $g_fReplayClock += $REPLAY_FRAME_MS
    $g_iReplayFrame += 1
    If $g_iReplayFrame = $g_iReplayClickEnd Then $g_iReplayMouseDown = 0
    Local $aSteps = StringSplit($REPLAY_SCENARIO, "|", 2)
    For $i = 0 To UBound($aSteps) - 1
        Local $aStep = StringSplit(StringStripWS($aSteps[$i], 3), " ", 2)
        If UBound($aStep) < 2 Then ContinueLoop
        If Int($aStep[0]) <> $g_iReplayFrame Then ContinueLoop
        Switch $aStep[1]
            Case "move"
                $g_iReplayMouseX = Int($aStep[2])
                $g_iReplayMouseY = Int($aStep[3])
            Case "down"
                $g_iReplayMouseDown = 1
            Case "up"
                $g_iReplayMouseDown = 0
            Case "click"
                $g_iReplayMouseX = Int($aStep[2])
                $g_iReplayMouseY = Int($aStep[3])
                $g_iReplayMouseDown = 1
                $g_iReplayClickEnd = $g_iReplayFrame + 3
            Case "call"
                If UBound($aStep) = 3 Then
                    Call($aStep[2])
                Else
                    Call($aStep[2], Int($aStep[3]))
                EndIf
                Replay_Log("appel " & $aStep[2] & " erreur " & @error)
            Case "quit"
                $g_tEngine[$ENGINE_RUNNING] = False
        EndSwitch
    Next
EndFunc

Func Replay_AfterFrame()
    If StringInStr($REPLAY_SHOTS, " " & $g_iReplayFrame & " ") = 0 Then Return
    Local $sName = StringFormat("%05d", $g_iReplayFrame)
    DllCall($__g_hGDIPDll, "int", "GdipFlush", "handle", $g_tEngine[$ENGINE_LOGICAL_GFX], "int", 1)
    BugReportCapture_SavePng($g_tEngine[$ENGINE_LOGICAL_BITMAP], $g_sReplayOut & "\" & $sName & ".png")
    Replay_DumpArray($sName, "engine", $g_tEngine)
    Replay_DumpArray($sName, "scene", $g_tScene)
    Replay_DumpArray($sName, "camera", $g_tCamera)
    Replay_DumpArray($sName, "mission", $g_tMission)
    Replay_DumpArray($sName, "students", $g_aStudents)
    Replay_DumpArray($sName, "tables", $g_aTables)
    FileWrite($g_sReplayOut & "\tirages.txt", $g_sReplayDraws)
    $g_sReplayDraws = ""
    Replay_Log("image " & $sName)
EndFunc

; Les pointeurs Windows changent a chaque lancement : seul leur type est ecrit.
Func Replay_Value($v)
    If IsPtr($v) Or IsHWnd($v) Then Return "<ptr>"
    If IsArray($v) Then Return "<tableau " & UBound($v) & ">"
    If IsDllStruct($v) Then Return "<struct>"
    If IsNumber($v) And Abs($v) > 100000000 Then Return "<grand>"
    If IsFloat($v) Then Return StringFormat("%.6f", $v)
    Return StringReplace(String($v), @LF, "\n")
EndFunc

Func Replay_DumpArray($sFrame, $sWhat, ByRef Const $a)
    Local $sOut = ""
    If Not IsArray($a) Then
        $sOut = "pas un tableau"
    ElseIf UBound($a, 0) = 1 Then
        For $i = 0 To UBound($a) - 1
            $sOut &= $i & "=" & Replay_Value($a[$i]) & @LF
        Next
    Else
        For $i = 0 To UBound($a) - 1
            For $j = 0 To UBound($a, 2) - 1
                $sOut &= $i & "," & $j & "=" & Replay_Value($a[$i][$j]) & @LF
            Next
        Next
    EndIf
    FileWrite($g_sReplayOut & "\" & $sFrame & "_" & $sWhat & ".txt", $sOut)
EndFunc

Func Replay_Log($sText)
    FileWriteLine($g_sReplayOut & "\journal.txt", $g_iReplayFrame & " " & $sText)
EndFunc
