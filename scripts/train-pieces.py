#!/usr/bin/env python3
"""Trains app/src/main/assets/pieces.bin: the small network that tells the pieces of sets the reader does not know.

    ./scripts/train-pieces.py [minutes] [--all] [--from weights.pt]

It is shown boards made of the sets and boards in reading.bin, spoilt in the ways boards on screens are: other colours,
arrows, marks, glows, badges, blur, compression, cut edges. Without --all, the sets in HELD are kept out and it is scored
on them, as on sets it never saw; with it, it learns from all. Needs torch, numpy and Pillow. Read by capture/reading/Pieces.kt.
"""
import io, struct, sys, time
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"
SIDE, ROOM, GRAIN = 32, 4, 16  # pixels of a square and around it, as in Pieces.kt; of a board's picture, as in Knowledge.kt
LETTERS = "KQRBNPkqrbnp"
HELD = {"Classic", "Light", "merida", "Ocean", "Club", "Bubblegum", "Vintage", "Tournament", "Condal", "Regal", "Wood", "Marble",
        "Howard", "Maya", "Champion", "rhosgfx", "Emerald", "Sky"}
SKIPPED = {"War is Over"}  # its White and Black look the same
WIDTHS = (24, 48, 96, 128)


def knowledge():
    data, at = (ASSETS / "reading.bin").read_bytes(), 0

    def take(n):
        nonlocal at
        at += n
        return data[at - n:at]

    text = lambda: take(struct.unpack(">H", take(2))[0]).decode()
    sets, boards = [], []
    for _ in range(struct.unpack(">H", take(2))[0]):
        name, _ = text(), text()
        sprites = []
        for _ in LETTERS:
            h = take(1)[0]
            sprites.append(np.frombuffer(take(4 * SIDE * h), np.uint8).reshape(4, h, SIDE).transpose(1, 2, 0).astype(np.float32) / 255)
        sets.append((name, sprites))
    for _ in range(struct.unpack(">H", take(2))[0]):
        text(), text()
        take(3 * 65)
        boards.append(np.frombuffer(take(3 * 64 * GRAIN * GRAIN), np.uint8).reshape(3, 8 * GRAIN, 8 * GRAIN).transpose(1, 2, 0))
    return sets, boards


class Maker:
    """Makes boards with all their squares known."""

    def __init__(self, seed, sets, boards):
        self.r, self.sets, self.boards = np.random.default_rng(seed), sets, boards
        fonts = [p for p in ("/usr/share/fonts",) for p in Path(p).rglob("*.ttf") if "Bold" in p.name or "Regular" in p.name][:40]
        self.fonts = [ImageFont.truetype(str(p), s) for p in fonts[:12] for s in (7, 9)] or [ImageFont.load_default()]

    def chance(self, p): return self.r.random() < p
    def color(self): return self.r.integers(0, 256, 3).astype(np.float32)

    def ground(self):
        r = self.r
        if self.chance(.5):
            b = np.asarray(Image.fromarray(self.boards[r.integers(len(self.boards))]).resize((256, 256), Image.BICUBIC), np.float32)
            return b.copy()
        while True:
            light, dark = self.color(), self.color()
            if self.chance(.6): light = 255 - (255 - light) * .35; dark = dark * .4 + light * .35
            if np.abs(light - dark).sum() > 60: break
        kind = np.add.outer(np.arange(256) // 32, np.arange(256) // 32) % 2
        b = np.where(kind[..., None] == 0, light, dark).astype(np.float32)
        if self.chance(.4):  # a grain
            size = (int(r.integers(4, 64)), int(r.integers(4, 64)))
            noise = Image.fromarray(r.integers(0, 256, size, np.uint8)).resize((256, 256), Image.BICUBIC)
            b += (np.asarray(noise, np.float32)[..., None] - 128) * r.uniform(.03, .25)
        return b

    def sprites(self):
        r = self.r
        name, own = self.sets[r.integers(len(self.sets))]
        out = [s.copy() for s in own]
        if self.chance(.35):  # the same shapes in other colours: White stays the lighter
            for side in (0, 6):
                tint, much = self.color() / 255, r.uniform(0, .45)
                for s in out[side:side + 6]:
                    a = s[..., 3:]
                    target = (tint * .5 + .5 if side == 0 else tint * .4) * a
                    s[..., :3] = s[..., :3] * (1 - much) + target * much
        if self.chance(.12):  # flat: one colour and its outline
            for k, s in enumerate(out):
                a, light = s[..., 3:], s[..., :3].mean(-1, keepdims=True) / np.maximum(s[..., 3:], .05)
                s[..., :3] = np.where((light > .5) if k < 6 else (light > .62), .97 if k < 6 else .85, .05 if k < 6 else .1) * a
        edge = r.uniform(.6, 1.6) if self.chance(.3) else 0  # an outline round it, of the other colour or its own
        turned = self.chance(.1)
        shadow = self.chance(.25)
        size, dx, dy = r.uniform(.82, 1.12), r.uniform(-1.5, 1.5), r.uniform(-2, 1.5)
        done = []
        for k, s in enumerate(out):
            if turned: s = s[:, ::-1]
            h = s.shape[0]
            im = np.zeros((96, 64, 4), np.float32)  # the square is at 48..80, 16..48
            im[80 - h:80, 16:48] = s
            if size != 1 or dx or dy:
                planes = [Image.fromarray(im[..., c]).transform((64, 96), Image.AFFINE, (1 / size, 0, 32 - (32 + dx) / size, 0, 1 / size, 64 - (64 + dy) / size), Image.BILINEAR) for c in range(4)]
                im = np.stack([np.asarray(p) for p in planes], -1)
            if edge:
                a = np.asarray(Image.fromarray((im[..., 3] * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(edge)), np.float32)[..., None] / 255
                a = np.clip(a * 3, 0, 1)
                c = float(k >= 6) if self.edge_other else float(k < 6)
                im = im + (1 - im[..., 3:]) * np.concatenate([a * c, a * c, a * c, a], -1)
            if shadow:
                a = np.roll(np.asarray(Image.fromarray((im[..., 3] * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1)), np.float32), (1, 1), (0, 1))[..., None] / 255 * .5
                im = im + (1 - im[..., 3:]) * np.concatenate([a * 0, a * 0, a * 0, a], -1)
            done.append(im)
        return done

    def board(self):
        r = self.r
        self.edge_other = self.chance(.7)
        sprites, ground = self.sprites(), self.ground()
        what = np.where(r.random(64) < r.uniform(.2, .7), r.integers(0, 12, 64), 12)
        pad = 64
        img = np.zeros((256 + 2 * pad, 256 + 2 * pad, 3), np.float32) + (0 if self.chance(.4) else self.color())
        img[pad:-pad, pad:-pad] = ground
        yy, xx = np.mgrid[0:32, 0:32]
        for i in np.where(r.random(64) < r.choice([0, .04, .15]))[0]:  # marked squares
            y, x = pad + i // 8 * 32, pad + i % 8 * 32
            c, m = self.color(), r.uniform(.3, .9)
            if self.chance(.25): m = m * np.clip(1.25 - np.hypot(yy - 16, xx - 16) / 16, 0, 1)[..., None]  # a glow
            img[y:y + 32, x:x + 32] = img[y:y + 32, x:x + 32] * (1 - m) + c * m
        over = Image.new("RGBA", (img.shape[1] * 2, img.shape[0] * 2))
        d = ImageDraw.Draw(over)
        P = pad * 2
        def mark(alpha=(110, 256)): return (*map(int, self.color() if self.chance(.5) else self.color() * [1, .3, .2]), int(r.integers(*alpha)))
        def arrow():
            (x0, y0), (x1, y1) = (r.integers(0, 8, 2) * 64 + 32 + P for _ in range(2))
            n = np.hypot(x1 - x0, y1 - y0)
            if n < 1: return
            u, v, w, c = (x1 - x0) / n, (y1 - y0) / n, r.uniform(4, 11), mark()
            head = w * r.uniform(1.6, 2.6)
            ends = [(x1, y1, u, v)] + ([(x0, y0, -u, -v)] if self.chance(.15) else [])
            d.line((x0, y0, x1 - u * head, y1 - v * head), c, int(2 * w))
            for x, y, a, b in ends: d.polygon([(x + a * w, y + b * w), (x - a * head - b * head, y - b * head + a * head), (x - a * head + b * head, y - b * head - a * head)], c)
        below = self.chance(.5)
        if below and self.chance(.35):
            for _ in range(r.integers(1, 4)): arrow()
            o = np.asarray(over.resize((img.shape[1], img.shape[0]), Image.BILINEAR), np.float32)
            img = img * (1 - o[..., 3:] / 255) + o[..., :3] * o[..., 3:] / 255
            over = Image.new("RGBA", over.size); d = ImageDraw.Draw(over)
        if self.chance(.6):  # coordinates
            font, corner, a = self.fonts[r.integers(len(self.fonts))], r.integers(0, 4), int(r.integers(80, 256))
            for i in range(8):
                for t, (cx, cy) in ((str(8 - i), ((0 if corner < 2 else 7), i)), ("abcdefgh"[i], (i, 7))):
                    c = (*map(int, img[pad + cy * 32 + 3, pad + (cx ^ 1) * 32 + 3]), a)
                    d.text((P + cx * 64 + (3 if (corner % 2 == 0) else 50), P + cy * 64 + (2 if t.isdigit() else 46)), t, c, font=font, font_size=None)
        base = np.asarray(over.resize((img.shape[1], img.shape[0]), Image.BILINEAR), np.float32)
        img = img * (1 - base[..., 3:] / 255) + base[..., :3] * base[..., 3:] / 255
        for i in range(64):
            if what[i] == 12: continue
            s = sprites[what[i]]
            y, x = pad + i // 8 * 32 - 48, pad + i % 8 * 32 - 16
            img[y:y + 96, x:x + 64] = img[y:y + 96, x:x + 64] * (1 - s[..., 3:]) + s[..., :3] * 255
        over = Image.new("RGBA", over.size); d = ImageDraw.Draw(over)
        if not below and self.chance(.5):
            for _ in range(r.integers(1, 4)): arrow()
        if self.chance(.3):  # where a piece can go
            c, s = (*([0] * 3 if self.chance(.7) else map(int, self.color())), int(r.integers(30, 130))), r.uniform(7, 14)
            for i in r.integers(0, 64, 10):
                x, y = P + i % 8 * 64 + 32, P + i // 8 * 64 + 32
                if what[i] == 12: d.ellipse((x - s, y - s, x + s, y + s), c)
                else: d.ellipse((x - 31, y - 31, x + 31, y + 31), None, c, 5)
        if self.chance(.35):  # badges on a corner
            for i in r.integers(0, 64, r.integers(1, 3)):
                x, y, s = P + i % 8 * 64 + r.uniform(52, 64), P + i // 8 * 64 + r.uniform(0, 12), r.uniform(9, 17)
                d.ellipse((x - s, y - s, x + s, y + s), (*map(int, self.color()), 255)); d.text((x - 5, y - 8), str(r.choice(list("!?*x+"))), (255,) * 4, font=self.fonts[-1])
        if self.chance(.15):  # a pointer
            x, y = r.uniform(P, P + 512, 2); d.polygon([(x, y), (x, y + 26), (x + 7, y + 20), (x + 18, y + 19)], (255,) * 4 if self.chance(.6) else (0, 0, 0, 255), (90, 90, 90, 255))
        o = np.asarray(over.resize((img.shape[1], img.shape[0]), Image.BILINEAR), np.float32)
        img = img * (1 - o[..., 3:] / 255) + o[..., :3] * o[..., 3:] / 255
        if self.chance(.2):  # cut at an edge or two
            for edge in r.integers(0, 4, r.integers(1, 3)):
                n = pad + int(r.uniform(2, 13)); c = 0 if self.chance(.6) else self.color()
                img = np.rot90(img, edge).copy(); img[:n] = c; img = np.rot90(img, -edge).copy()
        if self.chance(.3): img = img * (1 + (np.linspace(-1, 1, img.shape[0])[:, None, None] * r.uniform(-.25, .25) + np.linspace(-1, 1, img.shape[1])[None, :, None] * r.uniform(-.25, .25)))
        if self.chance(.5):
            img = (img - 128) * r.uniform(.6, 1.15) + 128 + r.uniform(-30, 25) + r.uniform(-14, 14, 3)
        im = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
        if self.chance(.6):  # shown small, then large again, and compressed on the way
            f = r.uniform(.5, 1.6); im = im.resize((int(im.width * f), int(im.height * f * r.uniform(.85, 1.15))), Image.BILINEAR)
        if self.chance(.5):
            to = io.BytesIO(); im.save(to, "JPEG", quality=int(r.integers(18, 90))); im = Image.open(to).convert("RGB")
        # Taken a little off, as the finder is.
        fx, fy, off, grown = im.width / (256 + 2 * pad), im.height / (256 + 2 * pad), r.normal(0, .7, 2), r.normal(1, .006)
        size = 256 + 2 * ROOM
        c = pad - ROOM + (1 - grown) * 128
        im = im.transform((size, size), Image.AFFINE, (grown * fx, 0, (c + off[0]) * fx, 0, grown * fy, (c + off[1]) * fy), Image.BILINEAR)
        if self.chance(.35): im = im.filter(ImageFilter.GaussianBlur(r.uniform(.2, 1.3)))
        a = np.asarray(im, np.uint8)
        n = SIDE + 2 * ROOM
        return np.stack([a[i // 8 * 32:i // 8 * 32 + n, i % 8 * 32:i % 8 * 32 + n] for i in range(64)]), what


def worker(seed, queue, held):
    sets, boards = knowledge()
    m = Maker(seed, [s for s in sets if s[0] not in SKIPPED and (held is None or (s[0] in HELD) == held)], boards)
    while True:
        made = [m.board() for _ in range(8)]
        queue.put((np.concatenate([a for a, _ in made]), np.concatenate([w for _, w in made])))


def main():
    import torch, torch.nn as nn, multiprocessing as mp
    torch.set_num_threads(3)
    args = sys.argv[1:]
    minutes, everything = float(args[0]) if args and args[0][0].isdigit() else 25, "--all" in args

    def block(a, b): return [nn.Conv2d(a, b, 3, padding=1, bias=False), nn.BatchNorm2d(b), nn.ReLU(), nn.MaxPool2d(2)]
    w = WIDTHS
    net = nn.Sequential(*block(3, w[0]), *block(w[0], w[1]), *block(w[1], w[2]), *block(w[2], w[3]), nn.Flatten(), nn.Dropout(.15), nn.Linear(w[3] * 4, 13))
    if "--from" in args: net.load_state_dict(torch.load(args[args.index("--from") + 1]))
    ready = lambda a: (torch.from_numpy(a).permute(0, 3, 1, 2).float() - 128) / 64
    queue, test = mp.Queue(12), mp.Queue(2)
    jobs = [mp.Process(target=worker, args=(1000 + int(time.time()) % 9999 * 10 + i, queue, None if everything else False), daemon=True) for i in range(5)]
    [j.start() for j in jobs]
    probe = mp.Process(target=worker, args=(7, test, True), daemon=True); probe.start()
    held = [test.get() for _ in range(24)]; probe.terminate()
    best, start, step, seen = 0, time.time(), 0, 0.
    optim = torch.optim.AdamW(net.parameters(), 3e-3, weight_decay=2e-3)
    while (gone := (time.time() - start) / 60 / minutes) < 1:
        for g in optim.param_groups: g["lr"] = 3e-3 * min(1, step / 200) * (.5 + .5 * np.cos(np.pi * gone)) + 2e-5
        a, what = queue.get(); net.train()
        loss = nn.functional.cross_entropy(net(ready(a)), torch.from_numpy(what), label_smoothing=.02)
        optim.zero_grad(); loss.backward(); optim.step(); step += 1; seen += loss.item()
        if step % 500 == 0:
            net.eval()
            with torch.no_grad(): right = np.concatenate([(net(ready(a)).argmax(1).numpy() == w) for a, w in held])
            print(f"{gone:4.0%} step {step} loss {seen / 500:.3f} held-out squares {right.mean():.4f} boards {right.reshape(-1, 64).all(1).mean():.3f}", flush=True); seen = 0
    [j.terminate() for j in jobs]
    net.eval()
    out = Path(args[args.index("--out") + 1]) if "--out" in args else ASSETS / "pieces.bin"
    torch.save(net.state_dict(), out.with_suffix(".pt"))
    # Each layer with its normalising taken in, as half-precision floats.
    with open(out, "wb") as f:
        layers = list(net)
        for i, l in enumerate(layers):
            if isinstance(l, nn.Conv2d):
                n = layers[i + 1]; k = n.weight / torch.sqrt(n.running_var + n.eps)
                weight, bias = l.weight * k[:, None, None, None], n.bias - n.running_mean * k
            elif isinstance(l, nn.Linear): weight, bias = l.weight, l.bias
            else: continue
            f.write(struct.pack(">HH", *weight.shape[:2]))
            for t in (weight, bias): f.write(t.detach().numpy().astype(">f2").tobytes())


if __name__ == "__main__":
    main()
