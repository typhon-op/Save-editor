#!/usr/bin/env python3
"""Resolve symbol names and direct call sites in the port's libpes17.so.

The recompiled guest keeps its PPC addresses as symbol names (`sub_832D18F0`),
so a call site can be attributed to the guest function that contains it.

Usage:
    python3 audit/callgraph.py owner 0x5205818
    python3 audit/callgraph.py callers sub_832D1AB0 [sub_832D18F0 ...]
    python3 audit/callgraph.py disasm sub_832D1A28 [--context 0 0x200]
"""

from __future__ import annotations

import bisect
import os
import struct
import subprocess
import sys

LIB = "fixtures/raw/port/extract/lib/arm64-v8a/libpes17.so"
TEXT_OFF = 0x38445F0
TEXT_SIZE = 0x470C254


def load_syms():
    syms = []
    dump = "/tmp/dynsyms.txt"
    if not os.path.exists(dump):
        with open(dump, "w", encoding="utf-8") as fh:
            subprocess.run(["readelf", "--dyn-syms", "-W", LIB], stdout=fh, check=True)
    with open(dump, encoding="utf-8", errors="replace") as fh:
        for line in fh:
            p = line.split()
            if len(p) >= 8 and p[3] == "FUNC" and p[6] == "14":
                try:
                    syms.append((int(p[1], 16), int(p[2]), p[7]))
                except ValueError:
                    continue
    syms.sort()
    return syms


class Index:
    def __init__(self, syms):
        self.syms = syms
        self.addrs = [s[0] for s in syms]
        self.by_name = {}
        for a, sz, n in syms:
            self.by_name.setdefault(n, (a, sz))

    def owner(self, addr):
        i = bisect.bisect_right(self.addrs, addr) - 1
        if i < 0:
            return ("?", 0, -1)
        a0, sz, n = self.syms[i]
        return (n, sz, addr - a0)


def branches(idx: Index, targets: set[int]):
    fh = open(LIB, "rb")
    fh.seek(TEXT_OFF)
    data = fh.read(TEXT_SIZE)
    out: dict[int, list[int]] = {}
    for i in range(0, len(data) - 3, 4):
        w = struct.unpack_from("<I", data, i)[0]
        if (w & 0xFC000000) not in (0x94000000, 0x14000000):
            continue
        imm = w & 0x03FFFFFF
        if imm & 0x02000000:
            imm -= 0x04000000
        pc = TEXT_OFF + i
        tgt = pc + (imm << 2)
        if tgt in targets:
            out.setdefault(tgt, []).append(pc)
    return out


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    idx = Index(load_syms())
    mode = argv[1]
    if mode == "owner":
        for a in argv[2:]:
            n, sz, off = idx.owner(int(a, 0))
            print(f"0x{int(a,0):08x} in {n} +0x{off:x} (size {sz})")
        return 0
    if mode == "callers":
        targets = {}
        for name in argv[2:]:
            if name not in idx.by_name:
                print(f"{name}: no such symbol")
                continue
            targets[idx.by_name[name][0]] = name
        for tgt, pcs in sorted(branches(idx, set(targets)).items()):
            print(f"== {targets[tgt]} (0x{tgt:x}), {len(pcs)} call site(s)")
            for pc in pcs:
                n, sz, off = idx.owner(pc)
                print(f"   0x{pc:08x} in {n} +0x{off:x} (size {sz})")
        return 0
    if mode == "disasm":
        import capstone
        start = idx.by_name[argv[2]][0]
        size = idx.by_name[argv[2]][1]
        data = open(LIB, "rb").read()
        md = capstone.Cs(capstone.CS_ARCH_ARM64, capstone.CS_MODE_ARM)
        for i in md.disasm(data[start:start + size], start):
            print(f"{i.address:08x}  {i.mnemonic:8s} {i.op_str}")
        return 0
    print(__doc__)
    return 2


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
