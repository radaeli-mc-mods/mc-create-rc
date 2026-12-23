"""Three options for the FPV camera and three for the goggles (PLANO-REMODELAGEM-VISUAL, phase 3). Offline study.

    python blockbench/tools/fpv_study.py

Writes docs/polimento/img/camera-estudo.png and oculos-estudo.png and prints the measures. With CREATE_JARS set, also
the camera beside Create's own blocks, in runs/visual-review (outside Git).
"""
import math
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from antenna_study import IRON, SIDES, cube, flat
from rcu_study import AND, BRA, COP, DARK, RED, ROOT, WOOD, planks, plate, rgb, shares, slit, write
from review_sheets import FONT as PLAIN, build
from model_review import metrics, render

try: FONT = ImageFont.truetype('segoeui.ttf', 16)  # Pillow's own font has no accents
except OSError: FONT = PLAIN
LENS = ['13161D', '171B23', '20232A', '282C37', '333846', '464C5F']
BLUE = ['5059AB', '5371C6', '86A6E8']
C, G = 'create_rc:block/fpv_camera', 'create_rc:item/fpv_goggles_worn_'


# --- camera ---------------------------------------------------------------------------------------------------------
def glass(n):
    """The lens from the front: a dark rim, the pupil and one short reflection at the upper left."""
    a = flat(n, n, LENS[3]); a[0] = a[:, 0] = rgb(LENS[1]); a[-1] = a[:, -1] = rgb(LENS[4]); m = n // 2
    a[m - 1:m + 1, m - 1:m + 1] = rgb(LENS[0]); a[1, 1:n // 2] = rgb(BLUE[1]); a[2, 1] = rgb(BLUE[0])
    if n > 6: a[m - 2:m + 2, m - 2:m + 2] = rgb(LENS[1]); a[m - 1:m + 1, m - 1:m + 1] = rgb(LENS[0]); a[2, 1:3] = rgb(BLUE[0]); a[-2, -3:-1] = rgb(LENS[5])
    return a


def panel(w, h):
    """Dark wood in a plain 1 px andesite frame."""
    a = plate(w, h, AND, 3); a[1:-1, 1:-1] = planks(w - 2, h - 2); return a


def lamp(name, a, b, on):
    w, h, d = (q - p for p, q in zip(a, b)); f = {}
    for s, (x, y) in dict(north=(w, h), south=(w, h), east=(d, h), west=(d, h), up=(w, d), down=(w, d)).items():
        t = flat(x, y, RED[on][1]); t[0] = rgb(RED[on][2]); f[s] = t
    return name, a, b, f, None


def rim(lo, hi, z0, z1, t=1):
    """A copper ring with its corners cut, t px wide."""
    return [cube('rim_top', (lo + t, hi - t, z0), (hi - t, hi, z1), COP, 5), cube('rim_bottom', (lo + t, lo, z0), (hi - t, lo + t, z1), COP, 3),
            cube('rim_west', (lo, lo + t, z0), (lo + t, hi - t, z1), COP, 4), cube('rim_east', (hi - t, lo + t, z0), (hi, hi - t, z1), COP, 4)]


def bulkhead(on):
    rear = plate(16, 16, AND, 4)
    for y in (2, 13):
        for x in (2, 13): rear[y, x] = rgb(AND[0])
    side, edge = plate(2, 16, AND, 4), plate(16, 2, AND, 4)
    return ('bulkhead', (0, 0, 14), (16, 16, 16), dict(north=plate(16, 16, AND, 3), south=slit(rear, 1, on), east=side, west=side, up=edge, down=edge), None)


def dipole(a, b):
    """The mod's dipole: copper with a brass tip."""
    top = (a[0], b[1] - 1, a[2])
    return [cube('dipole', a, (b[0], b[1] - 1, b[2]), COP, 4), cube('dipole_tip', top, b, BRA, 4)]


def pane(n, z0, z1):
    lo, hi = 8 - n // 2, 8 + n // 2
    return cube('glass', (lo, lo, z0), (hi, hi, z1), LENS, 2, north=glass(n))


def camera(k, on):
    if k == 'a':    # the Laser Sensor's recipe: a framed wooden box with the lens on it
        p, q = panel(10, 12), panel(12, 10)
        body = ('body', (2, 2, 4), (14, 14, 14), dict(north=panel(12, 12), south=plate(12, 12, AND, 3), east=p, west=p, up=q, down=q), None)
        return [bulkhead(on), body, *rim(4, 12, 2, 4), pane(6, 3, 4), lamp('tally', (6, 12, 3), (10, 13, 4), on), *dipole((14, 8, 12), (16, 15, 14))]
    if k == 'b':    # the lens is the camera: a wide copper hood around an 8 px glass
        p, q = panel(8, 10), panel(10, 8)
        body = ('body', (3, 3, 6), (13, 13, 14), dict(north=plate(10, 10, AND, 2), south=plate(10, 10, AND, 3), east=p, west=p, up=q, down=q), None)
        return [bulkhead(on), body, *rim(2, 14, 1, 6, 2), pane(8, 3, 6), lamp('tally', (6, 14, 2), (10, 15, 4), on), *dipole((13, 8, 12), (15, 15, 14))]
    # a drone's camera: a small head held by a fork, with the coil showing behind it
    p, q = panel(8, 10), panel(10, 8); fork = []
    for n, x in (('west', 1), ('east', 13)):
        s = plate(10, 6, AND, 4); s[2:4, 3:5] = rgb(BRA[3]); s[2, 3] = rgb(BRA[5]); s[3, 4] = rgb(BRA[1])
        s_ = s[:, ::-1].copy()
        fork.append(('fork_' + n, (x, 5, 4), (x + 2, 11, 14), dict(west=s, east=s_, north=plate(2, 6, AND, 4), south=plate(2, 6, AND, 4), up=plate(2, 10, AND, 5), down=plate(2, 10, AND, 2)), None))
    body = ('body', (3, 3, 3), (13, 13, 11), dict(north=panel(10, 10), south=plate(10, 10, AND, 3), east=p, west=p, up=q, down=q), None)
    return [bulkhead(on), body, *fork, cube('coil', (5, 5, 11), (11, 11, 14), COP, 3), *rim(4, 12, 1, 3), pane(6, 2, 3), lamp('tally', (6, 13, 4), (10, 14, 6), on), *dipole((13, 11, 11), (15, 16, 13))]


# --- goggles --------------------------------------------------------------------------------------------------------
def lens(w, h, lit):
    a = flat(w, h, BLUE[0] if lit else LENS[1]); a[0, 0] = rgb(BLUE[2] if lit else BLUE[1])
    if lit: a[0, 1:] = rgb(BLUE[1])
    else: a[-1, -1] = rgb(LENS[3])
    return a


def leather(w, h, k=4):
    a = flat(w, h, WOOD[k]); a[0] = rgb(WOOD[k + 2]); a[-1] = rgb(WOOD[k - 2]) if h > 1 else a[-1]; return a


def belt(name, a, b):
    w, h, d = (q - p for p, q in zip(a, b))
    return name, a, b, dict(north=leather(w, h), south=leather(w, h), east=leather(d, h), west=leather(d, h), up=flat(w, d, WOOD[6]), down=flat(w, d, WOOD[2])), None


def strap(bound):
    r = RED[bound][2]; box = cube('radio', (2, 7, 5), (3, 10, 8), COP, 4)
    for f in ('west', 'north'): box[3][f][1, box[3][f].shape[1] // 2] = rgb(r)
    pack = cube('battery', (6, 7, 13), (10, 10, 14), IRON, 3); pack[3]['south'][1, 1:3] = rgb(r)
    return [belt('strap_west', (3, 8, 4), (4, 10, 12)), belt('strap_east', (12, 8, 4), (13, 10, 12)), belt('strap_back', (3, 8, 12), (13, 10, 13)), pack, box,
            cube('mast', (2, 10, 6), (3, 13, 7), COP, 4), cube('mast_tip', (2, 13, 6), (3, 14, 7), BRA, 5)]


def optic(k, bound, lit):
    r = RED[bound][2]
    if k == 'b':    # two round eyepieces on a leather bridge
        out = [belt('bridge', (7, 7, 3), (9, 9, 4))]
        for n, x in (('west', 3), ('east', 9)):
            f = plate(4, 4, COP, 4); f[1:3, 1:3] = lens(2, 2, lit); mid = f[1:3].copy()
            out += [cube(f'eye_{n}', (x, 7, 2), (x + 4, 9, 4), COP, 4, north=mid), cube(f'eye_{n}_top', (x + 1, 9, 2), (x + 3, 10, 4), COP, 5), cube(f'eye_{n}_bottom', (x + 1, 6, 2), (x + 3, 7, 4), COP, 3)]
        return out
    f = plate(10, 4, COP, 4); f[1:3, 1:4] = lens(3, 2, lit); f[1:3, 6:9] = lens(3, 2, lit); f[0, 7:9] = rgb(r)  # on the rim, beside the radio
    frame = cube('frame', (3, 6, 2), (13, 10, 3), COP, 4, north=f)
    return [frame, cube('back', (3, 6, 3), (13, 10, 4), IRON, 3)]


def head():
    skin, hair = 'B8836A', '4A3426'; face = flat(8, 8, skin); face[:2] = rgb(hair); face[2, 0] = face[2, -1] = rgb(hair); face[4, 1] = face[4, 6] = rgb('E8E4DC'); face[4, 2] = face[4, 5] = rgb('3E5A78'); face[6, 3:5] = rgb('8F5F4C')
    side = flat(8, 8, skin); side[:4] = rgb(hair); up = flat(8, 8, hair); shirt = '3E6A66'
    return [('head', (4, 4, 4), (12, 12, 12), dict(north=face, south=flat(8, 8, hair), east=side, west=side, up=up, down=flat(8, 8, skin)), None),
            ('body', (4, -4, 6), (12, 4, 10), dict(north=flat(8, 8, shirt), south=flat(8, 8, shirt), east=flat(4, 8, shirt), west=flat(4, 8, shirt), up=flat(8, 4, shirt), down=flat(8, 4, shirt)), None),
            *[(n, (x, -4, 6), (x + 4, 4, 10), dict(dict.fromkeys(SIDES, flat(4, 8, '35595A')), up=flat(4, 4, shirt), down=flat(4, 4, shirt)), None) for n, x in (('arm_w', 0), ('arm_e', 12))]]


def pose(qs, degrees, pivot, lift=(0, 0, 0)):
    """Turned about an x axis, as FpvGogglesLayer does, then moved."""
    t = math.radians(degrees); c, s = math.cos(t), math.sin(t); R = np.array([[1, 0, 0], [0, c, -s], [0, s, c]]); o = np.array(pivot, float)
    return [{**q, 'p': [R @ (np.array(p) - o) + o + lift for p in q['p']], 'n': R @ q['n'], 'rotated': True} for q in qs]


HINGE = dict(degrees=100, pivot=(0, 10, 4))                       # GogglesRig today
SLIDE = dict(degrees=18, pivot=(0, 6, 4), lift=(0, 3, 0))         # the lenses keep facing forward


def tagged(tag, qs): return [{**q, 'el': (tag, q['el'])} for q in qs]


def goggles(k, session):
    """The parts on the head, bound; the optic at rest or over the eyes with the lenses lit."""
    if k == 'now': o, s = build([(G + 'optic_bound', (0, 0, 0))]), build([(G + 'strap_bound', (0, 0, 0))])
    else:
        o = build(write(f'optic_{k}_{session}', [e[:4] for e in optic(k, True, session)])); s = build(write(f'strap_{k}', [e[:4] for e in strap(True)]))
    return tagged('o', o if session else pose(o, **(SLIDE if k == 'c' else HINGE))) + tagged('s', s), tagged('o', o) + tagged('s', s)


# --- boards ---------------------------------------------------------------------------------------------------------
CAMERAS = [('now', 'Atual'), ('a', 'A · Caixa com lente'), ('b', 'B · Lente grande'), ('c', 'C · Garfo de drone')]
GOGGLES = [('now', 'Atual'), ('a', 'A · Visor, dobradiça'), ('b', 'B · Dois aros, dobradiça'), ('c', 'C · Visor que desliza')]
EYE, EYE_BACK = (-.62, .18, -.78), (.62, .18, .78)


def cam(k, on): return build([(C + ('_observing' if on else ''), (0, 0, 0))]) if k == 'now' else build(write(f'camera_{k}{"_on" if on else ""}', [e[:4] for e in camera(k, on)]))


def change(a, b):
    """Texels of light seen straight from the front and from behind that differ between the states (100 px per texel)."""
    return {n: round((np.array(render(a, v, 200, 10, (8, 8, 8))) != np.array(render(b, v, 200, 10, (8, 8, 8)))).any(-1).sum() / 100) for n, v in (('frente', (0, 0, -1)), ('costas', (0, 0, 1)), ('lado', (1, 0, 0)))}


def job(a):
    kind, k, cell = a
    if kind == 'cam':
        off, on = cam(k, False), cam(k, True); s = cell / 27
        pics = [render(off, '3/4', cell, s, (8, 8, 8)), render(on, 'frente (N)', cell, cell / 20, (8, 8, 8)), render(on, '3/4 costas', cell, s, (8, 8, 8))]
        far = [render(on, v, 60, 2.2, (8, 8, 8)) for v in ('3/4', 'frente (N)', '3/4 costas')]; own, note = off, dict(muda=change(off, on))
    else:
        rest, own = goggles(k, False); live, _ = goggles(k, True); h = tagged('h', build(write('head', [e[:4] for e in head()]))); mid = (8, 6, 7); s = cell / 21
        pics = [render(rest + h, 'frente (N)', cell, s, mid), render(rest + h, EYE, cell, s, mid), render(live + h, 'frente (N)', cell, s, mid), render(live + h, EYE_BACK, cell, s, mid)]
        far = [render(q + h, v, 60, 2.6, mid) for q, v in ((rest, 'frente (N)'), (rest, EYE), (live, 'frente (N)'))]; note = {}
    m = metrics(own)
    return kind, k, pics, far, dict(cubos=m['cubos'], contraste=m['contraste'], fora=m['fora_1x1'], coplanares=len(m['coplanares']), quente_escuro=shares(own), **note)


def board(cols, rows, path, foot):
    cell = cols[0][1][0].width; n = len(rows); im = Image.new('RGB', (cell * len(cols), 30 + cell * n + 96), (54, 57, 64)); d = ImageDraw.Draw(im)
    for i, (label, pics, far) in enumerate(cols):
        for j, p in enumerate(pics): im.paste(p, (cell * i, 30 + cell * j))
        d.text((cell * i + 10, 8), label, (235, 235, 235), FONT)
        for j, p in enumerate(far): im.paste(p, (cell * i + 10 + 70 * j, 34 + cell * n))
    for j, r in enumerate(rows): d.text((10, 34 + cell * j), r, (150, 153, 160), FONT)
    d.text((10, 30 + cell * n + 72), foot, (170, 170, 170), FONT); im.save(path, optimize=True)


if __name__ == '__main__':
    cell = 300; jobs = [('cam', k, cell) for k, _ in CAMERAS] + [('gog', k, cell) for k, _ in GOGGLES]
    with ProcessPoolExecutor(4) as pool: res = {(a, k): r for a, k, *r in pool.map(job, jobs)}
    for key, (_, _, m) in res.items(): print(*key, m)
    img = ROOT / 'docs/polimento/img'; col = lambda kind, names: [(label, *res[kind, k][:2]) for k, label in names]
    board(col('cam', CAMERAS), ['parada', 'transmitindo', 'transmitindo, costas'], img / 'camera-estudo.png', 'Embaixo: transmitindo, visto de longe. Render offline, sem a luz do jogo.')
    board(col('gog', GOGGLES), ['em repouso', 'em repouso, 3/4', 'em sessão', 'em sessão, costas'], img / 'oculos-estudo.png', 'Embaixo: visto de longe, em repouso e em sessão. Render offline, cabeça só de referência.')
    refs = [(n, build([(r, (0, 0, 0))])) for n, r in (('Laser Sensor', 'simulated:block/laser_sensor/item'), ('Mechanical Pump', 'create:block/mechanical_pump/item'))]
    if all(q for _, q in refs):
        pic = lambda q: [render(q, v, 260, 260 / 27, (8, 8, 8)) for v in ('3/4', '3/4 costas')]
        board([(n, pic(q), []) for n, q in (refs[0], *((l, cam(k, False)) for k, l in CAMERAS[1:]), refs[1])], ['', ''], ROOT / 'runs/visual-review/camera-estudo-contexto.png', '')
