"""Where the GPS module sits on the new RCU: today's place and three alternatives. Offline study, not game assets.

    python blockbench/tools/gps_study.py

Writes docs/polimento/img/gps-estudo.png and prints how much of each module is seen walking around the block.
"""
import json, math
import numpy as np
from PIL import Image, ImageDraw
from rcu_study import BRA, DARK, ROOT, RED, STUDY, plate, rgb, write
from review_sheets import FONT, build
from model_review import render, VIEWS

B = 'create_rc:block/'
CREAM = ['D4C2A4', 'EEE4CE']
SIDES = ('north', 'east', 'south', 'west')
part = lambda n: (B + n, (0, 0, 0))
ANTENNAS = {'sem antena': [part('new_remote_control_unit_dipoles')], **{f'T{t}': [part(f'rcu_antenna_t{t}'), part(f'rcu_antenna_t{t}_led')] +
            ([(B + 'rcu_antenna_t4_ring', (0, h, 0)) for h in (19.5, 22.5, 25.5)] if t == 4 else []) for t in range(1, 5)}}


def flat(w, h, c): a = np.empty((h, w, 3), np.uint8); a[:] = rgb(c); return a


def side(w):
    a = flat(w, 1, BRA[2]); a[0, 1:max(2, w // 2)] = rgb(BRA[4]); a[0, -1] = rgb(BRA[1]); return a


def face(n, hole):
    """Brass rim, lit from the top left, around a cream dial; the ring's dial is one pixel wide, around the dome."""
    a = flat(n, n, CREAM[1]); a[0] = a[:, 0] = rgb(BRA[4]); a[-1] = a[:, -1] = rgb(BRA[2]); a[0, 1:n // 2] = rgb(BRA[5])
    if hole:
        for i in (3, 4): a[1, i] = a[-2, i] = a[i, 1] = a[i, -2] = rgb(CREAM[0])
    return a


def module(name, x, z, n, hole, turn):
    """The case, one cube a pixel high, and the pointer turned about the dial's centre as the sublevel turns."""
    cx, cz = x + n / 2, z + n / 2; faces = {s: side(n) for s in SIDES}; faces['up'] = face(n, hole)
    red, cream = RED[True][1], CREAM[0]
    if hole: a, b, up = (cx - 1, 12.5, cz - 3.9), (cx + 1, 13.5, cz - 2.9), flat(2, 1, red)
    else: a, b, up = (cx - .5, 12.5, cz - 1.5), (cx + .5, 13.5, cz + 1.5), np.concatenate([flat(1, 2, red), flat(1, 1, cream)])
    w, d = up.shape[1], up.shape[0]
    pointer = {'up': up, 'north': flat(w, 1, red), 'south': flat(w, 1, red if hole else cream), 'east': flat(d, 1, red), 'west': flat(d, 1, red)}
    cubes = [('case', (x, 12, z), (x + n, 13, z + n), faces), ('pointer', a, b, pointer)]
    if hole:  # the ring's south mark: when the antenna hides one end, the other shows
        end = flat(2, 1, DARK[0]); cubes.append(('south_mark', (cx - 1, 12.5, cz + 2.9), (cx + 1, 13.5, cz + 3.9), dict(up=end, north=end, south=end, east=end[:, :1], west=end[:, :1])))
    ps = write('gps_' + name, cubes)
    f = STUDY / f'estudo/models/gps_{name}.json'; j = json.loads(f.read_text())
    for e in j['elements'][1:]: e['rotation'] = dict(angle=turn, axis='y', origin=[cx, 13, cz])
    f.write_text(json.dumps(j))
    return ps


def seen(gps, others):
    """Share of the module's top that shows, over eight directions, from a standing player's height about two blocks away."""
    out = []
    for k in range(8):
        t = math.radians(k * 45 + 22.5); v = (math.cos(t), math.tan(math.radians(25)), math.sin(t))
        mark = [{**q, 'tex': np.full_like(q['tex'], 255) * np.array([1, 0, 1, 1], np.uint8), 'n': q['n']} for q in gps]
        dark = [{**q, 'tex': np.where(q['tex'][..., 3:] > 25, np.array([0, 60, 0, 255], np.uint8), np.uint8(0))} for q in others]
        tops = [q for q in mark if q['n'][1] > .9]; rest = [{**q, 'tex': np.full_like(q['tex'], 60)} for q in mark if q['n'][1] <= .9]
        count = lambda qs: int((np.array(render(qs, v, 420, scale=18, centre=(8, 13, 8)))[..., 0] > 150).sum())
        out.append(100 * count(tops + rest + dark) / max(1, count(tops + rest)))
    return out


if __name__ == '__main__':
    turn = 30
    now = [part('rcu_gps'), part('rcu_gps_needle')]
    options = {'Atual': now, 'A · Canto alinhado': module('a', 10, 10, 4, False, turn), 'B · Junto da antena': module('b', 6, 10, 4, False, turn),
               'C · Anel de rumo': module('c', 4, 4, 8, True, turn)}
    body = [part('new_remote_control_unit')]
    for n, g in options.items():
        gps = build(g); all_ = {a: seen(gps, build(body + p)) for a, p in ANTENNAS.items()}
        flat_ = [v for r in all_.values() for v in r]
        print(n, 'media', round(sum(flat_) / len(flat_)), 'pior', round(min(flat_)), {a: (round(sum(r) / 8), round(min(r))) for a, r in all_.items()})
    cell = 300; rows = (('Com a T2, lado do canto', 'T2', (.62, .62, .78)), ('Com a T3, lado oposto', 'T3', (-.62, .62, -.78)), ('Topo, sem antena', 'sem antena', 'topo'))
    im = Image.new('RGB', (cell * 4, (cell + 26) * 3 + 30), (54, 57, 64)); d = ImageDraw.Draw(im)
    for i, (n, g) in enumerate(options.items()):
        d.text((i * cell + 10, 6), n, (240, 240, 240), FONT)
        for r, (label, a, v) in enumerate(rows):
            y = 30 + r * (cell + 26)
            im.paste(render(build(body + ANTENNAS[a] + g), v, cell, scale=13 if v != 'topo' else 16, centre=(8, 13, 8)), (i * cell, y + 22))
            if i == 0: d.text((10, y + 2), label, (180, 180, 180), FONT)
    im.save(ROOT / 'docs/polimento/img/gps-estudo.png', optimize=True)
