#!/usr/bin/env python3
"""Walk the chunked zlib stream at the end of a PES career save.

The save is a plaintext header/record area followed by a run of independent
zlib streams, each inflating to a fixed 262144 bytes. This tool finds the first
stream, inflates it, steps exactly as far as it consumed (including the adler32
trailer) and repeats until the file ends, writing the concatenated payload.

Usage:
    python3 audit/decompress_chunks.py in/data.bin out.bin
Prints one line per chunk: file offset, compressed size, inflated size.
"""

from __future__ import annotations

import sys
import zlib

SIGS = (b"\x78\xda", b"\x78\x9c", b"\x78\x01", b"\x78\x5e")


def first_stream(buf: bytes, from_off: int = 0):
    best = -1
    for sig in SIGS:
        i = buf.find(sig, from_off)
        while i >= 0:
            try:
                d = zlib.decompressobj()
                out = d.decompress(buf[i:])
                if d.eof and len(out) >= 1024:
                    if best < 0 or i < best:
                        best = i
                    break
            except zlib.error:
                pass
            i = buf.find(sig, i + 1)
    return best


def walk(buf: bytes, start: int):
    chunks = []
    off = start
    while off < len(buf):
        sig_off = first_stream(buf, off) if not buf.startswith(SIGS, off) else off
        if sig_off < 0:
            break
        try:
            d = zlib.decompressobj()
            out = d.decompress(buf[sig_off:])
        except zlib.error:
            break
        if not d.eof:
            break
        consumed = len(buf) - sig_off - len(d.unused_data)
        chunks.append((sig_off, consumed, out))
        off = sig_off + consumed
    return chunks


def main(argv: list[str]) -> int:
    if len(argv) < 3:
        print(__doc__)
        return 2
    src, dst = argv[1], argv[2]
    buf = open(src, "rb").read()
    start = first_stream(buf)
    if start < 0:
        print("no zlib stream found")
        return 1
    chunks = walk(buf, start)
    payload = b"".join(c[2] for c in chunks)
    with open(dst, "wb") as fh:
        fh.write(payload)
    print(f"{src}: {len(buf)} bytes, stream starts 0x{start:X}, {len(chunks)} chunks, "
          f"inflated {len(payload)} bytes -> {dst}")
    for off, consumed, out in chunks[:4]:
        print(f"  0x{off:08X}  compressed {consumed:7d}  inflated {len(out)}")
    if len(chunks) > 4:
        print(f"  ... {len(chunks) - 4} more chunks")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
