"""Figura estática do tempo até encontrar areia, incluindo tentativas sem achado."""

import argparse
import csv
from pathlib import Path

import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt

from analyze_benchmark import analyze


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('csv', type=Path, nargs='+')
    parser.add_argument('--output-stem', type=Path, required=True)
    args = parser.parse_args()
    result = analyze(args.csv)
    rows = []
    for path in args.csv:
        with path.open(encoding='utf-8', newline='') as stream:
            rows.extend(csv.DictReader(stream))
    labels = {'baseline': 'Referência 1.5', 'narrow': 'Passada estreita', 'fast': 'Ciclo rápido', 'vertical': 'Ajuste vertical'}
    fig, (curve, score) = plt.subplots(1, 2, figsize=(10, 4.5), gridspec_kw={'width_ratios': [1.7, 1]})
    cap = max(float(row['cost_seconds']) for row in rows)
    colors = ['#546e7a', '#157f61', '#e08a32', '#8163a8', '#bd5462']
    for index, (name, stats) in enumerate(result['profiles'].items()):
        found = sorted(float(row['seconds']) for row in rows if row['profile'] == name and row['success'] == 'true')
        color = colors[index % len(colors)]
        label = labels.get(name, name)
        curve.step([0] + found + [cap], [0] + [(i + 1) * 100 / stats['trials'] for i in range(len(found))]
                   + [stats['success_rate'] * 100], where='post', label=label, color=color, linewidth=2)
        score.bar(index, stats['budgeted_score_per_minute'], color=color, width=.6)
        score.text(index, stats['budgeted_score_per_minute'],
                   f"{stats['budgeted_score_per_minute']:.2f}\n{stats['finds']}/{stats['trials']} achados",
                   ha='center', va='bottom', fontsize=9)
    curve.set(xlabel='Tempo de busca (s)', ylabel='Rodadas com areia encontrada (%)',
              title='Tempo até o achado', xlim=(0, cap), ylim=(0, 100))
    curve.legend(frameon=False, loc='upper left')
    curve.grid(alpha=.2)
    score.set(xticks=range(len(result['profiles'])),
              xticklabels=[labels.get(name, name) for name in result['profiles']],
              ylabel='Achados por minuto de busca', title='Score com todas as tentativas')
    score.set_ylim(0, max(stats['budgeted_score_per_minute'] for stats in result['profiles'].values()) * 1.35 or 1)
    for axis in (curve, score):
        axis.spines[['top', 'right']].set_visible(False)
    fig.suptitle('Minecraft local · mesmas minas para cada estratégia', fontsize=12)
    fig.text(.5, .015, 'Sem achado: conta todo o limite de tempo. Simulação do ambiente; não reproduz o plugin original.',
             ha='center', fontsize=8, color='#555555')
    fig.tight_layout(rect=(0, .05, 1, .94))
    args.output_stem.parent.mkdir(parents=True, exist_ok=True)
    for extension in ('svg', 'png'):
        fig.savefig(args.output_stem.with_suffix('.' + extension), dpi=160)
    plt.close(fig)


if __name__ == '__main__':
    main()
