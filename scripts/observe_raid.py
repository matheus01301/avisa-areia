"""Record only the selected Minecraft window and raid log events. No game input."""
import argparse
import ctypes
from ctypes import wintypes
from datetime import datetime
import json
from pathlib import Path
import time

from PIL import ImageGrab


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--pid", type=int, required=True)
    parser.add_argument("--seconds", type=int, default=480)
    parser.add_argument("--interval", type=float, default=1)
    parser.add_argument("--log", type=Path, required=True)
    args = parser.parse_args()
    folder = Path("build/raid-observation") / datetime.now().strftime("%Y%m%d-%H%M%S")
    folder.mkdir(parents=True)
    user = ctypes.windll.user32
    user.SetProcessDPIAware()
    user.IsIconic.argtypes = [wintypes.HWND]
    user.IsWindowVisible.argtypes = [wintypes.HWND]
    user.GetWindowThreadProcessId.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.DWORD)]
    user.GetWindowTextW.argtypes = [wintypes.HWND, wintypes.LPWSTR, ctypes.c_int]
    windows = []
    callback_type = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)

    @callback_type
    def find(hwnd, _):
        pid = wintypes.DWORD()
        user.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
        title = ctypes.create_unicode_buffer(512)
        user.GetWindowTextW(hwnd, title, 512)
        if pid.value == args.pid and "Minecraft" in title.value and user.IsWindowVisible(hwnd):
            windows.append(hwnd)
        return True

    user.EnumWindows(find, 0)
    assert len(windows) == 1, "Expected exactly one visible Minecraft window for this PID"
    hwnd = windows[0]
    (folder / "session.json").write_text(json.dumps({"pid": args.pid, "started": datetime.now().isoformat(), "seconds": args.seconds, "interval": args.interval}, indent=2))
    print(str(folder.resolve()), flush=True)
    with args.log.open("r", encoding="utf-8", errors="replace") as source, (folder / "events.log").open("w", encoding="utf-8", buffering=1) as events, (folder / "frames.jsonl").open("w", encoding="utf-8", buffering=1) as frames:
        history = source.readlines()
        events.writelines(line for line in history if "[saque" in line or "Saque autom" in line)
        events.flush()
        started = time.monotonic()
        next_frame = 0
        while time.monotonic() - started < args.seconds:
            elapsed = time.monotonic() - started
            for line in source.readlines():
                if "[saque" in line or "Saque autom" in line:
                    events.write(line)
                    if any(token in line for token in ("derrota=", "recompensa confirmada", "sem recompensa", "Ciclo parado")):
                        print(line.strip(), flush=True)
            if elapsed >= next_frame:
                owner = wintypes.DWORD()
                user.GetWindowThreadProcessId(hwnd, ctypes.byref(owner))
                if owner.value != args.pid:
                    print("Minecraft window closed", flush=True)
                    break
                stamp = datetime.now().isoformat(timespec="milliseconds")
                record = {"at": stamp, "seconds": round(elapsed, 3), "minimized": bool(user.IsIconic(hwnd))}
                if not record["minimized"] and user.IsWindowVisible(hwnd):
                    try:
                        name = f"{int(elapsed * 1000):07d}.jpg"
                        ImageGrab.grab(window=hwnd).convert("RGB").save(folder / name, quality=88)
                        record["image"] = name
                    except OSError as error:
                        record["error"] = str(error)
                frames.write(json.dumps(record) + "\n")
                next_frame += args.interval
            time.sleep(.1)
    print("DONE " + str(folder.resolve()), flush=True)


if __name__ == "__main__":
    main()
