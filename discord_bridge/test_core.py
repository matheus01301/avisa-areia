import asyncio
import json
from pathlib import Path
import tempfile
import time
import unittest

from discord_bridge.core import Config, Instance, OutcomeTail, RewardTracker, atomic_json
from discord_bridge.legacy import LegacyStatus


class AccessTests(unittest.TestCase):
    def test_screenshot_is_limited_to_game_alert_pngs(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder); instance = Instance("a", root)
            name = "screenshots/avisa-atencao-00000000-0000-0000-0000-000000000001.png"
            image = root / name; image.parent.mkdir(); image.write_bytes(b"\x89PNG\r\n\x1a\nimage")
            self.assertEqual(instance.notice_image({"image": name}), image.resolve())
            for invalid in ("../config.json", "screenshots/../config.json", str(image.resolve()), "screenshots/other.png", None):
                self.assertIsNone(instance.notice_image({"image": invalid}))
            image.write_bytes(b"secret-not-a-png")
            self.assertIsNone(instance.notice_image({"image": name}))

    def test_screenshot_may_arrive_after_notice_and_large_files_are_rejected(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder); instance = Instance("a", root)
            name = "screenshots/avisa-atencao-00000000-0000-0000-0000-000000000001.png"
            self.assertIsNone(instance.notice_image({"image": name}))
            image = root / name; image.parent.mkdir(); image.write_bytes(b"\x89PNG\r\n\x1a\nimage")
            self.assertIsNotNone(instance.notice_image({"image": name}))
            with image.open("ab") as target: target.truncate(8 * 1024 * 1024 + 1)
            self.assertIsNone(instance.notice_image({"image": name}))

    def test_server_commands_use_same_channel_and_user_restrictions(self):
        from discord_bridge.bot import build_bot
        config = Config("secret", 12, 34, frozenset({56}), {"modrinth": Path.cwd()})
        with tempfile.TemporaryDirectory() as folder:
            bot = build_bot(config, Path(folder))
            commands = {item.name: item for item in bot.tree.get_commands(guild=__import__("discord").Object(id=12))}
            self.assertEqual(set(commands), {"saque", "ganhos", "servidor", "controle"})
            self.assertEqual({item.name for item in commands["servidor"].commands}, {"rejoin", "desconectar", "status"})
            self.assertEqual({item.name for item in commands["controle"].commands}, {"retomar", "status"})
            self.assertIn("ilha", {item.name for item in commands["saque"].commands})
            self.assertFalse(config.permits(57, 12, 34))
            self.assertFalse(config.permits(56, 12, 35))

    def test_requires_user_guild_and_channel_together(self):
        config = Config("secret", 12, 34, frozenset({56}), {})
        self.assertTrue(config.permits(56, 12, 34))
        self.assertFalse(config.permits(57, 12, 34))
        self.assertFalse(config.permits(56, 13, 34))
        self.assertFalse(config.permits(56, 12, 35))
        self.assertFalse(config.permits(56, None, 34))
        self.assertNotIn("secret", repr(config))

    def test_missing_whitelist_is_not_an_allow_everyone_default(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "config.json"
            atomic_json(path, {"token": "secret", "guild_id": "12", "channel_id": "34", "allowed_user_ids": [], "instances": {"test": folder}})
            with self.assertRaises(ValueError) as error:
                Config.load(path)
            self.assertNotIn("secret", str(error.exception))


class RewardTests(unittest.TestCase):
    def snapshot(self, totals, empty=0):
        return dict(connected=True, player="player", server="server", rewardTotals=totals, emptyRewards=empty)

    def test_title_and_subtitle_produce_one_final_reward(self):
        tracker = RewardTracker()
        tracker.changes("a", self.snapshot({}), 0)
        self.assertIsNone(tracker.changes("a", self.snapshot({"unknown": 1}), 1))
        self.assertIsNone(tracker.changes("a", self.snapshot({"Cacto": 1}), 2))
        self.assertIsNone(tracker.changes("a", self.snapshot({"Cacto": 1}), 6))
        key, value, delta, empty = tracker.changes("a", self.snapshot({"Cacto": 1}), 7)
        self.assertEqual(dict(delta), {"Cacto": 1}); self.assertEqual(empty, 0)
        tracker.commit(key, value)
        self.assertIsNone(tracker.changes("a", self.snapshot({"Cacto": 1}), 30))

    def test_empty_chest_and_separate_accounts(self):
        tracker = RewardTracker()
        tracker.changes("a", self.snapshot({"old": 10}), 0)
        tracker.changes("b", self.snapshot({}), 0)
        tracker.changes("b", self.snapshot({}, 1), 1)
        _, _, delta, empty = tracker.changes("b", self.snapshot({}, 1), 6)
        self.assertEqual(dict(delta), {}); self.assertEqual(empty, 1)
        self.assertIsNone(tracker.changes("a", self.snapshot({"old": 10}), 8))

    def test_does_not_replay_existing_history_at_startup(self):
        tracker = RewardTracker()
        self.assertIsNone(tracker.changes("a", self.snapshot({"Cacto": 500}), 0))
        self.assertIsNone(tracker.changes("a", self.snapshot({"Cacto": 500}), 20))

    def test_partial_outcome_lines_are_not_lost(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "outcomes.jsonl"
            path.write_text('{"result":"derrota","episode":1}\n')
            tail = OutcomeTail(path)
            self.assertEqual(tail.read(), [])
            with path.open("a") as target: target.write('{"result":"derrota","episode":2}')
            self.assertEqual(tail.read(), [])
            with path.open("a") as target: target.write('\n')
            self.assertEqual(tail.read()[0]["episode"], 2)


class CommandTests(unittest.IsolatedAsyncioTestCase):
    async def test_island_argument_is_sent_only_as_a_validated_configuration_value(self):
        with tempfile.TemporaryDirectory() as folder:
            instance = Instance("a", Path(folder)); atomic_json(instance.directory / "status.json", {"heartbeat": int(time.time() * 1000), "bootId": "boot"})
            async def client():
                for _ in range(100):
                    requests = list((instance.directory / "commands").glob("*.json"))
                    if requests:
                        request = json.loads(requests[0].read_text()); self.assertEqual(request["action"], "ilha"); self.assertEqual(request["value"], "Pantanal")
                        atomic_json(instance.directory / "replies" / requests[0].name, {"id": request["id"], "ok": True, "message": "ilha salva"}); return
                    await asyncio.sleep(.01)
                self.fail("pedido nao recebido")
            result, _ = await asyncio.gather(instance.command("ilha", value="Pantanal", timeout=2), client()); self.assertEqual(result, (True, "ilha salva"))
            for value in (None, "", "/spawn", "Pantanal\nspawn", "Pantanal;spawn"):
                with self.assertRaises(ValueError): await instance.command("ilha", value=value)
            with self.assertRaises(ValueError): await instance.command("iniciar", value="Pantanal")
    async def test_rejoin_and_disconnect_are_bounded_requests_without_credentials(self):
        with tempfile.TemporaryDirectory() as folder:
            instance = Instance("a", Path(folder))
            atomic_json(instance.directory / "status.json", {"heartbeat": int(time.time() * 1000), "bootId": "boot"})
            for action in ("rejoin", "desconectar", "retomar"):
                async def client():
                    for _ in range(100):
                        requests = list((instance.directory / "commands").glob("*.json"))
                        if requests:
                            request = json.loads(requests[0].read_text())
                            self.assertEqual(set(request), {"id", "bootId", "action", "issuedAt", "expiresAt"})
                            self.assertEqual(request["action"], action)
                            atomic_json(instance.directory / "replies" / requests[0].name, {"id": request["id"], "ok": True, "message": "recebido"})
                            return
                        await asyncio.sleep(.01)
                    self.fail("request was not written")
                reply, _ = await asyncio.gather(instance.command(action, timeout=2), client())
                self.assertEqual(reply, (True, "recebido"))

    async def test_legacy_monitoring_never_injects_remote_controls(self):
        with tempfile.TemporaryDirectory() as folder:
            instance = Instance("a", Path(folder))
            instance.status = lambda: {"source": "legacy", "heartbeat": int(time.time() * 1000), "connected": True}
            with self.assertRaisesRegex(ValueError, "próximo reinício"):
                await instance.command("iniciar")
            self.assertFalse((instance.directory / "commands").exists())

    async def test_only_selected_instance_receives_command_and_waits_for_ack(self):
        with tempfile.TemporaryDirectory() as folder:
            first = Instance("a", Path(folder) / "a"); second = Instance("b", Path(folder) / "b")
            atomic_json(first.directory / "status.json", {"heartbeat": int(time.time() * 1000), "bootId": "boot"})

            async def client():
                for _ in range(100):
                    requests = list((first.directory / "commands").glob("*.json"))
                    if requests:
                        request = json.loads(requests[0].read_text())
                        self.assertEqual(request["action"], "iniciar")
                        self.assertEqual(request["bootId"], "boot")
                        self.assertLessEqual(request["expiresAt"] - request["issuedAt"], 15000)
                        atomic_json(first.directory / "replies" / requests[0].name, {"id": request["id"], "ok": True, "message": "iniciado"})
                        return
                    await asyncio.sleep(.01)
                self.fail("request was not written")

            result, _ = await asyncio.gather(first.command("iniciar", timeout=2), client())
            self.assertEqual(result, (True, "iniciado"))
            self.assertFalse(second.directory.exists())
            self.assertEqual(list((first.directory / "commands").glob("*.json")), [])

    async def test_stale_client_and_unknown_actions_never_get_queued(self):
        with tempfile.TemporaryDirectory() as folder:
            instance = Instance("a", Path(folder))
            atomic_json(instance.directory / "status.json", {"heartbeat": int(time.time() * 1000) - 20000, "bootId": "boot"})
            with self.assertRaises(ValueError): await instance.command("iniciar")
            with self.assertRaises(ValueError): await instance.command("qualquer comando")
            self.assertFalse((instance.directory / "commands").exists())

    async def test_timeout_is_not_reported_as_success(self):
        with tempfile.TemporaryDirectory() as folder:
            instance = Instance("a", Path(folder))
            atomic_json(instance.directory / "status.json", {"heartbeat": int(time.time() * 1000), "bootId": "boot"})
            with self.assertRaises(TimeoutError): await instance.command("parar", timeout=.1)
            self.assertEqual(list((instance.directory / "commands").glob("*.json")), [])


class LegacyTests(unittest.TestCase):
    def test_reads_real_existing_ledgers_and_ignores_chat_spoofs(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "logs").mkdir()
            (root / "logs/latest.log").write_text("[INFO] Setting user: player\n[INFO] Ciclo contínuo ligado.\n[INFO] [saque combate] vida=10.0/20.0 mobs=12\n[CHAT] Ciclo parado: fake\n", encoding="utf-8")
            atomic_json(root / "avisa-areia/recompensas-saque.json", {"servers": {"server": {"Cacto": 5}}, "emptyRolls": {"server": 2}})
            bindings = root / "bindings.json"; atomic_json(bindings, {"test": {"pid": 1, "created": 2}})
            adapter = LegacyStatus("test", root, bindings, alive=lambda _: True)
            status = adapter.status()
            self.assertTrue(status["loop"]); self.assertEqual(status["rewards"], 5); self.assertEqual(status["emptyRewards"], 2)
            self.assertIn("12 inimigos", status["status"]); self.assertEqual(status["player"], "player")

    def test_only_new_watchdog_alerts_get_forwarded(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder); (root / "logs").mkdir()
            log = root / "logs/latest.log"; log.write_text("[INFO] [vigia] old\n")
            adapter = LegacyStatus("test", root, alive=lambda _: True)
            adapter.status(); self.assertIsNone(adapter.last_notice)
            with log.open("a") as target: target.write("[INFO] [vigia] Automina: stuck\n")
            adapter.status(); self.assertIn("stuck", adapter.last_notice["message"])


if __name__ == "__main__":
    unittest.main()
