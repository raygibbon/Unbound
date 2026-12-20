#!/usr/bin/env python3
"""Launch Brutal Doom Horde maps on an Android device through the isolated test harness."""

import argparse
import hashlib
import os
import re
import sqlite3
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET

PACKAGE = "org.riftdeck.app"
TEST_RUNNER = "org.riftdeck.app.test/androidx.test.runner.AndroidJUnitRunner"
TEST_CLASS = "org.riftdeck.app.StorageABBenchmarkTest#runVariant"
MOD_NAME = "brutal22test6.pk3"
MAPS = ("DF01", "DF02", "DF03", "DF04", "DF05")
BENCHMARK = "horde_map_runs"


def adb_run(adb, serial, *args, timeout=30, check=True, binary=False):
    result = subprocess.run(
        [adb, "-s", serial, *args],
        capture_output=True,
        text=not binary,
        timeout=timeout,
    )
    if check and result.returncode:
        detail = result.stderr if not binary else "binary command failed"
        raise RuntimeError(detail.strip() or f"adb exited {result.returncode}")
    return result


def device_serial(adb, requested):
    devices = subprocess.check_output([adb, "devices"], text=True)
    connected = [
        row.split()[0]
        for row in devices.splitlines()[1:]
        if len(row.split()) == 2 and row.split()[1] == "device"
    ]
    serial = requested or os.environ.get("ANDROID_SERIAL")
    if serial:
        if serial not in connected:
            raise RuntimeError(f"ADB device {serial!r} is not connected and authorized")
        return serial
    if len(connected) != 1:
        raise RuntimeError(f"Expected one connected device; found {connected}")
    return connected[0]


def read_private(adb, serial, path):
    return subprocess.check_output(
        [adb, "-s", serial, "exec-out", "run-as", PACKAGE, "cat", path]
    )


def preferences(adb, serial):
    root = ET.fromstring(read_private(adb, serial, "shared_prefs/LauncherActivity.xml"))
    values = {}
    for node in root:
        name = node.get("name")
        if not name:
            continue
        values[name] = node.get("value", node.text or "")
    return values


def active_content(adb, serial, prefs):
    game_id = prefs.get("selected_game", "")
    if not re.fullmatch(r"[0-9a-f]{64}", game_id):
        raise RuntimeError("Select the Doom II game in Unbound before running this script")

    pack_id = prefs.get(f"pack.current.{game_id}", "")
    pack_ids = prefs.get(f"pack.ids.{game_id}", "").splitlines()
    if not re.fullmatch(
        r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}",
        pack_id,
    ) or pack_id not in pack_ids:
        pack_id = ""

    mod_key = f"mods.{game_id}" + (f".{pack_id}" if pack_id else "")
    selected_mods = [item for item in prefs.get(mod_key, "").splitlines() if item]
    if len(selected_mods) != 1 or selected_mods[0].split("/")[-1] != MOD_NAME:
        raise RuntimeError(f"Select only {MOD_NAME} for the selected Doom II game")

    mod_id = selected_mods[0].split("/", 1)[0]
    if not re.fullmatch(r"[0-9a-f]{64}", mod_id):
        raise RuntimeError("The selected mod identity is not a verified content hash")

    if pack_id:
        profile_id = f"{game_id}-p-{pack_id}"
    else:
        suffix = hashlib.sha256("\n".join(selected_mods).encode()).hexdigest()
        profile_id = f"{game_id}-{suffix}"
    profile_path = f"files/profiles/{profile_id}/uzdoom.ini"
    exists = adb_run(
        adb, serial, "shell", "run-as", PACKAGE, "test", "-f", profile_path, check=False
    )
    if exists.returncode:
        raise RuntimeError(f"Active game profile config is missing: {profile_path}")

    raw = read_private(adb, serial, "databases/content-catalog.db")
    db = sqlite3.connect(":memory:")
    db.deserialize(raw)

    def resolve(identity, category, expected_name):
        row = db.execute(
            "SELECT sha256,name FROM canonical WHERE id=? AND category=?",
            (identity, category),
        ).fetchone()
        if (
            not row
            or row[1] != expected_name
            or not row[0]
            or not re.fullmatch(r"[0-9a-f]{64}", row[0])
        ):
            raise RuntimeError(f"No verified {category} fingerprint is available")
        location = db.execute(
            "SELECT c.document_uri FROM content c "
            "JOIN folders f ON f.uri=c.folder_uri "
            "WHERE c.canonical_id=? AND c.available=1 AND f.available=1 LIMIT 1",
            (identity,),
        ).fetchone()
        if not location:
            location = db.execute(
                "SELECT uri FROM individual WHERE canonical_id=? AND category=? AND available=1 LIMIT 1",
                (identity, category),
            ).fetchone()
        if not location:
            raise RuntimeError(f"No accessible document location for {category}")
        return row[0], location[0]

    return (
        game_id,
        profile_path,
        resolve(game_id, "games", "DOOM2.WAD"),
        resolve(mod_id, "mods", MOD_NAME),
    )


def instrumentation_args(
    benchmark,
    mode,
    iwad,
    mod,
    run=None,
    duration_ms=None,
    map_name=None,
    gl_multithread=None,
    gl_precache=None,
):
    args = [
        "shell",
        "am",
        "instrument",
        "-w",
        "-e",
        "class",
        TEST_CLASS,
        "-e",
        "benchmark",
        benchmark,
        "-e",
        "storage_mode",
        mode,
        "-e",
        "iwad_uri",
        iwad[1],
        "-e",
        "mod_uri",
        mod[1],
        "-e",
        "iwad_sha256",
        iwad[0],
        "-e",
        "mod_sha256",
        mod[0],
    ]
    if run:
        args += ["-e", "run", run, "-e", "duration_ms", str(duration_ms), "-e", "map", map_name]
        if gl_multithread is not None:
            args += ["-e", "gl_multithread", gl_multithread]
        if gl_precache is not None:
            args += ["-e", "gl_precache", gl_precache]
    args.append(TEST_RUNNER)
    return args


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("maps", nargs="*", choices=MAPS, help="DF01–DF05; defaults to DF03")
    parser.add_argument("--all", action="store_true", help="run DF01 through DF05 in order")
    parser.add_argument("--duration", type=int, default=60, help="seconds to leave each map running")
    parser.add_argument("--storage-mode", choices=("provider", "private"), default="provider")
    parser.add_argument("--gl-multithread", choices=("0", "1"), help="override this cvar in the isolated run config")
    parser.add_argument("--gl-precache", choices=("0", "1"), help="override this cvar in the isolated run config")
    parser.add_argument("--allow-capture", action="store_true", help="allow an existing performance capture to observe this run")
    parser.add_argument("--serial", help="ADB serial when multiple devices are connected")
    parser.add_argument("--adb", default=os.environ.get("ADB", "adb"))
    args = parser.parse_args()
    if args.all and args.maps:
        parser.error("provide map names or --all, not both")
    if args.duration < 8:
        parser.error("--duration must be at least 8 seconds")
    maps = list(MAPS) if args.all else (args.maps or ["DF03"])

    serial = device_serial(args.adb, args.serial)
    if adb_run(args.adb, serial, "shell", "pidof", f"{PACKAGE}:engine", check=False).stdout.strip():
        raise RuntimeError("Unbound is already running; close it before starting isolated map tests")
    if (
        adb_run(args.adb, serial, "shell", "getprop", "debug.unbound.perf").stdout.strip()
        and not args.allow_capture
    ):
        raise RuntimeError("Performance capture is active; stop it before launching maps")
    installed = adb_run(args.adb, serial, "shell", "pm", "list", "instrumentation").stdout
    if TEST_RUNNER not in installed:
        raise RuntimeError("The Unbound Android test runner is not installed")

    prefs = preferences(args.adb, serial)
    game_id, profile_path, iwad, mod = active_content(args.adb, serial, prefs)
    root = f"cache/storage-ab/{BENCHMARK}"
    adb_run(args.adb, serial, "shell", "run-as", PACKAGE, "mkdir", "-p", root)
    adb_run(
        args.adb,
        serial,
        "shell",
        "run-as",
        PACKAGE,
        "cp",
        profile_path,
        f"{root}/config-seed.ini",
    )

    print("Preparing hash-verified test-only cache copies; user files remain untouched.")
    prep = adb_run(
        args.adb,
        serial,
        *instrumentation_args(BENCHMARK, "prepare", iwad, mod),
        timeout=900,
    )
    print(prep.stdout.strip())
    if "OK (1 test)" not in prep.stdout:
        raise RuntimeError(prep.stderr.strip() or "Content preparation did not pass")

    for index, map_name in enumerate(maps):
        if index:
            adb_run(args.adb, serial, "shell", "am", "force-stop", PACKAGE)
            deadline = time.monotonic() + 15
            while time.monotonic() < deadline:
                if not adb_run(
                    args.adb, serial, "shell", "pidof", f"{PACKAGE}:engine", check=False
                ).stdout.strip():
                    break
                time.sleep(0.25)
            else:
                raise RuntimeError("Previous engine process did not stop")

        run = f"{map_name.lower()}_{uuid.uuid4().hex[:8]}"
        print(f"Launching {map_name} for {args.duration}s.")
        result = adb_run(
            args.adb,
            serial,
            *instrumentation_args(
                BENCHMARK,
                args.storage_mode,
                iwad,
                mod,
                run,
                args.duration * 1000,
                map_name,
                args.gl_multithread,
                args.gl_precache,
            ),
            timeout=args.duration + 120,
            check=False,
        )
        print(result.stdout.strip())
        if result.returncode or "OK (1 test)" not in result.stdout:
            raise RuntimeError(result.stderr.strip() or f"{map_name} launch failed")

    print(f"{maps[-1]} is left open on the device.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, sqlite3.Error, subprocess.SubprocessError, RuntimeError) as error:
        print(f"error: {error}", file=sys.stderr)
        sys.exit(1)
