import sys,re,zipfile,io,json,base64,posixpath as pp,collections as C
sys.path.insert(0,'.')
from agg import rows,ver,key
ROOT='jars/'
GAME='client.jar'
LAYER='../../src/main/resources/'
b=lambda s: base64.b64encode(s.encode('utf8','replace')).decode() if s is not None else '-'
out=open('programs.tsv','w',encoding='utf8',newline='\n'); n=C.Counter()
def emit(*a): out.write('\t'.join(a)+'\n'); n[a[0]+' '+a[1]]+=1
dec=lambda z,f: z.read(f).decode('utf8','replace')
EXT={'vsh':0,'vert':0,'vs':0,'vp':0,'fsh':1,'frag':1,'fs':1,'fp':1}
game=zipfile.ZipFile(GAME); G={f:dec(game,f) for f in game.namelist() if re.search(r'shaders/.*\.(vsh|fsh|glsl|json)$',f)}
for f,s in G.items():
    m=re.match(r'assets/minecraft/shaders/include/(.*)$',f)
    if m: emit('inc','*','minecraft:'+m.group(1),b(s))
def programs(v,mod,S,incs=True):
    """S: path -> text of one jar"""
    used=set()
    for f,s in S.items():
        m=re.match(r'assets/([^/]+)/shaders/include/(.*)$',f)
        if m: emit('inc',mod,m.group(1)+':'+m.group(2),b(s)); used.add(f)
    for f,s in S.items():
        m=re.match(r'assets/([^/]+)/shaders/(core|program)/(.*)\.json$',f)
        if not m: continue
        try: d=json.loads(re.sub(r'(?m)^\s*//.*$','',s))
        except Exception: continue
        if not isinstance(d,dict) or 'vertex' not in d or 'fragment' not in d: continue
        src=[]
        for k,e in(('vertex','.vsh'),('fragment','.fsh')):
            a=str(d[k]); ns,p=a.split(':',1) if ':' in a else ('minecraft',a)
            c=[f'assets/{ns}/shaders/{m.group(2)}/{p}{e}',f'assets/{m.group(1)}/shaders/{m.group(2)}/{p}{e}']
            hit=next((x for x in c if x in S),None); used.update(x for x in c if x in S)
            src.append(S[hit] if hit else next((G[x] for x in c if x in G),None))
        if None in src: emit('miss',v,mod,f,'stage not in the jar'); continue
        emit('json',v,mod,f,b(src[0]),b(src[1]))
    D=C.defaultdict(lambda:({},{}))
    for f,s in S.items():
        e=f.rsplit('.',1)[-1]
        if f in used or e not in EXT: continue
        D[pp.dirname(f)][EXT[e]][pp.basename(f).rsplit('.',1)[0]]=(f,s)
    for d,(V,F) in D.items():
        for k in sorted(set(V)|set(F)):
            vv,ff=V.get(k),F.get(k); how='pair'
            if vv is None and len(V)==1: vv=next(iter(V.values())); how='only vertex file of the folder'
            elif ff is None and len(F)==1 and V: ff=next(iter(F.values())); how='only fragment file of the folder'
            elif vv is None or ff is None: how='alone'
            bad=[x[0] for x in(vv,ff) if x and not re.search(r'\bmain\s*\(',x[1])]
            inc=[x[0] for x in(vv,ff) if x and re.search(r'(?m)^\s*#\s*(include|import|use|flw)|^\s*\{\{|\$\{|^\s*#(type|variable|template)',x[1])]
            name=(ff or vv)[0]
            if bad or inc: emit('miss',v,mod,name,'the mod puts it together itself: '+('no main' if bad else 'own includes')); continue
            emit('link' if v in('1.7.10','1.8-1.11','1.12.2') else 'raw',v,mod,name+('' if how=='pair' else ' ['+how+']'),b(vv and vv[1]),b(ff and ff[1]))
for r in rows:
    v=ver(r)
    if not r.get('sh') or v not in('1.7.10','1.8-1.11','1.12.2','1.16.5','1.20.1'): continue
    parts=r['j'].split('!'); z=zipfile.ZipFile(ROOT+parts[0])
    for p in parts[1:]: z=zipfile.ZipFile(io.BytesIO(z.read(p)))
    programs(v,key(r),{f:dec(z,f) for f in z.namelist() if re.search(r'\.(vsh|vert|vs|vp|fsh|frag|fs|fp|glsl)$',f) or '/shaders/' in f and f.endswith('.json')})
import os
S={}
for d,_,fs in os.walk(LAYER+'assets'):
    if 'shaders' in d:
        for f in fs: p=pp.join(d.replace('\\','/'),f); S[p[len(LAYER):]]=open(p,encoding='utf8').read()
programs('layer','legacyconnector',S); programs('game','minecraft',G)
out.close(); print(dict(n))
