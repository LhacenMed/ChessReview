#!/usr/bin/env python3
"""Builds app/src/main/assets/reading.bin: what the reader of other apps' boards knows before it sees one.

    ./scripts/build-reading.py [folder to keep the downloads in] [folder with further sets, as <set>/wk.png ...] [fonts ...]

Every piece set Chess.com has, its events' too, each piece SIDE pixels wide; every board, with
the colour of each of its squares and of its highlight; and the shapes of the digits and letters along a board. The layout is read by
capture/reading/Knowledge.kt, which also takes in what Chess.com adds later. What the file has and Chess.com no longer
offers stays in it: players who chose that still see it. Needs Pillow and numpy for Python, and curl.
"""
import gzip, hashlib, json, re, struct, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/reading.bin"
SERVICE = "https://www.chess.com/rpc/chesscom.themes.v2.ThemesService/ListAllThemeElements"
SIDE = 32  # as in Knowledge.kt
GLYPH = 16
GRAIN = 16
MIDDLE = slice(52, 156)  # of the 208 pixels near the border of a square, by brightness
BEHIND = (48, 46, 43)  # Chess.com's background, which shows through some boards
NOT_CHESS = re.compile(r"^Checkers( -|\s\d)|^Blindfold$|^Green [46]x")  # other games, pieces that are not drawn
PIECES = [c + p for c in ("white", "black") for p in ("King", "Queen", "Rook", "Bishop", "Knight", "Pawn")]


def old(offered):
    """The sets and the boards of the file as it is that are not offered now, as they are in it."""
    if not OUT.exists():
        return [], []
    data, at = OUT.read_bytes(), 0

    def number():
        nonlocal at
        at += 2
        return struct.unpack(">H", data[at - 2:at])[0]

    def text():
        nonlocal at
        length = number()
        at += length
        return data[at - length:at].decode()

    def entries(skip):
        nonlocal at
        kept = []
        for _ in range(number()):
            start = at
            text()
            source = text()
            skip()
            if source not in offered:
                kept.append(data[start:at])
        return kept

    def pieces():
        nonlocal at
        for _ in PIECES:
            at += 1 + 4 * SIDE * data[at]

    def board():
        nonlocal at
        at += 3 * 65 + 3 * 64 * GRAIN * GRAIN

    return entries(pieces), entries(board)


def main():
    work = Path(sys.argv[1] if len(sys.argv) > 1 else tempfile.mkdtemp(prefix="looks-"))
    work.mkdir(parents=True, exist_ok=True)

    def kept(url):
        path = work / hashlib.sha1(url.encode()).hexdigest()
        if not path.exists():
            path.write_bytes(subprocess.run(["curl", "-sSf", "--retry", "3", "-A", "ChessReview-Android", url], check=True, capture_output=True).stdout)
        return path

    listed = work / "themes.json"
    if not listed.exists():
        listed.write_bytes(subprocess.run(["curl", "-sSf", "-A", "ChessReview-Android", "-H", "Content-Type: application/json", "-d",
                                           '{"boardSize":200,"piecesSize":150}', SERVICE], check=True, capture_output=True).stdout)
    all_ = json.loads(listed.read_text())
    sets = [(s["name"], [s["images"][p] for p in PIECES]) for s in all_["pieceSets"] if not NOT_CHESS.search(s["name"])]
    boards = [(b["name"], b["image"] if isinstance(b["image"], str) else b["image"]["url"], b["highlightColor"])
              for b in all_["boardStyles"] if not NOT_CHESS.search(b["name"])]
    with ThreadPoolExecutor(8) as pool:
        list(pool.map(kept, [u for _, urls in sets for u in urls] + [u for _, u, _ in boards]))

    more = sorted(p for p in Path(sys.argv[2]).iterdir() if p.is_dir()) if len(sys.argv) > 2 else []
    withdrawn = old({urls[0] for _, urls in sets} | {url for _, url, _ in boards} | {f"more/{p.name}" for p in more})
    out = bytearray()

    def text(value):
        data = value.encode()
        out.extend(struct.pack(">H", len(data)) + data)

    def soft(plane):
        """Blurred a little, as the reader blurs the screen: so the size a board is shown at tells less."""
        for axis in (0, 1):
            wide = np.pad(plane, [(1, 1) if a == axis else (0, 0) for a in (0, 1)])
            plane = (np.take(wide, range(0, wide.shape[axis] - 2), axis) + 2 * plane + np.take(wide, range(2, wide.shape[axis]), axis)) / 4
        return plane

    def small(image):
        """SIDE wide, as high as that makes it, its colours times its opacity."""
        rgba = np.asarray(image.convert("RGBA"), np.float32)
        rgba[..., :3] *= rgba[..., 3:] / 255
        height = max(1, round(image.height * SIDE / image.width))
        planes = [np.asarray(Image.fromarray(rgba[..., c], "F").resize((SIDE, height), Image.BOX)) for c in range(4)]
        return np.stack([np.clip(np.rint(soft(p)), 0, 255) for p in planes]).astype(np.uint8)  # plane by plane packs better

    sets = [(name, urls[0], [Image.open(kept(u)) for u in urls]) for name, urls in sets]
    sets += [(p.name, f"more/{p.name}", [Image.open(p / f"{c}{k}.png") for c in "wb" for k in "kqrbnp"]) for p in more]
    out.extend(struct.pack(">H", len(sets) + len(withdrawn[0])))
    for name, source, images in sets:
        text(name)
        text(source)
        for image in images:
            planes = small(image)
            out.append(planes.shape[1])
            # An even error of 4 of 255 that nothing here can tell, for half the size.
            out.extend(np.where(planes > 251, 255, (planes.astype(int) + 4) // 8 * 8).clip(0, 255).astype(np.uint8).tobytes())
    out.extend(b"".join(withdrawn[0]) + struct.pack(">H", len(boards) + len(withdrawn[1])))
    border = np.zeros((SIDE, SIDE), bool)
    border[2:-2, 2:-2] = True
    border[4:-4, 4:-4] = False
    for name, url, highlight in boards:
        text(name)
        text(url)
        board = Image.open(kept(url)).convert("RGBA")
        board = Image.alpha_composite(Image.new("RGBA", board.size, BEHIND), board).convert("RGB")
        pixels = np.asarray(board.resize((8 * SIDE, 8 * SIDE), Image.BOX), np.uint8)
        for i in range(64):  # of their borders, as the reader takes them
            square = pixels[i // 8 * SIDE:(i // 8 + 1) * SIDE, i % 8 * SIDE:(i % 8 + 1) * SIDE]
            out.extend(np.rint(np.sort(square[border], 0)[MIDDLE].mean(0)).astype(np.uint8).tobytes())
        out.extend(bytes.fromhex(highlight.lstrip("#")[:6]))
        grain = np.asarray(board.resize((8 * GRAIN, 8 * GRAIN), Image.BOX), int)
        out.extend(((grain + 2) // 4 * 4).clip(0, 255).astype(np.uint8).transpose(2, 0, 1).tobytes())

    out.extend(b"".join(withdrawn[1]))
    fonts = [ROOT / "app/src/main/res/font/montserrat_bold.ttf"] + [Path(p) for p in sys.argv[3:]]
    out.append(len(fonts))
    for font in fonts:
        face = ImageFont.truetype(str(font), 96)
        for glyph in "12345678abcdefgh":
            image = Image.new("L", (200, 200))
            ImageDraw.Draw(image).text((40, 20), glyph, font=face, fill=255)
            image = image.crop(image.getbbox())
            out.append(min(255, round(image.width / image.height * 100)))
            out.extend(np.asarray(image.resize((GLYPH, GLYPH), Image.BOX)).tobytes())
    OUT.write_bytes(bytes(out))
    print(len(sets), "sets,", len(boards), "boards,", *map(len, withdrawn), "withdrawn ones,", len(fonts), "fonts,", len(out), "bytes,", len(gzip.compress(bytes(out), 9)), "packed")


main()
