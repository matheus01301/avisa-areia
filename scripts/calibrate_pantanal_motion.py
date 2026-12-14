"""Compare ground pursuit displacement, not just the movement attribute."""
import collections
import gzip
import json
import math
import os
import sys
from pathlib import Path

def measure(frames, baseline, names, rows):
    for previous, current in zip(frames, frames[1:]):
        dt = current['tick']-previous['tick']
        old = {m['id']:m for m in previous['mobs']}
        if dt <= 0:
            continue
        for mob in current['mobs']:
            if mob['id'] not in old:
                continue
            other = old[mob['id']]
            a, b = other['position'], mob['position']
            dx, dz = b['x']-a['x'], b['z']-a['z']
            length = math.hypot(dx,dz)
            px,pz = previous['player']['x']-a['x'], previous['player']['z']-a['z']
            distance = math.hypot(px,pz)
            if distance<4 or distance>22 or abs(b['y']-a['y'])>.15 or length<.05 or length/dt>.9:
                continue
            if (dx*px+dz*pz)/(length*distance)<.8:
                continue
            name=mob.get('name',names.get(mob['id'],'' )).split('\ue046')[0].strip()
            speed=baseline.get(mob['id'],baseline.get(name,mob['speed']))
            mode='frenzy' if mob['speed']/speed>1.15 else 'normal'
            rows[name,mode].append(length/dt*20)

real=collections.defaultdict(list)
root=Path(os.environ['APPDATA'])/'ModrinthApp/profiles/1.21/avisa-areia/saque'
for file in sorted(root.glob('derrota-*.json'),key=lambda p:p.stat().st_mtime,reverse=True)[:150]:
    catalog=root/f'mobs-{file.stem[8:]}.json.gz'
    if not catalog.exists(): continue
    c=json.loads(gzip.decompress(catalog.read_bytes())); baseline={};names={}
    if c.get('island')!='Ilha Pantanal':continue
    incident=json.loads(file.read_text(encoding='utf-8'))
    if incident.get('outcome',{}).get('difficulty')!='facil':continue
    for v in c['variants']:
        baseline.setdefault(v['id'],v['speed']);names.setdefault(v['id'],v['name'])
    measure(incident['frames'],baseline,names,real)

native=collections.defaultdict(list)
traces=[json.loads(p.read_text(encoding='utf-8'))['frames'] for p in Path('build/run/clientGameTest').glob('pantanal-trace-*.json')]
if not traces:raise SystemExit('Run the calibrated Pantanal native replay first; no motion traces found.')
baseline={}
for frames in traces:
    for f in frames:
        for m in f['mobs']:
            name=m['name'].split('\ue046')[0].strip();baseline[name]=min(baseline.get(name,m['speed']),m['speed'])
for frames in traces: measure(frames,baseline,{},native)

def stats(rows):
    return {k:{'n':len(v),'p90':sorted(v)[int((len(v)-1)*.9)]} for k,v in rows.items() if len(v)>=5}
a,b=stats(real),stats(native);gains={}
fixture_files=list(Path('benchmarks/pantanal-recorded-mobs').glob('*.gz'))
applied=json.loads(gzip.decompress(fixture_files[0].read_bytes())).get('replicaModel',{}).get('motionGains',{}) if fixture_files else {}
for kind in sorted({k[0] for k in a}):
    normal,frenzy=a.get((kind,'normal')),a.get((kind,'frenzy'))
    n,f=b.get((kind,'normal')),b.get((kind,'frenzy'))
    if not normal or not n:continue
    ratio=normal['p90']/n['p90']
    prior=applied.get(kind,{'normal':1,'frenzyExtra':1})
    extra=(frenzy['p90']/f['p90']/ratio) if frenzy and f else 1
    # Goal speed changes the effective navigation speed quadratically in this AI.
    gains[kind]={'normal':prior['normal']*math.sqrt(ratio),'frenzyExtra':prior['frenzyExtra']*math.sqrt(extra)}
report={'real':{str(k):v for k,v in a.items()},'native':{str(k):v for k,v in b.items()},'applied_gains':applied,'suggested_gains':gains,'method':'p90 ground pursuit, distance4..22, dy<=.15, forward cosine>=.8; excludes obvious impulses; goal correction uses square root of measured speed ratio'}
verify='--verify-only' in sys.argv
Path('benchmarks/pantanal-motion-verification.json' if verify else 'benchmarks/pantanal-motion-calibration.json').write_text(json.dumps(report,ensure_ascii=True,indent=2),encoding='utf-8')
if '--apply' in sys.argv:
    for file in Path('benchmarks/pantanal-recorded-mobs').glob('*.gz'):
        d=json.loads(gzip.decompress(file.read_bytes()));d['replicaModel']['motionGains']=gains;file.write_bytes(gzip.compress(json.dumps(d,ensure_ascii=True).encode(),mtime=0))
print(json.dumps(report,ensure_ascii=True))
