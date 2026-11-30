#!/usr/bin/env python3
"""Disable only the incompatible eager Log4j metrics reporter in gs-printing."""

from __future__ import annotations

import re
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


def main(library_dir: Path) -> None:
    jars = sorted(library_dir.glob("gs-printing-*.jar"))
    if len(jars) != 1:
        raise SystemExit(f"Expected one gs-printing jar, found {len(jars)}")
    if any("metrics-log4j2" in path.name for path in library_dir.glob("*.jar")):
        raise SystemExit("metrics-log4j2 must stay excluded from the WebUI overlay")

    jar_path = jars[0]
    with ZipFile(jar_path, "r") as source:
        if any(
            info.filename.endswith((".SF", ".RSA", ".DSA", ".EC"))
            for info in source.infolist()
        ):
            raise SystemExit("Refusing to modify a signed gs-printing jar")
        entries = [(info, source.read(info.filename)) for info in source.infolist()]
        comment = source.comment

    configs = [
        (index, info, data)
        for index, (info, data) in enumerate(entries)
        if info.filename.endswith(".xml") and b"loggingMetricsConfigurator" in data
    ]
    if len(configs) != 1:
        raise SystemExit(
            "Expected one gs-printing Spring XML with loggingMetricsConfigurator, "
            f"found {len(configs)}"
        )

    index, info, data = configs[0]
    bean = re.compile(
        rb"<bean\b(?=[^>]*\bid=['\"]loggingMetricsConfigurator['\"])[^>]*/>",
        re.DOTALL,
    )
    patched, count = bean.subn(b"", data)
    if count != 1 or b"loggingMetricsConfigurator" in patched:
        raise SystemExit("Could not remove exactly one loggingMetricsConfigurator bean")
    ET.fromstring(patched)
    entries[index] = (info, patched)

    with tempfile.NamedTemporaryFile(
        prefix=f"{jar_path.name}.", suffix=".tmp", dir=library_dir, delete=False
    ) as temp:
        temp_path = Path(temp.name)
    try:
        with ZipFile(temp_path, "w", compression=ZIP_DEFLATED) as target:
            target.comment = comment
            for entry_info, content in entries:
                target.writestr(entry_info, content)
        temp_path.replace(jar_path)
    finally:
        temp_path.unlink(missing_ok=True)

    with ZipFile(jar_path, "r") as patched_jar:
        if any(
            info.filename.endswith(".xml")
            and b"loggingMetricsConfigurator" in patched_jar.read(info.filename)
            for info in patched_jar.infolist()
        ):
            raise SystemExit("loggingMetricsConfigurator remains in gs-printing jar")

    print("Removed the incompatible gs-printing logging metrics bean in the overlay")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch-printing-metrics.py PRINTING_LIBS_DIRECTORY")
    main(Path(sys.argv[1]))
