import csv
from pathlib import Path
import tempfile
import unittest
from analyze_benchmark import analyze, summary


class BenchmarkAnalysisTest(unittest.TestCase):
    def test_slow_test_environment_is_rejected_instead_of_improving_the_score(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'slow.csv'
            path.write_text('profile,seed,success,seconds,cost_seconds,reason,wall_seconds\n'
                            'baseline,1,true,10,10,sand,30\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'lentidão'):
                analyze([path])

    def test_timeouts_do_not_reward_early_abandonment(self):
        risky = [{'success': 'true', 'seconds': '1', 'cost_seconds': '1', 'reason': 'sand'},
                 {'success': 'false', 'seconds': '1', 'cost_seconds': '30', 'reason': 'stuck'}]
        steady = [{'success': 'true', 'seconds': '10', 'cost_seconds': '10', 'reason': 'sand'}] * 2
        self.assertGreater(summary(steady)['budgeted_score_per_minute'], summary(risky)['budgeted_score_per_minute'])
        self.assertEqual(15.5, summary(risky)['budgeted_mean_seconds'])
        self.assertEqual(31, summary(risky)['effective_seconds_per_find'])

    def test_pairing_uses_seed_and_does_not_report_confidence_from_few_cases(self):
        rows = [
            {'profile': 'candidate', 'seed': '2', 'success': 'true', 'seconds': '18', 'cost_seconds': '18', 'reason': 'sand'},
            {'profile': 'baseline', 'seed': '1', 'success': 'true', 'seconds': '10', 'cost_seconds': '10', 'reason': 'sand'},
            {'profile': 'baseline', 'seed': '2', 'success': 'true', 'seconds': '20', 'cost_seconds': '20', 'reason': 'sand'},
            {'profile': 'candidate', 'seed': '1', 'success': 'true', 'seconds': '8', 'cost_seconds': '8', 'reason': 'sand'},
        ]
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'data.csv'
            with path.open('w', newline='', encoding='utf-8') as stream:
                writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
                writer.writeheader()
                writer.writerows(rows)
            result = analyze([path])['paired_against_baseline']['candidate']
            with self.assertRaisesRegex(ValueError, 'duplicada'):
                analyze([path, path])
        self.assertEqual(2, result['paired_trials'])
        self.assertEqual(-2, result['mean_cost_delta_seconds'])
        self.assertIsNone(result['bootstrap_95_percent_interval'])


if __name__ == '__main__':
    unittest.main()
