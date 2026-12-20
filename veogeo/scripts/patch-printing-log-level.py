#!/usr/bin/env python3
"""Remove the MapFish Log4j Core level mutation when using the SLF4J bridge."""
import struct
import sys
import tempfile
from pathlib import Path
from zipfile import ZipFile

CLASS = "org/mapfish/print/config/Config.class"
OWNER = "org/apache/logging/log4j/core/config/Configurator"
DESCRIPTOR = "(Lorg/apache/logging/log4j/Logger;Lorg/apache/logging/log4j/Level;)Lorg/apache/logging/log4j/Logger;"

def patch_class(data):
    b = bytearray(data)
    u2 = lambda p: struct.unpack_from(">H", b, p)[0]
    u4 = lambda p: struct.unpack_from(">I", b, p)[0]
    if b[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("Invalid class file")
    cp = [None] * u2(8)
    p, i = 10, 1
    while i < len(cp):
        tag = b[p]; p += 1
        if tag == 1:
            n = u2(p); p += 2
            cp[i] = (tag, bytes(b[p:p+n]).decode("utf-8", errors="surrogateescape")); p += n
        elif tag in (3, 4): p += 4
        elif tag in (5, 6): p += 8; i += 1
        elif tag in (7, 8, 16, 19, 20):
            cp[i] = (tag, u2(p)); p += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            cp[i] = (tag, u2(p), u2(p+2)); p += 4
        elif tag == 15: p += 3
        else: raise ValueError(f"Unknown constant pool tag {tag}")
        i += 1
    def utf(index): return cp[index][1]
    def method_ref(index):
        entry = cp[index]
        if not entry or entry[0] != 10: return None
        owner = utf(cp[entry[1]][1])
        nt = cp[entry[2]]
        return owner, utf(nt[1]), utf(nt[2])
    p += 6
    n = u2(p); p += 2 + 2*n
    def skip_attributes(pos):
        count = u2(pos); pos += 2
        for _ in range(count):
            length = u4(pos+2); pos += 6 + length
        return pos
    fields = u2(p); p += 2
    for _ in range(fields): p = skip_attributes(p+6)
    methods = u2(p); p += 2
    matches = 0
    # JVM fixed instruction lengths. Variable-length instructions are handled below.
    lengths = [1] * 256
    for op in (0x10, 0x12, *range(0x15,0x1a), *range(0x36,0x3b), 0xa9, 0xbc): lengths[op] = 2
    for op in (0x11,0x13,0x14,0x84,*range(0x99,0xa9),*range(0xb2,0xb9),0xbb,0xbd,0xc0,0xc1,0xc6,0xc7): lengths[op] = 3
    lengths[0xc5] = 4
    for op in (0xb9,0xba,0xc8,0xc9): lengths[op] = 5
    for _ in range(methods):
        name = utf(u2(p+2)); p += 6
        count = u2(p); p += 2
        for _ in range(count):
            attr, size = utf(u2(p)), u4(p+2); start = p+6
            if name == "getHttpClient" and attr == "Code":
                code = start+8; end = code+u4(start+4); q = code
                while q < end:
                    op = b[q]
                    if op == 0xb8 and method_ref(u2(q+1)) == (OWNER, "setLevel", DESCRIPTOR):
                        # Consume the two references and push null as the Logger result.
                        b[q:q+3] = bytes((0x58, 0x01, 0x00))
                        matches += 1
                    if op in (0xaa, 0xab):
                        pos = q+1
                        pos += (4 - ((pos-code) % 4)) % 4
                        if op == 0xaa:
                            low, high = struct.unpack_from(">ii", b, pos+4)
                            q = pos+12+4*(high-low+1)
                        else:
                            pairs = struct.unpack_from(">i", b, pos+4)[0]
                            q = pos+8+8*pairs
                    elif op == 0xc4: q += 6 if b[q+1] == 0x84 else 4
                    else: q += lengths[op]
                if q != end: raise ValueError("Invalid bytecode length")
            p = start+size
    if matches != 1: raise ValueError(f"Expected one MapFish setLevel call, found {matches}")
    return bytes(b)

def main(path):
    path = Path(path)
    if path.name != "print-lib-2.5.2.jar":
        raise SystemExit("Expected pinned print-lib-2.5.2.jar")
    with ZipFile(path) as src:
        if any(x.filename.upper().endswith((".SF", ".RSA", ".DSA", ".EC")) for x in src.infolist()):
            raise SystemExit("Refusing to patch a signed JAR")
        if src.namelist().count(CLASS) != 1: raise SystemExit("Expected one Config.class")
        entries = [(info, patch_class(src.read(info)) if info.filename == CLASS else src.read(info))
                   for info in src.infolist()]
        comment = src.comment
    with tempfile.NamedTemporaryFile(dir=path.parent, suffix=".tmp", delete=False) as temp:
        target = Path(temp.name)
    try:
        with ZipFile(target, "w") as out:
            out.comment = comment
            for info, contents in entries: out.writestr(info, contents)
        target.replace(path)
    finally:
        target.unlink(missing_ok=True)
    print("Removed MapFish's Log4j Core level mutation from print-lib-2.5.2.jar")

if __name__ == "__main__":
    if len(sys.argv) != 2: raise SystemExit("Usage: patch-printing-log-level.py JAR_PATH")
    main(sys.argv[1])
