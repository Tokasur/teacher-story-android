#include-once
; Partie rejouee : horloge a pas fixe, souris et actions du scenario, images et
; etat du jeu enregistres dans replay_out\. Voir patch.py.
#include "scenario.au3"
#include "etat.au3"
#include "BugReportCapture.au3"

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
; Partie au hasard a la place du scenario (hasard.txt : graine, nombre d'images). Le
; joueur a son propre tirage, sans toucher a celui du jeu.
Global $g_iReplayDice = 0
Global $g_iReplayDiceFrames = 0
Global $g_iReplayWait = 60
Global $g_iReplayShot = 0
Global $g_sReplaySeen = "|"

Func Replay_Start()
    $g_sReplayOut = Game_ProjectPath("replay_out")
    DirCreate($g_sReplayOut)
    Local $sDice = Game_ProjectPath("hasard.txt")
    If FileExists($sDice) Then
        Local $aDice = StringSplit(FileRead($sDice), " ", 2)
        $g_iReplayDice = Int($aDice[0])
        $g_iReplayDiceFrames = Int($aDice[1])
    EndIf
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
Func Replay_Random($sSite, $vA = Default, $vB = Default, $iFlag = 0)
    Local $v
    If IsKeyword($vA) Then
        $v = Random()
    ElseIf IsKeyword($vB) Then
        $v = Random($vA)
    Else
        $v = Random($vA, $vB, $iFlag)
    EndIf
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
    If $g_iReplayDice Then Return Replay_PlayDice()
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

Func Replay_Dice($iSides)
    $g_iReplayDice = Mod($g_iReplayDice * 16807, 2147483647)
    Return Mod($g_iReplayDice, $iSides)
EndFunc

; Joue au hasard, surtout sur les elements cliquables que le jeu donne a sa manette.
Func Replay_PlayDice()
    If $g_iReplayFrame >= $g_iReplayDiceFrames Then
        $g_tEngine[$ENGINE_RUNNING] = False
        Return
    EndIf
    $g_iReplayWait -= 1
    If $g_iReplayWait > 0 Then Return
    $g_iReplayWait = 5 + Replay_Dice(20)
    If Replay_Dice(10) = 0 Then $g_iReplayWait = 100
    If Replay_Dice(25) = 0 Then
        Replay_Boost(Replay_Dice(12))
        Return
    EndIf
    PadTargets_Build()
    Local $iDice = Replay_Dice(100), $sKey = ""
    Local $iX = Replay_Dice($g_tEngine[$ENGINE_LOGICAL_WIDTH]), $iY = Replay_Dice($g_tEngine[$ENGINE_LOGICAL_HEIGHT])
    If $iDice >= (StringLeft($g_sPadTargetsScreen, 4) = "game" ? 97 : 85) Then
        ; Boutons du haut : une page depuis le jeu, le jeu depuis une page.
        Local $iIcon = (StringLeft($g_sPadTargetsScreen, 4) = "game" ? 1 + Replay_Dice(3) : 0)
        $sKey = "haut." & $iIcon
        $iX = Int($g_aOutUiTopBarIconRects[$iIcon][0] + $g_aOutUiTopBarIconRects[$iIcon][2] / 2)
        $iY = Int($g_aOutUiTopBarIconRects[$iIcon][1] + $g_aOutUiTopBarIconRects[$iIcon][3] / 2)
    ElseIf $g_iPadTargetCount > 0 And $iDice < 90 Then
        Local $i = Replay_Dice($g_iPadTargetCount)
        $sKey = $g_aPadTargets[$i][$PAD_TGT_KEY]
        $iX = Int($g_aPadTargets[$i][$PAD_TGT_CLICK_X])
        $iY = Int($g_aPadTargets[$i][$PAD_TGT_CLICK_Y])
    EndIf
    $g_iReplayMouseX = $iX
    $g_iReplayMouseY = $iY
    $g_iReplayMouseDown = 1
    $g_iReplayClickEnd = $g_iReplayFrame + 3
    Replay_Log($g_sPadTargetsScreen & " " & $g_iPadTargetCount & " clic " & $sKey & " " & $iX & "," & $iY)
    Local $sScreen = $g_sPadTargetsScreen & ($g_iPadTargetCount ? "" : " fenetre")
    If StringInStr($g_sReplaySeen, "|" & $sScreen & "|") = 0 Then
        $g_sReplaySeen &= $sScreen & "|"
        $g_iReplayShot = $g_iReplayFrame
    EndIf
EndFunc

; Les touches de test du jeu (Input_HandleDevKeyboard), pour voir en peu d'images ce
; qui demande des heures : fins de cours, competences, attaques, niveaux, lieux.
Func Replay_Boost($iKind)
    Replay_Log("coup de pouce " & $iKind)
    Switch $iKind
        Case 0, 1, 2
            Scene_AdjustTurnElapsed(1 + Replay_Dice(4))
        Case 3
            Teacher_AddExperience(10, False)
        Case 4
            Scene_SetActiveScene($SCENE_TYPE_STAFF_ROOM)
        Case 5
            Scene_SetActiveScene($SCENE_TYPE_HOME)
        Case 6
            Scene_SetActiveScene($SCENE_TYPE_SCHOOL)
        Case 7
            Scene_SetActiveClassroom(Replay_Dice(3))
        Case 8
            AssistantUnlock_DebugAddPoints(10)
        Case 9
            If ChezSoi_IsActive() Then
                ChezSoi_ToggleDebugMode()
            Else
                Skills_DebugToggleRandomHand()
                Skills_DebugChangeRandomHandPage(Replay_Dice(6))
                Render_InvalidateHudCache()
            EndIf
        Case 10
            If Scene_IsSchool() And UBound($g_aStudents) > 0 And UBound($g_aStudentAttacks) > 0 Then
                StudentAttacks_ApplyAttack(Replay_Dice(UBound($g_aStudents)), Replay_Dice(UBound($g_aStudentAttacks)))
            EndIf
        Case 11
            Xmas_ToggleDebug()
    EndSwitch
EndFunc

Func Replay_AfterFrame()
    If $g_iReplayDice Then
        If Mod($g_iReplayFrame, 500) And $g_iReplayFrame <> $g_iReplayShot Then Return
        Replay_DumpGlobals($g_sReplayOut & "\" & StringFormat("%05d", $g_iReplayFrame) & "_tout.txt")
    ElseIf StringInStr($REPLAY_SHOTS, " " & $g_iReplayFrame & " ") = 0 Then
        Return
    EndIf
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
    FileWrite($g_sReplayOut & "\" & $sFrame & "_" & $sWhat & ".txt", Replay_ArrayText($a))
EndFunc

Func Replay_ArrayText(ByRef Const $a)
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
    Return $sOut
EndFunc

; Une variable globale du jeu, sur une ligne : les petits tableaux en entier.
Func Replay_GlobalText($sName, ByRef Const $v)
    If Not IsArray($v) Then Return $sName & "=" & Replay_Value($v) & @LF
    If UBound($v) * (UBound($v, 0) = 2 ? UBound($v, 2) : 1) > 400 Or UBound($v, 0) > 2 Then Return $sName & "=<tableau " & UBound($v) & ">" & @LF
    Return $sName & "=" & StringReplace(Replay_ArrayText($v), @LF, " ") & @LF
EndFunc

Func Replay_Log($sText)
    FileWriteLine($g_sReplayOut & "\journal.txt", $g_iReplayFrame & " " & $sText)
EndFunc
