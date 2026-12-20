#!/usr/bin/env python3
"""Exercise normal launcher/engine exits; screenshots still require review.

Run only on a dedicated test device with a known base game selected. This does
not clear logcat or application data and stops immediately on an uncertain exit.
"""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET

PACKAGE = "org.riftdeck.app"
SESSION = re.compile(r"session=([0-9a-f-]{36}) phase=PREPARING iwad_sha256=([0-9a-f]{64})")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--timeout", type=int, default=60)
    parser.add_argument("--settle", type=int, default=15, help="seconds before screenshot; not a readiness assertion")
    parser.add_argument("--output", type=Path, default=Path("build/riftdeck-launch-runs"))
    args = parser.parse_args()
    if not 1 <= args.count <= 100 or not 1 <= args.timeout <= 300 or not 0 <= args.settle <= 120:
        parser.error("count, timeout or settle is outside supported bounds")
    adb = os.environ.get("ADB", str(Path(os.environ.get("ANDROID_HOME", str(Path.home() / "Android/Sdk"))) / "platform-tools/adb"))

    def call(*command, check=True):
        return subprocess.run([adb, *command], stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=check).stdout

    def text(*command, check=True):
        return call(*command, check=check).decode("utf-8", "replace")

    def engine_pid():
        return text("shell", "pidof", PACKAGE + ":engine", check=False).strip().split()

    def logs():
        return text("logcat", "-d", "-v", "threadtime", "-s", "RiftDeck:I", "SDL:V", "SDL/APP:I", "libEGL:I", "*:S")

    def wait_until(predicate, limit):
        deadline = time.monotonic() + limit
        while time.monotonic() < deadline:
            value = predicate()
            if value:
                return value
            time.sleep(0.5)
        raise TimeoutError("Timed out waiting for " + predicate.__name__)

    def ui_root():
        raw = text("exec-out", "uiautomator", "dump", "/dev/tty", check=False)
        start, end = raw.find("<?xml"), raw.rfind("</hierarchy>")
        if start < 0 or end < 0:
            return None
        return ET.fromstring(raw[start:end + len("</hierarchy>")])

    def play_button():
        root = ui_root()
        if root is None:
            return None
        for node in root.iter("node"):
            if node.get("text", "").upper() == "PLAY SELECTED GAME" and node.get("enabled") == "true":
                coords = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
                if coords:
                    x1, y1, x2, y2 = map(int, coords.groups())
                    if x2 > x1 and y2 > y1:
                        return ((x1 + x2) // 2, (y1 + y2) // 2)
        return None

    if engine_pid():
        raise SystemExit("An engine session is active; exit it normally before running this test.")
    output = args.output / (time.strftime("%Y%m%d-%H%M%S") + "-" + uuid.uuid4().hex[:8])
    output.mkdir(parents=True)
    print("Evidence directory:", output, flush=True)
    text("shell", "am", "start", "-n", PACKAGE + "/.LauncherActivity")
    for index in range(1, args.count + 1):
        record = {"cycle": index, "game_ready": "not verified", "gameplay": "not verified", "exit": "not verified"}
        seen = {m.group(1) for m in SESSION.finditer(logs())}
        started = time.monotonic()
        try:
            position = play_button()
            if position is None:
                text("shell", "input", "swipe", "700", "700", "700", "250", "300")
                position = wait_until(play_button, args.timeout)
            text("shell", "input", "tap", str(position[0]), str(position[1]))

            def new_session():
                return next((m for m in SESSION.finditer(logs()) if m.group(1) not in seen), None)

            match = wait_until(new_session, args.timeout)
            record.update(session=match.group(1), iwad_sha256=match.group(2))

            def initialized():
                found = re.search(r"session=" + re.escape(record["session"]) + r" phase=INITIALIZING pid=(\d+)", logs())
                return found.group(1) if found else None

            record["engine_pid"] = wait_until(initialized, args.timeout)
            record["initialization_seconds"] = round(time.monotonic() - started, 3)

            def native_started():
                return any(re.search(r"\b" + re.escape(record["engine_pid"]) + r"\b", line) and
                           "Running main function" in line for line in logs().splitlines())

            wait_until(native_started, args.timeout)
            record["native_initialization"] = "SDL main started; full initialization not verified"
            time.sleep(args.settle)
            record["gles"] = "not verified"
            (output / f"cycle-{index:02d}.png").write_bytes(call("exec-out", "screencap", "-p"))
            # The normal console quit command lets the engine shut down itself.
            text("shell", "input", "keyevent", "68")
            text("shell", "input", "text", "quit")
            text("shell", "input", "keyevent", "66")

            def exited():
                return record["engine_pid"] not in engine_pid() and "session=" + record["session"] + " phase=EXITED" in logs()

            wait_until(exited, args.timeout)
            record["exit"] = "normal shutdown observed"
            wait_until(play_button, args.timeout)
        except (subprocess.CalledProcessError, TimeoutError, ET.ParseError) as exc:
            record["error"] = str(exc)
        (output / f"cycle-{index:02d}.log").write_text(logs(), encoding="utf-8")
        with (output / "results.jsonl").open("a", encoding="utf-8") as out:
            out.write(json.dumps(record, sort_keys=True) + "\n")
        print(json.dumps(record, sort_keys=True), flush=True)
        if "error" in record:
            raise SystemExit("Stopped after an incomplete cycle; the game was not force-stopped.")
    print("Lifecycle checks complete. Review screenshots and test actual gameplay separately.")


if __name__ == "__main__":
    main()
