"""Read existing 1.21 logs/ledgers without injecting input or changing Minecraft."""
from pathlib import Path
import csv
import ctypes
import hashlib
import json
import os
import re
import time


def read(path):
    try: return json.loads(path.read_text(encoding="utf-8-sig"))
    except (OSError, ValueError): return {}


def process_alive(binding):
    if not binding or os.name != "nt": return False
    from ctypes import wintypes
    kernel = ctypes.windll.kernel32
    kernel.OpenProcess.argtypes = [wintypes.DWORD, wintypes.BOOL, wintypes.DWORD]
    kernel.OpenProcess.restype = wintypes.HANDLE
    kernel.GetProcessTimes.argtypes = [wintypes.HANDLE] + [ctypes.POINTER(wintypes.FILETIME)] * 4
    kernel.GetExitCodeProcess.argtypes = [wintypes.HANDLE, ctypes.POINTER(wintypes.DWORD)]
    kernel.CloseHandle.argtypes = [wintypes.HANDLE]
    handle = kernel.OpenProcess(0x1000, False, int(binding["pid"]))
    if not handle: return False
    try:
        values = [wintypes.FILETIME() for _ in range(4)]; code = wintypes.DWORD()
        if not kernel.GetProcessTimes(handle, *[ctypes.byref(value) for value in values]): return False
        created = (values[0].dwHighDateTime << 32) | values[0].dwLowDateTime
        return abs(created - int(binding["created"])) < 10 and bool(kernel.GetExitCodeProcess(handle, ctypes.byref(code))) and code.value == 259
    finally: kernel.CloseHandle(handle)


class LegacyStatus:
    def __init__(self, name, root, bindings=None, alive=process_alive):
        self.name, self.root = name, root
        self.bindings = bindings or Path(os.environ.get("APPDATA", str(Path.home()))) / "AvisaAreiaDiscord/legacy-processes.json"
        self.alive = alive
        self.log = root / "logs/latest.log"
        self.offset = self.log.stat().st_size if self.log.exists() else 0
        self.last_notice = None
        self.csv_key = None; self.sand = 0

    @staticmethod
    def parse_status(lines):
        mode, mining, raiding, loop = "Aguardando registros do jogo.", False, False, False
        for line in lines:
            if "[CHAT]" in line: continue
            if "Automina ligada." in line: mining = True; mode = "Automina ligada."
            if "Automina parada:" in line: mining = False; mode = line.split("Automina parada:")[-1].strip()
            if "Saque automático ligado." in line: raiding = True; mode = "Saque iniciado."
            if "Saque automático parado:" in line: raiding = False; mode = line.split("Saque automático parado:")[-1].strip()
            if "Ciclo contínuo ligado." in line: loop = True
            if "Ciclo parado:" in line: loop = False; mode = line.split("Ciclo parado:")[-1].strip()
            if "[saque combate]" in line:
                raiding = True
                match = re.search(r"vida=([\d.]+)/([\d.]+) mobs=(\d+)", line)
                if match:
                    life, maximum, mobs = match.groups(); percent = float(life) / max(1, float(maximum)) * 100
                    mode = f"Combatendo: {mobs} inimigos · vida {percent:.0f}%."
            if "[saque ciclo] /spawn" in line: mode = "Voltando ao spawn."
            if "[saque ciclo] /saque" in line: mode = "Iniciando outra entrada no Saque."
            if "[saque] onda conclu" in line: mode = "Onda concluída; procurando o baú."
            if "[saque ciclo] escolhendo" in line: mode = "Selecionando a entrada pelo menu do Saque."
        return mode, mining, raiding, loop

    def status(self):
        bindings = read(self.bindings)
        active = self.alive(bindings.get(self.name))
        if not self.log.exists(): return None
        try:
            with self.log.open("rb") as source:
                head = source.read(128000).decode("utf-8", errors="replace")
                source.seek(max(0, self.log.stat().st_size - 160000))
                tail = source.read().decode("utf-8", errors="replace")
            match = re.search(r"Setting user:\s*([^\s]+)", head)
            player = match[1] if match else self.name
            mode, mining, raiding, loop = self.parse_status(tail.splitlines())
            if self.log.stat().st_size < self.offset: self.offset = 0
            if active:
                with self.log.open("rb") as source:
                    source.seek(self.offset)
                    while line := source.readline():
                        if not line.endswith(b"\n"): break
                        self.offset = source.tell()
                        text = line.decode("utf-8", errors="replace")
                        if "[vigia]" in text and "[CHAT]" not in text:
                            self.last_notice = dict(id=hashlib.sha256(line + str(self.offset).encode()).hexdigest(),
                                                    title="Avisa Areia · " + player, message=text.split("[vigia]")[-1].strip())
            ledger = read(self.root / "avisa-areia/recompensas-saque.json")
            servers = ledger.get("servers", {})
            server = max(servers, key=lambda key: sum(servers[key].values()), default="")
            totals = servers.get(server, {})
            csv_path = self.root / "avisa-areia/achados.csv"
            if csv_path.exists() and csv_path.stat().st_mtime_ns != self.csv_key:
                with csv_path.open(encoding="utf-8", errors="replace", newline="") as source:
                    self.sand = max(0, sum(1 for _ in csv.reader(source)) - 1)
                self.csv_key = csv_path.stat().st_mtime_ns
            return dict(source="legacy", heartbeat=int(time.time() * 1000) if active else 0,
                        connected=active, player=player, server=server, status=mode, mining=mining, raiding=raiding,
                        loop=loop, sand=self.sand, rewards=sum(totals.values()), rewardTotals=totals,
                        emptyRewards=ledger.get("emptyRolls", {}).get(server, 0), logUpdated=self.log.stat().st_mtime)
        except (OSError, ValueError, TypeError): return None
