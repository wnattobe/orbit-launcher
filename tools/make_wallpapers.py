#!/usr/bin/env python
"""Writes two visually unmistakable 1080x2400 test wallpapers (no third-party libraries).

They are used to prove that ORBIT renders the *system* wallpaper: each picture has a different
dominant colour and a different geometric pattern, so a screenshot can be compared by eye and by
mean colour.
"""
import struct
import sys
import zlib

W, H = 1080, 2400


def png(path, pixel):
    raw = bytearray()
    for y in range(H):
        raw.append(0)  # filter type 0
        for x in range(W):
            raw.extend(pixel(x, y))
    def chunk(tag, data):
        out = struct.pack(">I", len(data)) + tag + data
        return out + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    header = struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0)
    body = zlib.compress(bytes(raw), 6)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", header))
        f.write(chunk(b"IDAT", body))
        f.write(chunk(b"IEND", b""))


def wall_a(x, y):
    """Warm magenta-to-amber gradient with a large white circle in the middle."""
    t = y / H
    r = int(220 - 40 * t)
    g = int(30 + 170 * t)
    b = int(150 - 60 * t)
    dx, dy = x - W // 2, y - H // 2
    if dx * dx + dy * dy < 420 * 420:
        r, g, b = 250, 245, 235
    return bytes((r, g, b))


def wall_b(x, y):
    """Deep green-to-cyan gradient with wide diagonal black stripes."""
    t = y / H
    r = int(6 + 10 * t)
    g = int(150 - 60 * t)
    b = int(90 + 90 * t)
    if ((x + y) // 150) % 4 == 0:
        r, g, b = 10, 20, 25
    return bytes((r, g, b))


def wall_restore(x, y):
    """Smooth cyan-to-teal gradient: an equivalent of the device's original stock wallpaper."""
    t = y / H
    if t < 0.35:
        k = t / 0.35
        r, g, b = int(6 + 4 * k), int(20 + 150 * k), int(45 + 130 * k)
    elif t < 0.55:
        k = (t - 0.35) / 0.20
        r, g, b = int(10 + 10 * k), int(170 + 40 * k), int(175 + 40 * k)
    else:
        k = (t - 0.55) / 0.45
        r, g, b = int(20 - 15 * k), int(210 - 140 * k), int(215 - 155 * k)
    return bytes((r, g, b))


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    png(f"{out}/wall_a.png", wall_a)
    png(f"{out}/wall_b.png", wall_b)
    png(f"{out}/wall_restore.png", wall_restore)
    print("wrote wall_a.png wall_b.png wall_restore.png")


if __name__ == "__main__":
    main()
