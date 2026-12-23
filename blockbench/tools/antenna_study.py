"""The four antennas on the new RCU: today's and two families of alternatives. Offline study, not game assets.

    python blockbench/tools/antenna_study.py

Writes docs/polimento/img/antenas-estudo.png and prints the measures of each antenna and how far apart the tiers'
silhouettes are. Families: a = 1 px masts (centred on half units), b = 2 px masts on the grid.
"""
import itertools, json, sys
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image, ImageDraw
from rcu_study import AND, BRA, COP, RED, ROOT, STUDY, rgb, shares, write
from review_sheets import FONT, build
from model_review import metrics, render

B = 'create_rc:block/'
SIDES = ('north', 'east', 'south', 'west')
IRON = ['353438', '3F3E42', '494848', '4F4F4F', '595858', '676161', '757171']
CREAM = ['949188', 'B8AA92', 'D4C2A4', 'EEE4CE', 'F9F2DE']
QUARTZ, AETHER = ['C97A92', 'E8A6B8', 'F5C9D3'], ['7B4FD0', '5F9FA8', '86D4D6', 'B5F2EC', 'E6FFFB']
TILT = dict(angle=-22.5, axis='x', origin=[8, 22, 8])
unit = [(B + 'new_remote_control_unit', (0, 0, 0))]


def flat(w, h, c): a = np.empty((h, w, 3), np.uint8); a[:] = rgb(c); return a


def rod(w, h, ramp, k=3):
    """A vertical piece: one unbroken highlight down the lit side, the shadow only at its foot."""
    a = flat(w, h, ramp[k])
    if w > 1: a[:, 0] = rgb(ramp[k + 1]); a[:, -1] = rgb(ramp[k - 1])
    top = max(1, h // 3); a[:top, 0] = rgb(ramp[min(k + 2, len(ramp) - 1)])
    if h > 2: a[-1] = rgb(ramp[k - 2])
    return a


def bar(w, ramp, k=3):
    a = flat(w, 1, ramp[k]); a[0, 0] = rgb(ramp[k + 1]); a[0, -1] = rgb(ramp[k - 1])
    if w > 3: a[0, 1:w // 2] = rgb(ramp[min(k + 2, len(ramp) - 1)])
    return a


def cube(name, a, b, ramp, k=3, rot=None, **faces):
    """A cube of one material; whole-unit sizes give one texel per unit."""
    w, h, d = (round(q - p) for p, q in zip(a, b)); f = {}
    for s in SIDES:
        n = w if s in ('north', 'south') else d
        f[s] = bar(n, ramp, k) if h == 1 else rod(n, h, ramp, k)
    up = flat(w, d, ramp[k + 1]); up[0, :max(1, w // 2)] = rgb(ramp[min(k + 2, len(ramp) - 1)]); f['up'] = up; f['down'] = flat(w, d, ramp[k - 1])
    f.update(faces); return name, a, b, f, rot


def collar(tier, ramp):
    """The iron foot, the same on the four; the tier's pins are painted on its top, on two sides."""
    up = flat(4, 4, IRON[4]); up[0] = up[:, 0] = rgb(IRON[6])
    for i in range(tier): up[3, i] = up[0, 3 - i] = rgb(ramp[-1])
    side = bar(4, IRON, 2); return ('collar', (6, 14, 6), (10, 15, 10), dict(dict.fromkeys(SIDES, side), up=up, down=flat(4, 4, IRON[0])), None)


def leds():
    lit = flat(2, 1, RED[True][2]); lit[0, 1] = rgb(RED[True][1])
    return [(n, (7, 14, z), (9, 15, z + 1), dict(north=lit, south=lit, up=lit, down=lit, east=lit[:, :1], west=lit[:, :1]), None) for n, z in (('led_north', 5), ('led_south', 10))]


def dish(n):
    """The inside of the dish: two painted steps, darker in the middle, lit on the far lower side."""
    a = flat(n, n, CREAM[3]); a[0] = a[:, 0] = rgb(CREAM[2]); a[-1, 1:] = a[1:, -1] = rgb(CREAM[4])
    m = n // 2; a[m - 2:m + 2, m - 2:m + 2] = rgb(CREAM[2]); a[m - 2, m - 2:m + 2] = a[m - 2:m + 2, m - 2] = rgb(CREAM[1]); return a


def back(n):
    a = flat(n, n, IRON[3]); a[0] = rgb(IRON[5]); a[:, 0] = rgb(IRON[4]); a[-1] = a[:, -1] = rgb(IRON[1]); a[n // 2 - 1:n // 2 + 1, 1:-1] = rgb(BRA[2]); return a


def crystal(w, h):
    a = flat(w, h, AETHER[2]); a[:, 0] = rgb(AETHER[3]); a[:, -1] = rgb(AETHER[1]); a[-1] = rgb(AETHER[0]); a[0, :w // 2] = rgb(AETHER[4]); a[1, 0] = rgb(AETHER[4]); return a


def gem(name, a, b):
    w, h = b[0] - a[0], b[1] - a[1]; s = crystal(w, h); up = flat(w, w, AETHER[3]); up[0, :2] = rgb(AETHER[4])
    return name, a, b, dict(dict.fromkeys(SIDES, s), up=up, down=flat(w, w, AETHER[0])), dict(angle=45, axis='y', origin=[8, 24, 8])


def feed(a, b):
    """The feed arm: brass, with the only polished rose quartz of the set on its end."""
    w, h, d = (round(q - p) for p, q in zip(a, b)); e = flat(d, h, BRA[3]); e[0] = rgb(BRA[4]); w_, e_ = e.copy(), e.copy()
    w_[:, 0] = rgb(QUARTZ[1]); e_[:, -1] = rgb(QUARTZ[1]); u = flat(w, d, BRA[4]); u[0] = rgb(QUARTZ[2])
    dn = flat(w, d, BRA[1]); dn[-1] = rgb(QUARTZ[0])
    return 'feed', a, b, dict(north=flat(w, h, QUARTZ[2]), south=flat(w, h, BRA[1]), west=w_, east=e_, up=u, down=dn), TILT


def antenna(fam, t):
    m0, m1 = (7.5, 8.5) if fam == 'a' else (7, 9)
    pole = lambda name, y0, y1, ramp, k=3: cube(name, (m0, y0, m0), (m1, y1, m1), ramp, k)
    foot = [collar(t, {1: COP, 2: BRA, 3: BRA, 4: BRA}[t]), *leds()]
    if t == 1:
        if fam == 'a': return foot + [cube('base', (7, 15, 7), (9, 17, 9), COP), pole('mast', 17, 27, COP, 4), cube('tip', (7, 27, 7), (9, 28, 9), BRA, 4)]
        turns = [cube(f'turn_{i}', (6, y, 6), (10, y + 1, 10), COP, 3) for i, y in enumerate((18, 20, 22))]  # an open loading coil, as in the RCU's body
        return foot + [pole('mast', 15, 28, COP, 4), pole('tip', 28, 29, BRA, 4)] + turns
    if t == 2:
        z0, z1 = m0, m1; out = foot + [cube('sleeve', (7, 15, 7), (9, 19, 9), BRA, 4)]
        bars = ((4, 21), (5, 25), (6, 29)) if fam == 'a' else ((3, 21), (4, 25), (5, 29)); y = 19
        for i, (x, by) in enumerate(bars):
            out += [pole(f'mast_{i}', y, by, AND), cube(f'bar_{i}', (x, by, z0), (16 - x, by + 1, z1), BRA, 4)]; y = by + 1
        return out
    if t == 3:
        out = foot + [cube('mast', (7, 15, 7), (9, 20, 9), IRON), cube('support', (6, 20, 7), (10, 23, 9), BRA, 2)]
        if fam == 'a':
            out += [cube('back', (5, 23, 8), (11, 29, 9), IRON, 3, TILT, south=back(6)), cube('plate', (4, 22, 7), (12, 30, 8), BRA, 2, TILT, north=np.pad(dish(6), ((1, 1), (1, 1), (0, 0)), 'edge'))]
            out += [cube('rim_top', (4, 29, 6), (12, 30, 7), BRA, 4, TILT), cube('rim_bottom', (4, 22, 6), (12, 23, 7), BRA, 3, TILT),
                    cube('rim_west', (4, 23, 6), (5, 29, 7), BRA, 3, TILT), cube('rim_east', (11, 23, 6), (12, 29, 7), BRA, 3, TILT), feed((7.5, 25.5, 2), (8.5, 26.5, 7))]
        else:
            out += [cube('back', (5, 23, 8), (11, 29, 9), IRON, 3, TILT, south=back(6)), cube('plate', (4, 22, 7), (12, 30, 8), BRA, 2, TILT, north=dish(8), south=flat(8, 8, IRON[2]))]
            out += [cube('rim_top', (5, 30, 6), (11, 31, 8), BRA, 4, TILT), cube('rim_bottom', (5, 21, 6), (11, 22, 8), BRA, 3, TILT),
                    cube('rim_west', (3, 23, 6), (4, 29, 8), BRA, 3, TILT), cube('rim_east', (12, 23, 6), (13, 29, 8), BRA, 3, TILT), feed((7, 25, 3), (9, 26, 7))]
        return out
    mast = [cube('mast', (7, 15, 7), (9, 20, 9), BRA, 4)]
    if fam == 'a':   # a level ring on two claws, turning as one piece
        return foot + mast + [cube('arm', (4, 20, 7), (12, 21, 9), BRA, 3), cube('claw_west', (4, 21, 7), (5, 24, 9), BRA, 3), cube('claw_east', (11, 21, 7), (12, 24, 9), BRA, 3),
                cube('ring_north', (4, 24, 4), (12, 25, 5), BRA, 4), cube('ring_south', (4, 24, 11), (12, 25, 12), BRA, 4), cube('ring_west', (4, 24, 5), (5, 25, 11), BRA, 4),
                cube('ring_east', (11, 24, 5), (12, 25, 11), BRA, 4), gem('crystal', (6, 23, 6), (10, 26, 10)), gem('crystal_tip', (7, 22, 7), (9, 29, 9))]
    return foot + mast + [cube('hoop_bottom', (5, 20, 7), (11, 21, 9), BRA, 3), cube('hoop_top', (5, 30, 7), (11, 31, 9), BRA, 4), cube('hoop_west', (4, 21, 7), (5, 30, 9), BRA, 3),
            cube('hoop_east', (11, 21, 7), (12, 30, 9), BRA, 3), gem('crystal', (6, 24, 6), (10, 27, 10)), gem('crystal_tip', (7, 22, 7), (9, 29, 9))]


def place(fam, t, turn=0):
    if fam == 'now': return [(B + f'rcu_antenna_t{t}{s}', (0, 0, 0)) for s in ('', '_led')] + ([(B + 'rcu_antenna_t4_ring', (0, h, 0)) for h in (19.5, 22.5, 25.5)] if t == 4 else [])
    els = antenna(fam, t); name = f'antenna_{fam}{t}' + (f'_{turn}' if turn else ''); ps = write(name, [e[:4] for e in els])
    f = STUDY / f'estudo/models/{name}.json'; j = json.loads(f.read_text())
    for e, (n, *_, rot) in zip(j['elements'], els):
        if rot: e['rotation'] = rot
        elif turn and n.startswith(('hoop', 'ring', 'claw', 'arm')): e['rotation'] = dict(angle=turn, axis='y', origin=[8, 0, 8])
    f.write_text(json.dumps(j)); return ps


def measure(a):
    fam, t = a; own = build(place(fam, t)); m = metrics(own); els = {}
    for q in own: els.setdefault(q['el'], []).extend(q['size'])
    thin = sum(min(s) < .99 for s in els.values()); masks = []
    for v in ((-.62, .3, -.78), (.62, .3, .78), (0, .2, -1), (1, .2, 0)):  # a standing player's angles
        masks.append(np.abs(np.array(render(own, v, 160, scale=5, centre=(8, 22, 8)), int) - (54, 57, 64)).sum(-1) > 12)
    return a, dict(cubos=m['cubos'], finos=thin, fora=m['fora_1x1'], contraste=m['contraste'], cop=len(m['coplanares']), cor=shares(own)), np.stack(masks)


def picture(a): fam, t, cell = a; return render(build(unit + place(fam, t, 22.5 if t == 4 and fam != 'now' else 0)), '3/4', cell, scale=cell / 34, centre=(8, 15, 8))


if __name__ == '__main__':
    fams = [('now', 'Atual'), ('a', 'A · Fina, mastro de 1 px'), ('b', 'B · Robusta, mastro de 2 px')]; cell = 300; keys = [(f, t) for f, _ in fams for t in (1, 2, 3, 4)]
    with ProcessPoolExecutor(4) as pool:
        res = {a: (m, k) for a, m, k in pool.map(measure, keys)}; pics = dict(zip(keys, pool.map(picture, [(*k, cell) for k in keys])))
    for k in keys: print(*k, res[k][0])
    for f, _ in fams:
        iou = {f'T{a}/T{b}': round(100 * (res[f, a][1] & res[f, b][1]).sum() / (res[f, a][1] | res[f, b][1]).sum()) for a, b in itertools.combinations((1, 2, 3, 4), 2)}
        print(f, 'silhueta em comum %', iou)
    im = Image.new('RGB', (cell * 4, (cell + 26) * 3 + 100), (54, 57, 64)); d = ImageDraw.Draw(im)
    for r, (f, label) in enumerate(fams):
        y = r * (cell + 26); d.text((10, y + 4), label, (240, 240, 240), FONT)
        for t in (1, 2, 3, 4):
            im.paste(pics[f, t], ((t - 1) * cell, y + 26)); d.text(((t - 1) * cell + 262, y + 4), f'T{t}', (170, 170, 170), FONT)
            im.paste(pics[f, t].resize((66, 66), Image.LANCZOS).convert('L').convert('RGB'), (r * 400 + (t - 1) * 80 + 40, (cell + 26) * 3 + 6))
        d.text((r * 400 + 40, (cell + 26) * 3 + 76), label.split(' · ')[0] + ': de longe, sem cor', (170, 170, 170), FONT)
    im.save(ROOT / 'docs/polimento/img/antenas-estudo.png', optimize=True)
