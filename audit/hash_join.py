#!/usr/bin/env python3
"""Find a byte value change between two saves even when the record moved.

Same-offset scanning fails the moment a save grows: everything after the
insertion shifts and the field lands on a different offset. Block alignment
fails too, because a 90-byte record inside a 256-byte block is not separable.

This tool joins the two files on the *leading context* of the value instead.
It indexes the rarer side (say, every byte equal to `after` in save B together
with the 24-byte hash of what precedes it) and then streams the other side,
looking each anchor up in that index. A hit means: the same surrounding content
exists in both saves and one byte inside it reads `before` in A and `after` in B.

Usage:
    python3 audit/hash_join.py A/data.bin B/data.bin 84:85 0:3
    python3 audit/hash_join.py A/data.bin B/data.bin 65:66 --ctx 32
"""

from __future__ import annotations

import sys
import zlib

from pair_probe import plain_mask

CTX = 24


def positions(buf: bytes, value: int, mask, ctx: int):
    pat = bytes([value])
    i = buf.find(pat)
    while i >= 0:
        if i >= ctx and mask[i]:
            yield i
        i = buf.find(pat, i + 1)


def anchor_is_specific(buf: bytes, off: int, ctx: int, min_nonzero: int = 8) -> bool:
    """Padding (runs of zeros) recurs everywhere and would join anything."""
    return sum(1 for c in buf[off - ctx:off] if c) >= min_nonzero


def index(buf: bytes, value: int, mask, ctx: int, cap_per_key: int = 6):
    idx: dict[int, list[int]] = {}
    n = 0
    for o in positions(buf, value, mask, ctx):
        if not anchor_is_specific(buf, o, ctx):
            continue
        idx.setdefault(zlib.crc32(buf[o - ctx:o]), []).append(o)
        n += 1
    return idx, n


def join(a: bytes, b: bytes, before: int, after: int, mask_a, mask_b, ctx: int):
    count_a = a.count(bytes([before]))
    count_b = b.count(bytes([after]))
    if count_b <= count_a:
        idx, n_indexed = index(b, after, mask_b, ctx)
        scan_buf, scan_mask, scan_val, swap = a, mask_a, before, False
        other = "A"
    else:
        idx, n_indexed = index(a, before, mask_a, ctx)
        scan_buf, scan_mask, scan_val, swap = b, mask_b, after, True
        other = "B"

    hits = []
    for o in positions(scan_buf, scan_val, scan_mask, ctx):
        if not anchor_is_specific(scan_buf, o, ctx):
            continue
        key = zlib.crc32(scan_buf[o - ctx:o])
        for cand in idx.get(key, ()):
            # index side holds `after` when swap is False (index was built on B)
            oa, ob = (o, cand) if not swap else (cand, o)
            hits.append((oa, ob))
    return hits, count_a, count_b, n_indexed, other


def main(argv: list[str]) -> int:
    if len(argv) < 4:
        print(__doc__)
        return 2
    ctx = CTX
    args = []
    for arg in argv[1:]:
        if arg.startswith("--ctx"):
            ctx = int(arg.split("=", 1)[1]) if "=" in arg else ctx
        else:
            args.append(arg)
    path_a, path_b, specs = args[0], args[1], args[2:]
    a, b = open(path_a, "rb").read(), open(path_b, "rb").read()
    mask_a, mask_b = plain_mask(a), plain_mask(b)
    print(f"A = {path_a} ({len(a)})\nB = {path_b} ({len(b)})\ncontext = {ctx} bytes")
    for spec in specs:
        before, after = (int(x) for x in spec.split(":"))
        hits, ca, cb, nidx, other = join(a, b, before, after, mask_a, mask_b, ctx)
        print(f"\n== {before} -> {after}  (A has {ca}, B has {cb}; indexed {nidx} on side {other})")
        print(f"   context-joined hits: {len(hits)}")
        for oa, ob in hits[:25]:
            print(f"   A 0x{oa:08X} -> B 0x{ob:08X}  shift {ob - oa:+d}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
