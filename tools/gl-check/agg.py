"""The downloaded files in the shape the collecting scripts read."""
import json,hashlib
rows=[dict(j='!'.join([hashlib.sha1(p['url'].encode()).hexdigest()+'.jar']+p['inner']),sh=p['sh'],c={'glShaderSource':1},v=p['v'],k=p['k']) for p in json.load(open('pins.json'))]
ver=lambda r:r['v']
key=lambda r:r['k']
