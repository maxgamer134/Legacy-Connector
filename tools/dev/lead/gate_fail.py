"""gate_fail.py <folder of the gate-reports artifact>: the failed unit tests with their messages (long paths on Windows included)."""
import html, os, re, sys

def main(top):
    seen = {}
    for root in ('build', os.path.join('loader', 'build')):
        d = os.path.abspath(os.path.join(top, root, 'reports', 'tests', 'test'))
        if os.name == 'nt': d = '\\\\?\\' + d
        index = os.path.join(d, 'index.html')
        if not os.path.isfile(index): continue
        text = open(index, encoding='utf-8').read()
        part = text[text.find('<h2>Failed<'):] if '<h2>Failed<' in text else ''
        part = part[:part.find('<h2>All<')]
        for name in sorted(set(re.findall(r'href="([^"#]+)/index\.html"', part))):
            folder = os.path.join(d, *html.unescape(name).split('/'))
            for f in sorted(os.listdir(folder)):
                if f == 'index.html' or not f.endswith('.html'): continue
                body = html.unescape(re.sub(r'<[^>]+>', '\n', open(os.path.join(folder, f), encoding='utf-8').read()))
                lines = [l.strip() for l in body.splitlines()]
                at = next((i for i, l in enumerate(lines) if re.match(r'[\w.$]+(Error|Exception|Failure)\b', l) and 'TestAborted' not in l), None)
                if at is None: continue
                own = next((l for l in lines[at + 1:] if l.startswith('at ') and 'legacyconnector' in l), '')
                key = (lines[at][:400], own)
                seen.setdefault(key, []).append('%s %s' % (name.split('/')[-1], f[:-5]))
    for (message, own), tests in seen.items():
        print('== %d: %s' % (len(tests), '; '.join(tests[:4]) + (' ...' if len(tests) > 4 else '')))
        print('   ' + message + ('\n   ' + own if own else ''))

main(sys.argv[1])
