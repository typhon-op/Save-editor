#!/usr/bin/env python3
"""Deeper exploration of the native-port player/team records.

Read-only. Answers concrete questions the audit needs before any decoder is written.
"""
import hashlib
import os
import struct
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "fixtures", "raw")
SIG = bytes([0x32] * 4 + [0x02, 0x02])
STRIDE = 632


def u32le(b, o):
    return struct.unpack_from("<I", b, o)[0]


def u32be(b, o):
    return struct.unpack_from(">I", b, o)[0]


def name_at(b, o, width):
    end = min(o + width, len(b))
    stop = o
    while stop < end and b[stop] != 0:
        stop += 1
    raw = b[o:stop]
    try:
        return raw.decode("utf-8")
    except UnicodeDecodeError:
        return raw.decode("latin-1")


def load(game, pkg):
    p = os.path.join(RAW, game, "saves", pkg, "data.bin")
    with open(p, "rb") as fh:
        return fh.read()


def hexdump(b, start, length, label=""):
    print(f"  {label} @0x{start:X}")
    for row in range(0, length, 16):
        o = start + row
        if o >= len(b):
            break
        chunk = b[o:o + 16]
        text = "".join(chr(c) if 32 <= c < 127 else "." for c in chunk)
        print(f"    {o:08X}  {chunk.hex(' '):<47}  {text}")


def main():
    p17 = load("p17", "ML00000000")
    p17b = load("p17", "BL00000000")
    p18 = load("p18", "ML00000000")
    p18b = load("p18", "BL00000000")

    print("== candidate player table bases (2017 ML) ==")
    for base in (0xD08D0, 0xD0B48):
        print(f"  base 0x{base:X}: sig={p17[base:base+6].hex(' ')} name={name_at(p17, base+0x14, 46)!r}")
    print("  bytes before 0xD0B48:")
    hexdump(p17, 0xD0A48, 0x120, "lookback")

    print("\n== team record 0 (2017 ML) ==")
    hexdump(p17, 0x50, 0x120, "team0")
    print("  u32 BE words at 0x50+k*4, k=0..24:")
    print("   ", [u32be(p17, 0x50 + k * 4) for k in range(24)])

    print("\n== player record 0 (2017 ML) ==")
    b = 0xD0B48
    hexdump(p17, b, 0x278, "rec0")
    print("  632 = 0x278; record bytes after name:")
    print("   ", p17[b + 0x48:b + 0x48 + 64].hex(" "))

    print("\n== named players in 2017 ML table (first 40) ==")
    base = 0xD0B48
    names = []
    for i in range(650):
        n = name_at(p17, base + i * STRIDE + 0x14, 46)
        names.append(n)
    named = [n for n in names if n]
    print(f"  named={len(named)} unique={len(set(named))}")
    print("  ", names[:40])
    print("  last 12:", names[-12:])

    print("\n== famous-name search across all four payloads ==")
    for label, data in (("17ML", p17), ("17BL", p17b), ("18ML", p18), ("18BL", p18b)):
        hits = {}
        for probe in (b"AGUERO", b"AG\xc3\x9cERO", b"TAVARES", b"MESSI", b"RONALDO", b"BUFFON",
                      b"NEUER", b"HAZARD", b"GRIEZMANN"):
            positions = []
            start = 0
            while True:
                k = data.find(probe, start)
                if k < 0 or len(positions) >= 4:
                    break
                positions.append(k)
                start = k + 1
            if positions:
                hits[probe.decode("latin-1")] = [hex(x) for x in positions]
        print(f"  {label}: {hits}")

    print("\n== integrity block at 0x30: is it a hash? ==")
    for label, data in (("17ML", p17), ("17BL", p17b), ("18ML", p18), ("18BL", p18b)):
        stored = data[0x30:0x50]
        cands = {
            "sha256(body 0x50:)": hashlib.sha256(data[0x50:]).digest(),
            "sha256(0x00:0x30 + 0x50:)": hashlib.sha256(data[0:0x30] + data[0x50:]).digest(),
            "sha256(all, zeroed 0x30:0x50)": hashlib.sha256(data[0:0x30] + b"\0" * 32 + data[0x50:]).digest(),
            "sha256(0x00:0x30)": hashlib.sha256(data[0:0x30]).digest(),
        }
        match = [k for k, v in cands.items() if v == stored]
        print(f"  {label} stored={stored.hex()[:24]}… match={match or 'none'}")

    print("\n== where do ML and BL actually differ? (first differences beyond header) ==")
    for label, a, c in (("2017", p17, p17b), ("2018", p18, p18b)):
        n = min(len(a), len(c))
        diffs = []
        i = 0x50
        while i < n and len(diffs) < 12:
            if a[i] != c[i]:
                start = i
                while i < n and a[i] != c[i] and i - start < 64:
                    i += 1
                diffs.append((hex(start), a[start:i][:16].hex(" "), c[start:i][:16].hex(" ")))
            else:
                i += 1
        print(f"  {label}: {diffs}")

    print("\n== numeric field scan in 2017 ML career region ==")
    print("  file size 2017 ML:", len(p17))
    print("  region 0x134FF8..end length:", len(p17) - 0x134FF8)


if __name__ == "__main__":
    main()