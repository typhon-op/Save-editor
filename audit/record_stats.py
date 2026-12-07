#!/usr/bin/env python3
"""Structural statistics of the 632-byte player records + BAL career block."""
import os
import struct
from collections import Counter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "fixtures", "raw")
SIG = bytes([0x32] * 4 + [0x02, 0x02])
STRIDE = 632
BASE = {("p17", "ML00000000"): 0xD08D0, ("p17", "BL00000000"): 0xD08D0,
        ("p18", "ML00000000"): 0xC0890, ("p18", "BL00000000"): 0xC0890}
COUNT = {"p17": 651, "p18": 601}


def load(game, pkg):
    return open(os.path.join(RAW, game, "saves", pkg, "data.bin"), "rb").read()


def nm(b, o, w=46):
    e = o
    stop = min(o + w, len(b))
    while e < stop and b[e]:
        e += 1
    return b[o:e].decode("latin-1")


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
    for game in ("p17", "p18"):
        for pkg in ("ML00000000", "BL00000000"):
            b = load(game, pkg)
            base = BASE[(game, pkg)]
            n = COUNT[game]
            recs = [b[base + i * STRIDE: base + (i + 1) * STRIDE] for i in range(n)]
            print(f"\n=== {game}/{pkg}  base=0x{base:X} records={n}")
            # constant vs varying byte positions
            const, varying = [], []
            for off in range(STRIDE):
                vals = set(r[off] for r in recs)
                (const if len(vals) == 1 else varying).append(off)
            print(f"  constant bytes: {len(const)}/{STRIDE}; varying: {len(varying)}")
            # group varying offsets into runs
            runs = []
            start = None
            prev = None
            for off in varying:
                if start is None:
                    start = off
                elif off != prev + 1:
                    runs.append((start, prev))
                    start = off
                prev = off
            if start is not None:
                runs.append((start, prev))
            print(f"  varying runs ({len(runs)}):")
            for a, z in runs:
                print(f"    0x{a:03X}..0x{z:03X} ({z-a+1}B)")
            # candidate attribute columns: values in 40..99 for most records
            print("  columns whose values sit in 40..99 for >=80% of named records:")
            hits = []
            named_idx = [i for i, r in enumerate(recs) if nm(r, 0x14)]
            for off in varying:
                good = sum(1 for i in named_idx if 40 <= recs[i][off] <= 99)
                if named_idx and good / len(named_idx) >= 0.8:
                    vals = [recs[i][off] for i in named_idx]
                    hits.append((off, round(good / len(named_idx), 2), min(vals), max(vals),
                                 len(set(vals))))
            print("   ", hits[:60])

    print("\n=== diff record 0 vs record 1 (2017 ML) ===")
    b = load("p17", "ML00000000")
    r0 = b[0xD08D0:0xD08D0 + STRIDE]
    r1 = b[0xD08D0 + STRIDE:0xD08D0 + 2 * STRIDE]
    print("  name0:", nm(r0, 0x14), "name1:", nm(r1, 0x14))
    print("  differing offsets:", [hex(i) for i in range(STRIDE) if r0[i] != r1[i]][:80])

    print("\n=== PES 2018 BAL: created-player name region ===")
    b = load("p18", "BL00000000")
    hexdump(b, 0x84FE80, 0x140, "career block")
    print("  name occurrences:", [hex(o) for o in (0x84FEDB, 0x84FF02)])
    hexdump(b, 0x84FF02 - 0x40, 0x100, "second name context")
    # look at what is immediately after each name field
    for o in (0x84FEDB, 0x84FF02):
        end = o
        while end < o + 64 and b[end]:
            end += 1
        print(f"  name @0x{o:X} len={end-o} next bytes: {b[end:end+24].hex(' ')}")

    print("\n=== 2017 BL: created player is a real roster player (S. AGUERO) ===")
    b = load("p17", "BL00000000")
    for probe in (b"AGUERO", b"AG\xdcERO", b"KUN", b"MAN BLUE", b"MANCHESTER"):
        pos = []
        s = 0
        while True:
            k = b.find(probe, s)
            if k < 0 or len(pos) >= 5:
                break
            pos.append(hex(k))
            s = k + 1
        print(f"  {probe!r}: {pos}")

    print("\n=== header bytes 0x10..0x30 for each save ===")
    for game in ("p17", "p18"):
        for pkg in ("ML00000000", "BL00000000", "SYSTEM00000000"):
            b = load(game, pkg)
            print(f"  {game}/{pkg}: {b[0x10:0x30].hex(' ')}")


if __name__ == "__main__":
    main()