#!/usr/bin/env python3
"""Fail the Printing image build if the patched configuration is incomplete."""

from __future__ import annotations

import sys
from pathlib import Path
from zipfile import ZipFile

BEAN_ID = b"loggingMetricsConfigurator"
REPORTER = b"com/codahale/metrics/log4j2/InstrumentedAppender"
OVERLAY_CONTROLLER = b"org/veogeo/geoservercloud/printing/GeoServerCloudPrintingController"
CONFIG_CLASS = "org/veogeo/geoservercloud/printing/GeoServerPrintingAutoConfiguration_Generated.class"
FILTER_CLASS = "org/veogeo/geoservercloud/printing/GeoServerCloudPrintingPathInfoFilter.class"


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

    with ZipFile(gs_printing) as archive:
        config = archive.read("org/geoserver/printing/default-config.yaml")
        if b"http://" in config or b"https://" in config or b"!image" in config:
            raise SystemExit("Stock printing layout still contains remote images")
        if b"MapFish Print" not in config or b"GeoServer" not in config:
            raise SystemExit("Stock printing layout text replacement is missing")

    for jar in (gs_printing, print_lib):
        with ZipFile(jar) as archive:
            for name in archive.namelist():
                if name.endswith(".xml") and BEAN_ID in archive.read(name):
                    raise SystemExit(f"{jar.name}!/{name} still defines {BEAN_ID.decode()}")

    support_jar = one(library_dir, "veogeo-geoserver-cloud-webui-printing-support-*.jar")
    with ZipFile(support_jar) as support:
        support.read(FILTER_CLASS)
        support.read("org/veogeo/geoservercloud/printing/GeoServerCloudPrintingController.class")

    with ZipFile(overlay_jar) as archive:
        names = archive.namelist()
        try:
            generated = archive.read(CONFIG_CLASS)
            pass
        except KeyError as error:
            raise SystemExit("Transpiled config or path-info filter is missing") from error
        if OVERLAY_CONTROLLER not in generated:
            raise SystemExit("Transpiled Printing config does not reference the VeoGeo servlet wrapper")
        for name in names:
            if name.endswith(".class"):
                data = archive.read(name)
                if BEAN_ID in data or REPORTER in data:
                    raise SystemExit(f"Generated configuration retains the metrics bean: {name}")

    print("Verified patched metrics beans and packaged PDF path-info filter")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: verify-printing-overlay.py LIBRARY_DIR WEBUI_PRINTING_JAR")
    main(Path(sys.argv[1]), Path(sys.argv[2]))
