#!/usr/bin/env python3
"""Read-only decoder for the compressed roster payload of a PES 2017/2018 Android save.

The save's plaintext area ends in a run of independent zlib streams; the inflated
concatenation is the roster database (see docs/SAVE_FORMAT.md). This tool inflates
that payload in memory, locates the player records, and prints a field map in which
every claim is either measured on the payload in front of it or explicitly marked
as unresolved.

It never writes to the save and contains no editing path: no attribute column has
been bound to a named game value, so nothing here may be used to write.

Usage
-----
    python3 audit/roster_decode.py SAVE/data.bin                    # summary + field map
    python3 audit/roster_decode.py SAVE/data.bin --check            # verification suite
    python3 audit/roster_decode.py SAVE/data.bin --list 20          # first 20 records
    python3 audit/roster_decode.py SAVE/data.bin --player MESSI     # matching records
    python3 audit/roster_decode.py SAVE/data.bin --attribute-audit  # why attributes are unbound
    python3 audit/roster_decode.py SAVE/data.bin --json out.json    # machine-readable dump

`--check` exits 1 if any structural claim fails on the supplied save.
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import json
import math
import re
import struct
import zlib
from dataclasses import dataclass, field

# --- measured geometry -------------------------------------------------------
# Record offsets, all relative to a record base. Nothing here is copied from a
# modding guide; every value is reproduced by --check on the supplied saves.

STRIDE = 224          # record stride in the inflated payload
ID_OFF = 0x00         # u32 BE, duplicated at ID_OFF + 4
NAME_OFF = 0x08       # 46 bytes, UTF-8, NUL padded to the field end
NAME_LEN = 46
SHORT_OFF = 0x36      # 19 bytes, UTF-8, NUL padded
SHORT_LEN = 0x13
BLOCK_OFF = 0x49      # 48-byte table of 4-byte entries, `ff ff` terminated
BLOCK_LEN = 0x30
CLUB_OFF = 0x7A       # u16 BE club id (0xFFFF = unassigned)
DATE_OFF = 0x80       # expiry: u16 BE year, u8 month, u8 day
TAIL_OFF = 0xB0       # 48 bytes unique per record, high entropy (unresolved)
TAIL_LEN = 0x30

ZLIB_SIGS = (b"\x78\xda", b"\x78\x9c", b"\x78\x01", b"\x78\x5e")
CHUNK_OUT = 262144


# --- inflation ---------------------------------------------------------------

def _inflate_at(buf: bytes, off: int):
    """Inflate the zlib stream starting exactly at `off`; return (out, consumed)."""
    try:
        d = zlib.decompressobj()
        out = d.decompress(buf[off:])
    except zlib.error:
        return None, 0
    if not d.eof:
        return None, 0
    return out, len(buf) - off - len(d.unused_data)


def _find_stream(buf: bytes, frm: int) -> int:
    """Offset of the earliest zlib stream at or after `frm` that inflates; -1 if none."""
    best = -1
    for sig in ZLIB_SIGS:
        i = buf.find(sig, frm)
        while i >= 0:
            out, _ = _inflate_at(buf, i)
            if out is not None and len(out) >= 1024:
                if best < 0 or i < best:
                    best = i
                break
            i = buf.find(sig, i + 1)
    return best


def inflate_payload(buf: bytes):
    """Return (payload, chunks) where chunks is [(file offset, compressed, inflated)].

    Every stream is followed by a 12-byte trailer, so the walk re-locates the next
    stream instead of assuming the chunks are adjacent.
    """
    off = _find_stream(buf, 0)
    if off < 0:
        raise SystemExit("no zlib stream found: this is not a career save")

    chunks = []
    pieces = []
    while off >= 0:
        out, consumed = _inflate_at(buf, off)
        if out is None:
            break
        chunks.append((off, consumed, len(out)))
        pieces.append(out)
        off = _find_stream(buf, off + consumed)
    return b"".join(pieces), chunks


# --- record location ---------------------------------------------------------

_NAME_RE = re.compile(rb"[A-Z0-9][A-Za-z0-9 .'\-\xc0-\xff]*")


def _name_field(buf: bytes, off: int):
    """Decode a fixed-width NUL-padded name field, or return None."""
    raw = buf[off:off + NAME_LEN]
    if len(raw) < NAME_LEN:
        return None
    text, _, pad = raw.partition(b"\x00")
    if any(pad):                       # padding must be all NUL
        return None
    if not 3 <= len(text) < NAME_LEN:  # empty or unterminated field
        return None
    if not _NAME_RE.fullmatch(text):
        return None
    try:
        return text.decode("utf-8")
    except UnicodeDecodeError:
        return None


def _short_field(buf: bytes, off: int) -> bytes:
    return buf[off:off + SHORT_LEN].split(b"\x00")[0]


def find_record_bases(buf: bytes):
    """Bases of every record whose duplicated id and name field check out.

    The locator is structural — a 4-byte value repeated at +0x00/+0x04 followed by
    a NUL-padded name — so it does not depend on an assumed stride and also finds
    records outside the main array.
    """
    bases = []
    for off in range(0, len(buf) - STRIDE, 4):
        if buf[off:off + 4] != buf[off + 4:off + 8]:
            continue
        if _name_field(buf, off + NAME_OFF) is None:
            continue
        if not _short_field(buf, off + SHORT_OFF):
            continue
        bases.append(off)
    return bases


def entry_count(block: bytes) -> int:
    """Number of 4-byte entries before the `ff ff` sentinel in the 48-byte block."""
    n = 0
    for i in range(0, len(block) - 3, 4):
        if block[i:i + 2] == b"\xff\xff":
            break
        n += 1
    return n


@dataclass
class Record:
    base: int
    id: int
    name: str
    short: str
    club: int
    expiry: str          # "" when the slot has no contract date
    block: bytes
    tail: bytes
    raw: bytes = field(repr=False)

    def to_json(self) -> dict:
        return {
            "base": self.base,
            "id": self.id,
            "name": self.name,
            "short": self.short,
            "club": self.club,
            "expiry": self.expiry,
            "block": self.block.hex(),
            "tail": self.tail.hex(),
        }


def decode_records(buf: bytes):
    out = []
    for base in find_record_bases(buf):
        raw = buf[base:base + STRIDE]
        y, m, d = struct.unpack_from(">HBB", buf, base + DATE_OFF)
        out.append(Record(
            base=base,
            id=struct.unpack_from(">I", buf, base + ID_OFF)[0],
            name=_name_field(buf, base + NAME_OFF) or "",
            short=_short_field(buf, base + SHORT_OFF).decode("utf-8", "replace"),
            club=struct.unpack_from(">H", buf, base + CLUB_OFF)[0],
            # 0xFFFF in the year means the slot is unset (no contract recorded).
            expiry="" if y == 0xFFFF else f"{y:04d}-{m:02d}-{d:02d}",
            block=raw[BLOCK_OFF:BLOCK_OFF + BLOCK_LEN],
            tail=raw[TAIL_OFF:TAIL_OFF + TAIL_LEN],
            raw=raw,
        ))
    return out


# --- verification ------------------------------------------------------------

def verify(records: list[Record], chunks: list):
    """Return [(claim, ok, detail)] for every structural claim this tool relies on.

    Only claims that can actually fail are listed; the id repeat and the name field
    are premises of the locator, so they are asserted by finding a record at all.
    """
    checks = []

    def add(claim, ok, detail=""):
        checks.append((claim, bool(ok), detail))

    full = [c for c in chunks if c[2] == CHUNK_OUT]
    add("the payload is a run of 256 KiB zlib streams plus one short final stream",
        len(full) == len(chunks) - 1 and chunks[-1][2] < CHUNK_OUT,
        f"{len(chunks)} streams, {sum(c[2] for c in chunks)} bytes, "
        f"final {chunks[-1][2] if chunks else 0}")

    residues = {r.base % STRIDE for r in records}
    add("every record base shares one 224-byte grid",
        len(residues) == 1, f"residue(s) {sorted(residues)}")

    dup = [i for i, c in collections.Counter(r.id for r in records).items() if c > 1]
    add("record ids are unique", not dup, f"{len(dup)} duplicated ids")

    shorts = sum(1 for r in records if r.short in r.name)
    add("short name at +0x36 is a substring of the name",
        shorts >= len(records) * 0.9, f"{shorts}/{len(records)}")

    bad_date = []
    for r in records:
        if not r.expiry:
            continue
        y, m, d = map(int, r.expiry.split("-"))
        if not (2016 <= y <= 2030 and m in (1, 8) and d == 31):
            bad_date.append(r.expiry)
    add("expiry at +0x80 is a real date for every slot that has one "
        "(year 2016-2030, month 1 or 8, day 31)",
        not bad_date,
        f"{sum(1 for r in records if r.expiry)} dated, {len(bad_date)} violations")

    unset = [r for r in records if not r.expiry]
    add("a blank expiry means the slot has no club (club 0xFFFF)",
        all(r.club == 0xFFFF for r in unset), f"{len(unset)} unset slots")

    clubs = {r.club for r in records}
    add("club id at +0x7A is 100..0xFFFF",
        all(100 <= c <= 0xFFFF for c in clubs), f"{len(clubs)} distinct clubs")

    counts = collections.Counter(entry_count(r.block) for r in records)
    add("block at +0x49 holds at most 12 four-byte entries",
        max(counts) <= 12, f"entry counts {sorted(counts)}")

    tails = len({r.tail for r in records})
    add("tail at +0xB0 is not a shared table (distinct per record)",
        tails == len(records), f"{tails} distinct / {len(records)}")

    return checks


def attribute_audit(records: list[Record]):
    """Measure the candidates for 'the attribute bytes' and state the verdict."""
    contiguous = {r.base for r in records}
    sample = [r for r in records if r.base + STRIDE in contiguous] or records

    blocks = collections.Counter(r.block for r in records)
    lines = [f"block at +0x49: {len(blocks)} distinct 48-byte values across "
             f"{len(records)} records (most common covers "
             f"{blocks.most_common(1)[0][1]} records)",
             "  -> an enumerated, widely shared field, not per-player data"]

    byte_cols = sum(
        1 for off in range(STRIDE)
        if (lambda v: len(v) >= 40 and 1 <= min(v) and max(v) <= 99)(
            {r.raw[off] for r in sample})
    )
    lines.append(f"byte columns with >=40 distinct values, all within 1..99: {byte_cols}")

    wide_cols = sum(
        1 for off in range(0, STRIDE - 1, 2)
        if (lambda v: len(v) >= 40 and 1 <= min(v) and max(v) <= 99)(
            {struct.unpack_from(">H", r.raw, off)[0] for r in sample})
    )
    lines.append(f"16-bit BE columns with >=40 distinct values, all within 1..99: {wide_cols}")

    def entropy(chunks):
        cnt = collections.Counter()
        for c in chunks:
            cnt.update(c)
        tot = sum(cnt.values()) or 1
        return -sum(v / tot * math.log2(v / tot) for v in cnt.values())

    lines.append(f"entropy per byte: name {entropy(r.name.encode() for r in sample):.2f} b, "
                 f"block {entropy(r.block for r in sample):.2f} b, "
                 f"tail {entropy(r.tail for r in sample):.2f} b")

    by_club = collections.defaultdict(set)
    for r in records:
        by_club[r.club].add(r.block)
    shared = sum(1 for v in by_club.values() if len(v) == 1)
    lines.append(f"clubs whose players all share one block value: {shared} of {len(by_club)}")

    verdict = ("UNBOUND - no byte or 16-bit column in the 224-byte record behaves like a "
               "per-player 1..99 attribute, and the only per-player bytes are the "
               "high-entropy 48-byte tail, which has no known-plaintext anchor.")
    return lines, verdict


# --- reporting ---------------------------------------------------------------

def _row(r: Record) -> str:
    return (f"  0x{r.base:06X}  id {r.id:5d}  club {r.club:5d}  "
            f"expires {r.expiry or '-':<10}  {r.name} / {r.short}")


def print_map(records: list[Record]):
    print("\nRecord layout (offsets relative to a record base)")
    print("  +0x00  u32 BE  record id, repeated at +0x04        CONFIRMED")
    print("  +0x08  46 B    name, UTF-8, NUL padded             CONFIRMED")
    print("  +0x36  19 B    short name, UTF-8, NUL padded       CONFIRMED")
    print("  +0x49  48 B    12 x 4-byte entries, ff ff ends it  PRESENT, MEANING UNRESOLVED")
    print("  +0x7A  u16 BE  club id (0xFFFF = none)             CONFIRMED as a grouping id")
    print("  +0x80  date    u16 BE year, u8 month, u8 day       CONFIRMED (expiry)")
    print("  +0xB0  48 B    per-record high-entropy block       PRESENT, UNDECODED")
    print("  attribute columns (shooting, passing, ...)         NOT BOUND")
    print(f"\n{len(records)} records, first base 0x{records[0].base:X}, "
          f"last base 0x{records[-1].base:X}")
    print(f"{sum(1 for r in records if not r.expiry)} carry no expiry (unset slot)")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("save", help="path to a career data.bin (read only)")
    ap.add_argument("--check", action="store_true", help="run the verification suite")
    ap.add_argument("--list", type=int, metavar="N", help="print the first N records")
    ap.add_argument("--player", metavar="TEXT", help="print records whose name matches")
    ap.add_argument("--attribute-audit", action="store_true",
                    help="show the evidence for the attribute verdict")
    ap.add_argument("--json", metavar="PATH", help="write the decoded records as JSON")
    args = ap.parse_args(argv)

    buf = open(args.save, "rb").read()
    payload, chunks = inflate_payload(buf)
    print(f"save    {args.save} ({len(buf)} bytes)")
    print(f"sha256  {hashlib.sha256(buf).hexdigest()}")
    print(f"chunks  {len(chunks)} zlib streams -> {len(payload)} bytes")

    records = decode_records(payload)
    if not records:
        print("no records located")
        return 1
    print_map(records)

    failed = 0
    if args.check:
        print("\nVerification")
        for claim, ok, detail in verify(records, chunks):
            print(f"  [{'PASS' if ok else 'FAIL'}] {claim}"
                  + (f"  ({detail})" if detail else ""))
            failed += not ok

    if args.attribute_audit:
        lines, verdict = attribute_audit(records)
        print("\nAttribute candidate audit")
        for line in lines:
            print("  " + line)
        print(f"\n  verdict: {verdict}")

    if args.player:
        q = args.player.upper()
        hits = [r for r in records if q in r.name.upper() or q in r.short.upper()]
        print(f"\nMatches for {args.player!r}: {len(hits)}")
        for r in hits[:40]:
            print(_row(r))

    if args.list:
        print(f"\nFirst {args.list} records")
        for r in records[:args.list]:
            print(_row(r))

    if args.json:
        with open(args.json, "w", encoding="utf-8") as fh:
            json.dump({
                "save": args.save,
                "save_sha256": hashlib.sha256(buf).hexdigest(),
                "payload_bytes": len(payload),
                "payload_sha256": hashlib.sha256(payload).hexdigest(),
                "chunks": [{"offset": o, "compressed": c, "inflated": n}
                           for o, c, n in chunks],
                "records": [r.to_json() for r in records],
            }, fh, indent=1)
        print(f"\nwrote {args.json}")

    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
