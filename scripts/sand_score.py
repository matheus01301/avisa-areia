"""Acompanha rodadas reais da automina sem alterar o jogo ou contar o chat duas vezes."""

from __future__ import annotations

import argparse
import csv
import gzip
import json
import math
import os
from pathlib import Path
import re
import statistics
import time
from datetime import datetime, timedelta, timezone

LOCAL = timezone(timedelta(hours=-3))
EVENT = re.compile(r"^\[(\d\d:\d\d:\d\d)\] \[Render thread/INFO\]: (Automina ligada\..*|Automina parada: .*|Automina encontrou areia em .*)$")
VERSION = re.compile(r"^\s*- avisaareia (\S+)", re.MULTILINE)
COORDINATES = re.compile(r"areia encontrada em (-?\d+), (-?\d+), (-?\d+)")
MIN_FINDS = 30
MIN_ACTIVE_SECONDS = 300


def decode(data: bytes) -> str:
    lines = []
    for line in data.splitlines():
        try:
            lines.append(line.decode("utf-8"))
        except UnicodeDecodeError:
            lines.append(line.decode("cp1252", errors="replace"))
    return "\n".join(lines)


def parse_session(text: str, source: str, date: str) -> dict:
    match = VERSION.search(text)
    version = match.group(1) if match else "desconhecida"
    trials = []
    pending = None
    previous_time = None
    day = datetime.strptime(date, "%Y-%m-%d").replace(tzinfo=LOCAL)
    previous_columns = {}
    for line in text.splitlines():
        match = EVENT.match(line)
        if not match:
            continue
        stamp = datetime.strptime(match[1], "%H:%M:%S")
        at = day.replace(hour=stamp.hour, minute=stamp.minute, second=stamp.second)
        if previous_time is not None and at < previous_time - timedelta(hours=12):
            day += timedelta(days=1)
            at += timedelta(days=1)
        previous_time = at
        message = match[2]
        if message.startswith("Automina ligada."):
            pending = at
            continue
        if pending is None:
            continue
        continuing = message.startswith("Automina encontrou areia em ")
        reason = (message.replace("Automina encontrou areia em ", "areia encontrada em ", 1) if continuing
                  else message.removeprefix("Automina parada: ")).rstrip(".")
        seconds = max(1.0, (at - pending).total_seconds())
        success = reason.startswith(("areia encontrada", "areia coletada"))
        repeated = False
        coordinates = COORDINATES.search(reason)
        xyz = tuple(map(int, coordinates.groups())) if coordinates else None
        if success and xyz:
            column = xyz[0], xyz[2]
            prior = previous_columns.get(column)
            # G sobre a mesma areia que já parou a automina não é um novo achado.
            repeated = seconds <= 1 and prior is not None and (at - prior).total_seconds() <= 600
            previous_columns[column] = at
        trials.append({
            "id": source + "|" + pending.isoformat(), "source": source, "version": version,
            "start": pending.isoformat(), "end": at.isoformat(), "seconds": seconds,
            "success": success and not repeated, "repeated_known_sand": repeated,
            "reason": reason, "coordinates": list(xyz) if xyz else None,
        })
        pending = at if continuing else None
    return {"version": version, "trials": trials, "pending": pending, "source": source}


def percentile(values: list[float], fraction: float) -> float | None:
    if not values:
        return None
    ordered = sorted(values)
    position = (len(ordered) - 1) * fraction
    low = math.floor(position)
    high = math.ceil(position)
    return ordered[low] + (ordered[high] - ordered[low]) * (position - low)


def summarize(trials: list[dict], active_seconds: float = 0) -> dict:
    found_times = [trial["seconds"] for trial in trials if trial["success"]]
    total = sum(trial["seconds"] for trial in trials) + max(0, active_seconds)
    successes = len(found_times)
    return {
        "completed_trials": len(trials), "finds": successes,
        "interrupted_or_unsuccessful": sum(not t["success"] and not t["repeated_known_sand"] for t in trials),
        "repeated_known_sand": sum(t["repeated_known_sand"] for t in trials),
        "active_seconds": round(total, 2), "current_trial_seconds": round(active_seconds, 2),
        "score_finds_per_active_minute": round(successes * 60 / total, 4) if total > 0 else None,
        "effective_seconds_per_find": round(total / successes, 2) if successes else None,
        "successful_trial_mean_seconds": round(statistics.mean(found_times), 2) if found_times else None,
        "successful_trial_median_seconds": round(statistics.median(found_times), 2) if found_times else None,
        "successful_trial_p90_seconds": round(percentile(found_times, 0.9), 2) if found_times else None,
        "finds_within_10_seconds": sum(value <= 10 for value in found_times),
        "finds_within_20_seconds": sum(value <= 20 for value in found_times),
        "finds_within_30_seconds": sum(value <= 30 for value in found_times),
        "successful_trial_stddev_seconds": round(statistics.stdev(found_times), 2) if len(found_times) >= 2 else None,
        "ready_to_compare": successes >= MIN_FINDS and total >= MIN_ACTIVE_SECONDS,
        "minimum_finds": MIN_FINDS,
    }


def load(log_dir: Path, date: str) -> tuple[list[dict], dict]:
    trials = []
    for path in sorted(log_dir.glob(date + "-*.log.gz")):
        try:
            with gzip.open(path, "rb") as stream:
                result = parse_session(decode(stream.read()), path.name, date)
            trials.extend(result["trials"])
        except (OSError, EOFError):
            continue
    latest = log_dir / "latest.log"
    result = parse_session(decode(latest.read_bytes()), "latest.log", date)
    trials.extend(result["trials"])
    # No instante da rotação, latest.log e o arquivo compactado podem conter
    # a mesma sessão. A rodada deve continuar contando uma única vez.
    seen = {}
    unique = []
    for trial in trials:
        key = trial["version"], trial["start"], trial["end"], trial["reason"]
        if key in seen and seen[key] != trial["source"]:
            continue
        seen[key] = trial["source"]
        unique.append(trial)
    trials = sorted(unique, key=lambda trial: trial["start"])
    return trials, result


def report(log_dir: Path, output: Path, date: str) -> dict:
    trials, latest = load(log_dir, date)
    now = datetime.now(LOCAL)
    open_seconds = max(0, (now - latest["pending"]).total_seconds()) if latest["pending"] else 0
    versions = sorted({trial["version"] for trial in trials} | {latest["version"]})
    summaries = {}
    for version in versions:
        group = [trial for trial in trials if trial["version"] == version]
        active = open_seconds if version == latest["version"] else 0
        summaries[version] = summarize(group, active)
        summaries[version]["last_30_trials"] = summarize(group[-30:], active)
    current = summaries[latest["version"]]
    payload = {
        "updated": now.isoformat(), "current_version": latest["version"],
        "automatic_active": latest["pending"] is not None,
        "current": current, "versions": summaries,
        "method": "Achados por minuto de automina ativa. Rodadas interrompidas e tempo sem achados entram no denominador. Na versão 1.7+, o tempo de coleta automática também entra; um ciclo de coleta conta como um achado, mesmo com vários blocos de areia. Nas versões anteriores, contava a parada na areia. Pausas com automina desligada ficam fora. Tempos com resolução de 1 segundo.",
    }
    output.mkdir(parents=True, exist_ok=True)
    (output / "resumo.json").write_text(json.dumps(payload, indent=2, ensure_ascii=False), encoding="utf-8")
    with (output / "rodadas.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=["version", "source", "start", "end", "seconds", "success", "repeated_known_sand", "reason", "coordinates"])
        writer.writeheader()
        for trial in trials:
            writer.writerow({key: trial[key] for key in writer.fieldnames})
    lines = ["# Observação da busca de areia", "", "Atualizado: " + now.strftime("%d/%m/%Y %H:%M:%S") + " (São Paulo)", "",
             payload["method"], "", "Critério inicial de comparação: pelo menos 30 achados e 5 minutos de automina ativa por versão.", "",
             "| Versão | Rodadas | Achados | Tempo ativo (s) | Score (achados/min) | Média efetiva (s/achado) | Mediana dos acertos (s) | P90 dos acertos (s) | Amostra |",
             "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |"]
    for version, summary in summaries.items():
        values = [version, summary["completed_trials"], summary["finds"], summary["active_seconds"],
                  summary["score_finds_per_active_minute"], summary["effective_seconds_per_find"],
                  summary["successful_trial_median_seconds"], summary["successful_trial_p90_seconds"],
                  "pronta para comparar" if summary["ready_to_compare"] else "insuficiente"]
        lines.append("| " + " | ".join("—" if value is None else str(value) for value in values) + " |")
    lines += ["", "Automina atual: " + ("ativa" if payload["automatic_active"] else "parada"), "",
              "A média efetiva inclui o tempo de todas as rodadas, inclusive as interrompidas. Mediana e P90 descrevem apenas as rodadas que chegaram a um achado.", "",
              "As versões representam períodos diferentes de uso e não são um experimento controlado: região, densidade de areia, picareta e intervenções do jogador podem mudar o resultado."]
    (output / "relatorio.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    return payload


def main() -> None:
    parser = argparse.ArgumentParser()
    default_profile = Path(os.environ.get("APPDATA", ".")) / "ModrinthApp/profiles/1.21"
    parser.add_argument("--profile", type=Path, default=default_profile)
    parser.add_argument("--date", default=datetime.now(LOCAL).date().isoformat())
    parser.add_argument("--watch-seconds", type=int, default=0)
    parser.add_argument("--wait-for-version", help="Aguarda essa versão antes de parar por amostra suficiente")
    args = parser.parse_args()
    deadline = time.monotonic() + args.watch_seconds
    last_print = 0
    output = args.profile / "avisa-areia/score"
    while True:
        payload = report(args.profile / "logs", output, args.date)
        if time.monotonic() - last_print >= 30 or not args.watch_seconds:
            print(json.dumps({"version": payload["current_version"], "active": payload["automatic_active"], **payload["current"]}, ensure_ascii=False), flush=True)
            last_print = time.monotonic()
        ready = payload["current"]["ready_to_compare"] and (
            not args.wait_for_version or payload["current_version"] == args.wait_for_version)
        if time.monotonic() >= deadline or ready:
            break
        time.sleep(5)
    print("REPORT: " + str(output / "relatorio.md"), flush=True)


if __name__ == "__main__":
    main()
