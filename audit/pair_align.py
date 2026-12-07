#!/usr/bin/env python3
"""Align two career saves at block level, then report byte transitions.

Career saves grow between sessions, so absolute offsets drift and a field can
move. This tool splits both files into fixed-size blocks, aligns the blocks with
difflib, and compares checker-wise inside the aligned regions. A byte that went
`before` -> `after` is then reported with the block offset that contains it,
which is drift-free.

Usage:
    python3 audit/pair_align.py A/data.bin B/data.bin 84:85 0:3
    python3 audit/pair_align.py A/data.bin B/data.bin 84:85 --max-hunks 40
"""

from __future__ import annotations

import difflib
import sys

BLOCK = 256


def blocks(buf: bytes):
    return [buf[i:i + BLOCK] for i in range(0, len(buf), BLOCK)]


def main(argv: list[str]) -> int:
    if len(argv) < 4:
        print(__doc__)
        return 2
    args = [a for a in argv[1:] if not a.startswith("--")]
    path_a, path_b, pairs = args[0], args[1], args[2:]
    want = []
    for spec in pairs:
        before, after = spec.split(":")
        want.append((int(before), int(after)))
    max_hunks = 40
    for a in argv[1:]:
        if a.startswith("--max-hunks="):
            max_hunks = int(a.split("=", 1)[1])

    A = open(path_a, "rb").read()
    B = open(path_b, "rb").read()
    la, lb = blocks(A), blocks(B)
    print(f"A = {path_a} ({len(A)} bytes, {len(la)} blocks)")
    print(f"B = {path_b} ({len(B)} bytes, {len(lb)} blocks)")

    sm = difflib.SequenceMatcher(None, la, lb, autojunk=False)
    ops = sm.get_opcodes()
    print(f"alignment: {len(ops)} opcodes")

    hits = {w: [] for w in want}
    nreplace = 0
    for tag, i1, i2, j1, j2 in ops:
        if tag == "equal":
            continue
        if tag != "replace":
            print(f"  {tag}: A blocks {i1}..{i2} -> B blocks {j1}..{j2} (structural shift)")
            continue
        nreplace += 1
        if nreplace > max_hunks:
            print("  ... further replace hunks omitted")
            continue
        for k in range(min(i2 - i1, j2 - j1)):
            ba = la[i1 + k]
            bb = lb[j1 + k]
            if len(ba) != len(bb):
                continue
            for off in range(len(ba)):
                if ba[off] == bb[off]:
                    continue
                for w in want:
                    if ba[off] == w[0] and bb[off] == w[1]:
                        hits[w].append(((i1 + k) * BLOCK + off, i1 + k, off))
        if nreplace <= 12:
            print(f"  replace: A block {i1} (0x{i1 * BLOCK:08X}) .. {i2} | B {j1}..{j2}")
    print(f"replace hunks seen: {nreplace}")
    for w in want:
        print(f"\n== byte {w[0]} -> {w[1]}: {len(hits[w])} occurrences in aligned regions")
        for off, blk, inoff in hits[w][:30]:
            print(f"   0x{off:08X} (block {blk}, in-block {inoff})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
