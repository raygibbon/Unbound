#!/usr/bin/env python3
"""Inspect and conservatively prune retired Android build-cache directories."""
import argparse
import fcntl
import os
from pathlib import Path
import re
import shutil
import stat
import sys


ROOT = Path(__file__).resolve().parents[2]
PREVIOUS_SUFFIX = re.compile(r"\.previous-(?:[0-9]+|generator-[0-9]+|relocated-[0-9]+)\Z")
SOURCE_BASE = re.compile(r"(?:sdl2|libvpx|audiolibs|openal|mpg123|codec-[A-Za-z0-9-]+)\Z")
BUILD_BASE = re.compile(
    r"(?:host|sdl2-android|libvpx-android|fluidlite-android|openal-android|"
    r"mpg123-android|codec-[A-Za-z0-9-]+|"
    r"engine-android(?:-free)?(?:-(?:Debug|Release|Profiling|RelWithDebInfo))?)\Z"
)
ENGINE_STAGE_PREVIOUS = re.compile(r"engine-stage\.previous-[0-9]+\Z")


def fail_walk(error: OSError) -> None:
    raise error


def directory_size(path: Path) -> int:
    total = 0
    device = path.stat().st_dev
    for current, dirs, files in os.walk(path, followlinks=False, onerror=fail_walk):
        dirs[:] = []
        for name in os.listdir(current):
            item = Path(current) / name
            info = item.lstat()
            if stat.S_ISDIR(info.st_mode) and not stat.S_ISLNK(info.st_mode):
                if info.st_dev == device:
                    dirs.append(name)
            elif stat.S_ISREG(info.st_mode):
                total += info.st_size
    return total


def stays_on_filesystem(path: Path, device: int) -> bool:
    for current, dirs, files in os.walk(path, followlinks=False, onerror=fail_walk):
        for name in dirs + files:
            item = Path(current) / name
            info = item.lstat()
            if not stat.S_ISLNK(info.st_mode) and (
                info.st_dev != device or (stat.S_ISDIR(info.st_mode) and item.is_mount())
            ):
                return False
    return True


def candidate_paths(root: Path) -> list[Path]:
    candidates = []
    for parent, base_pattern in (
        (root / "src", SOURCE_BASE),
        (root / "build", BUILD_BASE),
    ):
        for item in parent.iterdir():
            base, separator, suffix = item.name.partition(".previous-")
            if separator and base_pattern.fullmatch(base) and PREVIOUS_SUFFIX.fullmatch(
                ".previous-" + suffix
            ):
                candidates.append(item)
    for item in root.iterdir():
        if ENGINE_STAGE_PREVIOUS.fullmatch(item.name):
            candidates.append(item)
    return sorted(candidates)


def acquire_lock(root: Path, exclusive: bool):
    lock_path = root / ".android-build.lock"
    if lock_path.is_symlink() or not lock_path.is_file():
        raise ValueError(f"Missing regular build lock: {lock_path}")
    descriptor = os.open(lock_path, os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0))
    operation = fcntl.LOCK_EX if exclusive else fcntl.LOCK_SH
    try:
        fcntl.flock(descriptor, operation | fcntl.LOCK_NB)
    except BlockingIOError:
        os.close(descriptor)
        raise ValueError(f"Another Android build is using {root}") from None
    return descriptor


def validate_root(path: Path) -> Path:
    if path.is_symlink():
        raise ValueError(f"Cache root must not be a symlink: {path}")
    root = path.resolve(strict=True)
    if (
        not root.is_dir()
        or root == Path(root.anchor)
        or (root / "src").is_symlink()
        or (root / "build").is_symlink()
        or not (root / "src").is_dir()
        or not (root / "build").is_dir()
    ):
        raise ValueError(f"Not an Android dependency cache root: {root}")
    return root


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root",
        type=Path,
        default=ROOT / "build" / "riftdeck-deps",
        help="Android dependency cache root",
    )
    parser.add_argument(
        "--prune",
        action="store_true",
        help="list retired build/source snapshots eligible for pruning",
    )
    parser.add_argument(
        "--apply",
        action="store_true",
        help="remove eligible snapshots (requires --prune)",
    )
    args = parser.parse_args()
    if args.apply and not args.prune:
        parser.error("--apply requires --prune")

    descriptor = None
    try:
        root = validate_root(args.root)
        descriptor = acquire_lock(root, exclusive=args.apply)
        for item in sorted(root.iterdir()):
            if item.is_symlink():
                print(f"{item.name}: symlink (not traversed)")
            elif item.is_dir():
                print(f"{item.name}: {directory_size(item)} bytes")
        if args.prune:
            reclaimable = 0
            for item in candidate_paths(root):
                if (
                    item.is_symlink()
                    or not item.is_dir()
                    or item.is_mount()
                    or item.lstat().st_dev != root.stat().st_dev
                    or not stays_on_filesystem(item, root.stat().st_dev)
                ):
                    print(f"Skip unsafe previous entry: {item}")
                    continue
                size = directory_size(item)
                reclaimable += size
                if args.apply:
                    shutil.rmtree(item)
                    print(f"Pruned {item}: {size} bytes")
                else:
                    print(f"Prune candidate {item}: {size} bytes (dry run)")
            print(f"Prune candidate total: {reclaimable} bytes")
        return 0
    except (OSError, ValueError) as error:
        print(f"Cache inspection failed: {error}", file=sys.stderr)
        return 1
    finally:
        if descriptor is not None:
            os.close(descriptor)


if __name__ == "__main__":
    raise SystemExit(main())
