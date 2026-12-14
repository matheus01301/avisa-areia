"""Audita se cada parada por areia pertence a um veio da semente atual.

Somente análise posterior: o controlador do Minecraft não acessa este código.
"""

import argparse
import csv
import re
from pathlib import Path


class JavaRandom:
    def __init__(self, seed):
        self.seed = (seed ^ 0x5DEECE66D) & ((1 << 48) - 1)

    def next_bits(self, bits):
        self.seed = (self.seed * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)
        return self.seed >> (48 - bits)

    def next_int(self, bound):
        if bound & (bound - 1) == 0:
            return (bound * self.next_bits(31)) >> 31
        while True:
            bits = self.next_bits(31)
            value = bits % bound
            if bits - value + bound - 1 < 1 << 31:
                return value


def vein_columns(seed, density):
    random = JavaRandom(seed)
    columns = set()
    for x in range(10, 126):
        for z in range(-22, 23):
            if random.next_int(density) == 0:
                random.next_int(4)
                random.next_bits(1)
                columns.add((x, z))
    return columns


def audit(paths):
    trials = finds = 0
    for path in paths:
        with path.open(encoding='utf-8', newline='') as stream:
            for row in csv.DictReader(stream):
                columns = vein_columns(int(row['seed']), int(row['column_one_in']))
                if len(columns) != int(row['hidden_veins']):
                    raise ValueError(f"Gerador divergiu: {path}, {row['seed']}")
                trials += 1
                if row['success'] != 'true':
                    continue
                finds += 1
                match = re.search(r'areia encontrada em (-?\d+); (-?\d+); (-?\d+)', row['reason'])
                if not match or (int(match[1]), int(match[3])) not in columns or int(row['revealed']) <= 0:
                    raise ValueError(f"Achado não pertence à mina atual: {path}, {row['profile']}, {row['seed']}")
    return {'audited_trials': trials, 'finds_matching_current_seed': finds}


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('csv', type=Path, nargs='+')
    args = parser.parse_args()
    print(audit(args.csv))
