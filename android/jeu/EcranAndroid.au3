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
; Classement, Forums, Musique, Sons, Aide, puis ce que la manette a sélectionné.
Func EcranAndroid_Zones()
    Local $aZones[2 + 4 * ($ECRAN_ZONES + 1)]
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
    If PadFocus_IsActive() And $g_iPadFocusIndex >= 0 And $g_iPadFocusIndex < $g_iPadTargetCount Then
        __EcranAndroid_Set($aZones, $ECRAN_ZONES, $g_aPadTargets[$g_iPadFocusIndex][$PAD_TGT_X], $g_aPadTargets[$g_iPadFocusIndex][$PAD_TGT_Y], _
                $g_aPadTargets[$g_iPadFocusIndex][$PAD_TGT_W], $g_aPadTargets[$g_iPadFocusIndex][$PAD_TGT_H])
    EndIf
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

; Molette d'une souris branchée au téléphone : vers le haut si $iNotches est positif ; de côté avec la touche Maj.
Func EcranAndroid_Wheel($iNotches)
    Local $bUp = ($iNotches > 0)
    For $i = 1 To Abs($iNotches)
        If Input_IsKeyDown(0x10) Then
            ViewScroll_HandleWheelX($bUp ? 120 : -120)
        Else
            Input_DispatchWheel($bUp ? 120 : -120)
        EndIf
    Next
EndFunc

; Économie d'énergie, depuis le menu de l'application : la touche Q du jeu. Les écrans où cette touche ne fait rien, parce
; que James n'y est pas pour l'annoncer, changent aussi de qualité.
Func EcranAndroid_Quality($bLow)
    If Quality_IsLow() = $bLow Then Return
    If Not Quality_IsScreenBlocked() Then Return Quality_Toggle()
    Quality_Set($bLow)
    Quality_Persist()
EndFunc

; Les textes du jeu qui parlent de la touche C et du signalement de bug, et ceux de l'aide tactile.
Func EcranAndroid_Texts()
    Switch L10n_Locale()
        Case "en"
            $g_mL10nUi["Tuto_Hat2"] = "**You can switch hats by tapping one on the Home page**."
            $g_mL10nUi["ChezSoi_HatWearHint"] = "Tap it to put it on or take it off."
            $g_mL10nUi["ControlsHelp_KeyQuality"] = "Power saving, low quality"
            $g_mL10nUi["ControlsHelp_PadSelect"] = "Menu: quality, saved game"
            __EcranAndroid_HelpTexts("Touch", "Tap|Keep your finger down|Tap a pupil's name|Tap a hat|Swipe|Two fingers|Android's Back|Menu|Écran complet", _
                    "Select, confirm|Tooltip, pupil details, cancel the action|Pupil details|At Home: put it on or take it off|Scroll a page" & _
                    "|Zoom in, in full screen|Back, close the window. Twice to leave|Power saving, saved game, report a problem" & _
                    "|Show the whole page, or enlarge the game")
        Case "es"
            $g_mL10nUi["Tuto_Hat2"] = "Puedes cambiar de sombrero tocando uno en la página Mi casa."
            $g_mL10nUi["ChezSoi_HatWearHint"] = "Tócalo para ponértelo o quitártelo."
            $g_mL10nUi["ControlsHelp_KeyQuality"] = "Ahorro de energía, calidad reducida"
            $g_mL10nUi["ControlsHelp_PadSelect"] = "Menú: calidad, partida guardada"
            __EcranAndroid_HelpTexts("Táctil", "Tocar|Mantener el dedo|Tocar un nombre|Tocar un sombrero|Deslizar|Dos dedos|Atrás de Android|Menu|Écran complet", _
                    "Seleccionar, confirmar|Información, detalle, cancelar la acción|Detalle de un alumno|En Mi casa: ponérselo o quitárselo|Desplazar una página" & _
                    "|Ampliar, en pantalla completa|Volver, cerrar la ventana. Dos veces para salir|Ahorro de energía, partida guardada, informe" & _
                    "|Ver toda la página, o ampliar el juego")
        Case Else
            $g_mL10nUi["Tuto_Hat2"] = "**Vous pouvez en changer en touchant un chapeau dans la page Chez soi**."
            $g_mL10nUi["ChezSoi_HatWearHint"] = "Touchez-le pour le porter ou l'enlever."
            $g_mL10nUi["ControlsHelp_KeyQuality"] = "Économie d'énergie, qualité réduite"
            $g_mL10nUi["ControlsHelp_PadSelect"] = "Menu : qualité, sauvegarde"
            __EcranAndroid_HelpTexts("Tactile", "Toucher|Garder le doigt posé|Toucher un nom d'élève|Toucher un chapeau|Glisser|Deux doigts|Retour d'Android|Menu|Écran complet", _
                    "Sélectionner, valider|Infobulle, détail d'un élève, annuler l'action|Ouvrir sa fiche|Dans Chez soi : le porter ou l'enlever|Faire défiler une page" & _
                    "|Grossir l'image, en écran complet|Retour, fermer la fenêtre. Deux fois pour quitter|Économie d'énergie, sauvegarde, rapport" & _
                    "|Voir toute la page, ou agrandir le jeu")
    EndSwitch
EndFunc

; --- Fenêtre « Aide » ---------------------------------------------------------
; Celle du jeu montre le clavier et la manette côte à côte. Ici, trois pages : tactile, manette, clavier et souris.

Global Enum $ECRAN_HELP_TOUCH = 0, $ECRAN_HELP_PAD, $ECRAN_HELP_KEYS, $ECRAN_HELP_PAGES
; Onglets, à la place des titres des colonnes. Le doigt a droit à toute la bande au-dessus des lignes.
Global Const $ECRAN_HELP_TAB_Y = 8
Global Const $ECRAN_HELP_TAB_H = 24
Global Const $ECRAN_HELP_TAB_GAP = 8
; Écart entre le geste et ce qu'il fait.
Global Const $ECRAN_HELP_GESTURE_GAP = 24
Global $g_iEcranHelpPage = $ECRAN_HELP_TOUCH
Global $g_iEcranHelpRows = 0

Func __EcranAndroid_HelpTexts($sTitle, $sGestures, $sActions)
    Local $aGestures = StringSplit($sGestures, "|", 2), $aActions = StringSplit($sActions, "|", 2)
    $g_mL10nUi["EcranAide_Titre"] = $sTitle
    $g_iEcranHelpRows = UBound($aGestures)
    For $i = 0 To $g_iEcranHelpRows - 1
        $g_mL10nUi["EcranAide_Geste" & $i] = $aGestures[$i]
        $g_mL10nUi["EcranAide_Action" & $i] = $aActions[$i]
    Next
EndFunc

; L'aide s'ouvre sur ce que le joueur a en main.
Func EcranAndroid_HelpOpen()
    $g_iEcranHelpPage = (PadFocus_IsActive() ? $ECRAN_HELP_PAD : $ECRAN_HELP_TOUCH)
EndFunc

Func EcranAndroid_HelpSetPage($iPage)
    $g_iEcranHelpPage = $iPage
    Sound_PlayUiBip()
EndFunc

; L2 / R2, qui changent déjà d'onglet dans les autres écrans.
Func EcranAndroid_HelpStep($iDelta)
    EcranAndroid_HelpSetPage(GamepadRules_CyclePage($g_iEcranHelpPage, $ECRAN_HELP_PAGES, $iDelta))
EndFunc

; Onglet sous ce point de la zone de jeu, -1 si aucun.
Func EcranAndroid_HelpTabAt($iX, $iY)
    Local $iPanelX, $iPanelY, $iPanelW, $iPanelH, $aReplay[4], $aClose[4]
    If Not ControlsHelp_IsOpen() Then Return -1
    If Not ControlsHelp_ComputeLayout($g_tEngine[$ENGINE_LOGICAL_GFX], $iPanelX, $iPanelY, $iPanelW, $iPanelH, $aReplay, $aClose) Then Return -1
    $iX -= $iPanelX
    $iY -= $iPanelY
    If $iX < 0 Or $iX >= $iPanelW Or $iY < 0 Or $iY >= $CTRL_HELP_PAD + $CTRL_HELP_TITLE_H + $CTRL_HELP_TITLE_ROWS_GAP Then Return -1
    Return Int($iX * $ECRAN_HELP_PAGES / $iPanelW)
EndFunc

; Les onglets, pour la manette.
Func EcranAndroid_HelpTargets()
    Local $iPanelX, $iPanelY, $iPanelW, $iPanelH, $aReplay[4], $aClose[4], $aTab[4]
    If Not ControlsHelp_ComputeLayout($g_tEngine[$ENGINE_LOGICAL_GFX], $iPanelX, $iPanelY, $iPanelW, $iPanelH, $aReplay, $aClose) Then Return
    For $i = 0 To $ECRAN_HELP_PAGES - 1
        __EcranAndroid_HelpTab($i, $iPanelW, $aTab)
        PadTargets_AddGame("controlshelp.tab." & $i, $iPanelX + $aTab[0], $iPanelY + $aTab[1], $aTab[2], $aTab[3])
    Next
EndFunc

; Place d'un onglet dans le panneau.
Func __EcranAndroid_HelpTab($iPage, $iPanelW, ByRef $aTab)
    $aTab[2] = Int(($iPanelW - 2 * $CTRL_HELP_PAD - ($ECRAN_HELP_PAGES - 1) * $ECRAN_HELP_TAB_GAP) / $ECRAN_HELP_PAGES)
    $aTab[0] = $CTRL_HELP_PAD + $iPage * ($aTab[2] + $ECRAN_HELP_TAB_GAP)
    $aTab[1] = $ECRAN_HELP_TAB_Y
    $aTab[3] = $ECRAN_HELP_TAB_H
EndFunc

; Remplace ControlsHelp_GetPanelBitmap : la page choisie, sur toute la largeur du panneau.
Func EcranAndroid_HelpPanel($iPanelW, $iPanelH)
    Local $sKey = L10n_Locale() & "|" & $g_iControlsHelpPadStyle & "|" & $iPanelW & "x" & $iPanelH & "|" & $g_iEcranHelpPage
    If $g_hControlsHelpPanelBitmap <> 0 And $g_sControlsHelpPanelKey = $sKey Then Return $g_hControlsHelpPanelBitmap
    ControlsHelp_DisposePanel()

    Local $hG = 0
    Local $hBitmap = Render_CreateOffscreenBitmap($iPanelW, $iPanelH, $hG)
    If $hBitmap = 0 Then Return 0
    Render_RegisterDisposer("ControlsHelp_DisposeCache")
    _GDIPlus_GraphicsSetInterpolationMode($hG, 7)
    _GDIPlus_GraphicsFillRect($hG, 0, 0, $iPanelW, $iPanelH, Render_GetSolidBrush($COLOR_MESSAGE_OVERLAY_PANEL))

    Local $aTitles[$ECRAN_HELP_PAGES] = ["EcranAide_Titre", "ControlsHelp_PadTitle", "ControlsHelp_KeyboardTitle"], $aTab[4]
    For $i = 0 To $ECRAN_HELP_PAGES - 1
        __EcranAndroid_HelpTab($i, $iPanelW, $aTab)
        ControlsHelp_DrawButton($hG, L10n_Get($aTitles[$i]), $aTab, $i = $g_iEcranHelpPage)
    Next

    Switch $g_iEcranHelpPage
        Case $ECRAN_HELP_PAD
            __EcranAndroid_HelpIcons($hG, ControlsHelpRules_GetPadRows($g_iControlsHelpPadStyle), $iPanelW)
        Case $ECRAN_HELP_KEYS
            __EcranAndroid_HelpIcons($hG, ControlsHelpRules_GetKeyboardRows(), $iPanelW)
        Case Else
            __EcranAndroid_HelpGestures($hG, $iPanelW)
    EndSwitch

    _GDIPlus_GraphicsDispose($hG)
    $g_hControlsHelpPanelBitmap = $hBitmap
    $g_sControlsHelpPanelKey = $sKey
    Return $hBitmap
EndFunc

; Une des deux colonnes du jeu, au milieu du panneau et sans son titre.
Func __EcranAndroid_HelpIcons($hG, $aRows, $iPanelW)
    Local $iW = ControlsHelp_ColumnNaturalWidth($hG, $aRows), $iRoom = $iPanelW - 2 * $CTRL_HELP_PAD
    If $iW > $iRoom Then $iW = $iRoom
    ControlsHelp_DrawColumn($hG, "", $aRows, Int(($iPanelW - $iW) / 2), $CTRL_HELP_PAD, $iW)
EndFunc

; Les gestes en jaune, et ce qu'ils font.
Func __EcranAndroid_HelpGestures($hG, $iPanelW)
    Local $hFont = Render_GetBigFontRaw($CTRL_HELP_TEXT_SIZE), $hFmt = Render_GetSharedBigStringFormat()
    If $hFont = 0 Then Return
    Local $iW = 0, $iH = 0, $iLeft = 0, $iRight = 0
    For $i = 0 To $g_iEcranHelpRows - 1
        Render_MeasureBigTextWithFont($hG, $hFont, $hFmt, L10n_Get("EcranAide_Geste" & $i), $iW, $iH)
        If $iW > $iLeft Then $iLeft = $iW
        Render_MeasureBigTextWithFont($hG, $hFont, $hFmt, L10n_Get("EcranAide_Action" & $i), $iW, $iH)
        If $iW > $iRight Then $iRight = $iW
    Next
    Local $iX = Int(($iPanelW - $iLeft - $ECRAN_HELP_GESTURE_GAP - $iRight) / 2)
    If $iX < $CTRL_HELP_PAD Then $iX = $CTRL_HELP_PAD
    Local $iTextX = $iX + $iLeft + $ECRAN_HELP_GESTURE_GAP
    Local $iY = $CTRL_HELP_PAD + $CTRL_HELP_TITLE_H + $CTRL_HELP_TITLE_ROWS_GAP
    For $i = 0 To $g_iEcranHelpRows - 1
        Local $sGesture = L10n_Get("EcranAide_Geste" & $i)
        Render_MeasureBigTextWithFont($hG, $hFont, $hFmt, $sGesture, $iW, $iH)
        Local $tLayout = _GDIPlus_RectFCreate($iX, $iY + Int(($CTRL_HELP_ROW_H - $iH) / 2), $iLeft + 8, $iH + 4)
        _GDIPlus_GraphicsDrawStringEx($hG, $sGesture, $hFont, $tLayout, $hFmt, Render_GetSolidBrush($COLOR_BRAND_YELLOW))
        ControlsHelp_DrawRowText($hG, L10n_Get("EcranAide_Action" & $i), $iTextX, $iY, $iPanelW - $CTRL_HELP_PAD - $iTextX)
        $iY += $CTRL_HELP_ROW_H
    Next
EndFunc

; Les lignes du clavier sans celle du signalement de bug (F12), la dernière.
Func EcranAndroid_NoBugRow($aRows)
    Local $iLast = UBound($aRows) - 1
    If $aRows[$iLast][$CTRL_HELP_ROW_KEY] = "ControlsHelp_KeyBug" Then ReDim $aRows[$iLast][2]
    Return $aRows
EndFunc
