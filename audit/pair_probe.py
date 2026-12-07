#!/usr/bin/env python3
"""Context-anchored field binding for PES career saves.

`bind_pairs.py` requires the two saves to keep a field at the SAME byte offset.
Real career saves grow between sessions (a curve gains a sample, a table gains a
row), so everything after the insertion point shifts and same-offset matching
silently misses the field.

This tool anchors a candidate by the bytes *before* it instead:

    the 32 bytes preceding the value in save A must appear verbatim in save B,
    and the byte/u32 that follows that anchor in B must hold the new value.

That survives insertions and deletions, and the long anchor keeps coincidences
out. High-entropy (compressed/encrypted) 4 KiB blocks are skipped unless asked,
because a match inside them is meaningless by construction.

Usage:
    python3 audit/pair_probe.py A/data.bin B/data.bin swerve:84:85 focus:0:3
    python3 audit/pair_probe.py A/data.bin B/data.bin --money transfer:32550980:31113430

Fields are declared as label:before:after. With --money the tool also tries
scale factors in both directions (stored in cents, thousands, or as f32).
"""

from __future__ import annotations

import math
import struct
import sys

SEARCH_CTX = 32          # bytes of leading context used as the anchor
ENTROPY_BLOCK = 4096
ENTROPY_MAX = 7.6


def load(path: str) -> bytes:
    with open(path, "rb") as fh:
        return fh.read()


def plain_mask(buf: bytes) -> bytearray:
    """1 for each byte that lives in a low-entropy (plaintext) block."""
    mask = bytearray(len(buf))
    for start in range(0, len(buf), ENTROPY_BLOCK):
        chunk = buf[start:start + ENTROPY_BLOCK]
        counts = [0] * 256
        for c in chunk:
            counts[c] += 1
        n = len(chunk)
        h = -sum((c / n) * math.log2(c / n) for c in counts if c)
        fill = 1 if h <= ENTROPY_MAX else 0
        mask[start:start + n] = bytes([fill]) * n
    return mask


def anchor_is_specific(anchor: bytes, min_nonzero: int = 8, min_distinct: int = 4) -> bool:
    """Reject anchors built from padding: zero runs match all over the save."""
    return (sum(1 for c in anchor if c) >= min_nonzero
            and len(set(anchor)) >= min_distinct)


def contexts(a: bytes, need: int, mask: bytearray | None, ctx: int,
             require_specific: bool = True):
    """Yield (value_offset, anchor_bytes) for each byte equal to `need`."""
    i = a.find(bytes([need]))
    while i >= 0:
        if i >= ctx and (mask is None or mask[i]):
            anchor = a[i - ctx:i]
            if not require_specific or anchor_is_specific(anchor):
                yield i, anchor
        i = a.find(bytes([need]), i + 1)


def context_hits(a: bytes, b: bytes, need_a: int, need_b: int,
                 mask_a, mask_b, ctx: int = SEARCH_CTX):
    """Direct same-offset hits, plus hits found by re-anchoring after a shift."""
    direct, shifted = [], []
    seen = set()
    for off, anchor in contexts(a, need_a, mask_a, ctx):
        if off < len(b) and b[off] == need_b and (mask_b is None or mask_b[off]):
            direct.append(off)
            seen.add(off)
        # Follow the record if everything after it moved.
        pos = b.find(anchor)
        while pos >= 0:
            cand = pos + ctx
            if (cand < len(b) and b[cand] == need_b
                    and (mask_b is None or mask_b[cand]) and cand not in seen):
                shifted.append((off, cand))
                seen.add(cand)
            pos = b.find(anchor, pos + 1)
    return direct, shifted


NUM_ENCODINGS = (
    ("u32le", 4, "<I"),
    ("u32be", 4, ">I"),
    ("u24le", 3, None),
    ("u16le", 2, "<H"),
    ("u16be", 2, ">H"),
    ("f32le", 4, "<f"),
    ("f32be", 4, ">f"),
    ("f64le", 8, "<d"),
    ("f64be", 8, ">d"),
)

# Stored value = displayed / divisor. PES money shows up in cents or thousands.
DIVISORS = (1, 10, 100, 1000, 10000)


def decode(buf: bytes, off: int, size: int, fmt: str | None):
    if off + size > len(buf):
        return None
    if fmt is None:
        return int.from_bytes(buf[off:off + size], "little")
    return struct.unpack_from(fmt, buf, off)[0]


def integer_offsets(a: bytes, enc: str, size: int, fmt: str | None, value: int):
    """Every offset holding `value` under the given integer encoding."""
    if value < 0 or value >= (1 << (size * 8)):
        return
    try:
        pat = (struct.pack(fmt, value) if fmt is not None
               else value.to_bytes(size, "little"))
    except struct.error:
        return
    for off in find_all(a, pat):
        yield off


def float_offsets(a: bytes, enc: str, want: float):
    """Offsets of an f32/f64 equal to `want` within float tolerance."""
    import array
    code, itemsize = ("f", 4) if enc.startswith("f32") else ("d", 8)
    buf = bytearray(a[:len(a) - len(a) % itemsize])
    if enc.endswith("be"):
        arr = array.array(code)
        arr.frombytes(bytes(buf))
        arr.byteswap()
    else:
        arr = array.array(code)
        arr.frombytes(bytes(buf))
    tol = max(1e-4, abs(want) * 1e-7)
    for idx, val in enumerate(arr):
        if math.isfinite(val) and abs(val - want) <= tol:
            yield idx * itemsize


def money_hits(a: bytes, b: bytes, before: int, after: int, mask_a, mask_b,
               ctx: int = 16):
    out = []
    for enc, size, fmt in NUM_ENCODINGS:
        if enc.startswith("f"):
            pairs = [(div, before / div, after / div) for div in DIVISORS
                     if before / div > 0]
        else:
            pairs = []
            for div in DIVISORS:
                qa, qb = before // div, after // div
                if qa > 0 and qb > 0:
                    pairs.append((div, qa, qb))
        for div, want_a, want_b in pairs:
            offsets = (float_offsets(a, enc, float(want_a)) if enc.startswith("f")
                       else integer_offsets(a, enc, size, fmt, want_a))
            for off in offsets:
                if mask_a is not None and not mask_a[off]:
                    continue
                anchor = a[max(0, off - ctx):off]
                if not anchor_is_specific(anchor):
                    continue
                for cand in find_all(b, anchor):
                    pos = cand + ctx
                    vb = decode(b, pos, size, fmt)
                    if vb is None:
                        continue
                    if enc.startswith("f"):
                        if abs(vb - want_b) <= max(1e-4, abs(want_b) * 1e-7):
                            out.append((enc, div, off, want_a, pos, vb))
                    elif vb == want_b:
                        out.append((enc, div, off, want_a, pos, vb))
    return out


def find_all(buf: bytes, pat: bytes, cap: int = 256):
    if not pat:
        return
    i = buf.find(pat)
    n = 0
    while i >= 0 and n < cap:
        yield i
        n += 1
        i = buf.find(pat, i + 1)


def main(argv: list[str]) -> int:
    if len(argv) < 4:
        print(__doc__)
        return 2
    money = "--money" in argv
    args = [x for x in argv[1:] if not x.startswith("--")]
    path_a, path_b, specs = args[0], args[1], args[2:]
    a, b = load(path_a), load(path_b)
    print(f"A = {path_a} ({len(a)} bytes)\nB = {path_b} ({len(b)} bytes)")
    mask_a = plain_mask(a)
    mask_b = plain_mask(b)

    for spec in specs:
        label, before, after = spec.split(":")
        before, after = int(before), int(after)
        print(f"\n== {label}: {before} -> {after}")
        if money:
            hits = money_hits(a, b, before, after, mask_a, mask_b)
            if not hits:
                print("   no plaintext numeric match under any encoding/scale")
            for enc, div, oa, va, ob, vb in hits[:20]:
                print(f"   {enc} /{div}: A 0x{oa:08X} {va} | B 0x{ob:08X} {vb}")
            if len(hits) > 20:
                print(f"   ... {len(hits) - 20} more")
            continue
        direct, shifted = context_hits(a, b, before, after, mask_a, mask_b)
        print(f"   same-offset hits in plaintext: {len(direct)} {[hex(x) for x in direct[:12]]}")
        print(f"   shifted (anchor-followed) hits: {len(shifted)} "
              f"{[(hex(x), hex(y)) for x, y in shifted[:12]]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
