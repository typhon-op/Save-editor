#!/usr/bin/env python3
"""Find guest functions that materialise the data.bin header constants.

The 0x50-byte header of every observed data.bin carries three constants that are
cheap to search for in AArch64 code:

    0x04  u32 BE 0x00000050    header size
    0x0C  u32 BE 0x00002710    10000
    0x20  u32 LE 25 / 80 / 81  version marker

This scans .text word by word (raw decode, capstone cannot hold the whole
section) for MOVZ forms that build those immediates, then reports the guest
function that owns each hit. A hit inside a save-I/O function is a strong
candidate for the code that lays out the header.

Usage:
    python3 audit/const_scan.py [0x50 0x2710 0x19 ...]
"""

from __future__ import annotations

import os
import struct
import sys
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from callgraph import LIB, TEXT_OFF, TEXT_SIZE, Index, load_syms  # noqa: E402

DEFAULT_CONSTS = [0x50, 0x2710, 25, 0x0A, 0x0B, 0x10, 0x520]


def movz_imm(w: int):
    """Return (imm16, hw, is64) for MOVZ, else None."""
    if (w & 0x7F800000) == 0x52800000:
        return ((w >> 5) & 0xFFFF, (w >> 21) & 0x3, False)
    if (w & 0x7F800000) == 0xD2800000:
        return ((w >> 5) & 0xFFFF, (w >> 21) & 0x3, True)
    return None


def main(argv):
    consts = [int(a, 0) for a in argv[1:]] or DEFAULT_CONSTS
    wanted = {}
    for c in consts:
        if 0 <= c <= 0xFFFF:
            wanted[c] = c
    idx = Index(load_syms())

    with open(LIB, "rb") as fh:
        fh.seek(TEXT_OFF)
        data = fh.read(TEXT_SIZE)

    hits = defaultdict(list)  # const -> [(pc, owner, off)]
    for i in range(0, len(data) - 3, 4):
        w = struct.unpack_from("<I", data, i)[0]
        got = movz_imm(w)
        if not got:
            continue
        imm, hw, is64 = got
        if imm not in wanted:
            continue
        pc = TEXT_OFF + i
        name, size, off = idx.owner(pc)
        hits[wanted[imm]].append((pc, name, off, is64, hw))

    for c in consts:
        rows = hits.get(c, [])
        print(f"== {c:#x} ({c}): {len(rows)} MOVZ site(s)")
        by_fn = defaultdict(list)
        for pc, name, off, is64, hw in rows:
            by_fn[(name, is64)].append((pc, off, hw))
        for (name, is64), sites in sorted(by_fn.items(), key=lambda kv: -len(kv[1])):
            print(f"   {name:14s} {'64' if is64 else '32'}-bit  {len(sites):4d} site(s)  "
                  + ", ".join(f"0x{pc:x}+0x{off:x}" for pc, off, _ in sites[:4]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
