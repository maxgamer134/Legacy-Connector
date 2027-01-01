import json,re,base64,sys,zipfile,io,collections as C
sys.path.insert(0,'.'); src=open('strings.py',encoding='utf8').read(); ns={}
exec(src[:src.index('GL=re.compile')],ns); strings=ns['strings']
ROOT='jars/'
b=lambda s: '-' if s is None else base64.b64encode(s.encode('utf8','replace')).decode()
rows=[];seen=set();R=C.defaultdict(set)
def emit(o,name,v,f):
    k=(o['v'],o['mod'],name,v,f)
    if k in seen: return
    seen.add(k); rows.append(['link' if o['v'] in('1.7.10','1.8-1.11','1.12.2') else 'raw',o['v'],o['mod'],'class '+o['cls'].split('/')[-1]+' '+name,b(v),b(f)])
def miss(o,why):
    k=(o['v'],o['mod'],o['cls'])
    if k not in seen: seen.add(k); rows.append(['miss',o['v'],o['mod'],'class '+o['cls'].split('/')[-1],why])
GENERATED={'angelica','oculus','embeddium','rubidium','physicsmod','gtnhlib','dragonapi'}
ALL=json.load(open('strings.json',encoding='utf8'))
for o in ALL:
    n=o['cls'].split('/')[-1]; w=[x for x in o['s'] if re.search(r'\bmain\s*\(',x)]
    if n in('ImGuiImplGl3.class','ImGuiGL3.class','ImGuiGl3Compat.class'):
        V=[x for x in w if 'gl_Position' in x]; F=[x for x in w if 'gl_Position' not in x]
        for h,v,f in zip(('120','130','300 es','410 core'),V,F): emit(o,'GLSL '+h,'#version '+h+'\n'+v,'#version '+h+'\n'+f)
        continue
    if n.startswith('CommonGLKt$'): R[(o['v'],o['mod'],o['jar'])].add(o['cls']); continue
    if n=='SafeWalkGuiScreen.class':
        z=zipfile.ZipFile(ROOT+o['jar'].split('!')[0])
        for p in o['jar'].split('!')[1:]: z=zipfile.ZipFile(io.BytesIO(z.read(p)))
        s=strings(z.read(o['cls'])); i=next(i for i,x in enumerate(s) if 'uWideMipBias;' in x)
        part=s[i-6:i+8]
        for x in part: print('SAFEWALK',repr(x[:70]),'...',repr(x[-90:]))
        o['part']=part; A=s[i]; E=[x for x in s if x.startswith('texture2D(')]
        B=next(x for x in s if 'roundedMask() * 0.975' in x); rest=[x for x in s if 'sampleWide(vec2' in x]
        print('wide def in',[('A' if x is A else 'B' if x is B else repr(x[:120])) for x in rest])
        v=next(x for x in s if 'ftransform' in x); mid=rest[0] if rest and rest[0] is not B and rest[0] is not A else None
        for h,q in(('with bias',(E[0],E[2])),('without bias',(E[1],E[1]))):
            emit(o,h,v,A+q[0]+(mid+q[1]+B if mid else B))
        continue
    whole=[x for x in w if '%' not in x and '\x01' not in x and len(x)>30 and ('gl_' in x or 'out vec4' in x) and 'Markdown' not in x]
    if n in('AttributeTransformer.class','VanillaTransformer.class','MarkdownFragment.class','Iris$ShaderTransformExecutor.class','GlslShaderRuntime.class') : whole=[]
    V=[x for x in whole if 'gl_Position' in x]; F=[x for x in whole if 'gl_Position' not in x]
    if n=='Programs.class' or len(V)==1:
        for i,f in enumerate(F): emit(o,str(i+1),V[0],f)
        if not F: emit(o,'vertex alone',V[0],None)
    else:
        for i in range(max(len(V),len(F))): emit(o,str(i+1),V[i] if i<len(V) else None,F[i] if i<len(F) else None)
    if not whole and w or len(o['s'])>len(whole) and o['mod'] in GENERATED or n in('KawasePass.class','GlslShaderRuntime.class'): miss(o,'the class puts it together while the game runs')
for (v,m,j),cl in R.items():
    z=zipfile.ZipFile(ROOT+j.split('!')[0])
    for p in j.split('!')[1:]: z=zipfile.ZipFile(io.BytesIO(z.read(p)))
    o=dict(v=v,mod=m,cls='CommonGLKt.class')
    for h in('120','130','410_core'):
        t=[]
        for k in('vertex','fragment'):
            c=next((x for x in cl if f'{k}Shader_glsl_{h}$' in x),None); s=strings(z.read(c)) if c else []
            s=[x for x in s if re.search(r'layout|main|uniform|vec',x)]; r=''
            if c and h=='410_core' : print('410 pieces',k,[x[:90] for x in s])
            for i,x in enumerate(s): r+=x+(str(i) if x.rstrip().endswith('=') else '')
            t.append('#version '+h.replace('_',' ')+'\n'+r)
        emit(o,'GLSL '+h,*t)
open('classes.tsv','w',encoding='utf8',newline='\n').write(''.join('\t'.join(r)+'\n' for r in rows))
print(C.Counter((r[0],r[1],r[2]) for r in rows))
