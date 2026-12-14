import unittest
from sand_score import parse_session, summarize


class SandScoreTest(unittest.TestCase):
    def test_continuous_collection_counts_finds_and_all_active_time(self):
        text = """ - avisaareia 1.7.0
[12:00:00] [Render thread/INFO]: Automina ligada. G para parar.
[12:00:10] [Render thread/INFO]: Automina encontrou areia em 10, 64, 20.
[12:00:10] [Render thread/INFO]: [System] [CHAT] Automina encontrou areia em 10, 64, 20.
[12:00:11] [Render thread/INFO]: Automina coletou 2 areia(s).
[12:00:20] [Render thread/INFO]: Automina retomou a busca.
[12:00:40] [Render thread/INFO]: Automina encontrou areia em 30, 64, 20.
[12:00:50] [Render thread/INFO]: Automina parada: controle manual detectado.
"""
        session = parse_session(text, "example", "2026-10-24")
        result = summarize(session['trials'])
        self.assertIsNone(session['pending'])
        self.assertEqual(2, result['finds'])
        self.assertEqual(50, result['active_seconds'])
        self.assertEqual(2.4, result['score_finds_per_active_minute'])
        active = parse_session(text.split('[12:00:50]')[0], 'example', '2026-10-24')
        self.assertIsNotNone(active['pending'], 'coleta não deve fazer a sessão parecer desligada')

    def test_chat_duplicates_and_same_sand_do_not_inflate_finds(self):
        text = """ - avisaareia 1.5.0
[12:00:00] [Render thread/INFO]: Automina ligada. G para parar.
[12:00:10] [Render thread/INFO]: Automina parada: areia encontrada em 10, 1, 20.
[12:00:10] [Render thread/INFO]: [System] [CHAT] [Avisa Areia] Automina parada: areia encontrada em 10, 1, 20.
[12:00:11] [Render thread/INFO]: Automina ligada. G para parar.
[12:00:11] [Render thread/INFO]: Automina parada: areia encontrada em 10, 2, 20.
"""
        trials = parse_session(text, "example", "2026-10-24")["trials"]
        self.assertEqual(2, len(trials))
        self.assertEqual(1, summarize(trials)["finds"])
        self.assertTrue(trials[1]["repeated_known_sand"])

    def test_unsuccessful_time_counts_and_idle_time_does_not(self):
        text = """ - avisaareia 1.5.0
[12:00:00] [Render thread/INFO]: Automina ligada. G para parar.
[12:00:10] [Render thread/INFO]: Automina parada: areia encontrada em 10, 1, 20.
[12:05:00] [Render thread/INFO]: Automina ligada. G para parar.
[12:05:50] [Render thread/INFO]: Automina parada: controle manual detectado.
"""
        result = summarize(parse_session(text, "example", "2026-10-24")["trials"])
        self.assertEqual(60, result["active_seconds"])
        self.assertEqual(1, result["score_finds_per_active_minute"])
        self.assertEqual(60, result["effective_seconds_per_find"])
        self.assertFalse(result["ready_to_compare"])

    def test_active_search_without_a_find_lowers_score(self):
        trial = {"seconds": 10, "success": True, "repeated_known_sand": False}
        self.assertEqual(1, summarize([trial], 50)["score_finds_per_active_minute"])
        self.assertFalse(summarize([trial])["ready_to_compare"])

    def test_a_few_fast_finds_cannot_make_the_sample_ready(self):
        trial = {"seconds": 1, "success": True, "repeated_known_sand": False}
        result = summarize([trial] * 3, 597)
        self.assertFalse(result["ready_to_compare"])
        self.assertEqual(0.3, result["score_finds_per_active_minute"])
        self.assertEqual(200, result["effective_seconds_per_find"])

    def test_thirty_finds_and_enough_active_time_make_sample_ready(self):
        trial = {"seconds": 12, "success": True, "repeated_known_sand": False}
        result = summarize([trial] * 30)
        self.assertTrue(result["ready_to_compare"])
        self.assertEqual(5, result["score_finds_per_active_minute"])
        self.assertEqual(30, result["finds_within_20_seconds"])


if __name__ == "__main__":
    unittest.main()
