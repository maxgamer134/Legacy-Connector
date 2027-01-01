import sys,re,zipfile,io,struct,json,collections as C
sys.path.insert(0,'.')
from agg import rows,ver,key
ROOT='jars/'
W=('1.7.10','1.8-1.11','1.12.2','1.16.5','1.20.1')
def strings(d):
    """the constants of one class that code loads as text, and the recipes of joined text"""
    n=struct.unpack('>H',d[8:10])[0]; p=10; U={}; S=[]; i=1
    while i<n:
        t=d[p]
        if t==1:
            l=struct.unpack('>H',d[p+1:p+3])[0]; U[i]=d[p+3:p+3+l]; p+=3+l
        elif t in(3,4,9,10,11,12,17,18): p+=5
        elif t in(5,6): p+=9; i+=1
        elif t in(7,8,16,19,20):
            if t==8: S.append(struct.unpack('>H',d[p+1:p+3])[0])
            p+=3
        elif t==15: p+=4
        else: raise ValueError(t)
        i+=1
    return [U[s].replace(b'\xc0\x80',b'\0').decode('utf8','replace') for s in S]
GL=re.compile(r'\bgl_[A-Z]\w+|#version\s+\d|\bvoid\s+main\b|\b(uniform|varying|attribute)\s+\w+\s+\w+|\btexture2D\(')
only=set(); out=[]; bad=C.Counter()
for r in rows:
    v=ver(r)
    if v not in W or not any(re.search(r'gl\w*ShaderSource|glCreateShaderProgram',c) for c in r.get('c',{})): continue
    if not r.get('sh'): only.add((v,key(r)))
    parts=r['j'].split('!'); z=zipfile.ZipFile(ROOT+parts[0])
    for p in parts[1:]: z=zipfile.ZipFile(io.BytesIO(z.read(p)))
    for f in z.namelist():
        if not f.endswith('.class'): continue
        try: d=z.read(f)
        except Exception as e: bad[str(e)[:60]]+=1; continue
        if not re.search(rb'gl_[A-Z]|#version|void main|uniform |texture2D\(',d): continue
        try: s=[x for x in strings(d) if GL.search(x)]
        except Exception as e: bad[type(e).__name__]+=1; continue
        if s: out.append(dict(v=v,mod=key(r),only=not r.get('sh'),jar=r['j'],cls=f,s=s))
json.dump(out,open('strings.json','w',encoding='utf8'),ensure_ascii=False)
print(len(only),'mods only in classes;',len(out),'classes; errors',dict(bad))
have=C.defaultdict(lambda:[0,0,0])
for o in out:
    h=have[(o['only'],o['v'],o['mod'])]; h[0]+=1
    for x in o['s']: h[1 if re.search(r'\bmain\s*\(',x) else 2]+=1
for k in sorted(have,reverse=True): print(k,'classes %d, whole %d, pieces %d'%tuple(have[k]))
print('no text found:',sorted(only-{(o['v'],o['mod']) for o in out}))
