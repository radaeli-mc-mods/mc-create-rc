"""First version of the four antennas of the RCU preview: family B of the study (antenna_study.py), with the ender palette.

    python blockbench/tools/antenna_preview.py [--force]
    python blockbench/tools/export_block.py blockbench/remote-control-unit/new_rcu_antenna_t<N>.bbmodel
    python blockbench/tools/antenna_preview.py --board      the exported models on the RCU, docs/polimento/img/new_rcu_antennas.png

The .bbmodel files it writes are the source from then on: without --force it refuses to run over an existing one.
Groups are the parts RcuAntennaRenderer moves (AntennaMotion): led; t3 yoke, which turns to the player, and dish, which
turns with it and tilts about (8, 27, 8); t4 hoop, which turns about the mast, and crystal, which floats inside it.
The dish is modelled level and facing north. Every face is kept: the parts lift, turn and grow, so all of them can show.
"""
import base64, io, json, sys, uuid
from pathlib import Path
import numpy as np
from PIL import Image
from antenna_study import AND, BRA, COP, IRON, SIDES, back, collar, cube, dish, flat, leds, rgb

DIR = Path(__file__).resolve().parents[2] / 'blockbench/remote-control-unit'
SIZE = 64
TINTED = ('led', 'crystal')  # the parts the renderer dims: the game only tints faces that carry an index
ENDER = ['0B4D42', '105E51', '258474', '349988', '2CCDB1', '8CF4E2']  # the ender pearl's own tones, dark to light


def facets(w, h):
    """A cut gem: lit upper left, deep at the foot, one short glint."""
    a = flat(w, h, ENDER[3]); a[:, 0] = rgb(ENDER[4]); a[:, -1] = rgb(ENDER[2]); a[-1] = rgb(ENDER[1])
    if h > 2: a[-2, w // 2:] = rgb(ENDER[2])
    a[0, :max(1, w // 2)] = rgb(ENDER[5]); return a


def gem(name, a, b):
    w, h, d = (q - p for p, q in zip(a, b)); up = flat(w, d, ENDER[4]); up[0, :max(1, w // 2)] = up[:max(1, d // 2), 0] = rgb(ENDER[5])
    return name, a, b, {**{s: facets(w if s in ('north', 'south') else d, h) for s in SIDES}, 'up': up, 'down': flat(w, d, ENDER[1])}, None


def pearl(a, b):
    """The feed's end. The dish faces the player, so its front is the side everyone sees: the lightest."""
    name, a, b, faces, rot = gem('pearl', a, b)
    return name, a, b, {**faces, 'north': np.array([[rgb(ENDER[5]), rgb(ENDER[4])], [rgb(ENDER[4]), rgb(ENDER[3])]], np.uint8)}, rot


def parts(t):
    pole = lambda name, y0, y1, ramp, k=4: cube(name, (7, y0, 7), (9, y1, 9), ramp, k)
    foot = [collar(t, {1: COP}.get(t, BRA))]
    if t == 1:
        return dict(body=foot + [pole('mast', 15, 28, COP), pole('tip', 28, 29, BRA)] + [cube(f'turn_{i}', (6, y, 6), (10, y + 1, 10), COP) for i, y in enumerate((18, 20, 22))])
    if t == 2:
        out = foot + [pole('sleeve', 15, 19, BRA)]; y = 19
        for i, (x, by) in enumerate(((3, 21), (4, 25), (5, 29))):
            out += [pole(f'mast_{i}', y, by, AND, 3), cube(f'bar_{i}', (x, by, 7), (16 - x, by + 1, 9), BRA, 4)]; y = by + 1
        return dict(body=out)
    if t == 3:
        return dict(body=foot + [pole('mast', 15, 20, IRON, 3)],
                    yoke=[cube('turntable', (6, 20, 6), (10, 22, 10), BRA, 3), cube('arm', (7, 22, 8), (9, 28, 10), IRON, 3)],
                    dish=[cube('plate', (4, 23, 6), (12, 31, 7), BRA, 2, north=dish(8), south=back(8)),
                          cube('rim_top', (5, 31, 5), (11, 32, 7), BRA, 4), cube('rim_bottom', (5, 22, 5), (11, 23, 7), BRA, 3),
                          cube('rim_west', (3, 24, 5), (4, 30, 7), BRA, 3), cube('rim_east', (12, 24, 5), (13, 30, 7), BRA, 3),
                          cube('hub', (6, 25, 7), (10, 29, 8), IRON, 2), cube('feed', (7.5, 26.5, 2), (8.5, 27.5, 6), BRA, 3), pearl((7, 26, 0), (9, 28, 2))])
    return dict(body=foot + [pole('mast', 15, 20, BRA)],
                hoop=[cube('hoop_bottom', (5, 20, 7), (11, 21, 9), BRA, 3), cube('hoop_top', (5, 30, 7), (11, 31, 9), BRA, 4),
                      cube('hoop_west', (4, 21, 7), (5, 30, 9), BRA, 3), cube('hoop_east', (11, 21, 7), (12, 30, 9), BRA, 3)],
                crystal=[gem('core', (6, 24, 6), (10, 27, 10)), gem('spindle', (7, 22, 7), (9, 29, 9))])


def bbmodel(name, groups):
    """The .bbmodel of the named groups of cubes, their paintings packed in one texture."""
    uid = lambda n: str(uuid.uuid5(uuid.NAMESPACE_URL, f'create_rc/{name}/{n}'))
    faces = sorted(((n, f, a) for els in groups.values() for n, _, _, fs, _ in els for f, a in fs.items()), key=lambda v: (-v[2].shape[0], -v[2].shape[1]))
    sheet = Image.new('RGBA', (SIZE, SIZE)); x = y = row = 0; seen, uv = {}, {}
    for n, f, a in faces:
        h, w = a.shape[:2]; key = (h, w, a.tobytes())
        if key not in seen:
            if x + w > SIZE: x, y, row = 0, y + row, 0
            assert y + h <= SIZE, 'atlas full'
            sheet.paste(Image.fromarray(np.ascontiguousarray(a)), (x, y)); seen[key] = [x, y, x + w, y + h]; x += w; row = max(row, h)
        uv[n, f] = seen[key]
    b = io.BytesIO(); sheet.save(b, 'PNG', optimize=True)
    elements = [dict(name=n, box_uv=False, rescale=False, locked=False, **{'from': list(p), 'to': list(q)}, autouv=0, color=0, origin=[8, 8, 8],
                     faces={f: dict(uv=uv[n, f], texture=0, **({'tint': 0} if g in TINTED else {})) for f in fs}, type='cube', uuid=uid(n)) for g, els in groups.items() for n, p, q, fs, _ in els]
    outliner = [dict(name=g, origin=[8, 27, 8] if g == 'dish' else [8, 8, 8], color=0, uuid=uid('group ' + g), export=True, isOpen=True, visibility=True, autouv=0,
                     children=[uid(e[0]) for e in els]) for g, els in groups.items()]
    texture = dict(name=name + '.png', folder='block', namespace='create_rc', id='0', particle=True, render_mode='default', visible=True, internal=True, saved=False,
                   uuid=uid(name), source='data:image/png;base64,' + base64.b64encode(b.getvalue()).decode())
    return dict(meta=dict(format_version='4.10', model_format='java_block', box_uv=False), name=name, model_identifier=name, visible_box=[1, 2, 0],
                resolution=dict(width=SIZE, height=SIZE), elements=elements, outliner=outliner, textures=[texture])


def board(cell=300):
    from antenna_study import build, render, unit
    im = Image.new('RGB', (cell * 4, cell * 2), (54, 57, 64))
    for t in (1, 2, 3, 4):
        qs = build(unit + [(f'create_rc:block/new_rcu_antenna_t{t}_full', (0, 0, 0))])
        for r, v in enumerate(('3/4', '3/4 costas')): im.paste(render(qs, v, cell, scale=cell / 34, centre=(8, 15, 8)), ((t - 1) * cell, r * cell))
    im.save(DIR.parents[1] / 'docs/polimento/img/new_rcu_antennas.png', optimize=True)


if __name__ == '__main__':
    if '--board' in sys.argv: sys.exit(board())
    files = {t: DIR / f'new_rcu_antenna_t{t}.bbmodel' for t in (1, 2, 3, 4)}
    old = [f.name for f in files.values() if f.exists()]
    if old and '--force' not in sys.argv: sys.exit(f'{old} exist; edit them in Blockbench, or pass --force to start over')
    for t, f in files.items(): f.write_text(json.dumps(bbmodel(f'new_rcu_antenna_t{t}', {**parts(t), 'led': leds()})), encoding='utf8', newline='\n')
