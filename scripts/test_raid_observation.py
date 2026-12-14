import unittest
from analyze_raid_observation import episodes, seconds, summarize


class ObservationTest(unittest.TestCase):
    def test_safety_stop_is_reported_separately_from_a_win_or_defeat(self):
        records = episodes("[21:00:00] [INFO]: Saque automático ligado. H para parar.\n[21:00:10] [INFO]: Saque automático parado: água, fogo ou queda.")
        report = summarize(records, seconds("21:00:00"), seconds("21:00:15"))
        self.assertEqual(report["safety_stops"], 1)
        self.assertEqual(report["fully_observed_runs"], 0)
        self.assertEqual(report["completed_first_areas"], 0)

    def test_deduplicates_chat_and_excludes_partial_runs_from_the_rate(self):
        log = """[21:00:00] [INFO]: Saque automático ligado. H para parar.
[21:00:00] [INFO]: [CHAT] Saque automático ligado. H para parar.
[21:00:10] [INFO]: [saque ciclo] aguardando retorno para reiniciar; derrota=true
[21:00:10] [INFO]: [CHAT] Mortes totais: 2
[21:00:20] [INFO]: Saque automático ligado. H para parar.
[21:00:30] [INFO]: Saque automático parado: baú sem recompensa; primeira área concluída.
[21:00:30] [INFO]: [CHAT] Saque automático parado: baú sem recompensa; primeira área concluída.
[21:00:40] [INFO]: Saque automático ligado. H para parar.
[21:00:50] [INFO]: [saque ciclo] aguardando retorno para reiniciar; derrota=true
"""
        records = episodes(log)
        self.assertEqual(len(records), 3)
        self.assertEqual(records[0]["reported_deaths"], 2)
        report = summarize(records, seconds("21:00:05"), seconds("21:00:45"))
        self.assertEqual(report["fully_observed_runs"], 1)
        self.assertEqual(report["completed_first_areas"], 1)
        self.assertEqual(report["defeat_rate"], 0)
        self.assertEqual(len(report["observed_runs"]), 3)


if __name__ == "__main__":
    unittest.main()
