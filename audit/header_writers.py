#!/usr/bin/env python3
"""Score the guest functions that call the data.bin write helper.

The recompiled guest keeps its PPC addresses as symbol names, so the callers of
`sub_832D1AB0` are guest functions. This tool disassembles each caller body and
records structural markers that a header *layout* routine must contain, but a
routine that merely serialises a chunk does not:

  * byte-order swaps (`rev`, `rev16`, `rev32`) — the 0x04/0x08 header fields are
    big-endian while the payload is little-endian;
  * immediates 0x50 (header size), 0x0A/0x0B/0x10 (save type), 0x20 (version
    offset) and 0x520 (club stride);
  * stores to a small positive offset from a pointer base (< 0x50);
  * calls to the open / create / write helpers, so the write order is visible.

Usage:
    python3 audit/header_writers.py [--dump DIR] [FUNC ...]
"""

from __future__ import annotations

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from callgraph import LIB, Index, load_syms  # noqa: E402

DEFAULT = [
    "sub_82EDCC98",
    "sub_824FB6B0",
    "sub_83079D78",
    "sub_831DBC10",
    "sub_831F95C8",
    "sub_8240F968",
    "sub_8240FCD8",
    "sub_824100E8",
    "sub_832B5B98",
    "sub_832B5C10",
    "sub_8352D450",
    "sub_83AE4588",
    "sub_83AE47A8",
]

HELPERS = {
    "sub_832D18F0": "open",
    "sub_832D1A28": "create+open",
    "sub_832D1AB0": "write",
    "sub_832D6C70": "create+write",
}

INTERESTING = {
    0x50: "0x50",
    0x0A: "0x0A",
    0x0B: "0x0B",
    0x10: "0x10",
    0x20: "0x20",
    0x30: "0x30",
    0x520: "0x520",
}


def movz_imm(w: int):
    for base, bits in ((0x52800000, 32), (0xD2800000, 64)):
        if (w & 0x7F800000) == base:
            return ((w >> 5) & 0xFFFF, (w >> 21) & 0x3, bits)
    return None


def main(argv):
    dumpdir = None
    names = DEFAULT
    if "--dump" in argv:
        i = argv.index("--dump")
        dumpdir = argv[i + 1]
        os.makedirs(dumpdir, exist_ok=True)
        argv = argv[:i] + argv[i + 2:]
    if len(argv) > 1:
        names = argv[1:]

    import capstone

    idx = Index(load_syms())
    data = open(LIB, "rb").read()
    md = capstone.Cs(capstone.CS_ARCH_ARM64, capstone.CS_MODE_ARM)
    md.detail = False

    rows = []
    for name in names:
        if name not in idx.by_name:
            print(f"{name}: no such symbol")
            continue
        start, size = idx.by_name[name]
        body = data[start:start + size]
        revs = []
        imms = {}
        smallstores = []
        calls = []
        lines = []
        for ins in md.disasm(body, start):
            text = f"{ins.address:08x}  {ins.mnemonic:8s} {ins.op_str}"
            lines.append(text)
            mn = ins.mnemonic
            if mn in ("rev", "rev16", "rev32"):
                revs.append((ins.address, mn, ins.op_str))
            elif mn and mn[0] == "m" and mn.startswith("mov"):
                w = int.from_bytes(body[ins.address - start:ins.address - start + 4], "little")
                got = movz_imm(w)
                if got and got[0] in INTERESTING:
                    imms.setdefault(INTERESTING[got[0]], []).append(
                        (ins.address, got[1], got[2]))
            if mn in ("str", "strb", "strh", "stur", "sturb", "sturh"):
                ops = ins.op_str
                if "[" in ops:
                    off = ops.split("[")[1].split("]")[0]
                    tail = off.split(",")[-1].strip()
                    try:
                        val = int(tail, 0)
                    except ValueError:
                        val = None
                    if val is not None and 0 <= val < 0x50:
                        smallstores.append((ins.address, mn, ops))
            if mn in ("bl", "b") and ins.op_str.startswith("#"):
                try:
                    tgt = int(ins.op_str[1:], 0)
                except ValueError:
                    tgt = None
                if tgt is not None:
                    for h, label in HELPERS.items():
                        if idx.by_name.get(h, (None,))[0] == tgt:
                            calls.append((ins.address, label))
        if dumpdir:
            with open(os.path.join(dumpdir, name + ".asm"), "w", encoding="utf-8") as fh:
                fh.write("\n".join(lines) + "\n")
        rows.append((name, size, len(lines), revs, imms, smallstores, calls))
        print(f"== {name} (0x{start:x}, {size} B, {len(lines)} insns)")
        print(f"   rev*: {len(revs)} at " + ", ".join(f"0x{a:x}/{m}" for a, m, _ in revs[:8]))
        print(f"   imm : " + ", ".join(
            f"{k}x{len(v)}@{','.join(f'0x{a:x}' for a, _, _ in v[:4])}"
            for k, v in sorted(imms.items())))
        print(f"   st<0x50 ({len(smallstores)}): " + "; ".join(
            f"0x{a:x} {m} {o}" for a, m, o in smallstores[:10]))
        print(f"   io  : " + ", ".join(f"0x{a:x}:{l}" for a, l in calls))
    print()
    print("rank by (rev* count, small-offset stores, 0x50 immediate)")
    for name, size, n, revs, imms, ss, calls in sorted(
            rows, key=lambda r: (-len(r[3]), -len(r[5]), -(0x50 in r[4]))):
        print(f"  {name:14s} rev={len(revs):3d} st<0x50={len(ss):3d} "
              f"imm50={'yes' if 0x50 in imms else 'no ':3s} io={len(calls)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
