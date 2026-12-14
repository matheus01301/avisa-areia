"""Join observed raid outcomes to the actual captured time range."""
import argparse
from datetime import datetime
import json
from pathlib import Path
import re
import unicodedata


def seconds(clock):
    h, m, s = map(int, clock.split(":"))
    return h * 3600 + m * 60 + s


def episodes(text):
    records = []
    current = None
    for line in text.splitlines():
        stamp = re.match(r"\[(\d\d:\d\d:\d\d)\]", line)
        if not stamp:
            continue
        at = seconds(stamp[1])
        clean = "".join(c for c in unicodedata.normalize("NFD", line).lower() if not unicodedata.combining(c))
        if "mortes totais:" in clean and current is not None and current.get("end") is not None and abs(at - current["end"]) < 4:
            match = re.search(r"mortes totais:\s*(\d+)", clean)
            if match:
                current["reported_deaths"] = int(match[1])
            continue
        if "[chat]" in clean:
            continue
        if "saque automatico ligado." in clean:
            if current is not None and current.get("end") is None:
                current.update(end=at, outcome="interrupted")
            current = {"start": at, "start_clock": stamp[1], "samples": [], "outcome": None, "end": None}
            records.append(current)
        if current is None:
            continue
        match = re.search(r"vida=([\d.eE+-]+)/([\d.eE+-]+) mobs=(\d+) distancia=([\d.eE+-]+).*?pos=\(([^)]+)\)", line)
        if match:
            current["samples"].append({"at": at, "health": float(match[1]), "max_health": float(match[2]), "mobs": int(match[3]), "distance": float(match[4]), "position": [float(x) for x in match[5].split(",")]})
        if "derrota=true" in clean:
            current.update(end=at, outcome="defeat")
        elif any(token in clean for token in ("parado: recompensa confirmada", "parado: bau sem recompensa", "parado: bau aberto")):
            current.update(end=at, outcome="completed_first_area")
        elif "saque automatico parado:" in clean and any(token in clean for token in ("interrompido por voce", "controle manual", "menu aberto")) and current["outcome"] is None:
            current.update(end=at, outcome="interrupted")
        elif "saque automatico parado:" in clean and current["outcome"] is None:
            reason = clean.split("saque automatico parado:", 1)[1].strip()
            safety = any(token in reason for token in ("agua, fogo ou queda", "arma com pouca durabilidade", "tempo limite", "arma trocada"))
            current.update(end=at, outcome="safety_stop" if safety else "interrupted", reason=reason)
    return records


def summarize(records, first, last):
    observed = [r for r in records if r["start"] <= last and (r["end"] is None or r["end"] >= first)]
    complete = [r for r in observed if r["start"] >= first and r["end"] is not None and r["end"] <= last and r["outcome"] in ("defeat", "completed_first_area")]
    defeats = [r for r in complete if r["outcome"] == "defeat"]
    cases = []
    for r in observed:
        samples = r["samples"]
        cases.append({k: v for k, v in r.items() if k != "samples"} | {"fully_observed": r in complete, "samples": len(samples), "minimum_sampled_health": min((s["health"] for s in samples), default=None), "last_sample": samples[-1] if samples else None, "near_contacts": sum(s["distance"] < 1.5 for s in samples)})
    safety = [r for r in observed if r["start"] >= first and r["end"] is not None and r["end"] <= last and r["outcome"] == "safety_stop"]
    return {"captured_seconds": last - first, "fully_observed_runs": len(complete), "defeated_runs": len(defeats), "completed_first_areas": len(complete) - len(defeats), "safety_stops": len(safety), "defeat_rate": len(defeats) / len(complete) if complete else None, "observed_runs": cases}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("folder", type=Path)
    parser.add_argument("--log", type=Path, required=True)
    args = parser.parse_args()
    frames = [json.loads(x) for x in (args.folder / "frames.jsonl").read_text().splitlines()]
    first = seconds(frames[0]["at"][11:19]); last = seconds(frames[-1]["at"][11:19])
    assert last >= first, "Capture across midnight needs an explicit date-aware merge"
    report = summarize(episodes(args.log.read_text(encoding="utf-8", errors="replace")), first, last)
    report["first_frame"] = frames[0]["at"]; report["last_frame"] = frames[-1]["at"]
    report["frames"] = sum("image" in frame for frame in frames)
    (args.folder / "analysis.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({k: v for k, v in report.items() if k != "observed_runs"}))


if __name__ == "__main__":
    main()
