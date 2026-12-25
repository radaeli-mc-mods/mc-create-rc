"""The paint the T1 and the T2 share (docs/polimento/basic_controller.md), applied to their .bbmodel in place.

    python blockbench/tools/controller_paint.py t1|t2|strap --force
    node blockbench/export-transmitter.mjs blockbench/transmitter-t<N>/<id>.bbmodel

The .bbmodel is the source: painting it again drops what was painted by hand in Blockbench, hence the --force. The
T3 is a case of its own, painted in its .bbmodel. strap paints the neck strap's texture.

One flat tone per small part: a face of 1 or 2 px has no room for a gradient, and the game already shades each side.
The lid has no screen; the bound texture differs from the other only in the two lit texels.
"""
import base64, io, json, sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
C = dict(b='#686C68', c='#707570', d='#828784', e='#8F9691',                                  # andesite
         i='#442B15', j='#4F3118', k='#5A3E1E', g='#614B2E', l='#886539',                    # wood
         n='#A75A40', o='#B26247', p='#C87456',                                              # copper
         s='#9E6947', t='#BF8E55', u='#CEA05A',                                              # brass
         y='#4F4F4F', z='#595858', B='#C8B794', D='#EEE4CE',                                 # iron, bone
         R='#580101', L='#FD0000')
rgb = lambda k: tuple(int(C[k][i:i + 2], 16) for i in (1, 3, 5)) + (255,)
SIDES = ('north', 'east', 'south', 'west')

def lid(w, h, led):
    """The body's top: bare andesite, lit from the north-west, with the two texels of the connection light."""
    rows = ['e' * w] + ['e' + 'd' * (w - 1)] * (h - 1); x, y = led
    rows[y] = rows[y][:x] + 'RR' + rows[y][x + 2:]
    return rows


# No recess behind the keys and no screen: the two texels are all the lid says.
LED_T1, LED = (5, 1), (6, 2)


def solid(up, side=None, down=None): return dict(up=up, down=down or side or up, **dict.fromkeys(SIDES, side or up))
def wall(n): return ['e' * n, *['b' + 'k' * (n - 2) + 'b'] * 2, 'b' + 'j' * (n - 2) + 'b']
def cheek(top, mid, low): return dict(up=top, down=low, **{f: (top, mid, mid, low) for f in SIDES})


BRASS, SMALL = solid('t', 't', 's'), solid('B')
CAP = {**solid('p', 'n'), 'up': ['ppp', 'pDp', 'ppp']}
SECTION = {'up': list('uuuuus'), 'down': list('sttttt'), 'east': ['suuuuu'], 'west': ['uuuuus'], 'north': 'u', 'south': 's'}  # one dark ring where it leaves the one before


def paint(tier, names):
    """Part name -> face -> one key (flat), one key per row, or the rows themselves."""
    out = {}
    for n in names:
        if n == 'body': f = {'north': wall, 'south': wall, 'east': wall, 'west': wall, 'up': lid(12, 8, LED_T1) if tier == 1 else lid(14, 10, LED), 'down': 'j'}
        elif n.startswith('cheek'): f = cheek('p', 'o', 'n') if tier == 1 else cheek('u', 't', 's')
        elif n.endswith('_cap'): f = CAP
        elif n.endswith('_stem'): f = solid('y')
        elif n.startswith('trig') or 'paddle' in n: f = solid('z')
        elif 'section' in n: f = SECTION
        elif n.endswith('sleeve'): f = solid('p', 'o')
        elif n == 'ant_hinge': f = solid('p', 'o')
        elif n == 'ant_mast': f = solid('p', 'o')
        elif n.endswith('_tip'): f = solid('u') if tier == 1 else solid('p')
        elif n in ('btn_w', 'btn_a', 'btn_s', 'btn_d') or 'dpad' in n or 'face' in n: f = SMALL
        elif n.startswith('btn_'): f = BRASS
        else: raise SystemExit(f'no paint for {n}')
        out[n] = f
    return out


def fill(px, uv, spec):
    u0, v0, u1, v1 = map(int, uv); w, h = u1 - u0, v1 - v0
    if callable(spec): spec = spec(w)
    if isinstance(spec, str): spec = [spec * w] * h
    rows = [r * w if len(r) == 1 else r for r in spec]
    assert len(rows) == h and all(len(r) == w for r in rows), (uv, rows)
    for y, r in enumerate(rows):
        for x, k in enumerate(r): px[u0 + x, v0 + y] = rgb(k)


def repaint(src, tier):
    """The .bbmodel at src painted, and upright on an item frame."""
    bb = json.loads(src.read_text(encoding='utf8'))
    off = next(t for t in bb['textures'] if '_bound' not in t['name'])
    off = Image.open(io.BytesIO(base64.b64decode(off['source'].split(',')[1]))).convert('RGBA')
    el = {e['name']: e for e in bb['elements']}; px = off.load()
    for part, faces in paint(tier, el).items():
        for face, spec in faces.items(): fill(px, el[part]['faces'][face]['uv'], spec)
    on = off.copy(); u, v = map(int, el['body']['faces']['up']['uv'][:2]); x, y = LED_T1 if tier == 1 else LED
    for i in (0, 1): on.putpixel((u + x + i, v + y), rgb('L'))
    name = src.stem
    for t in bb['textures']:
        lit = '_bound' in t['name']; b = io.BytesIO(); (on if lit else off).save(b, 'PNG')
        t['source'] = 'data:image/png;base64,' + base64.b64encode(b.getvalue()).decode(); t['name'] = name + ('_bound.png' if lit else '.png')
        for k in ('path', 'relative_path'): t.pop(k, None)
    bb['display']['fixed'].update(rotation=[-90, 180, 0], translation=[0, 0, -5])  # upright on an item frame, not sunk into the wall
    bb['name'] = bb['model_identifier'] = name
    return bb


def strap():
    """Leather webbing and pad, steel lugs and iron buckles, in the columns TransmitterRenderer samples."""
    im = Image.new('RGBA', (16, 16)); tones = dict(h='#3A2411', i='#442B15', j='#4F3118', k='#5A3E1E', l='#70522E')
    dye = lambda h: tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)
    for y in range(16):
        stitch = y % 4 == 1; row = [tones[c] for c in 'h' + ('l' if stitch else 'j') + 'jh' + 'i' + ('l' if stitch else 'k') + 'ki']
        row += ['#757171', '#A8B3AB', '#8F9691', '#595858', '#3F3E42', '#595858', '#595858', '#3F3E42']
        for x, h in enumerate(row): im.putpixel((x, y), dye(h))
    return im


if __name__ == '__main__':
    if len(sys.argv) < 3 or sys.argv[1] not in ('t1', 't2', 'strap') or sys.argv[2] != '--force': sys.exit(__doc__)
    if sys.argv[1] == 'strap': strap().save(ROOT / 'src/main/resources/assets/create_rc/textures/entity/transmitter_strap.png', optimize=True); sys.exit()
    tier = int(sys.argv[1][1]); out = ROOT / f"blockbench/transmitter-t{tier}/{('basic', 'intermediate')[tier - 1]}_controller.bbmodel"
    out.write_text(json.dumps(repaint(out, tier)), encoding='utf8', newline='\n')
