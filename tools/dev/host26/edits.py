"""Replacing a member use in Java source by a new name or a pattern ({r} receiver, {a} {a1} arguments, {t} class of a new)."""
import re


def skip_back(t, i):
    while i > 0 and t[i - 1].isspace():
        i -= 1
    return i


def close(t, i):
    depth, q = 0, None
    while i < len(t):
        c = t[i]
        if q:
            if c == '\\':
                i += 1
            elif c == q:
                q = None
        elif c in '"\'':
            q = c
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
            if not depth:
                return i + 1
        i += 1
    return -1


def receiver(t, dot):
    i = skip_back(t, dot)
    while True:
        j = i
        while j > 0 and t[j - 1] in ')]':
            depth, k = 0, j - 1
            while k >= 0:
                depth += (t[k] in ')]') - (t[k] in '([')
                if not depth:
                    break
                k -= 1
            if k < 0:
                return -1
            j = k
        while j > 0 and (t[j - 1].isalnum() or t[j - 1] in '_$'):
            j -= 1
        if j == i:
            return -1
        k = skip_back(t, j)
        if t[k - 1:k] == '.':
            i = skip_back(t, k - 1)
            continue
        return j


def arguments(t, a, b):
    """Ranges of the arguments between a and b."""
    out, depth, q, start, i = [], 0, None, a, a
    while i < b:
        c = t[i]
        if q:
            if c == '\\':
                i += 1
            elif c == q:
                q = None
        elif c in '"\'':
            q = c
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
        elif c == ',' and not depth:
            out.append((start, i))
            start = i + 1
        i += 1
    if t[start:b].strip():
        out.append((start, b))
    trim = []
    for s, e in out:
        while s < e and t[s].isspace():
            s += 1
        trim.append((s, skip_back(t, e)))
    return trim


def pieces(t, p, name, new, kind):
    """The replacements [(from, to, text)] of one use, or None when the pattern does not fit it."""
    if '{' not in new:
        dot = skip_back(t, p)
        if '.' in new and t[dot - 1:dot] == '.':  # a full name takes the place of what stands before the dot as well
            start = receiver(t, dot - 1)
            return None if start < 0 else [(start, p + len(name), new)]
        return [(p, p + len(name), new)]
    if kind not in ('call', 'field', 'new'):
        return None
    end = p + len(name)
    ranges = {}
    if kind == 'new':
        o = t.find('(', end)
        end = close(t, o)
        if end < 0 or t[end:end + 40].lstrip().startswith('{'):
            return None
        s = p + 3
        while t[s].isspace():
            s += 1
        ranges['t'] = (s, o)
        list_ = arguments(t, o + 1, end - 1)
        if list_:
            ranges['a'] = (list_[0][0], list_[-1][1])
        for i, r in enumerate(list_, 1):
            ranges['a%d' % i] = r
    if kind == 'call':
        o = t.find('(', end)
        end = close(t, o)
        if end < 0:
            return None
        list_ = arguments(t, o + 1, end - 1)
        if list_:
            ranges['a'] = (list_[0][0], list_[-1][1])
        for i, r in enumerate(list_, 1):
            ranges['a%d' % i] = r
    dot = skip_back(t, p)
    if kind != 'new' and t[dot - 1:dot] == '.':
        start = receiver(t, dot - 1)
        if start < 0:
            return None
        ranges['r'] = (start, skip_back(t, dot - 1))
    else:
        start = p
        new = new.replace('{r}.', '')
        if '{r}' in new:
            ranges['r'] = None
            new = new.replace('{r}', 'this')
    out, at = [], start
    parts = re.split(r'\{(\w+)\}', new)
    for i in range(0, len(parts), 2):
        lit = parts[i]
        if i + 1 < len(parts):
            key = parts[i + 1]
            if key not in ranges:
                if key == 'a':
                    ranges[key] = (end - 1, end - 1)
                else:
                    return None
            s, e = ranges[key]
            if s < at:
                return None
            out.append((at, s, lit))
            at = e
        else:
            out.append((at, end, lit))
    return out


def merged(now, edits):
    """The text with all replacements in it, and how many had to be left out because they overlap."""
    flat, lost = [], 0
    for group in edits:
        lo, hi = group[0][0], group[-1][1]
        for s, e, text in group:
            if s != e or text:
                # at one place the wider edit opens first and closes last
                flat.append((s, e, -(hi - lo) if s == lo else hi - lo, text))
    flat.sort(key=lambda x: (x[0], x[1], x[2]))
    out, at = [], 0
    for s, e, w, text in flat:
        if s < at:
            lost += 1
            continue
        out += [now[at:s], text]
        at = e
    return ''.join(out) + now[at:], lost
