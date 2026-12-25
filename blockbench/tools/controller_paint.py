"""The paint the T1 and the T2 share (docs/polimento/basic_controller.md), applied to their .bbmodel in place.

    python blockbench/tools/controller_paint.py t1|t2|strap --force
    node blockbench/export-transmitter.mjs blockbench/transmitter-t<N>/<id>.bbmodel

The .bbmodel is the source: painting it again drops what was painted by hand in Blockbench, hence the --force. The
T3 is a case of its own, painted in its .bbmodel. strap paints the neck strap's texture.

Light comes from the north-west, as on the T3's case: the lid, the walls and the cheeks have a lit edge, a dark one and
wide bands of the same material, and every control drops a soft contact shadow to its right and below. No noise, and
no dark recess behind the keys. The lid has no screen; the bound texture differs from the other only in the two lit
texels.
"""
import base64, io, json, math, sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
C = dict(Y='#5F6360', b='#686C68', c='#707570', q='#797E7A', d='#828784', e='#8F9691', f='#9AA49D', X='#A8B3AB',     # andesite
         i='#442B15', j='#4F3118', J='#553A1F', k='#5A4424', g='#614B2E', G='#70522E',                               # wood
         n='#A75A40', o='#B26247', p='#C87456', m='#D67B5B', M='#E3826C',                                            # copper
         s='#9E6947', t='#BF8E55', u='#CEA05A', v='#E4B763', w='#F7CB6C', W='#FFEB8C',                               # brass
         y='#444444', z='#595858', x='#676161', A='#A8997B', B='#C8B794', D='#DCCFB2', F='#EEE4CE',                  # iron, bone
         R='#580101', L='#FD0000')
rgb = lambda k: tuple(int(C[k][i:i + 2], 16) for i in (1, 3, 5)) + (255,)
SIDES = ('north', 'east', 'south', 'west')
LED_Z = 5  # the two texels of the connection light, at x 7 and 8 of the model


RAMP = 'XfedqcbY'  # andesite, light to dark
def darker(k, n=1): return RAMP[min(len(RAMP) - 1, RAMP.index(k) + n)]


def deck(box, controls):
    """The body's top seen from above. The light falls from the lit rim behind to the dark one in front in three wide
    bands; the middle plate stands one step up, with its own lit edge; every control drops a shadow one tone darker."""
    (x0, _, z0), (x1, _, z1) = box; w, h = int(x1 - x0), int(z1 - z0)
    band = lambda z: 'd' if z < h * .4 else 'q' if z < h - 2 else 'c'
    g = [[band(z)] * w for z in range(h)]
    foot = int(z1 - z0) - 3
    for z in range(int(LED_Z - z0), foot + 1):
        a = int(6 - x0)
        g[z][a:a + 5] = 'f' + ('d' if z == foot else 'e') * 3 + darker(band(z))     # its edge, itself, its shadow
    stands = {(int(x - x0), int(z - z0)) for a, b in controls for x in range(math.floor(a[0]), math.ceil(b[0])) for z in range(math.floor(a[2]), math.ceil(b[2]))}
    shade = {(x + dx, z + dz) for x, z in stands for dx, dz in ((1, 0), (0, 1))} - stands
    for x, z in shade:
        if x < w and z < h: g[z][x] = darker(g[z][x])
    for x in range(w): g[0][x] = 'f'; g[-1][x] = 'b'
    for z in range(h): g[z][0] = 'f' if z < h * .6 else 'e'; g[z][-1] = 'c' if z < h * .6 else 'b'
    for x in range(3): g[0][x] = 'X'                                                 # the one short reflection
    g[1][0] = 'X'; g[0][-1] = g[-1][0] = 'd'; g[-1][-1] = 'Y'
    for x in (7, 8): g[int(LED_Z - z0)][int(x - x0)] = 'R'
    return [''.join(r) for r in g]


def wall(n):
    """A side: the lid's rim, then wood between andesite posts in three bands, lit above and dark at the foot."""
    return ['X' + 'f' * (n - 2) + 'e', *(a + c * (n - 2) + b for a, c, b in ('eGc', 'dkb', 'cjY'))]


def bottom(w, h):
    """Boards along the body, each with its joint."""
    return [('J' if z % 4 else 'i') * w for z in range(h)]


def cheek(hi, top, mid, low):
    """A 1 px plate: a lit corner, wide bands, a dark foot."""
    def side(n): return [hi * 2 + top * (n - 2), top + mid * (n - 1), mid * (n - 1) + low, low * n]
    return dict(up=lambda w, h: [hi] * 2 + [top] * (h - 3) + [mid], down=low, east=lambda w, h: side(w), west=lambda w, h: side(w), north=(top, mid, mid, low), south=(top, mid, mid, low))


def solid(up, side=None, down=None): return dict(up=up, down=down or side or up, **dict.fromkeys(SIDES, side or up))


BRASS = dict(up='W', down='s', north=('u', 's'), south=('v', 't'), west=('v', 't'), east=('t', 's'))
SMALL = solid('D', 'B', 'A')
CAP = dict(up=['Mmp', 'mFp', 'pon'], down='n', north='o', west='p', south='o', east='n')
STEM = dict(up='z', down='y', north=('y', 'z'), south=('y', 'z'), east=('y', 'y'), west=('z', 'x'))
SECTION = {'up': list('uvvvvs'), 'down': list('sttttt'), 'east': ['suuuuu'], 'west': ['uuuuus'], 'north': 'u', 'south': 's'}  # one dark ring where it leaves the one before
MAST = dict(up=lambda w, h: ['m' * 3 + 'M' * 3 + 'm' * (w - 6)], down='n', north='o', south='p', east='o', west='o')
BLOCK = dict(up='m', down='n', north=('p', 'o'), south=('m', 'p'), west=('m', 'p'), east=('o', 'n'))


def paint(tier, el):
    """Part name -> face -> one key (flat), one key per row, the rows themselves, or a function of the face's size."""
    out = {}
    controls = [(e['from'], e['to']) for n, e in el.items() if e['from'][1] == 4 and n not in ('body',)]
    for n, e in el.items():
        if n == 'body': f = {**dict.fromkeys(SIDES, lambda w, h: wall(w)), 'up': deck((e['from'], e['to']), controls), 'down': bottom}
        elif n.startswith('cheek'): f = cheek(*('Mmpo' if tier == 1 else 'wvut'))
        elif n.endswith('_cap'): f = CAP
        elif n.endswith('_stem'): f = STEM
        elif n.startswith('trig'): f = dict(up='x', down='y', north=('x', 'z'), south='y', east=('z', 'y'), west=('x', 'z'))
        elif 'section' in n: f = SECTION
        elif n in ('ant_sleeve', 'ant_hinge'): f = BLOCK
        elif n == 'ant_mast': f = MAST
        elif n.endswith('_tip'): f = solid('W', 'v', 't') if tier == 1 else solid('M', 'm', 'o')
        elif n in ('btn_w', 'btn_a', 'btn_s', 'btn_d') or 'dpad' in n or 'face' in n: f = SMALL
        elif n in ('btn_select', 'btn_start'): f = solid('v', 'u', 's')
        elif n.startswith('btn_'): f = BRASS
        else: raise SystemExit(f'no paint for {n}')
        out[n] = f
    return out


def fill(px, uv, spec):
    u0, v0, u1, v1 = map(int, uv); w, h = u1 - u0, v1 - v0
    if callable(spec): spec = spec(w, h)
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
    on = off.copy(); body = el['body']; u, v = map(int, body['faces']['up']['uv'][:2]); x, y = 7 - int(body['from'][0]), LED_Z - int(body['from'][2])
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
