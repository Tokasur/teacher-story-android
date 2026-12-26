; Comportements d'AutoIt qui ne tiennent pas dans une expression. Execute par le
; vrai AutoIt (ref_stmt.txt) ET traduit en Java : les deux sorties doivent etre egales.
#include-once
Global $g_hOut = FileOpen(@ScriptDir & "\out_stmt.txt", 2 + 256)
Global $g_iG = 5, $g_aG[3] = [1, 2, 3]
Global Enum $E_A, $E_B = 5, $E_C
Global Enum Step *2 $F_A = 1, $F_B, $F_C
Global Enum Step 10 $H_A, $H_B, $H_C
Global Const $K = 3

Func P($sName, $v = "")
    Local $t = VarGetType($v)
    Local $s
    If $t = "Array" Then
        $s = ""
        If UBound($v, 0) = 1 Then
            For $i = 0 To UBound($v) - 1
                $s &= ($i ? "," : "") & (IsArray($v[$i]) ? "<arr" & UBound($v[$i]) & ">" : $v[$i])
            Next
        Else
            For $i = 0 To UBound($v, 1) - 1
                For $j = 0 To UBound($v, 2) - 1
                    $s &= $v[$i][$j] & ","
                Next
                $s &= ";"
            Next
        EndIf
    Else
        $s = String($v)
    EndIf
    FileWrite($g_hOut, $sName & "=" & $t & ":" & $s & @LF)
EndFunc

Func NoRet()
    Local $x = 1
EndFunc
Func EmptyRet()
    Return
EndFunc
Func ByR(ByRef $a)
    $a = $a + 1
    Return $g_iG
EndFunc
Func ByRArr(ByRef $a)
    $a[0] = 99
    ReDim $a[4]
    $a[3] = UBound($g_aG)
EndFunc
Func ByV($a)
    $a[0] = 77
    Return $a
EndFunc
Func ByVGlob($a)
    $g_aG[1] = 55
    Return $a[1]
EndFunc
Func Err($n)
    Return SetError($n, $n + 1, "r" & $n)
EndFunc
Func ErrThenCall()
    SetError(4)
    Local $x = NoRet()
    Return 1
EndFunc
Func ErrPlain()
    SetError(4, 5)
    Return 1
EndFunc
Func ErrBuiltin()
    SetError(4, 5)
    Local $x = StringLen("abc")
    Return 1
EndFunc
Func ErrLeak()
    Err(6)
    Return 1
EndFunc
Func ErrRead()
    SetError(4, 5)
    Local $x = @error
    Return $x
EndFunc
Func ErrUserAfter()
    SetError(4, 5)
    Return Sum(1)
EndFunc
Func SeeErr()
    Return @error & "/" & @extended
EndFunc
Func Opt3($a, $b = 2, $c = $K + 1)
    Return $a & $b & $c
EndFunc
Func Stat()
    Local Static $n = 10
    Static $m = 0
    $n += 1
    $m += 2
    Return $n & "/" & $m
EndFunc
Func LoopLocal()
    Local $s = ""
    For $i = 1 To 3
        Local $x
        $s &= "[" & $x & "]"
        $x = $i
        Local $a[2]
        $s &= "(" & $a[0] & ")"
        $a[0] = $i
    Next
    Return $s & $x
EndFunc
Func LoopDecl2()
    Local $s = ""
    For $i = 1 To 2
        Local $a[2] = [$i]
        $s &= $a[0] & "," & $a[1] & ";"
        $a[1] = 9
    Next
    Return $s
EndFunc
Global $g_iLoop = 100
Func ForGlobal()
    For $g_iLoop = 1 To 3
    Next
    Return $g_iLoop
EndFunc
Func ByRefDefault(ByRef $a, $b = 1)
    $a &= "z"
    Return $a & $b
EndFunc
Func Sum($a, $b = 0, $c = 0, $d = 0)
    Return $a + $b + $c + $d
EndFunc
Func SwitchT($v)
    Switch $v
        Case 1, 2
            Return "a"
        Case 5 To 9
            Return "b"
        Case "x"
            Return "x"
        Case "m" To "p"
            Return "mp"
        Case Else
            Return "else"
    EndSwitch
EndFunc
Func NestedMod($a)
    Local $in = $a[1]
    $in[0] = "changed"
    Return $a
EndFunc

P("noret", NoRet())
P("emptyret", EmptyRet())
Local $x = 1
P("byref ret", ByR($x))
P("byref x", $x)
P("byref global", ByR($g_iG))
P("g_iG", $g_iG)
ByRArr($g_aG)
P("byref arr", $g_aG)
Local $aa = $g_aG
$aa[1] = 1000
P("copy src", $g_aG)
P("copy dst", $aa)
P("byval", ByV($g_aG))
P("byval src", $g_aG)
P("byval alias", ByVGlob($g_aG))
Err(3)
P("err after stmt", @error & "/" & @extended)
Local $r = Err(7)
P("err2", @error)
$r = StringLen("abc")
P("err after builtin", @error)
Err(3)
P("err seen inside", SeeErr())
ErrThenCall()
P("ErrThenCall", @error)
ErrPlain()
Local $keep = @error & "/" & @extended
P("ErrPlain", $keep)
ErrBuiltin()
$keep = @error & "/" & @extended
P("ErrBuiltin", $keep)
P("opt1", Opt3(1))
P("opt2", Opt3(1, 5))
P("optD", Opt3(1, Default, 7))
Stat()
P("static", Stat())
P("looplocal", LoopLocal())
P("loopdecl2", LoopDecl2())
P("forglobal", ForGlobal())
P("forglobal after", $g_iLoop)
P("enum", $E_A & "," & $E_B & "," & $E_C & "|" & $F_A & "," & $F_B & "," & $F_C & "|" & $H_A & "," & $H_B & "," & $H_C)

Local $i, $s = ""
For $i = 1 To 3
Next
P("for after", $i)
For $i = 1 To 5
    If $i = 3 Then ExitLoop
Next
P("for exit", $i)
For $i = 5 To 1
    $s &= "never"
Next
P("for none", $i)
$s = ""
For $i = 0 To 1 Step 0.25
    $s &= $i & " "
Next
P("for float", $s)
$s = ""
For $i = 0 To 1 Step 0.1
    $s &= $i & " "
Next
P("for float 0.1", $s)
$s = ""
For $i = 3 To 1 Step -1
    $s &= $i
Next
P("for down", $s & "|" & $i)
$s = ""
Local $n = 3
For $i = 1 To $n
    $n = 5
    $s &= $i
Next
P("for bound", $s)
$s = ""
For $i = 1 To 6
    $s &= $i
    $i += 1
Next
P("for modif", $s)
$s = ""
For $i = 0 To 5 Step 0
    $s &= "x"
    If StringLen($s) > 3 Then ExitLoop
Next
P("for step0", $s)

Local $a1[3] = [1, 2]
P("arr short init", $a1)
Local $a2[] = [4, 5, 6]
P("arr auto", $a2)
Local $a3[2][2] = [[1, 2], [3, 4]]
P("arr 2d", $a3)
ReDim $a3[3][2]
P("redim 2d rows", $a3)
ReDim $a3[2][3]
P("redim 2d cols", $a3)
ReDim $a1[5]
P("redim 1d", $a1)
ReDim $a1[2]
P("redim shrink", $a1)
ReDim $a1[0]
P("redim 0", UBound($a1))
Local $a0[0][4]
P("ubound 0x4", UBound($a0) & "/" & UBound($a0, 2) & "/" & UBound($a0, 0))
P("ubound err", UBound($a0, 3))
P("elt type", $a2[1])
P("unset elt type", $a1)
Local $u[2]
P("unset elt", $u[0])
P("idx float", $a2[1.7])
P("idx str", $a2["2"])
Local $nest[2] = [1, $a2]
P("nested", ($nest[1])[1])
Local $nm = NestedMod($nest)
P("nestmod", ($nm[1])[0])
Local $nest2 = $nest
$nest2[1] = 5
P("nest orig", $nest)
$x = "ab"
P("byref default", ByRefDefault($x) & $x)
P("sw1", SwitchT(2) & SwitchT(7) & SwitchT("X") & SwitchT("n") & SwitchT("6") & SwitchT(9.5) & SwitchT("") & SwitchT("1.0"))
P("call", Call("Sum", 1, 2, 3))
P("call bad", Call("NoSuchFunc", 1))
Call("NoSuchFunc", 1)
P("call bad err", @error & "/" & @extended)
Local $fn = Sum
P("fn ref", $fn(4, 5))
P("fn name", FuncName($fn) & "|" & VarGetType($fn))

Local $m[]
$m["k"] = 1
$m["K"] = 2
$m[5] = "int"
$m["5"] = "str"
Local $m2 = $m
$m2["k"] = 100
P("map", $m["k"] & $m["K"] & $m[5] & $m["5"] & "|" & UBound($m) & "|" & $m2["k"] & "|" & VarGetType($m))
P("map miss", $m["zz"])
P("map exists", MapExists($m, "k") & "/" & MapExists($m, "zz"))
P("map dot", $m.k)
P("map keys", MapKeys($m))
P("map remove", MapRemove($m, "k"))
P("map keys2", MapKeys($m))
P("map append", MapAppend($m, "new"))
P("map keys3", MapKeys($m))
$s = ""
For $v In $a2
    $s &= $v & ";"
Next
P("for in", $s)
Local $mn[]
$mn["in"] = $m
$mn["arr"] = $a2
P("map nested", UBound($mn["in"]) & "/" & UBound($mn["arr"]))

$x = 5
$x += "3"
P("+= str", $x)
$x &= 1
P("&=", $x)
$x /= 2
P("/=", $x)
$x *= 2
P("*=", $x)
$x -= 0.5
P("-=", $x)

Local $c = 0
Do
    $c += 1
    If $c = 2 Then ContinueLoop
Until $c >= 4
P("do", $c)
$c = 0
While 1
    While 1
        $c += 1
        ExitLoop 2
    WEnd
WEnd
P("exit2", $c)

; Generateur aleatoire : la suite exacte.
SRandom(1195)
$s = ""
For $i = 1 To 40
    $s &= Random(0, 99, 1) & " "
Next
P("rand int", $s)
$s = ""
For $i = 1 To 12
    $s &= StringFormat("%.17g", Random()) & " "
Next
P("rand dbl", $s)
$s = ""
For $i = 1 To 12
    $s &= StringFormat("%.17g", Random(2, 5)) & " "
Next
P("rand rng", $s)
$s = ""
For $i = 1 To 12
    $s &= Random(-5, 5, 1) & " " & Random(0, 1000000, 1) & " " & Random(0, 2147483646, 1) & " "
Next
P("rand mix", $s)
$s = ""
For $i = 1 To 6
    $s &= Random(1.5, 4.5, 1) & " " & Random(3, 3, 1) & "e" & @error & " "
Next
P("rand odd", $s)
SRandom(-3)
P("rand neg seed", Random(0, 1000000, 1))
SRandom(1.7)
P("rand dbl seed", Random(0, 1000000, 1))
SRandom(1)
P("rand seed 1", Random(0, 1000000, 1))
SRandom(0)
P("rand seed 0", Random(0, 1000000, 1))

; Structures
Local $t = DllStructCreate("int a;byte b;double c;wchar s[5];short d[3]")
P("struct size", DllStructGetSize($t))
P("struct init", DllStructGetData($t, "a"))
DllStructSetData($t, "a", 300)
DllStructSetData($t, "b", 300)
DllStructSetData($t, 3, "1.5")
DllStructSetData($t, "s", "hello world")
DllStructSetData($t, "d", 7, 2)
P("struct get", DllStructGetData($t, 1) & "|" & DllStructGetData($t, 2) & "|" & $t.c & "|" & $t.s & "|" & DllStructGetData($t, "d", 2) & "|" & DllStructGetData($t, "d"))
P("struct types", VarGetType($t.a) & VarGetType($t.b) & VarGetType($t.c) & VarGetType($t))
Local $tu = DllStructCreate("uint x;dword y;int64 z;ptr p;float f")
$tu.x = -1
$tu.y = 0xFF000000
$tu.f = 0.1
P("struct u", $tu.x & "|" & $tu.y & "|" & VarGetType($tu.x) & "|" & $tu.p & "|" & VarGetType($tu.p) & "|" & $tu.f)
Local $tb = DllStructCreate("byte[4]")
DllStructSetData($tb, 1, 0x41, 1)
DllStructSetData($tb, 1, 255, 4)
P("struct bytes", DllStructGetData($tb, 1))
P("struct byte1", DllStructGetData($tb, 1, 4))
$tu.x = 5
P("struct small uint", VarGetType($tu.x) & VarGetType($tu.y) & VarGetType($tu.z))
Local $er[2] = [10, 20]
ByR($er[1])
P("byref elt", $er)
Local $bm = Binary("0x0102")
P("bin concat", $bm & "x")
P("str times", "5" * 2 & "|" & VarGetType("5" * 2) & VarGetType("5" + 2) & VarGetType(True + 1))
Local $sb = StringSplit("a|b", "|", 3)
P("split3", $sb)
P("ret sci", 1e15 & "|" & 123456789012345.6 & "|" & 0.00001234 & "|" & 1234567890123456789 & "|" & -1.5e-10)
ErrLeak()
$keep = @error & "/" & @extended
P("ErrLeak", $keep)
ErrRead()
$keep = @error & "/" & @extended
P("ErrRead", $keep)
ErrUserAfter()
$keep = @error & "/" & @extended
P("ErrUserAfter", $keep)
P("truth arr", ($a2 ? 1 : 0) & ($m ? 1 : 0) & (Binary("0x00") ? 1 : 0) & (Binary("") ? 1 : 0) & (Sum ? 1 : 0))
P("cmp arr", ($a2 = "") & ($a2 == "") & ($m = 0) & ($a2 = $a2))
P("str arr", "[" & $a2 & "|" & $m & "|" & Sum & "]")
P("cmp bin", (Binary("0x41") = "0x41") & (Binary("0x41") = Binary("0x41")) & (Binary("0x41") = "A"))
; Indices avec effet de bord : combien de fois et dans quel ordre AutoIt les calcule-t-il ?
Global $g_iIdx = 0, $g_sIdx = ""
Global $ai[8], $ai2[8][8]
Local $mi[]
IdxReset()
$ai[Idx("a")] = "v"
IdxShow("idx affect 1d", $ai)
IdxReset()
$ai2[Idx("a")][Idx("b")] = "v"
IdxShow("idx affect 2d", $ai2)
IdxReset()
$ai2[Idx("a")][3] = "v"
IdxShow("idx affect 2d premier", $ai2)
IdxReset()
$ai2[3][Idx("b")] = "v"
IdxShow("idx affect 2d second", $ai2)
IdxReset()
$ai[Idx("a")] = "v" & Idx("d")
IdxShow("idx affect droite", $ai)
IdxReset()
$ai[Idx("a")] += 5
IdxShow("idx plus", $ai)
IdxReset()
$ai[Idx("a")] &= "z" & Idx("d")
IdxShow("idx et droite", $ai)
IdxReset()
$ai2[Idx("a")][Idx("b")] &= "z"
IdxShow("idx et 2d", $ai2)
IdxReset()
$mi["k" & Idx("a")] = "v"
IdxShow("idx map", $mi["k0"] & "/" & $mi["k1"] & "/" & $mi["k2"])
IdxReset()
$mi["k" & Idx("a")] = "w" & Idx("d")
IdxShow("idx map droite", $mi["k0"] & "/" & $mi["k1"] & "/" & $mi["k2"])
IdxReset()
$mi["k" & Idx("a")] &= "z" & Idx("d")
IdxShow("idx map et", $mi["k0"] & "/" & $mi["k1"] & "/" & $mi["k2"])
IdxReset()
Local $vi = $ai[Idx("a")] & $ai2[Idx("b")][Idx("c")]
IdxShow("idx lecture", $vi)
IdxReset()
ByR($ai[Idx("a")])
IdxShow("idx byref", $ai)
IdxReset()
Local $an[3] = [$ai, $ai, $ai]
IdxReset()
$vi = ($an[Idx("a")])[Idx("b")]
IdxShow("idx imbrique lecture", $vi)
IdxReset()
$ai[$ai2[Idx("a")][Idx("b")] + 6] = "w"
IdxShow("idx dans idx", $ai)
IdxReset()
ReDim $ai[7 + Idx("a")]
IdxShow("idx redim", UBound($ai))
IdxReset()
Local $ad[2 + Idx("a")][2 + Idx("b")]
IdxShow("idx declaration", UBound($ad) & "x" & UBound($ad, 2))
IdxReset()
For $ii = Idx("a") To 2 + Idx("b") Step 1 + Idx("c") - 2
    $g_sIdx &= "i" & $ii & " "
Next
IdxShow("idx for", "")
IdxReset()
Switch Idx("a")
    Case Idx("b") To Idx("c")
        $g_sIdx &= "dedans "
    Case Idx("d"), Idx("e")
        $g_sIdx &= "ailleurs "
EndSwitch
IdxShow("idx switch", "")
IdxReset()
Local $ti = DllStructCreate("int a[8]")
$ti.a(Idx("a") + 1) = 9
IdxShow("idx struct", DllStructGetData($ti, 1, 1) & DllStructGetData($ti, 1, 2) & DllStructGetData($ti, 1, 3))
FileClose($g_hOut)

Func Idx($s)
    $g_iIdx += 1
    $g_sIdx &= $s & ($g_iIdx - 1) & " "
    Return $g_iIdx - 1
EndFunc

Func IdxReset()
    $g_iIdx = 0
    $g_sIdx = ""
    For $i = 0 To 7
        $ai[$i] = $i * 10
        For $j = 0 To 7
            $ai2[$i][$j] = ""
        Next
    Next
EndFunc

Func IdxShow($sName, $v)
    Local $s = ""
    If IsArray($v) And UBound($v, 0) = 2 Then
        For $i = 0 To UBound($v) - 1
            For $j = 0 To UBound($v, 2) - 1
                If $v[$i][$j] <> "" Then $s &= "[" & $i & "," & $j & "]=" & $v[$i][$j] & " "
            Next
        Next
        $v = $s
    EndIf
    P($sName & " (" & $g_sIdx & ")", $v)
EndFunc
