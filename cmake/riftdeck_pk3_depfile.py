#!/usr/bin/env python3
"""Write a Make depfile for every input consumed by zipdir."""
import os
import pathlib
import sys


def escape(path):
    value = str(path)
    if "\n" in value or "\r" in value:
        raise ValueError("Resource paths containing newlines are not supported")
    return (value.replace("\\", "\\\\").replace("$", "$$")
            .replace("#", "\\#").replace(" ", "\\ ").replace(":", "\\:"))


output, depfile, *roots = sys.argv[1:]
inputs = []
for root in roots:
    for directory, subdirs, files in os.walk(root):
        subdirs.sort()
        for name in sorted(files):
            inputs.append(pathlib.Path(directory, name))
pathlib.Path(depfile).write_text(escape(output) + ": " + " ".join(map(escape, inputs)) + "\n")
