"""Traduit un programme AutoIt en Java.

    python3 translator/au3java.py <fichier.au3> <paquet> <dossier de sortie> [--runtime DIR]
        [--avec FICHIER.AU3] [--remplace NOM.AU3=FICHIER.AU3]
    python3 translator/au3java.py --exprs <exprs.txt> <paquet> <dossier de sortie>

Chaque fichier .au3 devient une classe : ses variables globales sont des champs statiques, ses
fonctions des méthodes statiques, et son code de premier niveau la méthode init(). Les règles du
langage (types, opérateurs, tableaux) sont dans runtime/ (rt.Rt), les fonctions intégrées dans les
classes listées par BUILTIN_CLASSES. Rien n'est écrit à la main dans le code produit.
"""
import argparse
import os
import re
import sys

import au3parse

# Classes du runtime où chercher les fonctions intégrées, par priorité. Une fonction de la classe Ov
# remplace celle du jeu (son, manette, fenêtre...).
BUILTIN_CLASSES = ('Bi', 'Fs', 'Sql', 'Mem', 'Gdip', 'Txt', 'Ui', 'Snd')
OVERRIDES = 'Ov'
JAVA_RESERVED = {'int', 'float', 'double', 'long', 'char', 'byte', 'short', 'boolean'}
MACRO_CLASS = 'Mac'

INT, DBL, BOOL, STR, OBJ = 'I', 'D', 'B', 'S', 'O'
JTYPE = {INT: 'int', DBL: 'double', BOOL: 'boolean', STR: 'String', OBJ: 'Object'}
FROM_JAVA = {v: k for k, v in JTYPE.items()}


class E:
    """Expression Java : texte, type statique, et « lue dans une variable » (à copier si on la range)."""
    __slots__ = ('c', 't', 'lv', 'lit')

    def __init__(self, c, t=OBJ, lv=False, lit=None):
        self.c, self.t, self.lv, self.lit = c, t, lv, lit


def jstr(s):
    out = ['"']
    for ch in s:
        o = ord(ch)
        if ch in '"\\':
            out.append('\\' + ch)
        elif ch == '\n':
            out.append('\\n')
        elif ch == '\r':
            out.append('\\r')
        elif ch == '\t':
            out.append('\\t')
        elif o < 32 or o == 127:
            out.append('\\u%04x' % o)
        else:
            out.append(ch)
    return ''.join(out) + '"'


def number(text):
    """Littéral AutoIt -> E."""
    if text[:2].lower() == '0x':
        v = int(text, 16)
        if len(text) - 2 <= 8 or v < 1 << 32:
            v = v - (1 << 32) if v >= 1 << 31 else v
            return E(str(v), INT, lit=v)
        return E('%dL' % (v - (1 << 64) if v >= 1 << 63 else v), 'L', lit=v)
    if re.fullmatch(r'\d+', text):
        v = int(text)
        if v < 1 << 31:
            return E(str(v), INT, lit=v)
        if v < 1 << 63:
            return E('%dL' % v, 'L', lit=v)
    v = float(text)
    return E(repr(v), DBL, lit=v)


class RuntimeIndex:
    """Fonctions, constantes et macros offertes par le runtime, lues dans ses sources Java."""
    SIG = re.compile(r'^    public static (\w+(?:\[\])?) (\w+)\(([^)]*)\)', re.M)
    CONST = re.compile(r'^    public static (?:final )?(int|double|String|Object|boolean) (\w+)(?: = |;)', re.M)

    def __init__(self, dirs):
        self.funcs, self.over, self.macros, self.consts = {}, {}, {}, {}
        self.std = {}
        for cls in BUILTIN_CLASSES:
            for name, sigs in self.scan(dirs, cls).items():
                self.funcs.setdefault(name, sigs)
        self.over = self.scan(dirs, OVERRIDES)
        text = self.read(dirs, MACRO_CLASS)
        for t, name, _ in self.SIG.findall(text):
            self.macros[name.rstrip('_')] = E('%s.%s()' % (MACRO_CLASS, name), FROM_JAVA[t])
        for cls in ('Std',) + BUILTIN_CLASSES:
            for t, name in self.CONST.findall(self.read(dirs, cls)):
                if name == name.lower():
                    self.std.setdefault(name, E('%s.%s' % (cls, name), FROM_JAVA[t]))

    @staticmethod
    def read(dirs, cls):
        for d in dirs:
            p = os.path.join(d, 'rt', cls + '.java')
            if os.path.exists(p):
                return open(p, encoding='utf-8').read()
        return ''

    def scan(self, dirs, cls):
        out = {}
        for ret, name, params in self.SIG.findall(self.read(dirs, cls)):
            types = [p.strip().rsplit(' ', 1)[0] for p in params.split(',') if p.strip()]
            key = name[:-1] if name.endswith('_') and name[:-1] in JAVA_RESERVED else name
            out.setdefault(key, []).append((ret, types, '%s.%s' % (cls, name)))
        return out


class Func:
    def __init__(self, cls, decl):
        self.cls = cls
        self.name, self.line, self.params, self.body = decl
        self.key = self.name.lower()
        self.java = 'f_' + self.key
        self.min = 0
        for i, p in enumerate(self.params):
            if p[2] is None:
                self.min = i + 1


class Global:
    def __init__(self, cls, name):
        self.cls, self.name = cls, name
        self.boxed = False
        self.const = None      # E si constante connue à la traduction


def walk(node, fn):
    """Applique fn à chaque nœud (tuple) de l'arbre."""
    if isinstance(node, tuple):
        fn(node)
        for x in node:
            if isinstance(x, (tuple, list)):
                walk(x, fn)
    elif isinstance(node, list):
        for x in node:
            walk(x, fn)


class Program:
    def __init__(self, runtime):
        self.rt = runtime
        self.files = {}        # chemin réel -> FileUnit
        self.order = []
        self.extra = []        # fichiers traduits avec le programme sans y être inclus
        self.swap = {}         # nom d'un fichier inclus -> fichier traduit à sa place
        self.swapped = set()
        self.funcs = {}
        self.globals = {}
        self.warnings = []
        self.missing = {}
        self.com = {}          # méthode COM -> indices de ses paramètres de sortie

    def warn(self, where, msg):
        self.warnings.append('%s : %s' % (where, msg))

    def load(self, path, root):
        real = os.path.realpath(path)
        if real in self.files:
            return self.files[real]
        fp = au3parse.parse_file(path, os.path.relpath(real, root))
        u = FileUnit(self, fp, real, root)
        self.files[real] = u
        with open(path, encoding='utf-8-sig', errors='replace') as f:
            for name, types in re.findall(r'\b(\w+) hresult\(([^)]*)\)', f.read()):
                self.com[name.lower()] = [i for i, t in enumerate(types.split(';')) if t.endswith('*')]
        for st in fp.top:
            if st[0] == 'include' and not st[3]:
                inc = os.path.join(os.path.dirname(real), st[2].replace('\\', '/'))
                name = os.path.basename(inc)
                if name in self.swap:
                    inc = self.swap[name]
                    self.swapped.add(name)
                if not os.path.exists(inc):
                    raise SystemExit('%s:%d : fichier inclus introuvable : %s' % (fp.name, st[1], st[2]))
                u.includes[st[1]] = self.load(inc, root)
        self.order.append(u)
        for f in fp.funcs:
            fn = Func(u.cls, f)
            if fn.key in self.funcs:
                raise SystemExit('fonction en double : ' + fn.name)
            u.funcs.append(fn)
            self.funcs[fn.key] = fn
        return u

    # ------------------------------------------------------------- analyse globale

    def analyse(self):
        order = []
        seen = set()

        def visit(u):               # ordre d'exécution : celui des #include
            seen.add(u)
            for st in u.fp.top:
                if st[0] == 'include' and st[1] in u.includes and u.includes[st[1]] not in seen:
                    visit(u.includes[st[1]])
                else:
                    self.declare_top(u, st)
        self.exec_order = order
        visit(self.main)
        for u in self.extra:
            visit(u)
        for u in self.order:        # « Global » à l'intérieur d'une fonction
            for f in u.funcs:
                walk(f.body, lambda n, u=u: n and n[0] == 'decl' and n[2] == 'global' and
                     [self.add_global(u, x[0]) for x in n[4]])
        assigned = {}
        for u in self.order:
            for f in u.funcs:
                f.scope = self.local_names(f)
                self.collect_assigned(f.body, f.scope, assigned)
            self.collect_assigned(u.fp.top, set(), assigned)
        for g in self.globals.values():
            if g.const is not None and assigned.get(g.name, 0) > 0:
                g.const = None
        # ByRef : toute variable passée au moins une fois par référence est rangée dans une Ref.
        for u in self.order:
            for f in u.funcs:
                f.boxed = {p[0] for p in f.params if p[1]}
                self.collect_boxed(f.body, f.scope, f.boxed)
            self.collect_boxed(u.fp.top, set(), None)

    def declare_top(self, u, st):
        def one(n):
            if not n:
                return
            if n[0] == 'decl' and len(n) == 5:
                for name, dims, init in n[4]:
                    g = self.add_global(u, name)
                    if n[3] and dims is None and init is not None and n is st:
                        g.const = self.constant(init)
            elif n[0] == 'enum':
                for name, v in enum_values(n, self):
                    g = self.add_global(u, name)
                    g.const = E(str(v), INT, lit=v)
            elif n[0] == 'assign' and n[2][0] == 'var':
                self.add_global(u, n[2][1])
            elif n[0] in ('for', 'forin') and isinstance(n[1], int):
                self.add_global(u, n[2])
            elif n[0] == 'redim':
                for x in n[2]:
                    self.add_global(u, x[0])
        walk(st, one)

    def add_global(self, u, name):
        g = self.globals.get(name)
        if g is None:
            g = self.globals[name] = Global(u.cls, name)
            u.globals.append(g)
        return g

    def constant(self, e):
        """Valeur connue à la traduction, ou None."""
        k = e[0]
        if k == 'num':
            return number(e[1])
        if k == 'str':
            return E(jstr(e[1]), STR, lit=e[1])
        if k == 'kw' and e[1] in ('true', 'false'):
            return E(e[1], BOOL, lit=e[1] == 'true')
        if k == 'paren':
            return self.constant(e[1])
        if k == 'var':
            g = self.globals.get(e[1])
            return g.const if g else None
        if k == 'un' and e[1] == '-':
            if e[2] == ('num', '2147483648'):
                return E(str(-(1 << 31)), INT, lit=-(1 << 31))
            c = self.constant(e[2])
            if c and c.t in (INT, DBL) and c.lit != 0 and c.lit != -(1 << 31):
                return E(repr(-c.lit) if c.t == DBL else str(-c.lit), c.t, lit=-c.lit)
        if k == 'bin' and e[1] in ('+', '-', '*'):
            a, b = self.constant(e[2]), self.constant(e[3])
            if a and b and a.t == b.t == INT:
                v = a.lit + b.lit if e[1] == '+' else a.lit - b.lit if e[1] == '-' else a.lit * b.lit
                if -(1 << 31) <= v < 1 << 31:
                    return E(str(v), INT, lit=v)
        return None

    def local_names(self, f):
        """Variables locales d'une fonction."""
        names = {p[0] for p in f.params}
        glob = set()

        def one(n):
            if not n:
                return
            if n[0] == 'decl' and len(n) == 5 and n[2] == 'global':
                glob.update(x[0] for x in n[4])
            elif n[0] == 'decl' and len(n) == 5:
                names.update(x[0] for x in n[4])
            elif n[0] == 'enum':
                names.update(x[0] for x in n[4])
            elif n[0] in ('for', 'forin') and isinstance(n[1], int):
                names.add(n[2])
        walk(f.body, one)

        def assigned(n):
            if n and n[0] == 'assign' and n[2][0] == 'var' and n[2][1] not in self.globals:
                names.add(n[2][1])
        walk(f.body, assigned)
        hidden = {n for n in names if n in self.globals} - {p[0] for p in f.params}
        if hidden:       # AutoIt lit la globale jusqu'à la déclaration locale : cas non traduit
            self.warn(f.name, 'locales homonymes de globales : ' + ', '.join(sorted(hidden)))
        return names - glob

    def collect_assigned(self, body, scope, out):
        def one(n):
            if not n:
                return
            name = None
            if n[0] == 'assign':
                t = n[2]
                while t[0] in ('idx', 'dot'):
                    t = t[1]
                name = t[1] if t[0] == 'var' else None
            elif n[0] in ('for', 'forin') and isinstance(n[1], int):
                name = n[2]
            if name and name not in scope:
                out[name] = out.get(name, 0) + 1
            if n[0] == 'redim':
                for x in n[2]:
                    out[x[0]] = 1
        walk(body, one)

    def byref_args(self, n):
        """Indices des arguments ByRef d'un appel."""
        f = self.funcs.get(n[1])
        if n[1] in self.rt.over or f is None:
            sigs = self.rt.over.get(n[1]) or self.rt.funcs.get(n[1]) or []
            return [i for s in sigs if len(s[1]) == len(n[2]) for i, t in enumerate(s[1]) if t == 'Ref']
        return [i for i, p in enumerate(f.params) if p[1] and i < len(n[2])]

    def com_outputs(self, n):
        """Indices des paramètres de sortie (« ptr* », « dword* ») d'une méthode COM, lus dans la description de l'interface."""
        return [i for i in self.com.get(n[1][2].lower(), []) if i < len(n[2])]

    def collect_boxed(self, body, scope, boxed):
        def one(n):
            com = n and n[0] == 'callv' and n[1][0] == 'dot'
            if com or n and n[0] == 'call' and isinstance(n[1], str):
                for i in self.com_outputs(n) if com else self.byref_args(n):
                    a = n[2][i]
                    if a[0] == 'var':
                        if a[1] in scope:
                            boxed.add(a[1])
                        elif a[1] in self.globals:
                            self.globals[a[1]].boxed = True
                            self.globals[a[1]].const = None
        walk(body, one)


def enum_values(n, prog):
    op, step = n[3]
    step = int(step)
    v = None
    for name, _, init in n[4]:
        if init is not None:
            c = prog.constant(init)
            if c is None or c.t != INT:
                raise SystemExit('Enum : valeur non constante pour $' + name)
            v = c.lit
        elif v is None:
            v = 1 if op == '*' else 0
        else:
            v = v * step if op == '*' else v - step if op == '-' else v + step
        yield name, v


class FileUnit:
    def __init__(self, prog, fp, path, root):
        self.prog, self.fp, self.path = prog, fp, path
        rel = os.path.splitext(os.path.relpath(path, root))[0]
        rel = re.sub(r'^\.\./', '', rel.replace('\\', '/')).replace('../', '')
        self.cls = '_'.join(x[:1].upper() + x[1:] for x in re.split(r'[^A-Za-z0-9]+', rel) if x)
        self.includes, self.funcs, self.globals = {}, [], []


class ClassWriter:
    """Produit le Java d'un fichier."""

    MAX_LEAVES = 600           # au-delà, un tableau littéral est construit par plusieurs méthodes

    def __init__(self, prog, unit):
        self.p, self.u = prog, unit
        self.pool, self.fields, self.extra = {}, [], []
        self.n = 0
        self.elements = None

    def where(self, line=None):
        return '%s:%s' % (self.u.fp.name, line or self.line)

    def uid(self):
        self.n += 1
        return self.n

    # ------------------------------------------------------------------ valeurs

    def const(self, code):
        name = self.pool.get(code)
        if name is None:
            name = self.pool[code] = 'k%d' % len(self.pool)
        return name

    def obj(self, e, keep=True):
        """Vers Object ; keep : la valeur sera rangée quelque part (copie des tableaux)."""
        if e.t == OBJ:
            return 'Rt.cp(%s)' % e.c if e.lv and keep else e.c
        if e.t == STR:
            return e.c
        if e.t == 'L':
            return self.const('Long.valueOf(%s)' % e.c)
        if e.lit is not None:
            if e.t == INT and -1024 <= e.lit < 7000:
                return 'Rt.b(%s)' % e.c
            if e.t in (INT, DBL):
                return self.const('%s.valueOf(%s)' % ('Integer' if e.t == INT else 'Double', e.c))
        return 'Rt.b(%s)' % e.c

    def as_int(self, e):
        return e.c if e.t == INT else 'Rt.i(%s)' % (e.c if e.t in (DBL, OBJ) else self.obj(e, False))

    def as_dbl(self, e):
        return e.c if e.t == DBL else 'Rt.d(%s)' % (e.c if e.t == INT else self.obj(e, False))

    def as_str(self, e):
        return e.c if e.t == STR else 'Rt.s(%s)' % (e.c if e.t in (INT, DBL, BOOL) else self.obj(e, False))

    def as_bool(self, e):
        if e.t == BOOL:
            return e.c
        if e.t == INT:
            return '(%s != 0)' % e.c
        return 'Rt.t(%s)' % self.obj(e, False)

    # ------------------------------------------------------------------ expressions

    def ex(self, e):
        return getattr(self, 'x_' + e[0])(*e[1:])

    def x_num(self, v):
        return number(v)

    def x_str(self, v):
        return E(jstr(v), STR, lit=v)

    def x_kw(self, v):
        if v in ('true', 'false'):
            return E(v, BOOL)
        return E('Kw.' + v.upper())

    def x_paren(self, e):
        return self.ex(e)

    def x_var(self, name):
        if name in self.scope:
            if name in self.prim:
                return self.prim[name]
            v = self.localname(name)
            return E(v + '.v' if name in self.boxed else v, lv=True)
        g = self.p.globals.get(name)
        if g is None:
            c = self.p.rt.std.get(name)
            if c:
                return c
            self.p.missing.setdefault('$' + name, []).append(self.where())
            return E('Rt.missing(%s)' % jstr('$' + name))
        if g.const is not None:
            return g.const
        v = self.globalname(g)
        return E(v + '.v' if g.boxed else v, lv=True)

    def globalname(self, g):
        return ('' if g.cls == self.u.cls else g.cls + '.') + 'v_' + g.name

    def localname(self, name):
        return ('s%d_%s' % (self.fid, name)) if name in self.statics else 'v_' + name

    def x_mac(self, name):
        if name == 'error':
            return E('Rt.err', INT)
        if name == 'extended':
            return E('Rt.ext', INT)
        m = self.p.rt.macros.get(name)
        if m:
            return m
        self.p.missing.setdefault('@' + name, []).append(self.where())
        return E('Rt.missing(%s)' % jstr('@' + name))

    def x_fn(self, name):
        if name not in self.p.funcs and name not in self.p.rt.funcs:
            self.p.missing.setdefault(name, []).append(self.where())
        return E('Rt.fn(%s)' % jstr(name))

    def x_tern(self, c, a, b):
        c, a, b = self.as_bool(self.ex(c)), self.ex(a), self.ex(b)
        if a.t == b.t and a.t != 'L':
            return E('(%s ? %s : %s)' % (c, a.c, b.c), a.t, a.lv or b.lv)
        return E('(%s ? (Object) %s : (Object) %s)' % (c, self.obj(a, False), self.obj(b, False)), OBJ, a.lv or b.lv)

    def x_un(self, op, e):
        if op == 'not':
            return E('!' + self.as_bool(self.ex(e)), BOOL)
        c = self.p.constant(('un', op, e)) if e[0] == 'num' else None
        if c is not None:
            return c
        e = self.ex(e)
        if op == '+':
            return e
        if e.t == DBL:
            return E('(- %s)' % e.c, DBL)
        return E('Rt.neg(%s)' % self.obj(e, False))

    ARITH = {'+': 'add', '-': 'sub', '*': 'mul'}

    def x_bin(self, op, a, b):
        if op in ('and', 'or'):
            return E('(%s %s %s)' % (self.as_bool(self.ex(a)), '&&' if op == 'and' else '||',
                                     self.as_bool(self.ex(b))), BOOL)
        a, b = self.ex(a), self.ex(b)
        if op == '&':
            if a.t == b.t == OBJ:
                return E('Rt.cat(%s, %s)' % (a.c, b.c))
            return E('(%s + %s)' % (self.as_str(a), self.as_str(b)), STR)
        if op == '/':
            if b.lit:
                return E('(%s / %s)' % (self.as_dbl(a), self.as_dbl(b)), DBL)
            return E('Rt.div(%s, %s)' % (self.as_dbl(a), self.as_dbl(b)), DBL)
        if op == '^':
            return E('Rt.pow(%s, %s)' % (self.obj(a, False), self.obj(b, False)))
        if op in self.ARITH:
            if a.lit is not None and b.lit is not None and a.t == b.t == INT:
                v = {'+': a.lit + b.lit, '-': a.lit - b.lit, '*': a.lit * b.lit}[op]
                if -(1 << 31) <= v < 1 << 31:
                    return E(str(v), INT, lit=v)
            if a.t == DBL or (b.t == DBL and a.t == INT):
                return E('(%s %s %s)' % (self.as_dbl(a), op, self.as_dbl(b)), DBL)
            if b.t == DBL and not (op == '*' and a.t == OBJ):
                return E('(%s %s %s)' % (self.as_dbl(a), op, b.c), DBL)
            return E('Rt.%s(%s, %s)' % (self.ARITH[op], self.num_arg(a), self.num_arg(b)))
        return E(self.compare(op, a, b), BOOL)

    def num_arg(self, e):
        return e.c if e.t == INT else self.obj(e, False)

    def compare(self, op, a, b):
        num = a.t in (INT, DBL) and b.t in (INT, DBL)
        if num:
            return '(%s %s %s)' % (a.c, {'=': '==', '<>': '!='}.get(op, op), b.c)
        x, y = self.num_arg(a), self.num_arg(b)
        if op == '==':
            return 'Rt.seq(%s, %s)' % (self.obj(a, False), self.obj(b, False))
        if op in ('=', '<>'):
            if a.t == BOOL and b.t == BOOL:
                return '(%s %s %s)' % (a.c, '==' if op == '=' else '!=', b.c)
            return ('' if op == '=' else '!') + 'Rt.eq(%s, %s)' % (x, y)
        if op in ('<', '>='):
            return ('' if op == '<' else '!') + 'Rt.lt(%s, %s)' % (x, y)
        return ('' if op == '>' else '!') + 'Rt.lt(%s, %s)' % (y, x)

    def x_idx(self, base, index):
        return E('Rt.get(%s, %s)' % (self.ex(base).c, self.index(index)), lv=True)

    def index(self, index):
        xs = [self.ex(i) for i in index]
        if len(xs) == 1:
            return xs[0].c if xs[0].t == INT else self.obj(xs[0], False)
        if any(x.t == STR for x in xs):
            return ', '.join(self.obj(x, False) for x in xs)
        return ', '.join(self.as_int(x) for x in xs)

    def x_dot(self, base, name):
        return E('Mem.dot(%s, %s)' % (self.ex(base).c, jstr(name)), lv=True)

    def x_callv(self, f, args):
        out = self.p.com_outputs((None, f, args)) if f[0] == 'dot' else ()
        a = [self.byref(x) if i in out else self.obj(self.ex(x)) for i, x in enumerate(args)]
        if f[0] == 'dot':
            return E('Mem.dotcall(%s)' % ', '.join([self.ex(f[1]).c, jstr(f[2])] + a))
        return E('Rt.call(%s)' % ', '.join([self.ex(f).c] + a))

    def x_arr(self, items):
        return E('new Object[] {%s}' % ', '.join(self.obj(self.ex(x)) for x in items))

    def x_call(self, name, args):
        f = self.p.funcs.get(name)
        if name in self.p.rt.over or f is None:
            return self.builtin(name, args)
        if not f.min <= len(args) <= len(f.params):
            self.p.warn(self.where(), '%s : %d arguments' % (f.name, len(args)))
            return E('Rt.missing(%s)' % jstr(f.name + '/%d' % len(args)))
        out = [self.byref(a) if p[1] else self.obj(self.ex(a)) for a, p in zip(args, f.params)]
        return E('%s%s(%s)' % ('' if f.cls == self.u.cls else f.cls + '.', f.java, ', '.join(out)))

    def byref(self, a):
        if a[0] == 'var':
            name = a[1]
            if name in self.scope and name in self.boxed:
                return self.localname(name)
            g = self.p.globals.get(name)
            if name not in self.scope and g is not None and g.boxed:
                return self.globalname(g)
        if a[0] in ('idx', 'dot'):
            self.p.byref_elements += 1
            if self.elements is None:
                self.p.warn(self.where(), 'élément passé par référence hors d\'un appel simple')
            elif a[0] == 'idx':
                r = 'r%d' % self.uid()
                self.emit('final Ref %s = new Ref(%s);' % (r, self.ex(a).c))
                self.elements.append(('assign', self.line, a, '=', ('java', r + '.v')))
                return r
        return 'new Ref(%s)' % self.obj(self.ex(a))

    def builtin(self, name, args):
        sigs = self.p.rt.over.get(name) or self.p.rt.funcs.get(name) or []
        xs = [self.ex(a) for a in args]
        best = None
        for ret, types, java in sigs:
            var = bool(types) and types[-1].endswith('...')
            fixed = len(types) - var
            if len(xs) == fixed or (var and len(xs) >= fixed):
                score = sum(t == JTYPE.get(x.t) for t, x in zip(types, xs)) - 10 * var
                if best is None or score > best[0]:
                    best = (score, ret, types, java, var)
        if best is None:
            self.p.missing.setdefault(name, []).append(self.where() + ('' if not sigs else ' (%d arg.)' % len(xs)))
            return E('Rt.missing(%s)' % ', '.join([jstr(name)] + [self.obj(x, False) for x in xs]))
        _, ret, types, java, var = best
        out = []
        for i, x in enumerate(xs):
            t = types[-1][:-3] if var and i >= len(types) - 1 else types[i]
            out.append(self.byref(args[i]) if t == 'Ref' else self.coerce(x, t))
        return E('%s(%s)' % (java, ', '.join(out)), FROM_JAVA.get(ret, 'V' if ret == 'void' else OBJ))

    def coerce(self, x, t):
        if t == 'int':
            return self.as_int(x)
        if t == 'double':
            return self.as_dbl(x)
        if t == 'String':
            return self.as_str(x)
        if t == 'boolean':
            return self.as_bool(x)
        if t == 'long':
            return 'Rt.l(%s)' % self.obj(x, False)
        return self.obj(x)

    # ------------------------------------------------------------------ instructions

    def emit(self, s):
        self.out.append('    ' * self.depth + s)

    def block(self, body):
        self.depth += 1
        for st in body:
            self.line = st[1]
            getattr(self, 's_' + st[0])(*st[2:])
        self.depth -= 1

    def s_include(self, name, std):
        pass

    def store(self, name, value):
        """Range une expression Java de type Object dans une variable."""
        if name in self.scope:
            v = self.localname(name)
            boxed = name in self.boxed
        else:
            g = self.p.globals.get(name)
            if g is None:
                self.p.warn(self.where(), 'variable inconnue $' + name)
                return
            v, boxed = self.globalname(g), g.boxed
        self.emit('%s%s = %s;' % (v, '.v' if boxed else '', value))

    def s_decl(self, scope, const, items):
        for name, dims, init in items:
            if name in self.consts or (self.top and self.p.globals[name].const is not None):
                continue
            static = scope == 'static' and not self.top
            if static:
                flag = 'i%d_%s' % (self.fid, name)
                self.fields.append('private static boolean %s;' % flag)
                self.emit('if (!%s) {' % flag)
                self.depth += 1
                self.emit('%s = true;' % flag)
            if dims is not None:
                self.store(name, self.array(dims, init))
            elif init is not None:
                self.store(name, self.array([None], init) if init[0] == 'arr' else self.obj(self.ex(init)))
            if static:
                self.depth -= 1
                self.emit('}')

    def array(self, dims, init):
        if init is None:
            if dims == [None]:
                return 'new AMap()'
            return 'new Arr(%s)' % ', '.join(self.as_int(self.ex(d)) for d in dims)
        d = ['-1' if x is None else self.as_int(self.ex(x)) for x in dims]
        if init[0] != 'arr':                       # Local $a[n] = valeur
            return self.obj(self.ex(init))
        return 'Rt.init(%s, %s)' % (self.big(init), ', '.join(d))

    def big(self, init):
        """Tableau littéral ; les très grands sont construits par des méthodes annexes."""
        leaves = [0]
        walk(init, lambda n: leaves.__setitem__(0, leaves[0] + 1))
        if leaves[0] < self.MAX_LEAVES or not self.top:
            return self.ex(init).c
        k = self.uid()
        rows, chunks, size = init[1], [[]], 0
        for i, r in enumerate(rows):
            n = [0]
            walk(r, lambda _: n.__setitem__(0, n[0] + 1))
            if size and size + n[0] > self.MAX_LEAVES:
                chunks.append([])
                size = 0
            chunks[-1].append('        a[%d] = %s;' % (i, self.big(r) if r[0] == 'arr' else self.obj(self.ex(r))))
            size += n[0]
        self.extra.append('    private static Object[] t%d() {\n        Object[] a = new Object[%d];\n%s\n        return a;\n    }' % (
            k, len(rows), '\n'.join('        t%d_%d(a);' % (k, j) for j in range(len(chunks)))))
        for j, c in enumerate(chunks):
            self.extra.append('    private static void t%d_%d(Object[] a) {\n%s\n    }' % (k, j, '\n'.join(c)))
        return 't%d()' % k

    def s_enum(self, scope, step, items):
        pass                                        # valeurs connues : x_var les recopie

    def s_assign(self, target, op, value):
        if target[0] == 'var':
            name = target[1]
            if op == '&=' and name in self.builders:
                b, v = self.builders[name], self.localname(name)
                self.emit('if (%s == null) %s = new StringBuilder(Rt.s(%s));' % (b, b, v))
                self.emit('%s.append(%s);' % (b, self.as_str(self.ex(value))))
                return
            if op == '=':
                v = self.array([None], value) if value[0] == 'arr' else self.obj(self.ex(value))
            else:
                v = self.obj(self.x_bin(op[0], target, value), False)
            self.store(name, v)
            return
        if target[0] == 'dot':
            v = value if op == '=' else ('bin', op[0], target, value)
            self.emit('Mem.dotset(%s, %s, %s);' % (self.ex(target[1]).c, jstr(target[2]), self.obj(self.ex(v))))
            return
        base, index = target[1], target[2]
        if base[0] == 'idx' or base[0] == 'dot':
            self.p.warn(self.where(), 'affectation dans un tableau imbriqué')
        # AutoIt calcule les indices d'un tableau deux fois : une avant la valeur (résultat oublié), une après.
        # Une clé de Map n'est calculée qu'une fois.
        if any(self.effects(i) for i in index):
            self.emit('if (Rt.isArr(%s)) Rt.nop(%s);' % (self.ex(base).c, ', '.join(self.obj(self.ex(i), False) for i in index)))
        if self.effects(value) and value[0] != 'arr' and not all(self.stable(i) for i in index):
            value = self.keep(value)
        if op != '=':
            index = [self.keep(i) if self.effects(i) else i for i in index]
            value = ('bin', op[0], ('idx', base, index), value)
        v = self.array([None], value) if value[0] == 'arr' else self.obj(self.ex(value))
        self.emit('Rt.set(%s, %s, %s);' % (self.ex(base).c, self.index(index), v))

    IMPURE = {'random', 'srandom', 'call', 'execute', 'assign', 'dllcall', 'dllcalladdress', 'dllstructsetdata', 'timerinit',
              'fileread', 'filereadline', 'filewrite', 'filewriteline', 'filefindnextfile', 'setextended', 'seterror'}

    def effects(self, e):
        """Vrai si calculer cette expression peut changer autre chose (fonction du jeu, tirage, appel système)."""
        found = []
        walk(e, lambda n: n and (n[0] == 'callv' or n[0] == 'call' and (n[1] in self.p.funcs or n[1] in self.IMPURE)) and found.append(1))
        return bool(found)

    def stable(self, e):
        """Vrai si le calcul de la valeur affectée ne peut pas changer cet indice, ni lui @error."""
        found = []
        walk(e, lambda n: n and (n[0] in ('call', 'callv', 'macro', 'idx', 'dot') or n[0] == 'var' and n[1] not in self.consts
                                 and (n[1] not in self.scope or n[1] in self.boxed)) and found.append(1))
        return not found

    def keep(self, e):
        """Calcule une expression maintenant et la garde dans une variable Java."""
        t = 'x%d' % self.uid()
        self.emit('Object %s = %s;' % (t, self.obj(self.ex(e))))
        return ('java', t)

    def x_java(self, code):
        return E(code)

    def s_redim(self, items):
        for name, dims, _ in items:
            self.store(name, 'Rt.redim(%s, %s)' % (self.x_var(name).c, ', '.join(self.as_int(self.ex(d)) for d in dims)))

    def s_expr(self, e):
        self.elements = []
        x = self.ex(e)
        after, self.elements = self.elements, None
        while e[0] == 'paren':
            e = e[1]
        if e[0] in ('call', 'callv'):
            if self.top and self.p.guard and self.u is self.p.main:
                self.emit('Rt.guard(%s, () -> %s);' % (jstr(str(e[1])), x.c))
                return
            self.emit(x.c + ';')
            for st in after:
                self.s_assign(*st[2:])
        else:
            self.emit('Rt.nop(%s);' % self.obj(x, False))

    def s_return(self, e):
        if self.top:
            self.emit('if (Rt.yes) return;')
            return
        if e is None:
            self.emit('if (true) return Rt.%s(Rt.b(0));' % self.ret)
            return
        x = self.ex(e)
        dying = e[0] == 'var' and e[1] in self.scope and e[1] not in self.statics and e[1] not in self.boxed
        if x.t == 'V':
            self.emit(x.c + ';')
            x = E('Rt.b(1)')
        self.emit('if (true) return Rt.%s(%s);' % (self.ret, self.obj(x, not dying)))

    def s_exit(self, e):
        self.emit('if (true) throw Rt.exit(%s);' % ('0' if e is None else self.as_int(self.ex(e))))

    def jump(self, word, e):
        n = 1 if e is None else int(e[1])
        label = self.loops[-n]
        label[1] = True
        self.emit('if (true) %s %s;' % (word, label[0]))

    def s_exitloop(self, e):
        self.jump('break', e)

    def s_continueloop(self, e):
        self.jump('continue', e)

    def s_if(self, branches, other):
        for i, (cond, body) in enumerate(branches):
            c = self.as_bool(self.ex(cond))
            c = c if c.startswith('(') and self.closes(c) else '(%s)' % c
            self.emit('%sif %s {' % ('} else ' if i else '', c))
            self.block(body)
        if other:
            self.emit('} else {')
            self.block(other)
        self.emit('}')

    @staticmethod
    def closes(c):
        """La parenthèse ouvrante de c se ferme-t-elle à la fin ?"""
        depth, quote, i = 0, False, 0
        while i < len(c):
            ch = c[i]
            if quote:
                if ch == '\\':
                    i += 1
                elif ch == '"':
                    quote = False
            elif ch == '"':
                quote = True
            elif ch == '(':
                depth += 1
            elif ch == ')':
                depth -= 1
                if depth == 0:
                    return i == len(c) - 1
            i += 1
        return False

    def appended(self, body, cond):
        """Textes locaux que la boucle ne fait qu'allonger (« $s &= ... ») : un StringBuilder évite de
        recopier tout le texte à chaque tour."""
        if any(n[2] is not None for n in find(body, 'exitloop') + find(body, 'continueloop')):
            return []
        names = {}
        for n in find(body, 'assign'):
            if n[2][0] == 'var' and n[3] == '&=':
                names[n[2][1]] = names.get(n[2][1], 0) + 1
        return [x for x, k in sorted(names.items())
                if x in self.scope and x not in self.boxed and x not in self.statics and x not in self.builders
                and self.count(x, body) == k and not self.touched(x, body, ('&=',)) and not self.count(x, cond)]

    def loop(self, head, body, tail='}', before=None, cond=()):
        label = ['L%d' % self.uid(), False]
        built = self.appended(body, list(cond))
        for x in built:
            self.builders[x] = 'b%d_%s' % (self.uid(), x)
            self.emit('StringBuilder %s = null;' % self.builders[x])
        self.run_loop(label, head, body, tail, before)
        for x in built:
            b = self.builders.pop(x)
            self.emit('if (%s != null) %s = %s.toString();' % (b, self.localname(x), b))

    def run_loop(self, label, head, body, tail, before):
        at = len(self.out)
        self.emit(head)
        self.loops.append(label)
        if before:
            self.depth += 1
            for b in before:
                self.emit(b)
            self.depth -= 1
        self.block(body)
        self.loops.pop()
        self.emit(tail)
        if label[1]:
            self.out[at] = self.out[at].replace(head, label[0] + ': ' + head)

    def s_while(self, e, body):
        c = self.as_bool(self.ex(e))
        self.loop('while (%s) {' % ('Rt.yes' if c in ('(1 != 0)', 'true') else c), body, cond=[e])

    def s_do(self, e, body):
        c = self.as_bool(self.ex(e))
        self.loop('do {', body, '} while (!%s);' % c, cond=[e])

    def touched(self, name, body, allowed=()):
        """La variable est-elle modifiée dans ce bloc ?"""
        hit = []

        def one(n):
            if not n:
                return
            if n[0] == 'assign' and n[2] == ('var', name) and n[3] not in allowed:
                hit.append(1)
            elif n[0] in ('for', 'forin') and isinstance(n[1], int) and n[2] == name:
                hit.append(1)
            elif n[0] == 'decl' and any(x[0] == name for x in n[4]):
                hit.append(1)
        walk(body, one)
        return bool(hit)

    def s_for(self, name, a, b, step, body):
        start, end = self.ex(a), self.ex(b)
        inc = self.ex(step) if step is not None else E('1', INT, lit=1)
        k = self.uid()
        local = name in self.scope and name not in self.boxed and name not in self.statics
        if start.t == INT and inc.t == INT and inc.lit and local and not self.touched(name, body):
            i = 'i%d' % k
            up = inc.lit > 0
            bound = end.c if end.t == INT and end.lit is not None else 'e%d' % k
            if bound != end.c:
                self.emit('%s %s = %s;' % ('int' if end.t == INT else 'double', bound,
                                           end.c if end.t == INT else self.as_dbl(end)))
            self.emit('int %s = %s;' % (i, start.c))
            outside = self.uses[name] > self.count(name, body) + 1
            head = 'for (; %s %s %s; %s += %d) {' % (i, '<=' if up else '>=', bound, i, inc.lit)
            old = self.prim.get(name)
            self.prim[name] = E(i, INT)
            store = '%s = Rt.b(%s);' % (self.localname(name), i)
            self.loop(head, body, before=[store] if outside else None)
            if old is None:
                del self.prim[name]
            else:
                self.prim[name] = old
            if outside:
                self.emit(store)
            return
        var = self.x_var(name).c
        self.emit('Object e%d = %s;' % (k, self.obj(end, False)))
        self.store(name, self.obj(start))
        if inc.lit is not None:
            test = '!Rt.lt(e%d, %s)' % (k, var) if inc.lit >= 0 else '!Rt.lt(%s, e%d)' % (var, k)
            by = self.num_arg(inc)
        else:
            self.emit('Object s%d_ = %s;' % (k, self.obj(inc, False)))
            test = 'Rt.lt(s%d_, 0) ? !Rt.lt(%s, e%d) : !Rt.lt(e%d, %s)' % (k, var, k, k, var)
            by = 's%d_' % k
        self.loop('for (; %s; %s = Rt.add(%s, %s)) {' % (test, var, var, by), body)

    def count(self, name, body):
        n = [0]
        walk(body, lambda t: t == ('var', name) and n.__setitem__(0, n[0] + 1))
        return n[0]

    def s_forin(self, name, e, body):
        k = self.uid()
        var = self.x_var(name).c
        self.loop('for (Object o%d : Rt.each(%s)) {' % (k, self.ex(e).c), body, before=['%s = Rt.cp(o%d);' % (var, k)])

    def s_switch(self, subject, cases):
        s = self.ex(subject)
        t = 'w%d' % self.uid()
        self.emit('%s %s = %s;' % ('Object' if s.t == 'L' else JTYPE[s.t], t, self.obj(s, False) if s.t == 'L' else s.c))
        v = E(t, OBJ if s.t == 'L' else s.t)

        def test(tests):
            out = []
            for a, b in tests:
                if b is None:
                    out.append(self.compare('=', v, self.ex(a)))
                else:
                    out.append('(%s && %s)' % (self.compare('>=', v, self.ex(a)), self.compare('<=', v, self.ex(b))))
            return ' || '.join(out)
        self.cases([(tests and test(tests), body) for tests, body in cases])

    def s_select(self, subject, cases):
        self.cases([(tests and self.as_bool(self.ex(tests[0][0])), body) for tests, body in cases])

    def cases(self, cases):
        """« Case Else » n'est autorisé qu'en dernier."""
        first = True
        for cond, body in cases:
            if cond is None:
                self.emit('{' if first else '} else {')
            else:
                self.emit('%sif (%s) {' % ('' if first else '} else ', cond))
            first = False
            self.block(body)
        if cases:
            self.emit('}')

    # ------------------------------------------------------------------ fonctions

    def begin(self, top):
        self.out, self.depth, self.top = [], 1, top
        self.scope, self.boxed, self.statics, self.prim, self.consts, self.loops = set(), set(), set(), {}, set(), []
        self.uses, self.builders = {}, {}

    def function(self, f):
        self.begin(False)
        self.fid = self.uid()
        self.scope, self.boxed = f.scope, f.boxed
        self.line = f.line
        sets = [n for n in find(f.body, 'call') if n[1] in ('seterror', 'setextended')]
        self.ret = 'ret' if sets else 'ret0'
        self.locals_info(f)
        params = [p[0] for p in f.params]
        sig = ', '.join('%s v_%s' % ('Ref' if p[1] else 'Object', p[0] + ('_' if not p[1] and p[0] in f.boxed else ''))
                        for p in f.params)
        body_start = len(self.out)
        for p in f.params:
            if not p[1] and p[0] in f.boxed:
                self.emit('    final Ref v_%s = new Ref(v_%s_);' % (p[0], p[0]))
        for name in sorted(f.scope - set(params) - self.consts):
            if name in self.statics:
                self.fields.append('private static %s;' % (
                    'final Ref s%d_%s = new Ref()' % (self.fid, name) if name in f.boxed
                    else 'Object s%d_%s = ""' % (self.fid, name)))
            elif name in f.boxed:
                self.emit('    final Ref v_%s = new Ref();' % name)
            else:
                self.emit('    Object v_%s = "";' % name)
        self.emit('    Rt.enter();')
        self.block(f.body)
        body = self.out[body_start:]
        for u in range(f.min, len(f.params)):       # paramètres facultatifs : une surcharge par nombre d'arguments
            args = ['v_' + p[0] for p in f.params[:u]]
            dflt = []
            self.scope, self.boxed = set(), set()
            for p in f.params[u:]:
                d = self.obj(self.ex(p[2]))
                dflt.append('new Ref(%s)' % d if p[1] else d)
            self.extra.append('    public static Object %s(%s) {\n        return %s(%s);\n    }' % (
                f.java, ', '.join('%s v_%s' % ('Ref' if p[1] else 'Object', p[0]) for p in f.params[:u]),
                f.java, ', '.join(args + dflt)))
        return ['    /** %s, ligne %d. */' % (f.name, f.line), '    public static Object %s(%s) {' % (f.java, sig)] + \
            body + ['        return Rt.%s(Rt.b(0));' % self.ret, '    }', '']

    def locals_info(self, f):
        """Constantes et variables Static de la fonction, nombre d'emplois de chaque variable."""
        decls, assigned = {}, set()

        def one(n):
            if not n:
                return
            if n[0] == 'decl' and len(n) == 5 and n[2] != 'global':
                for x in n[4]:
                    decls.setdefault(x[0], []).append((n, x))
                    if n[2] == 'static':
                        self.statics.add(x[0])
            elif n[0] == 'enum':
                for name, v in enum_values(n, self.p):
                    self.prim[name] = E(str(v), INT, lit=v)
                    self.consts.add(name)
            elif n[0] == 'assign' and n[2][0] == 'var':
                assigned.add(n[2][1])
            elif n[0] in ('for', 'forin') and isinstance(n[1], int):
                assigned.add(n[2])
            elif n[0] == 'redim':
                assigned.update(x[0] for x in n[2])
            if n[0] == 'var' and len(n) == 2:
                self.uses[n[1]] = self.uses.get(n[1], 0) + 1
        walk(f.body, one)
        for name, ds in decls.items():
            (n, x) = ds[0]
            if len(ds) == 1 and n[3] and x[1] is None and x[2] and name not in assigned and name not in f.boxed:
                c = self.p.constant(x[2])
                if c is not None and not any(v[1] in f.scope for v in find(x[2], 'var')):
                    self.prim[name] = c
                    self.consts.add(name)
                    self.statics.discard(name)
        for name in f.scope:
            self.uses.setdefault(name, 0)
        for n in find(f.body, 'for'):
            self.uses[n[2]] = self.uses.get(n[2], 0) + 1

    def generate(self, package):
        u, p = self.u, self.p
        methods = []
        for f in u.funcs:
            methods += self.function(f)
        inits, size = [], 0
        self.begin(True)
        self.fid = 0

        def flush():
            if self.out:
                k = len(inits)
                inits.append('init%d();' % k)
                self.extra.append('    private static void init%d() {\n%s\n    }' % (k, '\n'.join(self.out)))
                self.out = []
        for st in u.fp.top:
            if st[0] == 'include':
                if st[1] in u.includes:
                    flush()
                    inits.append('%s.init();' % u.includes[st[1]].cls)
                continue
            self.block([st])
            if sum(map(len, self.out)) > 12000:
                flush()
        flush()
        head = ['// Produit par translator/au3java.py depuis %s : ne pas modifier.' % u.fp.name,
                'package %s;' % package, '', 'import rt.*;', '',
                '@SuppressWarnings("all")', 'public final class %s {' % u.cls]
        for g in u.globals:
            if g.const is None:
                head.append('    public static %s;' % ('final Ref v_%s = new Ref()' % g.name if g.boxed
                                                       else 'Object v_%s = ""' % g.name))
        head += ['    ' + x for x in self.fields]
        head += ['    private static final Object %s = %s;' % (n, c) for c, n in self.pool.items()]
        head += ['    private static boolean done;', '',
                 '    public static void init() {', '        if (done) return;', '        done = true;']
        if u.funcs:
            spec = ['%s,%d,%d' % (f.key, f.min, len(f.params)) for f in u.funcs]
            parts = ['']
            for s in spec:
                if len(parts[-1]) > 20000:
                    parts.append('')
                parts[-1] += s + ';'
            head.append('        Rt.reg(%s::call, %s);' % (u.cls, ' + '.join('"%s"' % x for x in parts)))
        head += ['        ' + x for x in inits] + ['    }', '']
        if u.funcs:
            head += ['    static Object call(int id, Object[] a) {', '        switch (id) {']
            for i, f in enumerate(u.funcs):
                def arg(j):
                    return 'new Ref(a[%d])' % j if f.params[j][1] else 'a[%d]' % j
                calls = []
                for n in range(f.min, len(f.params) + 1):
                    c = '%s(%s)' % (f.java, ', '.join(arg(j) for j in range(n)))
                    calls.append(c if n == len(f.params) else 'a.length == %d ? %s' % (n, c))
                head.append('            case %d: return %s;' % (i, ' : '.join(calls)))
            head += ['            default: throw new IllegalArgumentException();', '        }', '    }', '']
        return '\n'.join(head + methods) + '\n'.join(self.extra) + '\n}\n'


def find(node, kind):
    out = []
    walk(node, lambda n: n and n[0] == kind and out.append(n))
    return out


def write(path, text):
    """N'écrit que si le contenu change, pour ne pas recompiler inutilement."""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if os.path.exists(path) and open(path, encoding='utf-8').read() == text:
        return
    with open(path, 'w', encoding='utf-8') as f:
        f.write(text)


def translate(main, package, out, dirs, guard=False, extra=(), swap=None):
    prog = Program(RuntimeIndex(dirs))
    prog.swap = swap or {}
    prog.guard = guard
    prog.byref_elements = 0
    root = os.path.dirname(os.path.realpath(main))
    prog.main = prog.load(main, root)
    for name in prog.swap:
        if name not in prog.swapped:
            raise SystemExit('fichier à remplacer, inclus nulle part : ' + name)
    prog.extra = [prog.load(x, os.path.dirname(os.path.realpath(x))) for x in extra]
    prog.analyse()
    folder = os.path.join(out, *package.split('.'))
    keep = {'Start.java'}
    for u in prog.order:
        write(os.path.join(folder, u.cls + '.java'), ClassWriter(prog, u).generate(package))
        keep.add(u.cls + '.java')
    write(os.path.join(folder, 'Start.java'),
          'package %s;\n\n/** Point d\'entrée du programme traduit. */\npublic final class Start {\n'
          '    public static void main(String[] args) { rt.Boot.run(args, () -> { %s }); }\n}\n' % (
              package, ' '.join('%s.init();' % u.cls for u in prog.extra + [prog.main])))
    for f in os.listdir(folder):
        if f not in keep:
            os.remove(os.path.join(folder, f))
    return prog


def translate_exprs(path, package, out, dirs):
    """Une méthode par expression, pour comparer avec ref_exprs.txt."""
    prog = Program(RuntimeIndex(dirs))
    prog.byref_elements = 0
    lines = open(path, encoding='utf-8').read().splitlines()
    fp = au3parse.FileParser('', 'exprs').parse()
    folder = os.path.join(out, *package.split('.'))
    size = 500
    for k in range(0, len(lines), size):
        u = FileUnit(prog, fp, '/x/Exprs%d.au3' % (k // size), '/x')
        w = ClassWriter(prog, u)
        w.begin(True)
        w.fid = 0
        w.line = 0
        cases = []
        for i, s in enumerate(lines[k:k + size]):
            try:
                p = au3parse.LineParser(s)
                e = p.expr()
                p.end()
                code = w.obj(w.ex(e))
            except au3parse.Au3SyntaxError:
                code = 'Bi.seterror(1, 0, "")'
            cases.append('            case %d: return %s;' % (i, code))
        text = ['package %s;' % package, 'import rt.*;', '@SuppressWarnings("all")', 'public final class %s {' % u.cls]
        text += ['    private static final Object %s = %s;' % (n, c) for c, n in w.pool.items()]
        text += ['    public static Object run(int i) {', '        switch (i) {'] + cases
        text += ['            default: throw new IllegalArgumentException();', '        }', '    }', '}', '']
        write(os.path.join(folder, u.cls + '.java'), '\n'.join(text))
    return prog


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('source')
    ap.add_argument('package')
    ap.add_argument('out')
    ap.add_argument('--exprs', action='store_true')
    ap.add_argument('--guard', action='store_true', help='isole chaque appel de premier niveau (tests)')
    ap.add_argument('--strict', action='store_true', help='échoue s\'il manque une fonction')
    ap.add_argument('--runtime', action='append')
    ap.add_argument('--avec', action='append', default=[], metavar='FICHIER.AU3',
                    help='fichier de fonctions traduit avec le programme, sans y être inclus')
    ap.add_argument('--remplace', action='append', default=[], metavar='NOM.AU3=FICHIER.AU3',
                    help='traduit FICHIER.AU3 partout où NOM.AU3 est inclus')
    a = ap.parse_args()
    here = os.path.dirname(os.path.realpath(__file__))
    dirs = a.runtime or [os.path.join(here, '..', 'runtime', 'src', 'main', 'java')]
    if a.exprs:
        prog = translate_exprs(a.source, a.package, a.out, dirs)
    else:
        prog = translate(a.source, a.package, a.out, dirs, a.guard, a.avec, dict(x.split('=', 1) for x in a.remplace))
    for w in prog.warnings:
        print('attention :', w)
    for name, where in sorted(prog.missing.items(), key=lambda x: -len(x[1])):
        print('manque : %-40s %4d  %s' % (name, len(where), where[0]))
    print('%d fichiers, %d fonctions, %d globales, %d éléments passés par référence, %d manques' % (
        len(prog.order), len(prog.funcs), len(prog.globals), prog.byref_elements, len(prog.missing)))
    if a.strict and prog.missing:
        sys.exit(1)


if __name__ == '__main__':
    main()
