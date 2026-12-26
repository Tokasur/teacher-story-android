"""Analyse du code AutoIt : texte -> arbre.

L'arbre est fait de tuples. Expressions :
    ('num', texte) ('str', valeur) ('var', nom) ('mac', nom) ('fn', nom)
    ('un', op, e) ('bin', op, a, b) ('tern', c, a, b)
    ('call', nom, [args]) ('callv', e, [args]) ('idx', e, [i, j...]) ('dot', e, nom)
    ('arr', [elements])
Instructions : (type, numero de ligne, ...), voir parse_statement.
"""
import re

TOKEN = re.compile(r'''\s*(?:(?P<num>0[xX][0-9A-Fa-f]+|(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?)
  |(?P<str>"(?:[^"]|"")*"|'(?:[^']|\'\')*')
  |(?P<var>\$\w+)|(?P<mac>@\w+)|(?P<id>[A-Za-z_]\w*)
  |(?P<op><>|==|<=|>=|\+=|-=|\*=|/=|&=|\^=|[-+*/^&=<>()\[\],?:.]))''', re.X)

ASSIGN = ('=', '+=', '-=', '*=', '/=', '&=', '^=')
RESERVED = {'and', 'or', 'not', 'then', 'to', 'step', 'in'}
DECL = ('global', 'local', 'dim', 'static', 'const', 'enum')


class Au3SyntaxError(Exception):
    pass


def strip_comment(line):
    quote = None
    for i, ch in enumerate(line):
        if quote:
            if ch == quote:
                quote = None
        elif ch in '"\'':
            quote = ch
        elif ch == ';':
            return line[:i].rstrip()
    return line.rstrip()


def logical_lines(text):
    """Lignes utiles, sans commentaires, continuations « _ » recollees."""
    buf, start, depth = '', 0, 0
    for n, line in enumerate(text.splitlines(), 1):
        if re.match(r'\s*#(cs|comments-start)\b', line, re.I):
            depth += 1
            continue
        if re.match(r'\s*#(ce|comments-end)\b', line, re.I):
            depth = max(0, depth - 1)
            continue
        if depth:
            continue
        s = strip_comment(line)
        if re.search(r'(^|\s)_$', s):
            if not buf:
                start = n
            buf += s[:-1] + ' '
            continue
        if buf:
            s, n, buf = buf + s, start, ''
        if s.strip():
            yield n, s.strip()


def tokenize(s):
    pos, out, s = 0, [], s.rstrip()
    while pos < len(s):
        m = TOKEN.match(s, pos)
        if not m:
            raise Au3SyntaxError('caractere inattendu : ' + s[pos:pos + 20])
        out.append((m.lastgroup, m.group(m.lastgroup)))
        pos = m.end()
    out.append(('eof', ''))
    return out


class LineParser:
    def __init__(self, s):
        self.t = tokenize(s)
        self.i = 0

    def peek(self):
        return self.t[self.i]

    def next(self):
        self.i += 1
        return self.t[self.i - 1]

    def is_op(self, *ops):
        k, v = self.peek()
        return k == 'op' and v in ops

    def is_kw(self, *kws):
        k, v = self.peek()
        return k == 'id' and v.lower() in kws

    def expect(self, op):
        if not self.is_op(op):
            raise Au3SyntaxError('%s attendu, %r trouve' % (op, self.peek()[1]))
        self.i += 1

    def expect_kw(self, kw):
        if not self.is_kw(kw):
            raise Au3SyntaxError('%s attendu, %r trouve' % (kw, self.peek()[1]))
        self.i += 1

    def at_end(self):
        return self.peek()[0] == 'eof'

    def end(self):
        if not self.at_end():
            raise Au3SyntaxError('fin de ligne attendue, %r trouve' % (self.peek()[1],))

    # Priorites d'AutoIt, de la plus faible a la plus forte :
    # ?:  |  And Or  |  comparaisons  |  &  |  + -  |  * /  |  ^  |  Not et signe
    def expr(self):
        c = self.logic()
        if self.is_op('?'):
            self.next()
            a = self.expr()
            self.expect(':')
            return ('tern', c, a, self.expr())
        return c

    def _left(self, sub, ops):
        a = sub()
        while self.is_op(*ops):
            op = self.next()[1]
            a = ('bin', op, a, sub())
        return a

    def logic(self):
        a = self.compare()
        while self.is_kw('and', 'or'):
            op = self.next()[1].lower()
            a = ('bin', op, a, self.compare())
        return a

    def compare(self):
        return self._left(self.concat, ('=', '==', '<>', '<', '>', '<=', '>='))

    def concat(self):
        return self._left(self.add, ('&',))

    def add(self):
        return self._left(self.mul, ('+', '-'))

    def mul(self):
        return self._left(self.power, ('*', '/'))

    def power(self):
        return self._left(self.unary, ('^',))

    def unary(self):
        if self.is_kw('not'):
            self.next()
            return ('un', 'not', self.unary())
        if self.is_op('-', '+'):
            return ('un', self.next()[1], self.unary())
        return self.postfix()

    def args(self):
        out = []
        self.expect('(')
        if not self.is_op(')'):
            out.append(self.expr())
            while self.is_op(','):
                self.next()
                out.append(self.expr())
        self.expect(')')
        return out

    def index(self):
        """Suite d'indices [i][j] ; un indice vide vaut None."""
        out = []
        while self.is_op('['):
            self.next()
            out.append(None if self.is_op(']') else self.expr())
            self.expect(']')
        return out

    def postfix(self):
        k, v = self.next()
        if k == 'num':
            e = ('num', v)
        elif k == 'str':
            e = ('str', v[1:-1].replace(v[0] * 2, v[0]))
        elif k == 'var':
            e = ('var', v[1:].lower())
        elif k == 'mac':
            e = ('mac', v[1:].lower())
        elif k == 'id' and v.lower() not in RESERVED:
            if self.is_op('('):
                e = ('call', v.lower(), self.args())
            elif v.lower() in ('true', 'false', 'default', 'null'):
                e = ('kw', v.lower())
            else:
                e = ('fn', v.lower())
        elif (k, v) == ('op', '('):
            e = ('paren', self.expr())
            self.expect(')')
        else:
            raise Au3SyntaxError('expression attendue, %r trouve' % (v,))
        return self.suffix(e)

    def suffix(self, e):
        while True:
            if self.is_op('['):
                e = ('idx', e, self.index())
            elif self.is_op('('):
                e = ('callv', e, self.args())
            elif self.is_op('.'):
                self.next()
                e = ('dot', e, self.next()[1])
            else:
                return e

    def initializer(self):
        if not self.is_op('['):
            return self.expr()
        self.next()
        out = []
        if not self.is_op(']'):
            out.append(self.initializer())
            while self.is_op(','):
                self.next()
                out.append(self.initializer())
        self.expect(']')
        return ('arr', out)

    def declarations(self):
        """[(nom, dimensions ou None, valeur ou None)]"""
        out = []
        while True:
            k, v = self.next()
            if k != 'var':
                raise Au3SyntaxError('variable attendue, %r trouve' % (v,))
            dims = self.index() if self.is_op('[') else None
            init = None
            if self.is_op('='):
                self.next()
                init = self.initializer()
            out.append((v[1:].lower(), dims, init))
            if not self.is_op(','):
                break
            self.next()
        self.end()
        return out


def parse_simple(p, n):
    """Instruction qui tient sur une ligne (aussi apres « Then »)."""
    k, v = p.peek()
    word = v.lower() if k == 'id' else ''
    if word in ('return', 'exit', 'exitloop', 'continueloop'):
        p.next()
        e = None if p.at_end() else p.expr()
        p.end()
        return (word, n, e)
    if word == 'redim':
        p.next()
        return ('redim', n, p.declarations())
    if word in DECL:
        return parse_decl(p, n)
    if k == 'var':
        save = p.i
        p.next()
        target = p.suffix(('var', v[1:].lower()))
        if p.is_op(*ASSIGN):
            op = p.next()[1]
            value = p.initializer()
            p.end()
            return ('assign', n, target, op, value)
        p.i = save
    e = p.expr()
    p.end()
    return ('expr', n, e)


def parse_decl(p, n):
    words = []
    while p.is_kw(*DECL):
        words.append(p.next()[1].lower())
    step = ('+', '1')
    if 'enum' in words and p.is_kw('step'):
        p.next()
        op = p.next()[1] if p.is_op('*', '+', '-') else '+'
        step = (op, p.next()[1])
    scope = 'static' if 'static' in words else 'global' if 'global' in words else 'local'
    items = p.declarations()
    if 'enum' in words:
        return ('enum', n, scope, step, items)
    return ('decl', n, scope, 'const' in words, items)


class FileParser:
    """Un fichier : fonctions, et instructions de premier niveau dans l'ordre."""

    def __init__(self, text, name):
        self.name = name
        self.lines = list(logical_lines(text))
        self.pos = 0
        self.funcs = []
        self.once = False

    def error(self, n, msg):
        raise Au3SyntaxError('%s:%d : %s' % (self.name, n, msg))

    def parse(self):
        top = []
        while self.pos < len(self.lines):
            n, s = self.lines[self.pos]
            m = re.match(r'(?:Volatile\s+)?Func\s+(\w+)\s*', s, re.I)
            if m:
                self.pos += 1
                self.funcs.append(self.function(n, m.group(1), s[m.end():]))
                continue
            top += self.statement()
        self.top = top
        return self

    def function(self, n, name, rest):
        try:
            p = LineParser(rest)
            p.expect('(')
            params = []
            while not p.is_op(')'):
                byref = False
                while p.is_kw('byref', 'const'):
                    byref |= p.next()[1].lower() == 'byref'
                k, v = p.next()
                if k != 'var':
                    raise Au3SyntaxError('parametre attendu')
                default = None
                if p.is_op('='):
                    p.next()
                    default = p.expr()
                params.append((v[1:].lower(), byref, default))
                if p.is_op(','):
                    p.next()
            p.next()
            p.end()
        except Au3SyntaxError as e:
            self.error(n, str(e))
        body = self.block('endfunc')
        self.pos += 1
        return (name, n, params, body)

    def word(self):
        if self.pos >= len(self.lines):
            self.error(self.lines[-1][0], 'bloc non ferme')
        m = re.match(r'[A-Za-z]+', self.lines[self.pos][1])
        return m.group(0).lower() if m else ''

    def block(self, *enders):
        out = []
        while self.word() not in enders:
            out += self.statement()
        return out

    def statement(self):
        n, s = self.lines[self.pos]
        if s[0] == '#':
            self.pos += 1
            m = re.match(r'#include\s*([<"\'])([^>"\']+)', s, re.I)
            if m:
                return [('include', n, m.group(2), m.group(1) == '<')]
            if re.match(r'#include-once', s, re.I):
                self.once = True
            return []
        try:
            return [self._statement(n, s)]
        except Au3SyntaxError as e:
            if str(e).startswith(self.name):
                raise
            self.error(n, str(e) + '   [' + s[:100] + ']')

    def _statement(self, n, s):
        word = self.word()
        self.pos += 1
        if word == 'if':
            return self.if_(n, s)
        if word in ('while', 'switch'):
            p = LineParser(s)
            p.next()
            e = p.expr()
            p.end()
            if word == 'while':
                body = self.block('wend')
                self.pos += 1
                return ('while', n, e, body)
            return self.cases('switch', n, e, 'endswitch')
        if word == 'select':
            return self.cases('select', n, None, 'endselect')
        if word == 'do':
            body = self.block('until')
            p = LineParser(self.lines[self.pos][1])
            self.pos += 1
            p.next()
            e = p.expr()
            p.end()
            return ('do', n, e, body)
        if word == 'for':
            p = LineParser(s)
            p.next()
            k, v = p.next()
            if k != 'var':
                raise Au3SyntaxError('variable de boucle attendue')
            var = v[1:].lower()
            if p.is_kw('in'):
                p.next()
                e = p.expr()
                p.end()
                body = self.block('next')
                self.pos += 1
                return ('forin', n, var, e, body)
            p.expect('=')
            a = p.expr()
            p.expect_kw('to')
            b = p.expr()
            step = None
            if p.is_kw('step'):
                p.next()
                step = p.expr()
            p.end()
            body = self.block('next')
            self.pos += 1
            return ('for', n, var, a, b, step, body)
        return parse_simple(LineParser(s), n)

    def if_(self, n, s):
        p = LineParser(s)
        p.next()
        cond = p.expr()
        p.expect_kw('then')
        if not p.at_end():
            return ('if', n, [(cond, [parse_simple(p, n)])], [])
        branches, other = [], []
        body = self.block('elseif', 'else', 'endif')
        branches.append((cond, body))
        while self.word() == 'elseif':
            p = LineParser(self.lines[self.pos][1])
            self.pos += 1
            p.next()
            cond = p.expr()
            p.expect_kw('then')
            p.end()
            branches.append((cond, self.block('elseif', 'else', 'endif')))
        if self.word() == 'else':
            self.pos += 1
            other = self.block('endif')
        self.pos += 1
        return ('if', n, branches, other)

    def cases(self, kind, n, subject, ender):
        out = []
        while self.word() != ender:
            if self.word() != 'case':
                raise Au3SyntaxError('Case attendu')
            p = LineParser(self.lines[self.pos][1])
            self.pos += 1
            p.next()
            tests = []
            if p.is_kw('else'):
                p.next()
                tests = None
            else:
                while True:
                    a, b = p.expr(), None
                    if p.is_kw('to'):
                        p.next()
                        b = p.expr()
                    tests.append((a, b))
                    if not p.is_op(','):
                        break
                    p.next()
            p.end()
            out.append((tests, self.block('case', ender)))
        self.pos += 1
        return (kind, n, subject, out)


def parse_file(path, name=None):
    text = open(path, encoding='utf-8-sig', errors='strict').read()
    return FileParser(text, name or path).parse()
