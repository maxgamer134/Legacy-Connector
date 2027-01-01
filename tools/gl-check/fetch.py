"""The mods' own files from Modrinth, checked by their sums, and the game's client file from Mojang."""
import json,hashlib,os,urllib.request
from concurrent.futures import ThreadPoolExecutor
def get(u):
    for n in range(3):
        try: return urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'shader-check'}),timeout=120).read()
        except Exception:
            if n==2: raise
os.makedirs('jars',exist_ok=True); P={p['url']:p for p in json.load(open('pins.json'))}
def one(p):
    d=get(p['url'])
    if hashlib.sha512(d).hexdigest()!=p['sha512']: raise SystemExit('another file: '+p['url'])
    open('jars/'+hashlib.sha1(p['url'].encode()).hexdigest()+'.jar','wb').write(d)
with ThreadPoolExecutor(6) as e: list(e.map(one,P.values()))
m=json.loads(get('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')); v=json.loads(get(next(x['url'] for x in m['versions'] if x['id']=='1.21.1')))
d=get(v['downloads']['client']['url']); assert hashlib.sha1(d).hexdigest()==v['downloads']['client']['sha1']; open('client.jar','wb').write(d); print(len(P),'files and the client')
