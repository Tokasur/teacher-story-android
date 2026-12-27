#include-once

; Ce que l'application Android demande au jeu entre deux images. Traduit avec lui (--avec), pour lire ses variables et
; appeler ses fonctions par leur nom. Ne change aucune règle.

; Marge gardée autour des deux blocs de la colonne de gauche et des ronds du menu.
Global Const $ECRAN_COLUMN_PAD = 3
Global Const $ECRAN_ICON_PAD = 3
; Vide laissé par le jeu entre les objectifs et le nom de la classe.
Global Const $ECRAN_CLASS_GAP = 17
Global Const $ECRAN_ZONES = 10

; Où sont dessinées les parties que l'écran agrandi montre séparément.
; [0] : 1 si l'image montre la zone de jeu ; [1] : 1 si la page affichée défile en hauteur ; puis x, y, largeur, hauteur
; de : zone de jeu, haut de la colonne de gauche (niveau, objectifs), bas de la colonne (classe et notes), Jouer, Chez soi,
; Classement, Forums, Musique, Sons, Aide.
Func EcranAndroid_Zones()
    Local $aZones[2 + 4 * $ECRAN_ZONES]
    ; Pendant le chargement, rien n'est encore en place.
    If $g_iEngineFrameId < 1 Then Return $aZones
    $aZones[1] = (ViewScroll_GetMax($VIEW_SCROLL_AXIS_Y) > 0 ? 1 : 0)
    If RenderOutGameUi_GetPageKind() <> $OUT_UI_PAGE_HUB Or Celebration_IsActive() Then Return $aZones
    If WindowZoom_GetZoom() <> 1 Or ViewScroll_IsScrollable() Then Return $aZones
    $aZones[0] = 1
    __EcranAndroid_Set($aZones, 0, $g_tEngine[$ENGINE_GAME_VIEW_X], $g_tEngine[$ENGINE_GAME_VIEW_Y], $GAME_VIEW_WIDTH, $GAME_VIEW_HEIGHT)
    Local $iTop = RenderOutGameUi_GetLeftColumnTop(), $iBottom = RenderOutGameUi_GetLeftColumnBottom()
    If Mission_HasActive() Then
        Local $iClassY = RenderOutGameUi_GetClassListY()
        __EcranAndroid_SetColumn($aZones, 2, $iClassY, $iBottom)
        $iBottom = $iClassY - $ECRAN_CLASS_GAP
    EndIf
    __EcranAndroid_SetColumn($aZones, 1, $iTop, $iBottom)
    For $i = 0 To 3
        __EcranAndroid_Set($aZones, 3 + $i, $g_aOutUiTopBarIconRects[$i][0] - $ECRAN_ICON_PAD, $g_aOutUiTopBarIconRects[$i][1] - $ECRAN_ICON_PAD, _
                $g_aOutUiTopBarIconRects[$i][2] + 2 * $ECRAN_ICON_PAD, $g_aOutUiTopBarIconRects[$i][3] + 2 * $ECRAN_ICON_PAD)
    Next
    __EcranAndroid_Set($aZones, 7, $g_aOutUiVolumeMusicHit[0], $g_aOutUiVolumeMusicHit[1], $g_aOutUiVolumeMusicHit[2], $g_aOutUiVolumeMusicHit[3])
    __EcranAndroid_Set($aZones, 8, $g_aOutUiVolumeSfxHit[0], $g_aOutUiVolumeSfxHit[1], $g_aOutUiVolumeSfxHit[2], $g_aOutUiVolumeSfxHit[3])
    __EcranAndroid_Set($aZones, 9, $g_aOutUiHelpHit[0], $g_aOutUiHelpHit[1], $g_aOutUiHelpHit[2], $g_aOutUiHelpHit[3])
    Return $aZones
EndFunc

; Un bloc de la colonne de gauche, entre deux hauteurs.
Func __EcranAndroid_SetColumn(ByRef $aZones, $iZone, $iTop, $iBottom)
    __EcranAndroid_Set($aZones, $iZone, $OUT_UI_LEFT_X - $ECRAN_COLUMN_PAD, $iTop - $ECRAN_COLUMN_PAD, _
            $OUT_UI_LEFT_W + 2 * $ECRAN_COLUMN_PAD, $iBottom - $iTop + 2 * $ECRAN_COLUMN_PAD)
EndFunc

Func __EcranAndroid_Set(ByRef $aZones, $iZone, $iX, $iY, $iW, $iH)
    $aZones[2 + 4 * $iZone] = Int($iX)
    $aZones[3 + 4 * $iZone] = Int($iY)
    $aZones[4 + 4 * $iZone] = Int($iW)
    $aZones[5 + 4 * $iZone] = Int($iH)
EndFunc

; Vrai une fois la partie ouverte et jouée depuis environ une seconde.
Func EcranAndroid_Loaded()
    Return $g_iEngineFrameId > 60
EndFunc

; Le doigt fait glisser la page affichée de $iPixels vers le bas.
Func EcranAndroid_Scroll($iPixels)
    ViewScroll_SetAxisPos($VIEW_SCROLL_AXIS_Y, ViewScroll_GetPos($VIEW_SCROLL_AXIS_Y) + $iPixels)
EndFunc

; Bouton Retour d'Android : la touche Retour arrière du jeu. Faux s'il n'y a rien à fermer ni à quitter.
Func EcranAndroid_Back()
    Return ScreenNav_HandleBack()
EndFunc

; « Chez soi » : toucher un chapeau débloqué le met, toucher le chapeau porté l'enlève. Pas de touche C sur un téléphone :
; ceci la presse autant de fois qu'il faut. Vrai si un chapeau débloqué était sous le doigt.
Func EcranAndroid_Hat()
    Local $iSlot = $g_iChezSoiHoveredIconSlot + 1
    If $g_iChezSoiHoveredIconBlock <> $CHEZ_SOI_ICON_BLOCK_HATS Or Not Hats_IsIconUnlocked($iSlot) Then Return False
    Local $sHat = "", $sPlace = ""
    If $iSlot <= UBound($g_aHatKeys) Then
        $sHat = $g_aHatKeys[$iSlot - 1]
    Else
        XmasHats_GetSlotDef($iSlot, $sHat, $sPlace)
    EndIf
    If $g_sSelectedHat == $sHat Then $sHat = ""
    For $i = 0 To UBound(Hats_GetUnlockedKeys())
        If $g_sSelectedHat == $sHat Then ExitLoop
        Hats_OnCycleKey()
    Next
    Return True
EndFunc

; Les deux textes du jeu qui parlent de la touche C.
Func EcranAndroid_Texts()
    Switch L10n_Locale()
        Case "en"
            $g_mL10nUi["Tuto_Hat2"] = "**You can switch hats by tapping one on the Home page**."
            $g_mL10nUi["ChezSoi_HatWearHint"] = "Tap it to put it on or take it off."
        Case "es"
            $g_mL10nUi["Tuto_Hat2"] = "Puedes cambiar de sombrero tocando uno en la página Mi casa."
            $g_mL10nUi["ChezSoi_HatWearHint"] = "Tócalo para ponértelo o quitártelo."
        Case Else
            $g_mL10nUi["Tuto_Hat2"] = "**Vous pouvez en changer en touchant un chapeau dans la page Chez soi**."
            $g_mL10nUi["ChezSoi_HatWearHint"] = "Touchez-le pour le porter ou l'enlever."
    EndSwitch
EndFunc

; Les lignes de la fenêtre « Aide » sans celle du signalement de bug, la dernière de chaque colonne.
Func EcranAndroid_NoBugRow($aRows)
    Local $iLast = UBound($aRows) - 1
    Switch $aRows[$iLast][$CTRL_HELP_ROW_KEY]
        Case "ControlsHelp_KeyBug", "ControlsHelp_PadSelect"
            ReDim $aRows[$iLast][2]
    EndSwitch
    Return $aRows
EndFunc
