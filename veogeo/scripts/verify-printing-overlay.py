#!/usr/bin/env python3
"""Fail the printing image build if generated config retains the bad bean."""

from __future__ import annotations

import sys
from pathlib import Path
from zipfile import ZipFile

BEAN_ID = b"loggingMetricsConfigurator"
REPORTER = b"com/codahale/metrics/log4j2/InstrumentedAppender"


def one(directory: Path, pattern: str) -> Path:
    matches = sorted(directory.glob(pattern))
    if len(matches) != 1:
        raise SystemExit(f"Expected one {pattern} in {directory}, found {len(matches)}")
    return matches[0]


def main(library_dir: Path, overlay_jar: Path) -> None:
    if any("metrics-log4j2" in path.name for path in library_dir.glob("*.jar")):
        raise SystemExit("metrics-log4j2 must remain excluded from the WebUI image")

    gs_printing = one(library_dir, "gs-printing-*.jar")
    print_lib = one(library_dir, "print-lib-*.jar")
    one(library_dir, overlay_jar.name)

    for jar in (gs_printing, print_lib):
        with ZipFile(jar) as archive:
            for name in archive.namelist():
                if name.endswith(".xml") and BEAN_ID in archive.read(name):
                    raise SystemExit(f"{jar.name}!/{name} still defines {BEAN_ID.decode()}")

    with ZipFile(overlay_jar) as archive:
        for name in archive.namelist():
            if name.endswith(".class"):
                data = archive.read(name)
                if BEAN_ID in data or REPORTER in data:
                    raise SystemExit(f"Generated configuration retains the metrics bean: {name}")

    print("Verified patched printing JARs and generated WebUI configuration")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: verify-printing-overlay.py LIBRARY_DIR WEBUI_PRINTING_JAR")
    main(Path(sys.argv[1]), Path(sys.argv[2]))
