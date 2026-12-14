"""Resumo e comparação pareada dos ensaios locais no Minecraft."""

import argparse
import csv
import json
from pathlib import Path
import random
import statistics


def percentile(values, fraction):
    values = sorted(values)
    if not values:
        return None
    position = (len(values) - 1) * fraction
    low = int(position)
    high = min(low + 1, len(values) - 1)
    return values[low] + (values[high] - values[low]) * (position - low)


def summary(rows):
    good = [row for row in rows if row['success'] == 'true']
    costs = [float(row['cost_seconds']) for row in rows]
    active = sum(float(row['seconds']) for row in rows)
    found = [float(row['seconds']) for row in good]
    return {
        'trials': len(rows), 'finds': len(good), 'success_rate': len(good) / len(rows),
        'budgeted_mean_seconds': statistics.mean(costs),
        'budgeted_score_per_minute': 60 * len(good) / sum(costs),
        'effective_seconds_per_find': sum(costs) / len(good) if good else None,
        'active_score_per_minute': 60 * len(good) / active if active else 0,
        'successful_mean_seconds': statistics.mean(found) if found else None,
        'successful_median_seconds': statistics.median(found) if found else None,
        'successful_p90_seconds': percentile(found, 0.9),
        'failures': [row['reason'] for row in rows if row['success'] != 'true'],
    }


def analyze(paths):
    rows = []
    for path in paths:
        with path.open(encoding='utf-8', newline='') as stream:
            rows.extend(row for row in csv.DictReader(stream) if row.get('cost_seconds') is not None and row.get('reason') is not None)
    groups = {}
    seen = set()
    for row in rows:
        if row.get('wall_seconds') and float(row['wall_seconds']) > float(row['seconds']) * 1.25 + 1:
            raise ValueError(f"Rodada inválida por lentidão do ambiente: {row['profile']}, {row['seed']}")
        key = (row['profile'], row['seed'])
        if key in seen:
            raise ValueError(f'Rodada duplicada para perfil/semente: {key}')
        seen.add(key)
        groups.setdefault(row['profile'], []).append(row)
    results = {name: summary(group) for name, group in groups.items()}
    conditions = {}
    for field in ('reveal_radius', 'column_one_in', 'aoe'):
        values = sorted({row[field] for row in rows if field in row})
        if values:
            conditions[field] = {value: {name: summary([row for row in group if row.get(field) == value])
                                        for name, group in groups.items() if any(row.get(field) == value for row in group)}
                                 for value in values}
    paired = {}
    if 'baseline' in groups:
        baseline = {row['seed']: row for row in groups['baseline']}
        for name, group in groups.items():
            if name == 'baseline':
                continue
            other = {row['seed']: row for row in group}
            seeds = sorted(baseline.keys() & other.keys())
            differences = [float(other[seed]['cost_seconds']) - float(baseline[seed]['cost_seconds']) for seed in seeds]
            if not differences:
                continue
            rng = random.Random(20261024)
            bootstrap = []
            score_bootstrap = []
            baseline_costs = [float(baseline[seed]['cost_seconds']) for seed in seeds]
            other_costs = [float(other[seed]['cost_seconds']) for seed in seeds]
            baseline_hits = [baseline[seed]['success'] == 'true' for seed in seeds]
            other_hits = [other[seed]['success'] == 'true' for seed in seeds]
            if len(seeds) >= 20:
                for _ in range(5000):
                    sample = rng.choices(range(len(seeds)), k=len(seeds))
                    bootstrap.append(statistics.mean(differences[i] for i in sample))
                    score_bootstrap.append(60 * (sum(other_hits[i] for i in sample) / sum(other_costs[i] for i in sample)
                                                - sum(baseline_hits[i] for i in sample) / sum(baseline_costs[i] for i in sample)))
            paired[name] = {'paired_trials': len(seeds), 'mean_cost_delta_seconds': statistics.mean(differences),
                            'bootstrap_95_percent_interval': [percentile(bootstrap, .025), percentile(bootstrap, .975)] if bootstrap else None,
                            'score_delta_per_minute': 60 * (sum(other_hits) / sum(other_costs) - sum(baseline_hits) / sum(baseline_costs)),
                            'score_delta_bootstrap_95_percent_interval': [percentile(score_bootstrap, .025), percentile(score_bootstrap, .975)] if score_bootstrap else None,
                            'faster_seeds': sum(value < 0 for value in differences),
                            'slower_seeds': sum(value > 0 for value in differences),
                            'tied_seeds': sum(value == 0 for value in differences)}
    return {'profiles': results, 'paired_against_baseline': paired, 'conditions': conditions,
            'method': 'Mesmas posições ocultas por semente; ordem alternada. O custo de uma rodada sem areia é o limite completo de tempo, mesmo se o controlador parar antes. Intervalo bootstrap pareado descritivo somente a partir de 20 pares; a confirmação usa sementes novas.'}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('csv', nargs='+', type=Path)
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    result = analyze(args.csv)
    text = json.dumps(result, indent=2, ensure_ascii=False)
    print(text)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(text + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
