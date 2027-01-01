"""A small model of the repository's Java sources for quick_check.py: types with their supers, fields and methods, names resolved through the imports,
and a walk over code that knows the static type of most plain expressions (locals, parameters, fields, calls, casts, `var`). Not a compiler: what it
cannot type (untyped lambda parameters, generic results, members of classes without a source here) it leaves out, so its users miss a case, they do
not report a wrong one."""
import os, re

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
ROOTS = ["src/main/java", "loader/src/main/java", "src/test/java", "loader/src/test/java"]
TOKEN = re.compile(r'"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\'|(//[^\n]*|/\*[\s\S]*?\*/)|[A-Za-z_$][\w$]*|\d[\w.]*|->|::|&&|\|\||[^\s\w]')
IDENT = re.compile(r"[A-Za-z_$][\w$]*$")
MODIFIERS = {"public", "protected", "private", "static", "final", "abstract", "synchronized", "default", "native", "transient", "volatile", "strictfp", "sealed"}
PRIMITIVES = {"int", "long", "short", "byte", "char", "boolean", "float", "double", "void"}
KEYWORDS = MODIFIERS | {"return", "new", "throw", "else", "case", "instanceof", "if", "while", "for", "do", "switch", "try", "catch", "finally", "assert", "break",
                        "continue", "yield", "this", "super", "null", "true", "false", "class", "interface", "enum", "extends", "implements", "throws", "import", "package"}
OPEN = {"(": ")", "[": "]", "{": "}"}


class Type:
    def __init__(self, src, name, kind, outer):
        self.src, self.name, self.kind, self.outer = src, name, kind, outer
        self.extends, self.implements, self.params = None, [], set()
        self.mods, self.known, self.up = set(), None, None
        self.fields, self.methods, self.inner, self.blocks = {}, [], {}, []  # blocks: (static, start, end)

    def supers(self):
        """The names of the super class (also .up) and the interfaces. A header is resolved outside the type itself."""
        if self.known is None:
            self.known = []
            self.up = self.src.resolve(self.extends, self.outer) if self.extends else None
            self.known = [s for s in [self.up] + [self.src.resolve(i, self.outer) for i in self.implements] if s]
        return self.known

    def super(self): return self.supers() and self.up or None


class Field:
    def __init__(self, type_, mods, init):
        self.type, self.mods, self.init = type_, mods, init  # init: (start, end) of the initialiser's tokens or None


class Method:
    def __init__(self, name, type_, mods, params, body, pos, generic=()):
        self.generic = set(generic)  # its own type parameters
        self.name, self.type, self.mods, self.params, self.body, self.pos = name, type_, mods, params, body, pos  # params: (type, name)


class Source:
    def __init__(self, path, repo, text=None):
        self.path, self.repo, self.text = path, repo, text
        if text is None:
            with open(os.path.join(ROOT, path), encoding="utf-8") as f: self.text = f.read()
        self.tok, self.at = [], []
        for m in TOKEN.finditer(self.text):
            if m.group(1) is None: self.tok.append(m.group()); self.at.append(m.start())
        self.tok += [""] * 4  # look-ahead without bounds checks
        self.match, stack = {}, []
        for i, t in enumerate(self.tok):
            if t in OPEN: stack.append(i)
            elif t in (")", "]", "}") and stack: j = stack.pop(); self.match[j] = i; self.match[i] = j
        self.package, self.imports, self.stars, self.types = "", {}, [], {}
        self.all, i = [], 0
        while self.tok[i]:
            t = self.tok[i]
            if t in ("package", "import"):
                j = self.tok.index(";", i); words = [w for w in self.tok[i + 1:j] if w != "."]
                if t == "package": self.package = "/".join(words)
                elif words[0] != "static":
                    if words[-1] == "*": self.stars.append(words[:-1])
                    else: self.imports[words[-1]] = words
                i = j + 1
            elif t == "@" and self.tok[i + 1] != "interface": i = self.annotation(i)
            elif self.type_starts(i): i = self.parse_type(i, None)
            else: i += 1

    def line(self, i): return self.text.count("\n", 0, self.at[min(i, len(self.at) - 1)]) + 1

    def annotation(self, i):
        i += 2
        while self.tok[i] == ".": i += 2
        return self.match[i] + 1 if self.tok[i] == "(" else i

    def type_starts(self, i):
        t = self.tok
        return bool((t[i] in ("class", "interface", "enum") and t[i - 1] != "." or t[i] == "record" and t[i + 2] in ("(", "<")) and IDENT.match(t[i + 1]))

    def name_at(self, i):
        """A type at token i: ((words, array dimensions), index after it) or (None, i)."""
        t, words = self.tok, []
        while t[i] == "@": i = self.annotation(i)
        if not IDENT.match(t[i]) or t[i] in KEYWORDS: return None, i
        while True:
            words.append(t[i]); i += 1
            if t[i] == "<":
                j = self.angles(i)
                if j is None: return (None, i)
                i = j
            if t[i] == "." and IDENT.match(t[i + 1]) and t[i + 1] not in KEYWORDS: i += 1
            else: break
        dims = 0
        while t[i] == "[" and t[i + 1] == "]": dims += 1; i += 2
        if t[i:i + 3] == [".", ".", "."]: dims += 1; i += 3
        return (words, dims), i

    def angles(self, i):
        depth = 0
        while True:
            t = self.tok[i]
            if t == "<": depth += 1
            elif t == ">":
                depth -= 1
                if not depth: return i + 1
            elif t == "@": i = self.annotation(i) - 1
            elif not (t in (",", ".", "?", "&", "[", "]", "extends", "super") or t in PRIMITIVES or IDENT.match(t) and t not in KEYWORDS): return None
            i += 1

    def parse_type(self, i, outer, mods=()):
        kind, simple = self.tok[i], self.tok[i + 1]
        name = outer.name + "$" + simple if outer else (self.package + "/" if self.package else "") + simple
        ty = Type(self, name, kind, outer); i += 2
        ty.mods = set(mods) | ({"static"} if kind != "class" or outer and outer.kind == "interface" else set())
        (outer.inner if outer else self.types)[simple] = ty
        if self.tok[i] == "<":
            j = self.angles(i); ty.params = {self.tok[k + 1] for k in range(i, j) if self.tok[k] in ("<", ",")}; i = j
        if kind == "record":
            for t, n in self.parameters(i): ty.fields[n] = Field(t, {"private", "final"}, None); ty.methods.append(Method(n, t, {"public"}, [], None, i))
            i = self.match[i] + 1
        clause = None
        while self.tok[i] != "{":
            if self.tok[i] in ("extends", "implements", "permits"): clause = self.tok[i]; i += 1
            elif self.tok[i] == ",": i += 1
            else:
                n, i = self.name_at(i)
                if n is None: i += 1
                elif clause == "extends" and kind != "interface": ty.extends = n
                elif clause != "permits": ty.implements.append(n)
        self.parse_body(ty, i)
        return self.match[i] + 1

    def parameters(self, i):
        end, out, i = self.match[i], [], i + 1
        while i < end:
            while self.tok[i] in ("final", "@"): i = i + 1 if self.tok[i] == "final" else self.annotation(i)
            n, j = self.name_at(i)
            if n is None: i += 1; continue
            out.append((n, self.tok[j])); i = j + 1
            while i < end and self.tok[i] != ",": i += 1
            i += 1
        return out

    def until(self, i, stops):
        while self.tok[i] and self.tok[i] not in stops: i = self.match.get(i, i) + 1 if self.tok[i] in OPEN else i + 1
        return i

    def parse_body(self, ty, i):
        self.all.append(ty)
        t, end, i = self.tok, self.match[i], i + 1
        if ty.kind == "enum":
            while i < end and t[i] != ";":
                if t[i] == "@": i = self.annotation(i); continue
                if IDENT.match(t[i]):
                    j = self.until(i + 1, (",", ";", "}")); ty.fields[t[i]] = Field(([ty.name.split("$")[-1].split("/")[-1]], 0), {"public", "static", "final"}, (i + 1, j)); i = j
                else: i += 1
        mods = set()
        while i < end:
            if t[i] == ";": i += 1; mods = set()
            elif t[i] == "@" and t[i + 1] != "interface": i = self.annotation(i)
            elif t[i] == "@": i += 1
            elif t[i] in MODIFIERS: mods.add(t[i]); i += 1
            elif t[i] == "non" and t[i + 1] == "-": i += 3
            elif t[i] == "{": ty.blocks.append(("static" in mods, i + 1, self.match[i])); i = self.match[i] + 1; mods = set()
            elif self.type_starts(i): i = self.parse_type(i, ty, mods); mods = set()
            else:
                generic = ()
                if t[i] == "<": k = self.angles(i); generic = [t[x + 1] for x in range(i, k) if t[x] in ("<", ",")]; i = k
                n, j = self.name_at(i)
                if n is None: i += 1; continue
                if t[j] in ("(", "{"):  # a constructor
                    ps = self.parameters(j) if t[j] == "(" else []; b = self.until(j, ("{", ";")) if t[j] == "(" else j
                    ty.methods.append(Method("<init>", None, mods, ps, (b + 1, self.match[b]), i, generic)); i = self.match[b] + 1
                elif t[j + 1] == "(":
                    ps = self.parameters(j + 1); b = self.until(self.match[j + 1] + 1, ("{", ";", "default"))
                    if t[b] == "default": b = self.until(b, (";",))
                    ty.methods.append(Method(t[j], n, mods, ps, (b + 1, self.match[b]) if t[b] == "{" else None, j, generic)); i = self.match[b] + 1 if t[b] == "{" else b + 1
                else:
                    if ty.kind == "interface": mods = mods | {"static", "final", "public"}
                    while True:
                        name, k, dims = t[j], j + 1, n[1]
                        while t[k] == "[": dims += 1; k += 2
                        e = self.until(k, (",", ";", "}")) if t[k] != "=" else self.initialiser_end(k + 1)
                        ty.fields[name] = Field((n[0], dims), mods, (k + 1, e) if t[k] == "=" else None)
                        if t[e] != ",": break
                        j = e + 1
                    i = e + 1
                mods = set()

    def initialiser_end(self, i):
        """The ',' or ';' that ends a field initialiser; a ',' inside type arguments (new HashMap<A, B>()) does not."""
        while True:
            i = self.until(i, (",", ";", "}", "<"))
            if self.tok[i] != "<": return i
            i = self.angles(i) or i + 1

    def initialiser_end_or_close(self, i):
        """The end of an argument or lambda body: the ',' ';' or closing bracket after it."""
        while True:
            i = self.until(i, (",", ";", "}", ")", "]", "<"))
            if self.tok[i] != "<": return i
            i = self.angles(i) or i + 1

    def resolve(self, words, ty):
        """The internal name of the type a source name means inside ty, or None (type parameters, unknown names)."""
        if isinstance(words, tuple): words = words[0]
        first, base, rest = words[0], None, words[1:]
        if first in PRIMITIVES: return None
        o = ty
        while o and not base:
            if first in o.params: return None
            if o.name.split("$")[-1].split("/")[-1] == first: base = o.name
            base = base or self.repo.member_type(o.name, first); o = o.outer
        if not base and first in self.imports: return join(self.imports[first] + rest)
        if not base and first in self.types: base = self.types[first].name
        if not base and self.repo.has(self.package + "/" + first): base = self.package + "/" + first
        if not base:
            for s in self.stars:
                if self.repo.has(join(s + [first])): base = join(s + [first]); break
        if base: return "$".join([base] + rest)
        return join(words) if len(words) > 1 and first[0].islower() and any(w[0].isupper() for w in words) else None


def join(words):
    k = next((i for i, w in enumerate(words) if w[0].isupper()), len(words) - 1)
    return "/".join(words[:k + 1]) + "".join("$" + w for w in words[k + 1:])


class Repo:
    def __init__(self): self.files, self.sources, self.fields, self.members = {}, {}, {}, {}

    def path(self, name):
        top = name.split("$")[0] if not name.split("/")[-1].startswith("$") else name
        if top not in self.files: self.files[top] = next((r + "/" + top + ".java" for r in ROOTS if os.path.isfile(os.path.join(ROOT, r, top + ".java"))), None)
        return self.files[top]

    def has(self, name): return self.path(name) is not None

    def source(self, path):
        if path not in self.sources: self.sources[path] = Source(path, self)
        return self.sources[path]

    def load(self, name):
        path = self.path(name) if name else None
        if not path: return None
        simple = name.split("/")[-1].split("$")
        ty = self.source(path).types.get(simple[0])
        rest = simple[1:]
        while ty and rest:  # a class's own name may hold a $ (mcc$Recorder)
            k = next((k for k in range(1, len(rest) + 1) if "$".join(rest[:k]) in ty.inner), None)
            ty = ty.inner["$".join(rest[:k])] if k else None; rest = rest[k or 0:]
        return ty

    def chain(self, name):
        """The types of a super class chain that have a source here."""
        seen = set()
        while name and name not in seen:
            seen.add(name); ty = self.load(name)
            if ty is None: return
            yield ty
            name = ty.super()

    def all_supers(self, name, seen=None):
        """Every super type's name, with those that have no source here."""
        seen = set() if seen is None else seen
        ty = self.load(name)
        for s in ty.supers() if ty else []:
            if s not in seen: seen.add(s); self.all_supers(s, seen)
        return seen

    def member_type(self, owner, simple):
        if (owner, simple) not in self.members:
            self.members[owner, simple] = None  # ends a circle
            ty = self.load(owner)
            if ty: self.members[owner, simple] = ty.inner[simple].name if simple in ty.inner else next((r for r in (self.member_type(s, simple) for s in ty.supers()) if r), None)
        return self.members[owner, simple]

    def field(self, owner, name):
        """(declaring type, field) of a field seen from owner, or None."""
        if (owner, name) not in self.fields:
            ty, found = self.load(owner), None
            if ty: found = (ty, ty.fields[name]) if name in ty.fields else next((r for r in (self.field(s, name) for s in ty.supers()) if r), None)
            self.fields[owner, name] = found
        return self.fields[owner, name]

    def result(self, owner, name, argc):
        """The result type (name, dims) of a call when every method of that name and count agrees, else None."""
        for ty in [self.load(owner)] + [self.load(s) for s in self.all_supers(owner)]:
            found = {(ty.src.resolve(m.type, ty), m.type[1]) for m in ty.methods if m.name == name and m.type and len(m.params) == argc} if ty else set()
            if found: return found.pop() if len(found) == 1 and not any(f[0] is None for f in found) else None
        return None


class Walker:
    """Walks code of a type and reports what it touches: on(kind, type name, member, token) with kind get, call, new, array, cast, class.
    run_lambdas=False leaves out what only runs later (lambda and anonymous class bodies)."""

    def __init__(self, ty, on, run_lambdas=True):
        self.ty, self.src, self.repo, self.on_, self.lambdas = ty, ty.src, ty.src.repo, on, run_lambdas
        self.seen, self.scopes, self.contexts = set(), [{}], []

    def on(self, kind, name, member, i):
        if name and (kind, i) not in self.seen: self.seen.add((kind, i)); self.on_(kind, name, member, i)

    def named(self, n): return (self.src.resolve(n, self.ty), n[1]) if n and self.src.resolve(n, self.ty) else None

    def walk(self, start, end, params=()):
        t, src = self.src.tok, self.src
        self.scopes.append({n: self.named(p) for p, n in params})
        i, closes, further = start, {}, {}
        while i < end:
            if i in further: self.scopes[-1][t[i]] = further[i]; i += 1; continue
            x, prev = t[i], t[i - 1]
            if x == "{":
                self.scopes.append({})
                if i in closes: self.contexts.append((src.match[i], closes[i]))
            elif x == "}":
                if len(self.scopes) > 1: self.scopes.pop()
                if self.contexts and self.contexts[-1][0] == i: self.contexts.pop()
            elif x == "->":
                k = i - 1
                for n in ([t[k]] if t[k] != ")" else t[src.match[k] + 1:k] if t[src.match[k] + 2] in (",", ")") else []):
                    if IDENT.match(n): self.scopes[-1][n] = None
                if not self.lambdas:
                    i = src.match[i + 1] + 1 if t[i + 1] == "{" else src.initialiser_end_or_close(i + 1); continue
            elif x == "@" and IDENT.match(t[i + 1]) and t[i + 1] != "interface": i = src.annotation(i); continue
            elif x == "new":
                n, j = src.name_at(i + 1)
                body = src.match[j] + 1 if t[j] == "(" else None
                if body and t[body] == "{":
                    closes[body] = self.named(n)
                    if not self.lambdas:
                        self.expression(i); self.walk(j + 1, src.match[j]); i = src.match[body] + 1; continue
                self.expression(i); i = j; continue
            elif x == "instanceof":
                n, j = src.name_at(i + 1 + (t[i + 1] == "final"))
                if n:
                    self.on("cast", src.resolve(n, self.ty), None, i)
                    if IDENT.match(t[j]) and t[j] not in KEYWORDS: self.scopes[-1][t[j]] = self.named(n); j += 1
                    i = j; continue
            elif x == "(" : self.expression(i)
            elif IDENT.match(x) and prev not in (".", "::") and (x not in KEYWORDS or x in ("this", "super")):
                n, j = src.name_at(i)
                if n and IDENT.match(t[j]) and t[j] not in KEYWORDS and t[j + 1] in ("=", ";", ",", ":", ")", "["):
                    if x == "var": 
                        kind, e = self.expression(j + 2) if t[j + 1] == "=" else (None, 0)
                        self.scopes[-1][t[j]] = kind if t[e] in (";", ")") else None  # "a ? b : c", "a + b": not typed
                    else:
                        self.scopes[-1][t[j]] = self.named((n[0], n[1] + (t[j + 1] == "[")))
                        k = j + 1  # "float a = x(), b = y();": b is declared where it stands, a's value does not see it
                        while True:
                            while t[k] == "[": k = src.match[k] + 1
                            if t[k] == "=": k = src.initialiser_end_or_close(k + 1)
                            if t[k] != "," or not IDENT.match(t[k + 1]) or t[k + 1] in KEYWORDS or t[k + 2] not in ("=", ",", ";", "["): break
                            k += 1; further[k] = self.named((n[0], n[1] + (t[k + 1] == "["))); k += 1
                    i = j + 1; continue
                self.expression(i)
            i += 1
        self.scopes.pop()

    def expression(self, i):
        """The static type (name, dims) of the expression at token i, or None, and the index after it."""
        t, src = self.src.tok, self.src
        x, cur, static = t[i], None, False
        if x == "(":
            m = src.match[i]; n, j = src.name_at(i + 1)
            if n and j == m and (IDENT.match(t[m + 1]) and t[m + 1] != "instanceof" or t[m + 1][:1] in ('"', "(", "'") or t[m + 1][:1].isdigit()) and t[i - 1] != ")" and not IDENT.match(t[i - 1] or "."):
                self.on("cast", src.resolve(n, self.ty), None, i); return self.named(n), self.expression(m + 1)[1]
            if IDENT.match(t[i - 1]) and t[i - 1] not in KEYWORDS: return None, m + 1
            cur, e = self.expression(i + 1)
            if e != m: cur = None
            i = m + 1
        elif x == "new":
            n, j = src.name_at(i + 1)
            if t[j] == "(": self.on("new", src.resolve(n, self.ty), None, i); cur, i = self.named(n), src.match[j] + 1
            else:
                if n: self.on("array", src.resolve(n, self.ty), None, i)
                return None, j
            if t[i] == "{": i = src.match[i] + 1
        elif x in ("this", "super"):
            here = self.contexts[-1][1] if self.contexts else (self.ty.name, 0)
            if x == "super" and not self.contexts: here = (self.ty.super(), 0) if self.ty.super() else None
            cur, i = here, i + 1
            if t[i] == "(": return None, i
        elif IDENT.match(x) and x not in KEYWORDS:
            found = next((s for s in reversed(self.scopes) if x in s), None)
            if t[i + 1] == "(": cur, i = self.bare(x, i, True), src.match[i + 1] + 1
            elif found: cur, i = found[x], i + 1
            else:
                cur = self.bare(x, i, False)
                if cur: i += 1; cur = cur if cur[0] else None
                else:  # a type name, perhaps qualified
                    j, words = i, [x]
                    while True:
                        name = src.resolve(words, self.ty) if words[-1][0].isupper() else None
                        if name or t[j + 1] != "." or not IDENT.match(t[j + 2]) or len(words) > 12: break
                        words.append(t[j + 2]); j += 2
                    if not name: return None, i + 1
                    while t[j + 1] == "." and t[j + 2][:1].isupper() and self.repo.member_type(name, t[j + 2]): name = self.repo.member_type(name, t[j + 2]); j += 2
                    cur, i, static = (name, 0), j + 1, True
        else: return None, i + 1
        while cur:
            if t[i] == "[" and t[i + 1] != "]" and cur[1]: cur, i = (cur[0], cur[1] - 1), src.match[i] + 1
            elif t[i] == "." and IDENT.match(t[i + 1]):
                name, i = t[i + 1], i + 1
                if name == "this": i += 1; continue
                if name == "class": self.on("class", cur[0], None, i); return None, i + 1
                if name in KEYWORDS or cur[1]: return None, i + 1
                if t[i + 1] == "(":
                    self.on("call", cur[0], name, i); cur, i = self.repo.result(cur[0], name, self.count(i + 1)), src.match[i + 1] + 1
                else: self.on("get", cur[0], name, i); cur, i = self.type_of(self.repo.field(cur[0], name)), i + 1
            else: break
        return cur, i

    def count(self, i):
        """Arguments of the call whose '(' is at i."""
        end, n, i = self.src.match[i], 0, i + 1
        while i < end:
            i = self.src.initialiser_end_or_close(i); n += 1
            i += 1
        return n

    def type_of(self, found):
        if not found: return None
        owner, f = found
        name = owner.src.resolve(f.type, owner)
        return (name, f.type[1]) if name else None

    def bare(self, x, i, call):
        """A name without a qualifier: a member of the innermost enclosing type that has it. For fields (None, 0) when its type is unknown."""
        owners, o = [c[1][0] for c in reversed(self.contexts) if c[1]], self.ty
        while o: owners.append(o.name); o = o.outer
        for o in owners:
            if call:
                r = self.repo.result(o, x, self.count(i + 1))
                if r: return r
            else:
                f = self.repo.field(o, x)
                if f: self.on("get", o, x, i); return self.type_of(f) or (None, 0)
        return None
