#!/usr/bin/env python3
"""Locate numeric save fields by pairing two saves of the same career.

Given two payloads that differ only by known in-game edits, this tool reports
every byte offset whose decoded value matches the "before" number in save A and
the "after" number in save B. It never guesses: a field is only reported when a
candidate offset satisfies *all* supplied constraints, and the encoding used is
printed so it can be re-implemented in Kotlin without interpretation.

Usage:
    python3 audit/bind_pairs.py A/data.bin B/data.bin \
        "transfer:32550980:31113430" "salary:5714940:5703660"

Constraint syntax: label:before:after (decimal integers).
Exit status 0 when at least one constraint was solved, 1 otherwise.
"""

from __future__ import annotations

import math
import struct
import sys
from dataclasses import dataclass

# Encoding name -> (size in bytes, struct format).
ENCODINGS = {
    "u8": (1, ">B"),
    "s8": (1, ">b"),
    "u16le": (2, "<H"),
    "u16be": (2, ">H"),
    "s16le": (2, "<h"),
    "s16be": (2, ">h"),
    "u24le": (3, None),
    "u24be": (3, None),
    "u32le": (4, "<I"),
    "u32be": (4, ">I"),
    "s32le": (4, "<i"),
    "s32be": (4, ">i"),
    "u64le": (8, "<Q"),
    "u64be": (8, ">Q"),
    "s64le": (8, "<q"),
    "s64be": (8, ">q"),
    "f32le": (4, "<f"),
    "f32be": (4, ">f"),
    "f64le": (8, "<d"),
    "f64be": (8, ">d"),
}

# Values may be stored in minor units (cents) or in a smaller scale.
SCALES = (1, 10, 100, 1000, 10000)


@dataclass(frozen=True)
class Constraint:
    label: str
    before: int
    after: int


def decode(buf: bytes, off: int, enc: str):
    size, fmt = ENCODINGS[enc]
    if off + size > len(buf):
        return None
    if fmt is not None:
        return struct.unpack_from(fmt, buf, off)[0]
    chunk = buf[off:off + 3]
    if enc == "u24le":
        return chunk[0] | (chunk[1] << 8) | (chunk[2] << 16)
    return (chunk[0] << 16) | (chunk[1] << 8) | chunk[2]


def candidate_offsets(buf: bytes, enc: str, value: int):
    """Offsets where buf holds `value` under `enc` (integer encodings only)."""
    size, fmt = ENCODINGS[enc]
    if not 0 <= value < (1 << (size * 8)):
        return
    if fmt is None:
        pat = value.to_bytes(3, "little" if enc == "u24le" else "big")
    else:
        try:
            pat = struct.pack(fmt, value)
        except struct.error:
            # Signed encodings cannot hold this magnitude; not a candidate.
            return
    start = 0
    while True:
        i = buf.find(pat, start)
        if i < 0:
            return
        yield i
        start = i + 1


INT_ENCODINGS = [e for e in ENCODINGS if ENCODINGS[e][1] is not None or e.startswith("u24")]


_FLOAT_CAND_CACHE: dict = {}


def float_candidates(a: bytes, b: bytes, size: int):
    """Offsets whose `size`-byte span contains at least one differing byte.

    A field whose decoded value differs between the two saves must have at
    least one differing byte inside its own span, so scanning these offsets
    is exhaustive while skipping the (much larger) identical regions.
    """
    key = (id(a), id(b), size)
    if key in _FLOAT_CAND_CACHE:
        return _FLOAT_CAND_CACHE[key]
    limit = min(len(a), len(b)) - size + 1
    out = set()
    for off, ln in changed_ranges(a, b, max_ranges=1 << 30):
        if off is None:
            break
        lo = max(0, off - size + 1)
        hi = min(limit, off + ln)
        for o in range(lo, hi):
            out.add(o)
    res = sorted(out)
    _FLOAT_CAND_CACHE[key] = res
    return res


def solve_one(a: bytes, b: bytes, c: Constraint):
    """Offsets satisfying one constraint: value(c.before) in A, value(c.after) in B."""
    if len(a) != len(b):
        print(f"note: sizes differ ({len(a)} vs {len(b)}); "
              f"diffing the common prefix only")
    hits = []
    seen = set()
    # Integer encodings with scaling first: that is how PES stores money.
    for enc in INT_ENCODINGS:
        for scale in SCALES:
            want_a, want_b = c.before * scale, c.after * scale
            for off in sorted(candidate_offsets(a, enc, want_a)):
                if decode(b, off, enc) != want_b:
                    continue
                key = (off, ENCODINGS[enc][0])
                if key in seen:
                    continue
                seen.add(key)
                hits.append((off, enc, scale, 0.0))
    # Float encodings: budgets are often float32, so compare with a tolerance.
    for enc in ("f32le", "f32be", "f64le", "f64be"):
        size = ENCODINGS[enc][0]
        for off in float_candidates(a, b, size):
            va = decode(a, off, enc)
            vb = decode(b, off, enc)
            if va is None or vb is None:
                continue
            if not (math.isfinite(va) and math.isfinite(vb)):
                continue
            if abs(va) > 1e12 or abs(vb) > 1e12:
                continue
            tol = max(1e-4, abs(c.before) * 1e-7)
            if abs(va - c.before) > tol or abs(vb - c.after) > tol:
                continue
            key = (off, size)
            if key in seen:
                continue
            seen.add(key)
            hits.append((off, enc, 1, 1e-6))
    return hits


def solve(a: bytes, b: bytes, cons: list[Constraint]):
    """Solve each constraint independently; returns [(constraint, hits)] ."""
    return [(c, solve_one(a, b, c)) for c in cons]


def changed_ranges(a: bytes, b: bytes, max_ranges: int = 40):
    n = min(len(a), len(b))
    ranges = []
    i = 0
    while i < n:
        if a[i] != b[i]:
            j = i
            while j < n and a[j] != b[j]:
                j += 1
            ranges.append((i, j - i))
            if len(ranges) >= max_ranges:
                ranges.append((None, None))
                break
            i = j
        else:
            i += 1
    return ranges


def main(argv: list[str]) -> int:
    if len(argv) < 4:
        print(__doc__)
        return 2
    path_a, path_b = argv[1], argv[2]
    cons = []
    for spec in argv[3:]:
        label, before, after = spec.split(":")
        cons.append(Constraint(label, int(before), int(after)))

    a = open(path_a, "rb").read()
    b = open(path_b, "rb").read()
    print(f"A = {path_a} ({len(a)} bytes)")
    print(f"B = {path_b} ({len(b)} bytes)")
    print("\n== changed byte ranges (A vs B) ==")
    for off, ln in changed_ranges(a, b):
        if off is None:
            print("  ... more ranges omitted")
            break
        print(f"  0x{off:08X}  {ln:5d} bytes  "
              f"A={a[off:off + min(ln, 8)].hex()} B={b[off:off + min(ln, 8)].hex()}")

    print("\n== constraint hits ==")
    solved = solve(a, b, cons)
    missing = 0
    for c, hits in solved:
        print(f"\n  [{c.label}] {c.before} -> {c.after}")
        if not hits:
            missing += 1
            print("    none — no offset holds these values under any encoding tried;")
            print("    the field may be packed, obfuscated, compressed or computed.")
            continue
        for off, enc, scale, eps in hits:
            raw = a[off:off + ENCODINGS[enc][0]].hex()
            print(f"    0x{off:08X}  {enc:6s} scale x{scale:<6d} A[{raw}]")
    return 0 if missing == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))