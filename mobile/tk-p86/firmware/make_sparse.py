# -*- coding: utf-8 -*-
"""Convert a raw ext4 partition image into an Android sparse image.

`fastboot flash` sparsifies a raw image in memory, which blows up on big
images ("std::bad_alloc"). Handing fastboot an already sparse file avoids
that: it streams the chunks instead of allocating the whole image.

    python make_sparse.py <raw.img> <out.img>

Runs of zero blocks become "don't care" chunks, so the result is never bigger
than the source and usually a bit smaller.
"""
import os
import struct
import sys

BLOCK = 4096
CHUNK_RAW = 0xCAC1
CHUNK_DONT_CARE = 0xCAC3
MAGIC = 0xED26FF3A
MAX_CHUNK = 1 << 20  # 1 MiB of raw data per chunk


def main():
    if len(sys.argv) != 3:
        raise SystemExit('usage: make_sparse.py <raw.img> <out.img>')
    src_path, dst_path = sys.argv[1:]

    size = os.path.getsize(src_path)
    if size % BLOCK:
        raise SystemExit('image size is not a multiple of %d' % BLOCK)
    total_blocks = size // BLOCK

    with open(src_path, 'rb') as src, open(dst_path, 'wb') as out:
        out.write(struct.pack('<IHHHHIIII', MAGIC, 1, 0, 28, 12, BLOCK,
                              total_blocks, 0, 0))
        chunks = 0
        zeros = 0
        raw = bytearray()

        def flush_raw():
            nonlocal raw, chunks
            while raw:
                piece = raw[:MAX_CHUNK]
                del raw[:MAX_CHUNK]
                blocks = len(piece) // BLOCK
                out.write(struct.pack('<HHII', CHUNK_RAW, 0, blocks,
                                      12 + len(piece)))
                out.write(piece)
                chunks += 1

        def flush_zeros():
            nonlocal zeros, chunks
            while zeros:
                n = min(zeros, MAX_CHUNK // BLOCK)
                out.write(struct.pack('<HHII', CHUNK_DONT_CARE, 0, n, 12))
                zeros -= n
                chunks += 1

        while True:
            block = src.read(BLOCK)
            if not block:
                break
            if block.count(0) == len(block):
                flush_raw()
                zeros += 1
            else:
                flush_zeros()
                raw += block
                if len(raw) >= MAX_CHUNK:
                    flush_raw()

        flush_raw()
        flush_zeros()
        out.seek(28)
        out.write(struct.pack('<I', chunks))

    print('%s -> %s: %d blocks, %d chunks, %d bytes (%.1f%% of raw)' % (
        os.path.basename(src_path), os.path.basename(dst_path), total_blocks,
        chunks, os.path.getsize(dst_path),
        100.0 * os.path.getsize(dst_path) / size))


if __name__ == '__main__':
    main()
