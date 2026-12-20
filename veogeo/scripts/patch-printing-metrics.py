#!/usr/bin/env python3
"""Remove the eager Log4j metrics bean from a Printing JAR."""

from __future__ import annotations

import re
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

BEAN_ID = b"loggingMetricsConfigurator"


def main(jar_path: Path) -> None:
    if not jar_path.is_file() or not jar_path.name.startswith(("gs-printing-", "print-lib-")):
        raise SystemExit("Expected one gs-printing or print-lib JAR path")

    with ZipFile(jar_path, "r") as source:
        if any(info.filename.endswith((".SF", ".RSA", ".DSA", ".EC")) for info in source.infolist()):
            raise SystemExit(f"Refusing to modify signed JAR: {jar_path.name}")
        entries = [(info, source.read(info.filename)) for info in source.infolist()]
        comment = source.comment

    configs = [
        (index, info, data)
        for index, (info, data) in enumerate(entries)
        if info.filename.endswith(".xml") and BEAN_ID in data
    ]
    if len(configs) != 1:
        raise SystemExit(
            f"Expected one XML with {BEAN_ID.decode()} in {jar_path.name}, found {len(configs)}"
        )

    index, info, data = configs[0]
    bean = re.compile(
        rb"<bean\b(?=[^>]*\bid=['\"]loggingMetricsConfigurator['\"])[^>]*/>",
        re.DOTALL,
    )
    patched, removed = bean.subn(b"", data)
    if removed != 1 or BEAN_ID in patched:
        raise SystemExit(f"Could not remove exactly one metrics bean from {jar_path.name}")

    if jar_path.name.startswith("gs-printing-"):
        upstream = b"org.geoserver.printing.PrintingServletWrappingController"
        overlay = b"org.veogeo.geoservercloud.printing.GeoServerCloudPrintingController"
        if patched.count(upstream) != 1:
            raise SystemExit("Expected one upstream Printing servlet wrapper")
        patched = patched.replace(upstream, overlay)
    ET.fromstring(patched)
    entries[index] = (info, patched)

    with tempfile.NamedTemporaryFile(
        prefix=f"{jar_path.name}.", suffix=".tmp", dir=jar_path.parent, delete=False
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
        xml_contents = [
            patched_jar.read(name)
            for name in patched_jar.namelist()
            if name.endswith(".xml")
        ]
    if any(BEAN_ID in content for content in xml_contents):
        raise SystemExit(f"Metrics bean remains in {jar_path.name}")


    print(f"Removed the eager printing metrics bean from {jar_path.name}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch-printing-metrics.py JAR_PATH")
    main(Path(sys.argv[1]))
