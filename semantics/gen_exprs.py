"""Produit semantics/exprs.txt : des expressions AutoIt, une par ligne.

Le vrai AutoIt (Windows, GitHub Actions) les evalue avec Execute() ; le runtime
Java doit donner le meme type et la meme valeur (voir probe_exprs.au3).
"""
import itertools, os

out = []
add = out.append

VALS = ['0', '1', '-1', '2', '3', '7', '10', '2147483647', '-2147483648', '2147483648', '9223372036854775807',
        '0.5', '1.5', '2.5', '-0.5', '-1.5', '-2.5', '0.1', '1e20', '1e-7', '0x10', '0xFFFFFFFF', '0xFF000000',
        '""', '"0"', '"1"', '"12abc"', '"abc"', '"ABC"', '" 5"', '"0x1F"', '"1.5"', '"1e3"', '"-3"', 'True', 'False', 'Default', 'Null']
for a, b in itertools.product(VALS, VALS):
    for op in ('+', '-', '*', '=', '<', '>='):
        add('%s %s %s' % (a, op, b))
SMALL = ['0', '1', '-1', '2', '3', '10', '-7', '2.5', '0.5', '"4"', '"a"', 'True', '""', '2147483648']
for a, b in itertools.product(SMALL, SMALL):
    for op in ('/', '^', '&', '==', '<>', '>', '<=', 'And', 'Or'):
        add('%s %s %s' % (a, op, b))
    for f in ('Mod', 'BitAND', 'BitOR', 'BitXOR', 'BitShift'):
        add('%s(%s, %s)' % (f, a, b))
UN = ['Int', 'Number', 'String', 'Abs', 'Round', 'Floor', 'Ceiling', 'Not ', '-', 'IsNumber', 'IsString', 'IsBool', 'IsInt',
      'IsFloat', 'IsKeyword', 'IsArray', 'Hex', 'StringLen', 'StringIsInt', 'StringIsDigit', 'Binary', 'BitNOT', 'VarGetType', 'Sqrt', 'UBound', 'StringUpper']
for f, a in itertools.product(UN, VALS + ['-7.9', '7.9', '1/3', '2/3', '100000000000000000', '123456789012345678', '1e15', '1e16', '1.0', '3.14159265358979']):
    add('%s(%s)' % (f, a))
for a in ['2.5', '3.5', '-2.5', '1.005', '2.675', '1234.5678', '-1234.5678', '0.5', '1e10', '7', '"3.456"']:
    for d in ('0', '1', '2', '3', '-1', '-2'):
        add('Round(%s, %s)' % (a, d))
for x in ['1/3', '2/3', '10/4', '10/5', '1e15/3', '1e16', '123456789.123456789', '0.1+0.2', '1-0.9', '1e100', '1e-5', '0.0001', '1/0', '-1/0', '0/0',
          '5/2*2', '1000000*1000000', '2147483647+1', '-2147483648-1', '9223372036854775807+1', '100000*100000*100000*100000', '3.0', '3.0*2', '2^0.5', '2^31', '2^62', '2^63', '2^10',
          '-2^2', '(-2)^2', '2^3^2', 'Not 1 = 0', 'Not 0 = 1', '1 + 2 & 3 + 4', '1 & 2 = 12', '1 < 2 = True', '1 = 1 And 0 = 0', '1 Or 0 And 0', '0 And 0 Or 1', '-3 * -2', '10 - 3 - 2', '100 / 10 / 5', '2 * 3 ^ 2',
          '"a" = "A"', '"a" == "A"', '"a" < "B"', '"B" < "a"', '"é" = "É"', '"10" < "9"', '"10" < 9', '10 < "9"', '"1.0" = 1', '"abc" = 0', '"" = 0', '"" = False', '"0" = False', '"a" = True', '1 = True', '2 = True', '"True" = True',
          'True & ""', 'True + True', 'False & "x"', 'Default & ""', 'Null & ""', 'Null = 0', 'Null = ""', 'Default = Default', 'Default = ""', 'Default = -1', 'Null = Null', '1 ? "a" : "b"', '"" ? 1 : 2', '"0" ? 1 : 2', '"a" ? 1 : 2', '0.1 ? 1 : 2',
          '1 ? 2 ? 3 : 4 : 5', '0 ? 1 : 0 ? 2 : 3', 'Int("12.9")', 'Int(-0.9)', 'Int(1e12)', 'Int(3000000000)', 'Int("3000000000")', 'Int("abc")', 'Number("12.5abc")', 'Number("0x1F")', 'Number("1e3")', 'Number(".5")', 'Number("-.5")', 'Number("- 5")', 'Number("+5")', 'Number("5.")', 'Number("1,5")',
          'Number("9999999999")', 'Number("99999999999999999999")', 'Number(True)', 'Number("True")', 'VarGetType(4/2)', 'VarGetType(2^2)', 'VarGetType(2*3)', 'VarGetType(Mod(7,2))', 'VarGetType(Mod(7.5,2))', 'Mod(-7,3)', 'Mod(7,-3)', 'Mod(7.5,2)', 'Mod(5,0)', 'VarGetType(Abs(-3))', 'VarGetType(Floor(3.7))', 'VarGetType(Round(3.7))', 'VarGetType(Round(3))', 'VarGetType(Ceiling(3.2))', 'VarGetType(BitAND(1,1))', 'VarGetType(Sqrt(4))',
          'BitShift(1,-4)', 'BitShift(-16,2)', 'BitShift(0xFF000000,24)', 'BitShift(0xFF000000,16)', 'BitShift(1,-31)', 'BitShift(1,-32)', 'BitAND(0xFFFFFFFF,0xFF)', 'BitAND(-1,0xFF00FF00)', 'BitOR(0xFF000000,0x00FF00)', 'BitOR(0x80000000,1)', 'BitAND(1099511627775,0xFFFF)', 'BitOR(1,2,4,8)', 'BitAND(BitShift(0xFFEECCAA,16),0xFF)', '0xFF000000 + 1', '0xFFFFFFFF', '0x7FFFFFFF', '0x80000000', '0x100000000', '0xFFFFFFFFFFFFFFFF', 'BitXOR(5,1)',
          'Hex(255)', 'Hex(255,2)', 'Hex(-1,4)', 'Hex(255,6)', 'Hex(4294967296)', 'Hex(1.5)', 'Hex(3.0,2)', 'Hex("a")', 'Dec("FF")', 'Dec("FFFFFFFF")', 'Dec("zz")', 'Dec("7FFFFFFF")', 'Chr(65)', 'Asc("A")', 'AscW("é")', 'ChrW(233)',
          'StringLeft("abcdef",2)', 'StringLeft("abc",10)', 'StringLeft("abc",-1)', 'StringLeft("abc",0)', 'StringRight("abcdef",2)', 'StringRight("abc",0)', 'StringMid("abcdef",2)', 'StringMid("abcdef",2,3)', 'StringMid("abcdef",0,2)', 'StringMid("abcdef",10)', 'StringMid("abcdef",2,0)', 'StringMid("abcdef",2,-1)', 'StringMid("abcdef",-1,3)',
          'StringTrimLeft("abc",1)', 'StringTrimRight("abc",1)', 'StringTrimLeft("abc",5)', 'StringTrimLeft("abc",-1)', 'StringTrimRight("abc",0)', 'StringInStr("abcABC","B")', 'StringInStr("abcABC","B",1)', 'StringInStr("abcABC","b",0,2)', 'StringInStr("abcABC","b",0,-1)', 'StringInStr("abcABC","z")', 'StringInStr("abcABC","b",0,1,3)', 'StringInStr("abc","")', 'StringInStr("abcabc","c",0,1,1,2)', 'StringInStr("abcabc","B",2,2)',
          'StringReplace("aXbxc","x","-")', 'StringReplace("aXbxc","x","-",0,1)', 'StringReplace("aXbxc","x","-",1)', 'StringReplace("aXbxc","x","-",-1)', 'StringReplace("abcdef",2,"ZZ")', 'StringReplace("abc","","x")', 'StringReplace("aaa","a","aa")',
          'StringStripWS("  a  b  ",3)', 'StringStripWS("  a  b  ",7)', 'StringStripWS("  a  b  ",8)', 'StringStripWS("  a  b  ",1)', 'StringStripWS("  a  b  ",2)', 'StringStripWS("  a  b  ",4)', 'StringStripWS(@TAB & "a" & @CRLF & "b" & @CR,7)', 'StringStripCR("a" & @CRLF)', 'StringLower("ÉA")', 'StringUpper("éa")', 'StringCompare("a","B")', 'StringCompare("a","A")', 'StringCompare("a","A",1)', 'StringCompare("b","a")', 'StringCompare("_","a")', 'StringCompare("Z","_")',
          'StringFormat("%d",3.7)', 'StringFormat("%d","12a")', 'StringFormat("%02d:%02d",5,7)', 'StringFormat("%.2f",3.14159)', 'StringFormat("%.2f",2.675)', 'StringFormat("%.1f",0.25)', 'StringFormat("%s|%s","a",1)', 'StringFormat("%5s|%-5s|","a","b")', 'StringFormat("%05d",-42)', 'StringFormat("%x",255)', 'StringFormat("%X",255)', 'StringFormat("%08X",0xFF00FF)', 'StringFormat("%%")', 'StringFormat("%i",5)', 'StringFormat("%+d",5)', 'StringFormat("%u",5)', 'StringFormat("%g",0.0001)', 'StringFormat("%.0f",2.5)', 'StringFormat("%.0f",3.5)', 'StringFormat("%s",1.5)', 'StringFormat("%e",12345.678)', 'StringFormat("a\\nb")', 'StringFormat("%c",65)', 'StringFormat("%.3s","abcdef")', 'StringFormat("%s")',
          'StringIsDigit("123")', 'StringIsDigit("")', 'StringIsInt("-5")', 'StringIsInt("+5")', 'StringIsInt("0x10")', 'StringIsInt(" 5")', 'StringIsFloat("1.5")', 'StringIsAlpha("abc")', 'StringIsAlNum("a1")', 'StringIsSpace(" ")',
          'StringRegExp("abc123","\\d+")', 'StringRegExp("abc","\\d+")', 'StringRegExp("ABC","abc")', 'StringRegExp("ABC","(?i)abc")', 'StringRegExpReplace("a1b22","\\d+","#")', 'StringRegExpReplace("a1b22","(\\d+)","<$1>")', 'StringRegExpReplace("a1b22","(\\d+)","<\\1>")', 'StringRegExpReplace("a1b22","\\d+","#",1)', 'StringRegExpReplace("ab","(?s).","${0}x")', 'UBound(StringRegExp("a1b22","\\d+",3))', 'UBound(StringRegExp("a1b22","(\\w)(\\d)",1))', 'UBound(StringRegExp("a1b22","(\\w)(\\d)",3))', 'UBound(StringRegExp("a","\\d",3))', 'StringRegExp("a","\\d",3)', 'StringRegExp("a1","\\d",1)[0]',
          'UBound(StringSplit("a,b,c",","))', 'StringSplit("a,b,c",",")[0]', 'StringSplit("a,b,c",",")[3]', 'UBound(StringSplit("a,b,c",",",2))', 'UBound(StringSplit("",","))', 'StringSplit("",",")[0]', 'UBound(StringSplit("",",",2))', 'StringSplit("abc","")[0]', 'StringSplit("abc",",")[0]', 'StringSplit("a--b-c","--",1)[0]', 'StringSplit("a--b-c","--")[0]', 'StringSplit("a--b-c","--",1)[2]', 'UBound(StringSplit("a,b;c",",;",2))',
          'Binary("0x4142")', 'BinaryToString(Binary("0x4142"))', 'BinaryLen(Binary("0x4142"))', 'BinaryMid(Binary("0x414243"),2,1)', 'StringToBinary("AB")', 'StringToBinary("é",4)', 'StringToBinary("é",2)', 'BinaryToString("0xC3A9",4)', 'String(Binary("0x4142"))', 'Binary(65)', 'Binary("AB")', 'Int(Binary("0x01000000"))', 'Number(Binary("0x01000000"))',
          'Sin(1)', 'Cos(1)', 'Tan(1)', 'ATan(1)', 'ACos(0.5)', 'ASin(0.5)', 'Exp(1)', 'Log(10)', 'Sqrt(2)', 'Sqrt(-1)', 'Log(0)', 'Log(-1)', 'Sin("a")', 'Abs("-3")', 'Abs(-2147483648)', 'Abs("abc")', 'Floor("3.7")', 'Ceiling(-0.5)', 'Round(-0.4)', 'Round("abc")', 'Int(Round(2.5))', 'Floor(-0.0)', '-0.0', '0 * -1', '0.0 * -1', 'String(-0.0)',
          'Call("StringLen","abc")', 'IsFunc(StringLen)', 'FuncName(StringLen)', 'VarGetType(StringLen)', 'IsArray(0)', 'UBound(5)', 'Execute("1+")', 'StringLen(12.5)', 'StringLen(1/3)', '12.50 & ""', '1e3 & ""', '1e21 & ""', '123456789012 & ""', '0.1 & ""', '100000 * 1.1 & ""', '1.1 * 1.1 & ""', '1e14+0.5 & ""', '4.35*100 & ""', 'Int(4.35*100)', 'Round(4.35*100) & ""', '1.10 = 1.1', '0.1+0.2 = 0.3', '0.1*3 = 0.3', '1/3 = 0.333333333333333', '1e15+0.3 = 1e15', '1.0 == 1', '"1.0" == 1', '1.0 == "1"',
          'Mod("7","4")', 'Mod(7, 2.5)', 'Mod(2147483648, 7)', '7 - "2"', '"3" * "4"', '"3" + "4"', '"a" + 1', '"3" & "4"', '3 & 4', '(1=1) + 1', 'BitAND("7","3")', 'BitAND(7.9,3)', 'BitOR(1.5,2.5)', 'BitNOT(0)', 'BitNOT(0xFF)', 'BitShift(255, 4)', 'BitShift("255", "4")', 'BitShift(4294967296, 4)', 'BitRotate(1,1)', 'Int(2147483648)', 'VarGetType(Int(5.5))', 'VarGetType(Int(3e9))', 'VarGetType(Int("5"))', 'VarGetType(Number("5"))', 'VarGetType(Number("5.0"))', 'VarGetType(Number("9999999999"))', 'VarGetType(Random(1,5,1))', 'VarGetType(Random(1,5))', 'VarGetType(0x80000000)', 'VarGetType(2147483647+1)', 'VarGetType(2147483647*2)', 'VarGetType(5-5.0)', 'VarGetType(BitShift(1,1))', 'VarGetType(TimerInit())', 'VarGetType(StringLen("a"))', 'VarGetType(UBound(StringSplit("a","b")))', 'Random(5,5,1)', 'Random(5,1,1)', 'Random(3,3)',
          'Int("5", 2)', 'VarGetType(Int("5", 2))', 'Number("5", 3)', 'VarGetType(Number("5", 3))', 'Int(1.9999999999999999)', 'Int(0.99999999999999999)', 'Floor(1e10)', 'VarGetType(Floor(1e10))', 'Round(1e10)', 'VarGetType(Round(1e10))', 'VarGetType(Round(2.555,2))', 'VarGetType(Round(3,2))', 'VarGetType(Abs(-3.5))', 'VarGetType(-(3))', 'VarGetType(-"3")', '-"3"', '-"abc"', '+"3"', 'Not ""', 'Not "0"', 'Not "a"', 'Not 0.0', 'Not Null', 'Not Default', 'Default ? 1 : 2', 'Null ? 1 : 2', 'IsKeyword(Null)', 'IsKeyword(Default)', 'String(Null)', 'String(Default)', 'Int(Null)', 'Int(Default)', 'Number(Null)', 'StringLen(Null)', 'StringLen(Default)']:
    add(x)
seen = set(); res = []
for e in out:
    if e not in seen:
        seen.add(e); res.append(e)
open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exprs.txt'), 'w', encoding='utf-8', newline='\n').write('\n'.join(res) + '\n')
print(len(res), 'expressions')
