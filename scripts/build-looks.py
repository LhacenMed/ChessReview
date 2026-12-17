#!/usr/bin/env python3
"""Builds app/src/main/assets/looks: every board, piece set, background and sound set the app offers.

    ./scripts/build-looks.py [folder to keep the downloads in]

Takes the originals from Chess.com and writes each once, as small as it goes without a visible loss:
  - a board that is only two colours is kept as these, any other as a WebP;
  - a piece set is one WebP, six pieces by two colours in the order KQRBNP, without loss where that is smaller;
  - sounds are Opus, without the silence before them; a sound that sets share is there once.
catalogue.json has their names in the order the app lists them, and which go together as a theme on Chess.com.
Needs ffmpeg, and Pillow and numpy for Python.
"""
import hashlib, io, json, re, shutil, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/looks"
SERVICE = "https://www.chess.com/rpc/chesscom.themes.v2.ThemesService/ListAllThemeElements"

# What the app offers, in its order: names as Chess.com has them.
BOARDS = {
    "Standard": ["Green", "Wood", "Brown", "Icy Sea", "Purple", "Blue", "Pink"],
    "Legacy": ["Glass", "Newspaper", "Walnut", "Sky", "Lolz", "Stone", "Bases", "8-Bit", "Marble", "Translucent", "Metal", "Tournament", "Dash",
               "Burled Wood", "Dark Blue", "Bubblegum", "Checkers", "Graffiti", "Light", "Neon", "Orange", "Overlay", "Parchment", "Red", "Sand", "Tan",
               "Event - Esports World Cup 2026", "Event - Naroditsky Memorial", "Chess The Musical", "Sky and Sea"],
}
PIECES = {
    "Standard": ["Neo", "Neo Angle", "Wood", "Glass", "Classic", "Neo-Wood"],
    "Legacy": ["Game Room", "Gothic", "Metal", "Bases", "Icy Sea", "Club", "Ocean", "Newspaper", "Blindfold", "Space", "Cases", "Condal",
               "3D - ChessKid", "8-Bit", "Marble", "Book", "Alpha", "Bubblegum", "Dash", "Graffiti", "Light", "Lolz", "Luca", "Maya", "Modern",
               "Nature", "Neon", "Sky", "Tigers", "Tournament", "Vintage", "3D - Wood", "3D - Staunton", "3D - Plastic"],
}
BACKGROUNDS = {
    "": ["Standard", "Game Room", "Classic", "Light", "Wood", "Glass", "Tournament", "Staunton", "Newspaper", "Tigers", "Nature", "Sky", "Cosmos",
         "Ocean", "Metal", "Gothic", "Marble", "Graffiti", "Bubblegum", "Lolz", "8-Bit", "Bases", "Blues", "Dash", "Icy Sea", "Walnut",
         "Bots - Martin's Family", "Chess The Musical"],
}
SOUNDS = {
    "Standard": ["Default"],
    "Legacy": ["Nature", "Metal", "Marble", "Space", "Beat", "Lolz", "Newspaper", "Pebbles", "Chess The Musical",
               "RuneScape - Vannaka & Wise Old Man", "RuneScape - Sliske", "RuneScape - Bentnoze and Wartface", "RuneScape - Bob the Cat"],
}
# Themes of Chess.com's that are tests, or say nothing about what they are made of.
NOT_THEMES = {"Dr. Hikaru", "Dr. Hikaru Disrespect", "Stone Capture (test)", "Event - Collegiate Chess League Spring", "Visualization 1",
              "Visualization 2", "Visualization 3", "Visualization 4", "Sam's Theme", "Event - President Cup 2024", "Bots - Chess Pieces", "Events - BCC 2024"}
RENAMED = {"Bluesky": "Sky", "Hikaru Sea": "Sky and Sea", "Events - Naroditsky Memorial": "Event - Naroditsky Memorial", "Blindfold Pieces": "Blindfold"}

SOUND_FILES = ["move-self", "capture", "move-check", "castle", "promote", "game-end", "puzzle-correct", "puzzle-wrong", "game-start"]  # as Sound has them
PIECE_FILES = [color + piece for color in ("white", "black") for piece in ("King", "Queen", "Rook", "Bishop", "Knight", "Pawn")]


def slug(name):  # as in look/Catalogue.kt
    return re.sub("[^a-z0-9]+", "_", name.lower()).strip("_")


def curl(url, *more):
    return subprocess.run(["curl", "-sSf", "--retry", "3", "-A", "ChessReview-Android", *more, url], check=True, capture_output=True).stdout


def webp(image, **how):
    out = io.BytesIO()
    image.save(out, "WEBP", method=6, **how)
    return out.getvalue()


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def main():
    work = Path(sys.argv[1] if len(sys.argv) > 1 else tempfile.mkdtemp(prefix="looks-"))
    work.mkdir(parents=True, exist_ok=True)

    def kept(url):
        path = work / hashlib.sha1(url.encode()).hexdigest()
        if not path.exists():
            path.write_bytes(curl(url))
        return path

    listed = work / "themes.json"
    if not listed.exists():
        listed.write_bytes(curl(SERVICE, "-H", "Content-Type: application/json", "-d", '{"boardSize":200,"piecesSize":150}'))
    all_ = json.loads(listed.read_text())

    def named(kind, names):
        there = {item["name"]: item for item in all_[kind]}
        return [(name, there[name]) for name in names]

    def picture(item):
        return item["image"] if isinstance(item["image"], str) else item["image"]["url"]

    urls = [picture(item) for group in BOARDS.values() for _, item in named("boardStyles", group)]
    urls += [picture(item) for group in BACKGROUNDS.values() for _, item in named("backgrounds", group) if "image" in item]
    urls += [item["images"][file] for group in PIECES.values() for _, item in named("pieceSets", group) for file in PIECE_FILES]
    urls += [item["soundFiles"]["mp3"][file] for group in SOUNDS.values() for _, item in named("soundSets", group) for file in SOUND_FILES]
    with ThreadPoolExecutor(8) as pool:
        list(pool.map(kept, sorted(set(urls))))

    for old in ("boards", "pieces", "backgrounds", "sounds"):
        for path in (OUT / old).glob("*"):
            if path.name != "brilliant.ogg":  # not in the list: from a game review on Chess.com
                shutil.rmtree(path) if path.is_dir() else path.unlink()

    def board(name, item):
        image = Image.open(kept(picture(item))).convert("RGB")
        pixels = np.asarray(image, int)
        side = pixels.shape[0] // 8
        colors = [pixels[side // 2, side // 2 + i * side] for i in (0, 1)]
        dark = np.add.outer(np.arange(side * 8) // side, np.arange(side * 8) // side) % 2
        off = np.abs(pixels[:side * 8, :side * 8] - np.where(dark[..., None], colors[1], colors[0])).max(-1) > 12
        entry = {"name": name}
        if off.mean() < 0.001:
            entry |= {"light": "#%02x%02x%02x" % tuple(colors[0]), "dark": "#%02x%02x%02x" % tuple(colors[1])}
        else:  # the colours of its coordinates: each stands on the other's squares
            entry |= {"light": item["coordinateColorLight"].lower(), "dark": item["coordinateColorDark"].lower(), "picture": True}
            write(OUT / f"boards/{slug(name)}.webp", webp(image.resize((1200, 1200), Image.LANCZOS), quality=72))
        return entry | {"highlight": item["highlightColor"].lower()}

    def pieces(name, item):
        images = [Image.open(kept(item["images"][file])).convert("RGBA") for file in PIECE_FILES]
        width, height = max(i.width for i in images), max(i.height for i in images)
        sheet = Image.new("RGBA", (width * 6, height * 2))
        for i, image in enumerate(images):  # they stand on the same line
            sheet.paste(image, (i % 6 * width, i // 6 * height + height - image.height))
        write(OUT / f"pieces/{slug(name)}.webp", min(webp(sheet, quality=90), webp(sheet, lossless=True, quality=100), key=len))
        return {"name": name}

    def background(name, item):
        if "image" in item:
            image = Image.open(kept(picture(item))).convert("RGB")
            scale = min(1, 1600 / min(image.size))
            write(OUT / f"backgrounds/{slug(name)}.webp", webp(image.resize([round(x * scale) for x in image.size], Image.LANCZOS), quality=60))
        return {"name": name}

    written = {}

    def sounds(name, item):
        files = []
        for file in SOUND_FILES:
            source = kept(item["soundFiles"]["mp3"][file])
            digest = hashlib.sha1(source.read_bytes()).hexdigest()
            if digest not in written:
                written[digest] = f"{slug(name)}/{file}"
                path = OUT / f"sounds/{written[digest]}.ogg"
                path.parent.mkdir(parents=True, exist_ok=True)
                subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", source, "-af",
                                "silenceremove=start_periods=1:start_threshold=-48dB:start_silence=0.001:detection=peak,aresample=48000",
                                "-map_metadata", "-1", "-c:a", "libopus", "-b:a", "48k", path], check=True)
            files.append(written[digest])
        return {"name": name, "files": files}

    def built(kind, groups, build):
        return [{"title": title, "items": [build(name, item) for name, item in named(kind, names)]} for title, names in groups.items()]

    catalogue = {
        "boards": built("boardStyles", BOARDS, board),
        "pieces": built("pieceSets", PIECES, pieces),
        "backgrounds": built("backgrounds", BACKGROUNDS, background),
        "sounds": built("soundSets", SOUNDS, sounds),
        "themes": [],
    }
    names = {item["id"]: item["name"] for kind in ("boardStyles", "pieceSets", "backgrounds", "soundSets") for item in all_[kind]}
    parts = {"boards": ("boardStyleId", BOARDS), "pieces": ("pieceSetId", PIECES), "backgrounds": ("backgroundId", BACKGROUNDS), "sounds": ("soundSetId", SOUNDS)}
    for theme in all_["themes"]:
        name = theme["attributes"]["name"].strip()
        have = {kind: slug(part) for kind, (key, groups) in parts.items()
                if (part := names.get(theme["elementIds"].get(key))) and any(part in group for group in groups.values())}
        if name not in NOT_THEMES and "boards" in have and "pieces" in have and (len(have) > 2 or name == "Neon"):
            catalogue["themes"].append({"name": RENAMED.get(name, name)} | have)
    lines = json.dumps(catalogue, ensure_ascii=False)
    write(OUT / "catalogue.json", (re.sub(r'(\{"(?:name|title)"|"\w+": \[\{)', r"\n\1", lines) + "\n").encode())  # an entry a line, for diffs


main()
