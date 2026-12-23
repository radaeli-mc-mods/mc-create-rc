"""Three options for the RCU's body (PLANO-REMODELAGEM-VISUAL, phase 1). Offline study, not game assets.

    python blockbench/tools/rcu_study.py

Writes the models to runs/visual-review/estudo/assets (outside Git), the board of the options to
docs/polimento/img/rcu-estudo.png and, with CREATE_JARS set, the board beside Create blocks to runs/visual-review.
"""
import json, os
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
STUDY = ROOT / 'runs/visual-review/estudo/assets'
os.environ['REVIEW_ASSETS'] = str(STUDY)
from model_review import metrics, render, tiles  # noqa: E402
from review_sheets import FONT, build  # noqa: E402

AND = ['505351', '60635F', '686C68', '707570', '828784', '8F9691', '9AA49D', 'A8B3AB']
WOOD = ['301E0E', '3A2411', '442B15', '4F3118', '53381A', '5A3E1E', '614B2E', '70522E']
COP = ['904931', '9A5038', 'A75A40', 'B26247', 'C26B4C', 'C87456', 'D67B5B', 'E3826C']
BRA = ['724731', '9E6947', 'BF8E55', 'CEA05A', 'E4B763', 'F7CB6C', 'FFEB8C']
DARK, RED = ['2B2B2E'], {False: ['460000', '500101', '580101'], True: ['AE0000', 'CD0000', 'FD0000']}
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def plate(w, h, ramp, k, rivets=False):
    """One flat surface: light on the top edge, the material's own shade on the bottom one."""
    a = np.empty((h, w, 3), np.uint8); a[:] = rgb(ramp[k]); a[0] = rgb(ramp[min(k + 2, len(ramp) - 1)]); a[-1] = rgb(ramp[max(k - 2, 0)])
    a[1:-1, 0] = rgb(ramp[k + 1]); a[1:-1, -1] = rgb(ramp[k - 1])
    if rivets: a[h // 2, [1, -2]] = rgb(ramp[max(k - 3, 0)])
    return a


def planks(w, h):
    a = np.empty((h, w, 3), np.uint8); a[:] = rgb(WOOD[5])
    for y in range(h): a[y] = rgb(WOOD[(6, 5, 4)[min(y, 2)] if y < h - 1 else 3])
    for y, x in ((1, 2), (1, 3), (2, w - 4), (2, w - 5)):
        if y < h - 1 and 0 <= x < w: a[y, x] = rgb(WOOD[3])
    return a


def slit(a, y, on, w=4, h=2):
    W = a.shape[1]; x = (W - w) // 2
    a[y:y + h, x - 1:x + w + 1] = rgb(DARK[0]); a[y:y + h, x:x + w] = rgb(RED[on][1]); a[y, x:x + w - 1] = rgb(RED[on][2])
    return a


def framed(w, h, on, slot, border=1, corner=2):
    a = plate(w, h, AND, 4); a[border:h - border, corner:w - corner] = planks(w - 2 * corner, h - 2 * border)
    a[border + 0, corner:w - corner] = rgb(WOOD[3])  # the frame's shadow on the panel
    return slit(a, slot, on) if slot is not None else a


def coil(w, h):
    a = np.empty((h, w, 3), np.uint8)
    for y in range(h): a[y] = rgb(COP[(3, 4, 3, 2, 2, 1)[y] if h > 3 else (3, 4, 2)[y] if h == 3 else (4, 2)[y]])
    k = 1 if h > 2 else 0; a[k, 2:w // 2 - 1] = rgb(COP[6]); a[:, 0] = a[:, -1] = rgb(COP[0])
    return a


def top(socket=True):
    a = np.empty((16, 16, 3), np.uint8); a[:] = rgb(AND[4])
    a[0] = a[:, 0] = rgb(AND[6]); a[-1] = a[:, -1] = rgb(AND[2]); a[1, 1:-1] = a[1:-1, 1] = rgb(AND[5]); a[-2, 1:-1] = a[1:-1, -2] = rgb(AND[3])
    for y in (2, 13):
        for x in (2, 13): a[y, x] = rgb(AND[0])
    if socket:
        a[5:11, 5:11] = rgb(BRA[2]); a[5, 5:11] = a[5:11, 5] = rgb(BRA[4]); a[10, 5:11] = a[5:11, 10] = rgb(BRA[1]); a[5, 6:8] = rgb(BRA[5])
        a[6:10, 6:10] = rgb(DARK[0])
    for x in (1, 11): a[6:10, x:x + 4] = rgb(AND[2]); a[7:9, x + 1:x + 3] = rgb(DARK[0])
    return a


def ledge(w): return plate(w, w, AND, 4)
def bottom(): return plate(16, 16, AND, 2)


def dome(on):
    side = np.empty((2, 4, 3), np.uint8); side[0] = rgb(RED[on][1]); side[1] = rgb(BRA[1]); side[0, 0] = rgb(RED[on][2]); side[1, 1] = rgb(BRA[3])
    up = np.empty((4, 4, 3), np.uint8); up[:] = rgb(RED[on][1]); up[0, :3] = up[:3, 0] = rgb(RED[on][2]); up[3] = up[:, 3] = rgb(RED[on][0])
    return side, up


def box(name, a, b, side, up, down): return name, a, b, dict(north=side, south=side, east=side, west=side, up=up, down=down)


def dipoles():
    s = np.empty((4, 2, 3), np.uint8); s[0] = rgb(BRA[4]); s[0, 0] = rgb(BRA[5]); s[1:, 0] = rgb(COP[5]); s[1:, 1] = rgb(COP[2]); s[3, 0] = rgb(COP[3])
    u = np.array([[rgb(BRA[5]), rgb(BRA[4])], [rgb(BRA[4]), rgb(BRA[3])]], np.uint8)
    return [box('dipole_' + n, (x, 12, 7), (x + 2, 16, 9), s, u, u) for n, x in (('west', 2), ('east', 12))]


def option(k, on):
    ds, du = dome(on); els = []
    copper = plate(14, 14, COP, 3)
    if k == 'a':   # same mesh: wooden panels in the crown
        els += [box('base', (0, 0, 0), (16, 4, 16), plate(16, 4, AND, 4, True), ledge(16), bottom()),
                box('coil', (1, 4, 1), (15, 7, 15), coil(14, 3), copper, copper),
                box('crown', (0, 7, 0), (16, 12, 16), framed(16, 5, on, 1), top(), ledge(16))]
    elif k == 'b':  # wooden cabinet below, coil under a thin andesite lid
        els += [box('cabinet', (0, 0, 0), (16, 7, 16), framed(16, 7, on, 2), ledge(16), bottom()),
                box('coil', (1, 7, 1), (15, 10, 15), coil(14, 3), copper, copper),
                box('lid', (0, 10, 0), (16, 12, 16), plate(16, 2, AND, 4), top(), ledge(16))]
    else:           # two slabs held by posts, wooden core with copper hoops
        core = planks(12, 6); core[0] = rgb(COP[3]); core[5] = rgb(COP[2]); core[0, 2:6] = rgb(COP[6]); core = slit(core, 2, on)
        els += [box('base', (0, 0, 0), (16, 3, 16), plate(16, 3, AND, 4), ledge(16), bottom()),
                box('core', (2, 3, 2), (14, 9, 14), core, plate(12, 12, WOOD, 4), plate(12, 12, WOOD, 4)),
                box('crown', (0, 9, 0), (16, 12, 16), plate(16, 3, AND, 4), top(), ledge(16))]
        for i, (x, z) in enumerate(((0, 0), (14, 0), (0, 14), (14, 14))):
            els.append(box(f'post_{i}', (x, 3, z), (x + 2, 9, z + 2), plate(2, 6, AND, 3), plate(2, 2, AND, 4), plate(2, 2, AND, 4)))
    return els + [box('dome', (6, 12, 6), (10, 14, 10), ds, du, du)] + dipoles()


def write(name, els):
    atlas = Image.new('RGBA', (128, 128)); x = y = row = 0; out, seen = [], {}
    faces = sorted(((i, f, a) for i, e in enumerate(els) for f, a in e[3].items()), key=lambda t: -t[2].shape[0]); uv = {}
    for i, f, a in faces:
        h, w = a.shape[:2]; key = (h, w, a.tobytes())
        if key not in seen:
            if x + w > 128: x, y, row = 0, y + row, 0
            atlas.paste(Image.fromarray(a), (x, y)); seen[key] = [x / 8, y / 8, (x + w) / 8, (y + h) / 8]; x += w; row = max(row, h)
        uv[i, f] = seen[key]
    for i, (n, a, b, fs) in enumerate(els): out.append(dict(name=n, **{'from': a, 'to': b}, faces={f: dict(uv=uv[i, f], texture='#0') for f in fs}))
    for d in ('models', 'textures'): (STUDY / 'estudo' / d).mkdir(parents=True, exist_ok=True)
    atlas.save(STUDY / f'estudo/textures/{name}.png')
    (STUDY / f'estudo/models/{name}.json').write_text(json.dumps(dict(textures={'0': f'estudo:{name}'}, elements=out)))
    return [(f'estudo:{name}', (0, 0, 0))]


def shares(qs):
    """Warm and dark share of the texels someone can see: not the underside, nor what another cube covers."""
    solids = {}
    for q in qs:
        c = np.array([*q['p'], q['p'][1] + q['p'][2] - q['p'][0]]); lo, hi = solids.get(q['el'], (c.min(0), c.max(0)))
        solids[q['el']] = np.minimum(lo, c.min(0)), np.maximum(hi, c.max(0))
    seen = []
    for q in qs:
        if q['n'][1] < -.9: continue
        t = tiles(q); h, w = t.shape[:2]
        for y in range(h):
            for x in range(w):
                at = q['p'][0] + (q['p'][1] - q['p'][0]) * (x + .5) / w + (q['p'][2] - q['p'][0]) * (y + .5) / h + q['n'] * .01
                if t[y, x, 3] > 25 and not any((at > lo).all() and (at < hi).all() for e, (lo, hi) in solids.items() if e != q['el']): seen.append(t[y, x, :3])
    p = np.array(seen, int); L = p @ np.array([.299, .587, .114])
    return round(100 * ((p[:, 0] - p[:, 2]) >= 20).mean()), round(100 * (L < 48).mean())


def board(cols, path, cell=300):
    im = Image.new('RGB', (cell * len(cols), cell * 3 + 60), (54, 57, 64)); d = ImageDraw.Draw(im)
    for i, (label, off, on) in enumerate(cols):
        for j, (qs, v) in enumerate(((off, '3/4'), (off, 'frente (N)'), (on, '3/4'))):
            im.paste(render(qs, v, cell, scale=cell / 28 if v == '3/4' else cell / 20, centre=(8, 8, 8)), (cell * i, 30 + cell * j))
        d.text((cell * i + 10, 8), label, (230, 230, 230), FONT)
        small = render(off, '3/4', 54, scale=2, centre=(8, 8, 8)); im.paste(small, (cell * i + cell - 60, 34))
    d.text((10, cell * 3 + 34), 'Linhas: apagado, frente, com piloto. Miniatura: visto de longe. Render offline.', (170, 170, 170), FONT)
    im.save(path, optimize=True)


if __name__ == '__main__':
    B = 'create_rc:block/'
    now = lambda s: build([(B + 'remote_control_unit' + s, (0, 0, 0)), (B + 'rcu_dipoles', (0, 0, 0))])
    cols = [('Atual', now(''), now('_powered'))]
    for k, label in (('a', 'A · Painel na laje'), ('b', 'B · Gabinete de madeira'), ('c', 'C · Colunas')):
        cols.append((label, *(build(write(f'rcu_{k}{"_on" if on else ""}', option(k, on))) for on in (False, True))))
    for n, off, on in cols:
        m = metrics(off); print(n, 'cubos', m['cubos'], 'contraste', m['contraste'], '1:1 fora', m['fora_1x1'], 'quente/escuro', shares(off), 'coplanares', m['coplanares'],
                                'muda', sum(int((tiles(a)[..., :3] != tiles(b)[..., :3]).any(-1).sum()) for a, b in zip(off, on)))
    board(cols, ROOT / 'docs/polimento/img/rcu-estudo.png')
    ref = build([('create:block/redstone_link/transmitter', (0, 0, 0))]); obs = build([('create:block/content_observer/block', (0, 0, 0))])
    if ref and obs: board([('Redstone Link', ref, ref), *cols[1:], ('Content Observer', obs, obs)], ROOT / 'runs/visual-review/rcu-estudo-contexto.png', 250)
