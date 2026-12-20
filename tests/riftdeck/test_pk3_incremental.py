#!/usr/bin/env python3
"""Resource archives rebuild for changed inputs and stay unchanged on a no-op build."""
import os
import pathlib
import shutil
import subprocess
import tempfile
import time

root = pathlib.Path(__file__).resolve().parents[2]
with tempfile.TemporaryDirectory() as directory:
    base = pathlib.Path(directory)
    cmake_source = base / "CMakeLists.txt"
    cmake_source.write_text((root / "CMakeLists.txt").read_text())
    for patch in ("010-incremental-engine-resources.patch", "011-pk3-input-dependencies.patch"):
        # Only the top-level CMake portion is required in this isolated fixture.
        text = (root / "patches/android" / patch).read_text().split("--- a/wadsrc/CMakeLists.txt")[0]
        subprocess.run(["patch", "-p1", "--batch"], cwd=base, input=text, text=True,
                       stdout=subprocess.PIPE, check=True)
    full = cmake_source.read_text()
    function = full[full.index("function( add_pk3 PK3_NAME )"):]
    function = function[:function.index("endfunction()") + len("endfunction()")]
    cmake_source.write_text('''cmake_minimum_required(VERSION 3.20)
project(pk3_test NONE)
find_package(Python3 REQUIRED COMPONENTS Interpreter)
set(ZDOOM_OUTPUT_DIR "${CMAKE_BINARY_DIR}")
set(ZDOOM_RESOURCE_DIR "${CMAKE_BINARY_DIR}")
add_custom_target(zdoom)
add_executable(zipdir IMPORTED GLOBAL)
set_target_properties(zipdir PROPERTIES IMPORTED_LOCATION "${CMAKE_SOURCE_DIR}/zipdir")
function(assort_pk3_source_folder)
endfunction()
''' + function + '\nadd_pk3(test.pk3 "${CMAKE_SOURCE_DIR}/inputs")\n')
    zipper = base / "zipdir"
    zipper.write_text('#!/bin/sh\nprintf "build\\n" >> "$RESOURCE_TEST_LOG"\ntouch "$2"\n')
    zipper.chmod(0o755)
    inputs = base / "inputs"
    inputs.mkdir()
    (base / "cmake").mkdir()
    shutil.copy(root / "cmake/riftdeck_pk3_depfile.py", base / "cmake")
    sample = inputs / "file[1].txt"
    sample.write_text("first")
    (inputs / "ROB3[0.png").write_text("first")
    (inputs / "ROB3]0.png").write_text("first")
    log = base / "runs"
    env = dict(os.environ, RESOURCE_TEST_LOG=str(log))
    subprocess.run(["cmake", "-G", "Ninja", "-S", str(base), "-B", str(base / "build")],
                   check=True, stdout=subprocess.DEVNULL, env=env)
    def build():
        subprocess.run(["cmake", "--build", str(base / "build")], check=True,
                       stdout=subprocess.DEVNULL, env=env)
        return len(log.read_text().splitlines())
    assert build() == 1
    assert build() == 1
    time.sleep(1.1)
    sample.write_text("changed")
    assert build() == 2
    time.sleep(1.1)
    extra = inputs / "new.txt"
    extra.write_text("new")
    assert build() == 3
    time.sleep(1.1)
    extra.unlink()
    assert build() == 4
    assert build() == 4
    time.sleep(1.1)
    (inputs / "ROB3[0.png").write_text("changed")
    assert build() == 5
    assert build() == 5
print("PASS: incremental PK3 rebuilds for edits, additions and removals")
