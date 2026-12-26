#include-once

; Ce que l'application Android demande au jeu entre deux images. Traduit avec lui (--avec), pour lire ses variables et
; appeler ses fonctions par leur nom. Ne change aucune règle.

; Marge gardée autour de la colonne de gauche et des ronds du menu.
Global Const $ECRAN_COLUMN_PAD = 8
Global Const $ECRAN_ICON_PAD = 3
Global Const $ECRAN_ZONES = 9

; Où sont dessinées les parties que l'écran agrandi montre séparément.
; [0] : 1 si l'image montre la zone de jeu ; [1] : 1 si la page affichée défile en hauteur ; puis x, y, largeur, hauteur
; de : zone de jeu, colonne de gauche, Jouer, Chez soi, Classement, Forums, Musique, Sons, Aide.
Func EcranAndroid_Zones()
    Local $aZones[2 + 4 * $ECRAN_ZONES]
    ; Pendant le chargement, rien n'est encore en place.
    If $g_iEngineFrameId < 1 Then Return $aZones
    $aZones[1] = (ViewScroll_GetMax($VIEW_SCROLL_AXIS_Y) > 0 ? 1 : 0)
    If RenderOutGameUi_GetPageKind() <> $OUT_UI_PAGE_HUB Or Celebration_IsActive() Then Return $aZones
    If WindowZoom_GetZoom() <> 1 Or ViewScroll_IsScrollable() Then Return $aZones
    $aZones[0] = 1
    __EcranAndroid_Set($aZones, 0, $g_tEngine[$ENGINE_GAME_VIEW_X], $g_tEngine[$ENGINE_GAME_VIEW_Y], $GAME_VIEW_WIDTH, $GAME_VIEW_HEIGHT)
    __EcranAndroid_Set($aZones, 1, $OUT_UI_LEFT_X - $ECRAN_COLUMN_PAD, $OUT_UI_PAPER_Y, _
            $OUT_UI_LEFT_W + 2 * $ECRAN_COLUMN_PAD, $OUT_UI_PAPER_H)
    For $i = 0 To 3
        __EcranAndroid_Set($aZones, 2 + $i, $g_aOutUiTopBarIconRects[$i][0] - $ECRAN_ICON_PAD, $g_aOutUiTopBarIconRects[$i][1] - $ECRAN_ICON_PAD, _
                $g_aOutUiTopBarIconRects[$i][2] + 2 * $ECRAN_ICON_PAD, $g_aOutUiTopBarIconRects[$i][3] + 2 * $ECRAN_ICON_PAD)
    Next
    __EcranAndroid_Set($aZones, 6, $g_aOutUiVolumeMusicHit[0], $g_aOutUiVolumeMusicHit[1], $g_aOutUiVolumeMusicHit[2], $g_aOutUiVolumeMusicHit[3])
    __EcranAndroid_Set($aZones, 7, $g_aOutUiVolumeSfxHit[0], $g_aOutUiVolumeSfxHit[1], $g_aOutUiVolumeSfxHit[2], $g_aOutUiVolumeSfxHit[3])
    __EcranAndroid_Set($aZones, 8, $g_aOutUiHelpHit[0], $g_aOutUiHelpHit[1], $g_aOutUiHelpHit[2], $g_aOutUiHelpHit[3])
    Return $aZones
EndFunc

Func __EcranAndroid_Set(ByRef $aZones, $iZone, $iX, $iY, $iW, $iH)
    $aZones[2 + 4 * $iZone] = Int($iX)
    $aZones[3 + 4 * $iZone] = Int($iY)
    $aZones[4 + 4 * $iZone] = Int($iW)
    $aZones[5 + 4 * $iZone] = Int($iH)
EndFunc

; Le doigt fait glisser la page affichée de $iPixels vers le bas.
Func EcranAndroid_Scroll($iPixels)
    ViewScroll_SetAxisPos($VIEW_SCROLL_AXIS_Y, ViewScroll_GetPos($VIEW_SCROLL_AXIS_Y) + $iPixels)
EndFunc

; Bouton Retour d'Android : la touche Retour arrière du jeu. Faux s'il n'y a rien à fermer ni à quitter.
Func EcranAndroid_Back()
    Return ScreenNav_HandleBack()
EndFunc
