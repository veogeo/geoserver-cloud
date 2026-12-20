#!/usr/bin/env python3
"""Remove network-dependent images from the pinned stock MapFish layout."""
import hashlib
import sys
import tempfile
from pathlib import Path
from zipfile import ZipFile

ENTRY = "org/geoserver/printing/default-config.yaml"
ORIGINAL_SHA = "24cd4b79f65e0e0d01cfc66f1bde96ff540d0e35e287dc58dcb8679542771ffc"
REPLACEMENTS = [
    ("""        - !image
          maxWidth: 160
          maxHeight: 160
          spacingAfter: 100
          align: center
          url: http://trac.mapfish.org/trac/mapfish/attachment/ticket/3/logo_v8_sphere.svg?format=raw""",
     """        - !text
          font: Helvetica
          fontSize: 16
          spacingAfter: 100
          align: center
          text: 'MapFish Print'"""),
    ("""              - !image
                align: center
                maxWidth: 100
                maxHeight: 30
                spacingAfter: 200
                url: 'http://geoserver.org/img/geoserver-logo.png'""",
     """              - !text
                align: center
                spacingAfter: 200
                text: 'GeoServer'"""),
    ("""              cell: !image
                align: center
                maxWidth: 15
                maxHeight: 15
                url: 'http://www.mapfish.org/svn/mapfish/trunk/MapFish/client/mfbase/mapfish/img/${icon}.png'""",
     """              cell: !text
                align: center
                text: '${icon}'"""),
]


def sanitize(data):
    if hashlib.sha256(data).hexdigest() != ORIGINAL_SHA:
        raise ValueError("Unexpected stock printing configuration")
    text = data.decode("utf-8")
    for old, new in REPLACEMENTS:
        if text.count(old) != 1:
            raise ValueError("Unexpected stock printing layout")
        text = text.replace(old, new)
    if "http://" in text or "https://" in text:
        raise ValueError("External URLs remain in stock printing layout")
    return text.encode("utf-8")


def main(path):
    if path.name != "gs-printing-3.1.0-CLOUD-SNAPSHOT.jar":
        raise SystemExit("Expected pinned gs-printing 3.1.0-CLOUD-SNAPSHOT")
    with ZipFile(path) as src:
        if any(i.filename.upper().endswith((".SF", ".RSA", ".DSA", ".EC")) for i in src.infolist()):
            raise SystemExit("Refusing to modify signed JAR")
        if src.namelist().count(ENTRY) != 1:
            raise SystemExit("Expected one default printing configuration")
        entries = [(i, sanitize(src.read(i)) if i.filename == ENTRY else src.read(i))
                   for i in src.infolist()]
        comment = src.comment
    with tempfile.NamedTemporaryFile(dir=path.parent, suffix=".tmp", delete=False) as f:
        temp = Path(f.name)
    try:
        with ZipFile(temp, "w") as dst:
            dst.comment = comment
            for info, data in entries:
                dst.writestr(info, data)
        temp.replace(path)
    finally:
        temp.unlink(missing_ok=True)
    print("Replaced external images in the stock printing configuration")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch-print-default.py GS_PRINTING_JAR")
    main(Path(sys.argv[1]))
