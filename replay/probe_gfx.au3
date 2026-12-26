; Dessins elementaires GDI+ : la meme source tourne sous Windows et en Java, les
; images sont comparees une a une (replay/compare.py).
#include <GDIPlus.au3>
#include <WinAPI.au3>
#include <WinAPIGdi.au3>

Global $g_sOut = @ScriptDir & "\out_gfx"
Global $g_hBmp = 0, $g_hG = 0
Global $g_ahFam[4]
Global $g_hFmtTypo = 0
Global $g_hSrc = 0

DirCreate($g_sOut)
FileDelete($g_sOut & "\mesures.txt")
FileDelete($g_sOut & "\largeurs.txt")
_GDIPlus_Startup()
Main()
If Not FileExists("/system") And FileExists("C:\Windows\Fonts\arial.ttf") Then
    FontMetrics()
    CharPlaces(True)
Else
    CharPlaces(False)
EndIf
_GDIPlus_Shutdown()

Func Begin($iW, $iH, $iColor = 0xFFFFFFFF)
    $g_hBmp = _GDIPlus_BitmapCreateFromScan0($iW, $iH, $GDIP_PXF32ARGB)
    $g_hG = _GDIPlus_ImageGetGraphicsContext($g_hBmp)
    _GDIPlus_GraphicsClear($g_hG, $iColor)
EndFunc

Func Finish($sName)
    _GDIPlus_GraphicsDispose($g_hG)
    _GDIPlus_ImageSaveToFile($g_hBmp, $g_sOut & "\" & $sName & ".png")
    _GDIPlus_BitmapDispose($g_hBmp)
EndFunc

Func Modes($iInterp, $iOffset, $iSmooth, $iText = 1)
    _GDIPlus_GraphicsSetInterpolationMode($g_hG, $iInterp)
    _GDIPlus_GraphicsSetPixelOffsetMode($g_hG, $iOffset)
    _GDIPlus_GraphicsSetSmoothingMode($g_hG, $iSmooth)
    _GDIPlus_GraphicsSetTextRenderingHint($g_hG, $iText)
EndFunc

Func Private($sFile, $sName)
    Local $hCol = _GDIPlus_FontPrivateCreateCollection()
    _GDIPlus_FontPrivateAddFont($hCol, @ScriptDir & "\..\upstream\assets\fonts\" & $sFile)
    Return _GDIPlus_FontFamilyCreateFromCollection($sName, $hCol)
EndFunc

Func Main()
    $g_ahFam[0] = _GDIPlus_FontFamilyCreate("Arial")
    $g_ahFam[1] = Private("1893_small.ttf", "small")
    $g_ahFam[2] = Private("1894_big.ttf", "big")
    $g_ahFam[3] = Private("537_DS-Digital.ttf", "DS-Digital")
    Local $aGen = DllCall($__g_hGDIPDll, "int", "GdipStringFormatGetGenericTypographic", "handle*", 0)
    Local $aClone = DllCall($__g_hGDIPDll, "int", "GdipCloneStringFormat", "handle", $aGen[1], "handle*", 0)
    $g_hFmtTypo = $aClone[2]
    MakeSource()
    Texts()
    Wraps()
    Aligns()
    Widths()
    Shapes()
    Images()
    Colors()
    Clips()
    Gdi()
    Blurs()
    Blends()
EndFunc

; Image de 8 x 8 : un pixel de couleur different par case, moitie droite translucide.
Func MakeSource()
    $g_hSrc = _GDIPlus_BitmapCreateFromScan0(8, 8, $GDIP_PXF32ARGB)
    Local $hG = _GDIPlus_ImageGetGraphicsContext($g_hSrc)
    _GDIPlus_GraphicsSetPixelOffsetMode($hG, 2)
    _GDIPlus_GraphicsSetCompositingMode($hG, 1)
    For $y = 0 To 7
        For $x = 0 To 7
            Local $iA = ($x < 5 ? 255 : 40 * ($x - 4))
            Local $hB = _GDIPlus_BrushCreateSolid($iA * 0x1000000 + ($x * 36) * 0x10000 + ($y * 36) * 0x100 + (Mod($x + $y, 2) * 255))
            _GDIPlus_GraphicsFillRect($hG, $x, $y, 1, 1, $hB)
            _GDIPlus_BrushDispose($hB)
        Next
    Next
    _GDIPlus_GraphicsDispose($hG)
EndFunc

Func Texts()
    Local $aText[4] = ["Choisir cette mission", "Sixième W : 12/20 (reste 4 cours)", "Self-control 30 / 30", "AVATAR fil l'été ?!"]
    Local $aSize[7] = [6, 7, 8, 9, 10, 12, 18]
    Local $hBrush = _GDIPlus_BrushCreateSolid(0xFF000000)
    For $f = 0 To 3
        For $iStyle = 0 To ($f = 0 ? 1 : 0)
            For $iHint = 1 To 4
                If $iHint = 2 Then ContinueLoop
                Begin(420, 7 * 40)
                Modes(5, 2, 0, $iHint)
                For $s = 0 To 6
                    Local $hFont = _GDIPlus_FontCreate($g_ahFam[$f], $aSize[$s], $iStyle, ($iHint = 4 ? 2 : 3))
                    Local $hFmt = _GDIPlus_StringFormatCreate()
                    Local $sText = $aText[Mod($s, 4)]
                    Local $tLay = _GDIPlus_RectFCreate(4, $s * 40 + 2, 1000, 100)
                    _GDIPlus_GraphicsDrawStringEx($g_hG, $sText, $hFont, $tLay, $hFmt, $hBrush)
                    Local $aM = _GDIPlus_GraphicsMeasureString($g_hG, $sText, $hFont, $tLay, $hFmt)
                    Local $aT = _GDIPlus_GraphicsMeasureString($g_hG, $sText, $hFont, $tLay, $g_hFmtTypo)
                    FileWriteLine($g_sOut & "\mesures.txt", $f & " " & $iStyle & " " & $iHint & " " & $aSize[$s] & " " & _
                            StringFormat("%.3f %.3f %.3f %.3f %d %d", DllStructGetData($aM[0], "Width"), DllStructGetData($aM[0], "Height"), _
                            DllStructGetData($aT[0], "Width"), DllStructGetData($aT[0], "Height"), $aM[1], $aM[2]))
                    _GDIPlus_StringFormatDispose($hFmt)
                    _GDIPlus_FontDispose($hFont)
                Next
                Finish("texte_" & $f & "_" & $iStyle & "_" & $iHint)
            Next
        Next
    Next
    _GDIPlus_BrushDispose($hBrush)
EndFunc

; Largeurs avec toutes leurs decimales : le jeu les tronque ou les arrondit.
Func Widths()
    Local $aText[12] = [" ", "...", "tandis", "que", "la", "l'infiniment", "Ag", "12", "Objectif bonus : ", "a b", "e", "W"]
    Local $aSize[7] = [6, 7, 9, 10, 12, 18, 24]
    Begin(8, 8)
    Modes(5, 2, 0, 1)
    For $f = 0 To 2
        For $s = 0 To 6
            Local $hFont = _GDIPlus_FontCreate($g_ahFam[$f], $aSize[$s], 0)
            Local $hFmt = _GDIPlus_StringFormatCreate()
            For $i = 0 To 11
                Local $tLay = _GDIPlus_RectFCreate(0, 0, 4000, 4000)
                Local $aM = _GDIPlus_GraphicsMeasureString($g_hG, $aText[$i], $hFont, $tLay, $g_hFmtTypo)
                Local $aD = _GDIPlus_GraphicsMeasureString($g_hG, $aText[$i], $hFont, $tLay, $hFmt)
                FileWriteLine($g_sOut & "\largeurs.txt", $f & " " & $aSize[$s] & " " & $i & " " & StringFormat("%.9g %.9g %.9g %.9g", DllStructGetData($aM[0], "Width"), _
                        DllStructGetData($aM[0], "Height"), DllStructGetData($aD[0], "Width"), DllStructGetData($aD[0], "Height")))
            Next
            _GDIPlus_StringFormatDispose($hFmt)
            _GDIPlus_FontDispose($hFont)
        Next
    Next
    Finish("largeurs")
EndFunc

; Placement au quart de pixel : 8 decalages par rangee, une rangee par taille, une image par alignement.
Func Aligns()
    Local $aSize[6] = [6, 8, 9, 12, 18, 24]
    Local $hBrush = _GDIPlus_BrushCreateSolid(0xFF000000)
    For $f = 0 To 1
        For $iAlign = 0 To 2
            For $iVert = 0 To 2
                Begin(8 * 100, 6 * 80)
                Modes(5, 2, 0, 1)
                For $s = 0 To 5
                    Local $hFont = _GDIPlus_FontCreate($g_ahFam[$f], $aSize[$s], 0)
                    Local $hFmt = _GDIPlus_StringFormatCreate()
                    _GDIPlus_StringFormatSetAlign($hFmt, $iAlign)
                    _GDIPlus_StringFormatSetLineAlign($hFmt, $iVert)
                    For $i = 0 To 7
                        Local $tLay = _GDIPlus_RectFCreate($i * 100 + 4 + $i / 8, $s * 80 + 4 + $i / 8, 90, 72)
                        _GDIPlus_GraphicsDrawStringEx($g_hG, "IiL" & ($iVert = 1 ? @CRLF & "Li" : ""), $hFont, $tLay, $hFmt, $hBrush)
                    Next
                    _GDIPlus_StringFormatDispose($hFmt)
                    _GDIPlus_FontDispose($hFont)
                Next
                Finish("cale_" & $f & "_" & $iAlign & "_" & $iVert)
            Next
        Next
    Next
    _GDIPlus_BrushDispose($hBrush)
EndFunc

Func Wraps()
    Local $sText = "Dans Teacher Story, votre objectif est de vaincre la bêtise de vos élèves pour faire progresser leur NOTE." & @CRLF & "Deuxième ligne."
    Local $hBrush = _GDIPlus_BrushCreateSolid(0xFF000000)
    For $f = 0 To 2
        Begin(640, 160)
        Modes(5, 2, 0, 1)
        For $i = 0 To 3
            Local $hFont = _GDIPlus_FontCreate($g_ahFam[$f], ($f = 0 ? 8 : 6), 0)
            Local $hFmt = _GDIPlus_StringFormatCreate()
            _GDIPlus_StringFormatSetAlign($hFmt, Mod($i, 3))
            If $i = 3 Then _GDIPlus_StringFormatSetLineAlign($hFmt, 1)
            Local $tLay = _GDIPlus_RectFCreate($i * 160 + 2, 2, 150, 150)
            _GDIPlus_GraphicsDrawStringEx($g_hG, $sText, $hFont, $tLay, $hFmt, $hBrush)
            Local $aM = _GDIPlus_GraphicsMeasureString($g_hG, $sText, $hFont, $tLay, $hFmt)
            FileWriteLine($g_sOut & "\mesures.txt", "retour " & $f & " " & $i & " " & StringFormat("%.3f %.3f %.3f %.3f %d %d", DllStructGetData($aM[0], "X"), DllStructGetData($aM[0], "Y"), _
                    DllStructGetData($aM[0], "Width"), DllStructGetData($aM[0], "Height"), $aM[1], $aM[2]))
        Next
        Finish("retour_" & $f)
    Next
EndFunc

Func Shapes()
    Local $hB = _GDIPlus_BrushCreateSolid(0xFF2040C0), $hT = _GDIPlus_BrushCreateSolid(0x80C02020)
    Local $hP = _GDIPlus_PenCreate(0xFF000000, 1), $hP3 = _GDIPlus_PenCreate(0xFF207020, 3), $hIn = _GDIPlus_PenCreate(0xFF000000, 1)
    _GDIPlus_PenSetAlignment($hIn, 1)
    Local $aPoly[5][2] = [[4, 0], [5, 65], [35, 70], [30, 95], [8, 88]]
    For $iOff = 0 To 2 Step 2
        For $iSm = 0 To 4 Step 2
            Begin(400, 100)
            Modes(5, $iOff, $iSm)
            _GDIPlus_GraphicsFillRect($g_hG, 5, 5, 20, 10, $hB)
            _GDIPlus_GraphicsFillRect($g_hG, 5.5, 20.5, 20, 10, $hB)
            _GDIPlus_GraphicsFillRect($g_hG, 5.3, 40.7, 20.4, 10.4, $hT)
            _GDIPlus_GraphicsFillEllipse($g_hG, 40, 5, 30, 20, $hB)
            _GDIPlus_GraphicsFillEllipse($g_hG, 40, 30, 7, 7, $hB)
            _GDIPlus_GraphicsFillEllipse($g_hG, 52, 30, 12, 12, $hT)
            _GDIPlus_GraphicsDrawRect($g_hG, 80, 5, 20, 10, $hP)
            _GDIPlus_GraphicsDrawRect($g_hG, 80, 25, 20, 10, $hP3)
            _GDIPlus_GraphicsDrawRect($g_hG, 80, 45, 20, 10, $hIn)
            _GDIPlus_GraphicsDrawEllipse($g_hG, 110, 5, 30, 20, $hP)
            _GDIPlus_GraphicsDrawEllipse($g_hG, 110, 35, 30, 20, $hP3)
            _GDIPlus_GraphicsDrawLine($g_hG, 150, 5, 180, 5, $hP)
            _GDIPlus_GraphicsDrawLine($g_hG, 150, 10, 180, 25, $hP)
            _GDIPlus_GraphicsDrawLine($g_hG, 150, 30, 150, 50, $hP)
            _GDIPlus_GraphicsDrawLine($g_hG, 160, 30, 180, 50, $hP3)
            _GDIPlus_GraphicsFillPolygon($g_hG, $aPoly, $hB)
            _GDIPlus_GraphicsDrawPolygon($g_hG, $aPoly, $hP)
            For $i = 0 To 2
                Local $hPath = _GDIPlus_PathCreate()
                Local $x = 200 + $i * 60, $d = 6 + 4 * $i
                _GDIPlus_PathAddArc($hPath, $x, 5, $d, $d, 180, 90)
                _GDIPlus_PathAddArc($hPath, $x + 50 - $d, 5, $d, $d, 270, 90)
                _GDIPlus_PathAddArc($hPath, $x + 50 - $d, 35 - $d, $d, $d, 0, 90)
                _GDIPlus_PathAddArc($hPath, $x, 35 - $d, $d, $d, 90, 90)
                _GDIPlus_PathCloseFigure($hPath)
                _GDIPlus_GraphicsFillPath($g_hG, $hPath, $hT)
                If $i > 0 Then _GDIPlus_GraphicsDrawPath($g_hG, $hPath, ($i = 1 ? $hP : $hIn))
                _GDIPlus_PathDispose($hPath)
            Next
            Local $hL = _GDIPlus_LineBrushCreate(0, 50, 0, 90, 0xFFFF0000, 0x400000FF, 1)
            _GDIPlus_GraphicsFillRect($g_hG, 200, 50, 40, 45, $hL)
            Local $hE = _GDIPlus_PathCreate()
            _GDIPlus_PathAddEllipse($hE, 260, 50, 60, 40)
            Local $hR = _GDIPlus_PathBrushCreateFromPath($hE)
            _GDIPlus_PathBrushSetCenterColor($hR, 0xFFFF8000)
            _GDIPlus_PathBrushSetSurroundColor($hR, 0x00FFFFFF)
            _GDIPlus_PathBrushSetFocusScales($hR, 0.3, 0.3)
            _GDIPlus_GraphicsFillPath($g_hG, $hE, $hR)
            Local $hX = _GDIPlus_TextureCreate($g_hSrc)
            _GDIPlus_GraphicsFillRect($g_hG, 330, 50, 30, 30, $hX)
            Finish("formes_" & $iOff & "_" & $iSm)
        Next
    Next
EndFunc

Func Images()
    Local $aInterp[4] = [0, 3, 5, 7]
    For $i = 0 To 3
        For $iOff = 0 To 2 Step 2
            Begin(300, 100, 0xFFE0E0E0)
            Modes($aInterp[$i], $iOff, 0)
            _GDIPlus_GraphicsDrawImage($g_hG, $g_hSrc, 2, 2)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 20, 2, 16, 16)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 40, 2, 20, 13)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 65, 2, 4, 4)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 75, 2, 5, 3)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 90.5, 2.5, 8, 8)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 105.3, 2.7, 24.4, 24.4)
            _GDIPlus_GraphicsDrawImageRectRect($g_hG, $g_hSrc, 2, 2, 4, 4, 140, 2, 24, 24)
            _GDIPlus_GraphicsDrawImageRectRect($g_hG, $g_hSrc, 1.5, 1.5, 4, 4, 170, 2, 24, 24)
            _GDIPlus_GraphicsDrawImageRectRect($g_hG, $g_hSrc, -2, -2, 12, 12, 200, 2, 24, 24)
            _GDIPlus_GraphicsDrawImageRectRect($g_hG, $g_hSrc, 0, 0, 8, 8, 260, 2, -24, 24)
            _GDIPlus_GraphicsTranslateTransform($g_hG, 40, 40)
            _GDIPlus_GraphicsScaleTransform($g_hG, -1, 1)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 0, 0, 24, 24)
            _GDIPlus_GraphicsResetTransform($g_hG)
            _GDIPlus_GraphicsTranslateTransform($g_hG, 90, 50)
            _GDIPlus_GraphicsRotateTransform($g_hG, 30)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 0, 0, 24, 24)
            _GDIPlus_GraphicsResetTransform($g_hG)
            _GDIPlus_GraphicsSetCompositingMode($g_hG, 1)
            _GDIPlus_GraphicsDrawImageRect($g_hG, $g_hSrc, 140, 40, 24, 24)
            Finish("image_" & $aInterp[$i] & "_" & $iOff)
        Next
    Next
EndFunc

Func Colors()
    Begin(300, 60, 0xFFE0E0E0)
    Modes(5, 2, 0)
    For $i = 0 To 4
        Local $tM = _GDIPlus_ColorMatrixCreate()
        Switch $i
            Case 0
                DllStructSetData($tM, "m", 0.5, 19)
            Case 1
                $tM = _GDIPlus_ColorMatrixCreateScale(0.3, 1.2, 0.8, 0.7)
            Case 2
                DllStructSetData($tM, "m", 0.4, 21)
                DllStructSetData($tM, "m", -0.2, 22)
            Case 3
                For $k = 1 To 3
                    DllStructSetData($tM, "m", 0, ($k - 1) * 5 + $k)
                    DllStructSetData($tM, "m", 1, 20 + $k)
                Next
            Case 4
                For $k = 1 To 3
                    DllStructSetData($tM, "m", 0.299, $k)
                    DllStructSetData($tM, "m", 0.587, 5 + $k)
                    DllStructSetData($tM, "m", 0.114, 10 + $k)
                Next
        EndSwitch
        Local $hA = _GDIPlus_ImageAttributesCreate()
        _GDIPlus_ImageAttributesSetColorMatrix($hA, 0, True, $tM)
        _GDIPlus_GraphicsDrawImageRectRect($g_hG, $g_hSrc, 0, 0, 8, 8, 5 + 50 * $i, 5, 40, 40, $hA)
    Next
    Finish("couleurs")
    Local $aR[4] = [1, 3, 6, 12]
    For $i = 0 To 3
        Begin(80, 80, 0)
        Local $hB = _GDIPlus_BrushCreateSolid(0xFF30C060), $hT = _GDIPlus_BrushCreateSolid(0x80FF0000)
        _GDIPlus_GraphicsFillRect($g_hG, 25, 25, 25, 25, $hB)
        _GDIPlus_GraphicsFillRect($g_hG, 60, 0, 20, 30, $hT)
        Local $hE = _GDIPlus_EffectCreateBlur($aR[$i], False)
        _GDIPlus_BitmapApplyEffectEx($g_hBmp, $hE)
        Finish("flou_" & $aR[$i])
    Next
EndFunc

Func Clips()
    Local $hB = _GDIPlus_BrushCreateSolid(0xFF2040C0)
    For $iOff = 0 To 2 Step 2
        Begin(200, 50)
        Modes(5, $iOff, 0)
        _GDIPlus_GraphicsSetClipRect($g_hG, 5, 5, 20, 20)
        _GDIPlus_GraphicsFillRect($g_hG, 0, 0, 200, 50, $hB)
        _GDIPlus_GraphicsSetClipRect($g_hG, 35.5, 5.5, 20, 20)
        _GDIPlus_GraphicsFillRect($g_hG, 0, 0, 200, 50, $hB)
        _GDIPlus_GraphicsResetClip($g_hG)
        _GDIPlus_GraphicsSetClipRect($g_hG, 75, 5, 20, 20, 4)
        _GDIPlus_GraphicsFillRect($g_hG, 65, 0, 40, 50, $hB)
        Local $hE = _GDIPlus_PathCreate()
        _GDIPlus_PathAddEllipse($hE, 110, 5, 40, 40)
        _GDIPlus_GraphicsSetClipPath($g_hG, $hE)
        _GDIPlus_GraphicsFillRect($g_hG, 0, 0, 200, 50, $hB)
        Finish("decoupe_" & $iOff)
    Next
EndFunc

; Flous aux rayons du jeu, sur un bord franc loin des limites de l'image.
Func Blurs()
    Local $aR[6] = [4.8, 8, 19.2, 25, 38.4, 60]
    For $i = 0 To 5
        Begin(300, 60, 0)
        Local $hB = _GDIPlus_BrushCreateSolid(0xFF000000)
        _GDIPlus_GraphicsFillRect($g_hG, 150, 0, 150, 60, $hB)
        Local $hE = _GDIPlus_EffectCreateBlur($aR[$i], False)
        _GDIPlus_BitmapApplyEffectEx($g_hBmp, $hE)
        Finish("bord_" & $i)
    Next
    ; Un coin plein, pour lire l'etalement dans les deux sens selon le rayon et la taille de l'image.
    Local $aCoin[12] = [2, 5, 8, 12, 19, 19.2, 19.5, 19.9, 20, 25, 38.4, 60]
    For $i = 0 To 11
        For $j = 0 To 1
            Begin($j ? 400 : 200, $j ? 300 : 200, 0)
            $hB = _GDIPlus_BrushCreateSolid(0xFF000000)
            _GDIPlus_GraphicsFillRect($g_hG, 100, 100, 300, 200, $hB)
            $hE = _GDIPlus_EffectCreateBlur($aCoin[$i], False)
            _GDIPlus_BitmapApplyEffectEx($g_hBmp, $hE)
            Finish("coin_" & $j & "_" & $aCoin[$i])
        Next
    Next
EndFunc

; Melanges : fond opaque de gris x, dessus une couleur d'alpha y. 0 et 1 : pinceau ; 2 et 3 : image ARGB ; 4 et 5 : image PARGB.
Func Blends()
    Local $aRgb[3] = [0x000000, 0xFFFFFF, 0x6496C8]
    For $iDst = 0 To 1
        For $iKind = 0 To 2
            For $c = 0 To 2
                $g_hBmp = _GDIPlus_BitmapCreateFromScan0(256, 256, $iDst ? $GDIP_PXF32PARGB : $GDIP_PXF32ARGB)
                $g_hG = _GDIPlus_ImageGetGraphicsContext($g_hBmp)
                _GDIPlus_GraphicsClear($g_hG, 0xFF000000)
                For $x = 0 To 255
                    Local $hB = _GDIPlus_BrushCreateSolid(0xFF000000 + $x * 0x10101)
                    _GDIPlus_GraphicsFillRect($g_hG, $x, 0, 1, 256, $hB)
                    _GDIPlus_BrushDispose($hB)
                Next
                Local $hTop = $g_hG, $hImg = 0
                If $iKind > 0 Then
                    $hImg = _GDIPlus_BitmapCreateFromScan0(256, 256, $iKind = 2 ? $GDIP_PXF32PARGB : $GDIP_PXF32ARGB)
                    $hTop = _GDIPlus_ImageGetGraphicsContext($hImg)
                    _GDIPlus_GraphicsClear($hTop, 0)
                EndIf
                For $y = 0 To 255
                    $hB = _GDIPlus_BrushCreateSolid($y * 0x1000000 + $aRgb[$c])
                    _GDIPlus_GraphicsFillRect($hTop, 0, $y, 256, 1, $hB)
                    _GDIPlus_BrushDispose($hB)
                Next
                If $hImg <> 0 Then
                    _GDIPlus_GraphicsDispose($hTop)
                    _GDIPlus_GraphicsSetInterpolationMode($g_hG, 5)
                    _GDIPlus_GraphicsDrawImageRect($g_hG, $hImg, 0, 0, 256, 256)
                    _GDIPlus_BitmapDispose($hImg)
                EndIf
                Finish("melange_" & $iDst & "_" & $iKind & "_" & $c)
            Next
        Next
    Next
EndFunc

Func Gdi()
    Local $hDC = _WinAPI_CreateCompatibleDC(0)
    Local $hDib = _WinAPI_CreateDIB(64, 64)
    Local $hOld = _WinAPI_SelectObject($hDC, $hDib)
    Local $hG = _GDIPlus_GraphicsCreateFromHDC($hDC)
    _GDIPlus_GraphicsClear($hG, 0xFF000000)
    _GDIPlus_GraphicsSetInterpolationMode($hG, 5)
    _GDIPlus_GraphicsSetPixelOffsetMode($hG, 2)
    _GDIPlus_GraphicsDrawImageRect($hG, $g_hSrc, 0, 0, 24, 24)
    _GDIPlus_GraphicsDrawImageRect($hG, $g_hSrc, 32, 32, 8, 8)
    _GDIPlus_GraphicsDispose($hG)
    Local $hDC2 = _WinAPI_CreateCompatibleDC(0)
    Local $hDib2 = _WinAPI_CreateDIB(300, 200)
    Local $hOld2 = _WinAPI_SelectObject($hDC2, $hDib2)
    _WinAPI_SetStretchBltMode($hDC2, $STRETCH_HALFTONE)
    _WinAPI_StretchBlt($hDC2, 0, 0, 32, 32, $hDC, 0, 0, 64, 64, $SRCCOPY)
    _WinAPI_StretchBlt($hDC2, 40, 0, 20, 20, $hDC, 0, 0, 64, 64, $SRCCOPY)
    _WinAPI_StretchBlt($hDC2, 70, 0, 100, 100, $hDC, 0, 0, 64, 64, $SRCCOPY)
    _WinAPI_SetStretchBltMode($hDC2, $COLORONCOLOR)
    _WinAPI_StretchBlt($hDC2, 0, 100, 32, 32, $hDC, 0, 0, 64, 64, $SRCCOPY)
    _WinAPI_StretchBlt($hDC2, 40, 100, 20, 20, $hDC, 0, 0, 64, 64, $SRCCOPY)
    _WinAPI_StretchBlt($hDC2, 70, 100, 100, 100, $hDC, 0, 0, 64, 64, $SRCCOPY)
    _WinAPI_BitBlt($hDC2, 200, 0, 64, 64, $hDC, 0, 0, $SRCCOPY)
    _WinAPI_BitBlt($hDC2, 210, 5, 64, 64, $hDC, 0, 0, 0x00EE0086)
    _WinAPI_SelectObject($hDC2, $hOld2)
    $g_hBmp = _GDIPlus_BitmapCreateFromHBITMAP($hDib2)
    _GDIPlus_ImageSaveToFile($g_hBmp, $g_sOut & "\gdi.png")
    _WinAPI_SelectObject($hDC, $hOld)
EndFunc

; Mesures entieres d'Arial (police remplacee sur Android), par taille en pixels : gras, taille, ligne de base
; du texte GDI+, puis marge gauche et chasse de chaque caractere de 32 a 255.
Func FontMetrics()
    Local $sOut = "", $hDC = _WinAPI_CreateCompatibleDC(0)
    Local $hFam = _GDIPlus_FontFamilyCreate("Arial"), $hBrush = _GDIPlus_BrushCreateSolid(0xFF000000)
    For $iBold = 0 To 1
        For $iPx = 6 To 48
            Begin(60, 80)
            Modes(5, 2, 0, 1)
            Local $hFont = _GDIPlus_FontCreate($hFam, $iPx, $iBold, 2), $hFmt = _GDIPlus_StringFormatCreate()
            _GDIPlus_GraphicsDrawStringEx($g_hG, "H", $hFont, _GDIPlus_RectFCreate(4, 4, 500, 500), $hFmt, $hBrush)
            Local $iBase = -1
            For $y = 79 To 0 Step -1
                For $x = 0 To 59
                    If BitAND(_GDIPlus_BitmapGetPixel($g_hBmp, $x, $y), 0xFFFFFF) = 0 Then
                        $iBase = $y + 1 - 4
                        ExitLoop 2
                    EndIf
                Next
            Next
            _GDIPlus_StringFormatDispose($hFmt)
            _GDIPlus_FontDispose($hFont)
            _GDIPlus_GraphicsDispose($g_hG)
            _GDIPlus_BitmapDispose($g_hBmp)
            Local $aF = DllCall("gdi32.dll", "handle", "CreateFontW", "int", -$iPx, "int", 0, "int", 0, "int", 0, "int", ($iBold ? 700 : 400), _
                    "dword", 0, "dword", 0, "dword", 0, "dword", 1, "dword", 0, "dword", 0, "dword", 3, "dword", 0, "wstr", "Arial")
            Local $hOld = _WinAPI_SelectObject($hDC, $aF[0])
            Local $tW = DllStructCreate("int[672]")
            DllCall("gdi32.dll", "bool", "GetCharABCWidthsW", "handle", $hDC, "uint", 32, "uint", 255, "struct*", $tW)
            $sOut &= $iBold & " " & $iPx & " " & $iBase
            For $i = 0 To 223
                Local $iA = DllStructGetData($tW, 1, 3 * $i + 1)
                Local $iB = DllStructGetData($tW, 1, 3 * $i + 2)
                $sOut &= " " & $iA & " " & ($iA + $iB + DllStructGetData($tW, 1, 3 * $i + 3)) & " " & $iB
            Next
            $sOut &= @LF
            _WinAPI_SelectObject($hDC, $hOld)
            _WinAPI_DeleteObject($aF[0])
        Next
    Next
    _WinAPI_DeleteDC($hDC)
    FileWrite($g_sOut & "\arial.txt", $sOut)
EndFunc

; Place de chaque lettre d'Arial dans un mot : GDI+ resserre les lettres calees sur la grille quand le mot devient trop large.
Func CharPlaces($bMeasure)
    Local $aText = StringSplit("Classement|Chez soi|Forums|Jouer|Objectifs|Aucun redoublant|(reste 4 cours)|Soir|/ 20|Millimetre|mmmmmm|iiiiiiiiii|" & _
            "Choisir cette mission|Inconnu|Jean-Baptiste|Georgette|Vos objectifs :|Dossiers du psy :|La classe de|a besoin de vos connaissances en|" & _
            "Mentions 'Tres Bien' x 4|Bonne chance, Mr Norray|Votre salaire du mois|Niveau 3|Experience|Difficulte :|Caractere|Musique|Sons|Aide|" & _
            "mmmmmmmmmmmm|immimmimm|m m m m m m|i i i i i i i i|nnnnnnnnnnnnnnnn|Le professeur a termine son cours en avance|Suivant|Annuler|Reprendre la partie|Heures supplementaires", "|")
    Local $aSize[14] = [6, 6.5, 7, 7.5, 8, 8.5, 9, 9.5, 10, 10.5, 11, 12, 13.5, 14]
    Local $sLog = $g_sOut & "\places.txt", $sOut = ""
    FileDelete($sLog)
    Local $hBrush = _GDIPlus_BrushCreateSolid(0xFF000000)
    ; Format ordinaire, puis format typographique (sans marge ni espacement).
    For $k = 0 To 3
        Local $iStyle = Mod($k, 2), $bTypo = ($k > 1)
        For $s = 0 To 13
            Begin(500, $aText[0] * 24)
            Modes(5, 2, 0, 1)
            Local $hFont = _GDIPlus_FontCreate($g_ahFam[0], $aSize[$s], $iStyle)
            For $t = 1 To $aText[0]
                Local $iLen = StringLen($aText[$t]), $hFmt = _GDIPlus_StringFormatCreate(), $sLine = ($bTypo ? 1 : 0) & "|" & $iStyle & "|" & $aSize[$s] & "|" & $aText[$t] & "|"
                If $bTypo Then
                    _GDIPlus_StringFormatDispose($hFmt)
                    $hFmt = DllCall($__g_hGDIPDll, "int", "GdipCloneStringFormat", "handle", $g_hFmtTypo, "handle*", 0)[2]
                EndIf
                Local $tLay = _GDIPlus_RectFCreate(4, $t * 24 - 22, 1000, 100)
                _GDIPlus_GraphicsDrawStringEx($g_hG, $aText[$t], $hFont, $tLay, $hFmt, $hBrush)
                ; Au plus 32 plages par format.
                For $iFrom = 0 To ($bMeasure ? $iLen : 0) - 1 Step 32
                    Local $iCount = ($iLen - $iFrom > 32 ? 32 : $iLen - $iFrom), $aRanges[$iCount + 1][2]
                    $aRanges[0][0] = $iCount
                    For $i = 1 To $iCount
                        $aRanges[$i][0] = $iFrom + $i - 1
                        $aRanges[$i][1] = 1
                    Next
                    _GDIPlus_StringFormatSetMeasurableCharacterRanges($hFmt, $aRanges)
                    Local $aRgn = _GDIPlus_GraphicsMeasureCharacterRanges($g_hG, $aText[$t], $hFont, $tLay, $hFmt)
                    For $i = 1 To $iCount
                        Local $tB = _GDIPlus_RectFCreate()
                        DllCall($__g_hGDIPDll, "int", "GdipGetRegionBounds", "handle", $aRgn[$i], "handle", $g_hG, "struct*", $tB)
                        $sLine &= " " & StringFormat("%.4g:%.4g", DllStructGetData($tB, "X"), DllStructGetData($tB, "Width"))
                        _GDIPlus_RegionDispose($aRgn[$i])
                    Next
                Next
                $sOut &= $sLine & @CRLF
                _GDIPlus_StringFormatDispose($hFmt)
            Next
            _GDIPlus_FontDispose($hFont)
            Finish("places_" & ($bTypo ? 1 : 0) & "_" & $iStyle & "_" & $aSize[$s])
        Next
    Next
    FileWrite($sLog, $sOut)
    _GDIPlus_BrushDispose($hBrush)
EndFunc
