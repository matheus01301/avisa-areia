"""Build test inputs from locally recorded mobs; retain the measured/estimated boundary."""
import collections
import gzip
import json
import os
from pathlib import Path
import re
import statistics

root = Path(os.environ['APPDATA']) / 'ModrinthApp/profiles/1.21/avisa-areia/saque'
out = Path('benchmarks/pantanal-recorded-mobs')
out.mkdir(exist_ok=True)
motion_profile = json.loads(Path('benchmarks/pantanal-motion-profile.json').read_text(encoding='utf-8'))
files = sorted(root.glob('mobs-*.json.gz'), key=lambda p: p.stat().st_mtime, reverse=True)[:180]
catalogs = [(p, json.loads(gzip.decompress(p.read_bytes()))) for p in files]
heart = re.compile('\ue046\\s*([0-9]+)')
damages = collections.defaultdict(list)
freeze = collections.defaultdict(list)
for _, data in catalogs:
    if data.get('island') != 'Ilha Pantanal':
        continue
    labels = collections.defaultdict(list)
    for label in data['labels']:
        match = heart.search(label['text'])
        if match:
            labels[label['id']].append((label['tick'], int(match[1]), label['text'].split('\ue046')[0].strip()))
    for attack in data['attacks']:
        if attack['charge'] < .95:
            continue
        series = labels[attack['target']]
        before = [v for v in series if v[0] <= attack['tick']]
        after = [v for v in series if 0 < v[0] - attack['tick'] <= 6]
        if before and after and 0 < before[-1][1] - after[0][1] < before[-1][1]:
            damages[before[-1][2]].append(before[-1][1] - after[0][1])
    base = min((o['movementSpeed'] for o in data['overlays'] if o['frozenTicks'] == 0), default=data['entry']['movementSpeed'])
    for overlay in data['overlays']:
        if overlay['frozenTicks'] > 0:
            freeze[overlay['frozenTicks'] // 5 * 5].append(overlay['movementSpeed'] / base)

medians = {kind: statistics.median(values) for kind, values in damages.items()}
# Lower quantile limits the sprinting contribution; provenance remains explicit.
curve = [{'frozenTicks': f, 'speedRatio': sorted(values)[int(len(values)*.2)], 'samples': len(values)}
         for f, values in sorted(freeze.items()) if len(values) >= 5]
selected = {}
for path, data in catalogs:
    effects = [e['text'].strip().lower() for e in data['events']]
    effect = next((e.split(':', 1)[1].strip() for e in effects if e in ('efeito: frenesi', 'efeito: congelamento')), None)
    if not effect or data['result'] not in ('derrota', 'recompensa') or (effect, data['result']) in selected:
        continue
    entry_tick = data['entry']['tick']
    first = {}
    for variant in data['variants']:
        if variant['tick'] <= entry_tick + 40:
            first.setdefault(variant['id'], variant)
    if not 28 <= len(first) <= 34:
        continue
    max_hp = max((int(match[1]) for o in data['overlays'] for s in o['lines']
                  if 'atlasofwar' in s and (match := heart.search(s))), default=200)
    start_tick = next(e['tick'] for e in data['events'] if e['text'].strip().lower() == 'efeito: ' + effect)
    data['replicaModel'] = {
        'playerMaxHP': max_hp, 'damageByKind': medians, 'freezeCurve': curve,
        'soulCapacity': 6, 'challengeKills': 8, 'challengeTicks': 400,
        'effect': effect, 'effectStartsAt': max(0, start_tick-entry_tick),
        'frenzySpeedMultiplier': 1.25, 'frenzyDamageMultiplier': 1,
        'incomingDamageHP': 22, 'regenHPPerSecond': 4,
        'motionGains': motion_profile['navigation_goal_factors'],
        'estimated': ['incoming damage lacks exact source attribution', 'passive healing',
                      'freeze lower quantile removes sprint imperfectly', 'freeze tail beyond observations',
                      'ranged mob AI remains vanilla', 'own damage skill uses round median'],
    }
    target = out / (effect + '-' + data['result'] + '.json.gz')
    target.write_bytes(gzip.compress(json.dumps(data, ensure_ascii=True).encode(), mtime=0))
    selected[effect, data['result']] = {'source': path.name, 'target': str(target), 'mobs': len(first)}

report = {'selected': list(selected.values()), 'damage_samples': {k: len(v) for k,v in damages.items()},
          'damage_medians': medians, 'freeze_curve': curve, 'map': 'benchmarks/pantanal-arena.json.gz'}
Path('benchmarks/pantanal-real-calibration.json').write_text(json.dumps(report, ensure_ascii=True, indent=2), encoding='utf-8')
print(json.dumps({'selected': list(selected.values()), 'damage_medians': medians, 'freeze_bins':len(curve)}, ensure_ascii=True))
