#!/usr/bin/env python3
"""Byte-level audit of the PES 2017 / 2018 native-port backups.

Read-only: prints structure, counts and cross-save diffs. Nothing is written to the
fixtures. Run from the repository root:

    python3 tools/audit_fixtures.py
"""
import json
import os
import struct
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "fixtures", "raw")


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
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        text = raw.decode("latin-1")
    return text


def plausible(text):
    if not (2 <= len(text) <= 45):
        return False
    return any(c.isalpha() for c in text) and all(32 <= ord(c) != 127 for c in text)


SIG = bytes([0x32] * 4 + [0x02, 0x02])
PLAYER_STRIDE = 632
TEAM_STRIDE = 0x520


def header(b):
    return {
        "size": len(b),
        "type": u32le(b, 0),
        "header_tag": u32be(b, 4),
        "declared": u32be(b, 8),
        "size_tag": u32be(b, 12),
        "version": u32le(b, 0x20),
        "integrity": b[0x30:0x50].hex(),
    }


def teams(b):
    out = []
    for i in range(4000):
        off = 0x50 + i * TEAM_STRIDE
        if off + TEAM_STRIDE > len(b):
            break
        nm = name_at(b, off + 4, 46)
        if not plausible(nm):
            break
        short = name_at(b, off + 0x4A, 6)
        out.append((i, off, u32be(b, off), nm, short))
    return out


def find_players(b, start):
    best = None
    off = start
    last = len(b) - PLAYER_STRIDE
    while off <= last:
        if b[off:off + 6] != SIG:
            off += 1
            continue
        cnt = 1
        while off + cnt * PLAYER_STRIDE <= last and b[off + cnt * PLAYER_STRIDE:off + cnt * PLAYER_STRIDE + 6] == SIG:
            cnt += 1
        if cnt >= 8 and (best is None or cnt > best[1]):
            best = (off, cnt)
        # Advance one byte: jumping a whole run can skip over the real table start when a
        # false signature match appears earlier in the payload.
        off += 1
    return best


def load(path):
    with open(path, "rb") as fh:
        return fh.read()


def main():
    files = {}
    for game, base in (("2017", "p17"), ("2018", "p18")):
        for pkg in ("ML00000000", "BL00000000", "SYSTEM00000000"):
            p = os.path.join(RAW, base, "saves", pkg, "data.bin")
            if os.path.exists(p):
                files[f"{game}/{pkg}"] = load(p)

    report = {}
    for key, b in files.items():
        h = header(b)
        t = teams(b)
        pl = find_players(b, 0x50 + len(t) * TEAM_STRIDE) if t else None
        report[key] = {"header": h, "teams": len(t), "team_end": 0x50 + len(t) * TEAM_STRIDE,
                       "players": pl}
        print(f"--- {key}")
        print(f"    size={h['size']} type={h['type']} declared=0x{h['declared']:X} "
              f"version={h['version']} tag0x04=0x{h['header_tag']:X} tag0x0C={h['size_tag']}")
        print(f"    teams={len(t)} first={t[0][3]!r}/{t[0][4]!r} last={t[-1][3]!r}")
        print(f"    team table ends 0x{0x50 + len(t)*TEAM_STRIDE:X}")
        if pl:
            base, cnt = pl
            named = sum(1 for i in range(cnt)
                        if name_at(b, base + i * PLAYER_STRIDE + 0x14, 46))
            print(f"    player table 0x{base:X} records={cnt} named={named} "
                  f"end=0x{base + cnt*PLAYER_STRIDE:X}")
            for i in (0, 1, 2, cnt - 3, cnt - 2, cnt - 1):
                o = base + i * PLAYER_STRIDE
                print(f"      [{i}] id=0x{u32be(b,o):08X} name={name_at(b,o+0x14,46)!r}")
        else:
            print("    no player table")
        inf = os.path.join(os.path.dirname(os.path.join(RAW, "p17" if key.startswith("2017") else "p18",
                                                       "saves", key.split("/")[1], "data.bin")), "data.inf")
        if os.path.exists(inf):
            print(f"    data.inf: {open(inf,'rb').read().strip()[:200]!r}")

    # Cross-save comparison inside one game: ML vs BL.
    for game, base in (("2017", "p17"), ("2018", "p18")):
        a = files.get(f"{game}/ML00000000")
        c = files.get(f"{game}/BL00000000")
        if not a or not c:
            continue
        n = min(len(a), len(c))
        prefix = 0
        while prefix < n and a[prefix] == c[prefix]:
            prefix += 1
        suffix = 0
        while suffix < n - prefix and a[n - 1 - suffix] == c[n - 1 - suffix]:
            suffix += 1
        print(f"=== {game} ML vs BL: sizes {len(a)} / {len(c)}; common prefix 0x{prefix:X}; "
              f"common suffix {suffix}")
        if prefix < min(len(a), len(c)):
            print(f"    first differing window @0x{prefix:X}:")
            print("      ML:", a[prefix:prefix + 64].hex(" "))
            print("      BL:", c[prefix:prefix + 64].hex(" "))


if __name__ == "__main__":
    main()
