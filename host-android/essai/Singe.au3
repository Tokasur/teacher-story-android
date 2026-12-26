#include-once

; Ce que la partie au hasard (host/Singe.java) demande au jeu entre deux images. Traduit avec lui (--avec).

; Ecran affiche, puis les points de clic du bouton Jouer et de tous les elements : "ecran|x,y,jouer|x,y,cle|x,y,cle...".
Func Singe_Targets()
    PadTargets_Build()
    Local $sOut = ($g_bLateStudentNoteVisible ? "billet" : $g_sPadTargetsScreen) & "|" & Int($g_aOutUiTopBarIconRects[0][0] + $g_aOutUiTopBarIconRects[0][2] / 2) & "," & _
            Int($g_aOutUiTopBarIconRects[0][1] + $g_aOutUiTopBarIconRects[0][3] / 2) & ",jouer"
    For $i = 0 To $g_iPadTargetCount - 1
        $sOut &= "|" & $g_aPadTargets[$i][$PAD_TGT_CLICK_X] & "," & $g_aPadTargets[$i][$PAD_TGT_CLICK_Y] & "," & $g_aPadTargets[$i][$PAD_TGT_KEY]
    Next
    Return $sOut
EndFunc

; Un eleve de la classe arrive en retard : son billet attend un clic.
Func Singe_Late()
    LateStudent_MakeLate(0, 1)
    LateStudent_TriggerArrival(0)
EndFunc
