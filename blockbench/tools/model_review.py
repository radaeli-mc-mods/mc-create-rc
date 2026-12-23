"""Offline review of block and item models: orthographic sheets and metrics from the same JSON and PNG the game loads.

Not in-game evidence. Models are read from src/main/resources; Create and Simulated models, used only as a ruler, are
read from the jars passed in CREATE_JARS (os.pathsep separated) and never written to the repository.
"""
import io, json, math, os, zipfile
from functools import lru_cache
from pathlib import Path
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / 'src/main/resources/assets'
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
NORMAL = {'down': (0, -1, 0), 'up': (0, 1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0)}
VIEWS = {'3/4': (-.62, .55, -.78), '3/4 costas': (.62, .5, .78), 'frente (N)': (0, 0, -1), 'lado (O)': (-1, 0, 0),
         'topo': (0, 1, 0), 'fundo': (0, -1, 0)}


@lru_cache(None)
def jars():
    out = []
    for p in filter(None, os.environ.get('CREATE_JARS', '').split(os.pathsep)):
        z = zipfile.ZipFile(p); out.append(z)
        out += [zipfile.ZipFile(io.BytesIO(z.read(n))) for n in z.namelist() if n.startswith('META-INF/jarjar/') and n.endswith('.jar')]
    return out


def asset(rid, kind, ext):
    ns, path = rid.split(':') if ':' in rid else ('minecraft', rid)
    for root in (RES, *map(Path, filter(None, os.environ.get('REVIEW_ASSETS', '').split(os.pathsep)))):  # studies live outside src
        f = root / ns / kind / (path + ext)
        if f.exists(): return f.read_bytes()
    for z in jars():
        try: return z.read(f'assets/{ns}/{kind}/{path}{ext}')
        except KeyError: pass
    return None


@lru_cache(None)
def texture(rid):
    raw = asset(rid, 'textures', '.png')
    if raw is None: return np.full((16, 16, 4), (255, 0, 255, 255), np.uint8)
    a = np.array(Image.open(io.BytesIO(raw)).convert('RGBA'))
    return a[:a.shape[1]] if a.shape[0] > a.shape[1] and a.shape[0] % a.shape[1] == 0 else a


def model(rid):
    tex, elements, display = {}, None, {}
    while rid and not rid.startswith('builtin'):
        raw = asset(rid, 'models', '.json')
        if raw is None: break
        j = json.loads(raw)
        tex = {**j.get('textures', {}), **tex}; display = {**j.get('display', {}), **display}
        if elements is None and j.get('elements'): elements = j['elements']
        rid = j.get('parent')
    def res(k):
        for _ in range(9):
            if isinstance(k, dict): k = k.get('sprite', '')
            if not k.startswith('#'): return k
            k = tex.get(k[1:], 'missing')
        return 'missing'
    return elements or [], res, display


def default_uv(f, a, b):
    x, y, z = a; X, Y, Z = b
    return {'down': (x, 16 - Z, X, 16 - z), 'up': (x, z, X, Z), 'north': (16 - X, 16 - Y, 16 - x, 16 - y),
            'south': (x, 16 - Y, X, 16 - y), 'west': (z, 16 - Y, Z, 16 - y), 'east': (16 - Z, 16 - Y, 16 - z, 16 - y)}[f]


def corners(f, a, b):  # top-left, top-right, bottom-left of the texture as seen from outside
    x, y, z = a; X, Y, Z = b
    return {'down': ((x, y, Z), (X, y, Z), (x, y, z)), 'up': ((x, Y, z), (X, Y, z), (x, Y, Z)),
            'north': ((X, Y, z), (x, Y, z), (X, y, z)), 'south': ((x, Y, Z), (X, Y, Z), (x, y, Z)),
            'west': ((x, Y, z), (x, Y, Z), (x, y, z)), 'east': ((X, Y, Z), (X, Y, z), (X, y, Z))}[f]


def quads(rid, offset=(0, 0, 0)):
    els, res, _ = model(rid); out = []
    for i, e in enumerate(els):
        a, b = np.array(e['from'], float), np.array(e['to'], float)
        R, org, sc = np.eye(3), np.zeros(3), np.ones(3)
        r = e.get('rotation')
        if r and r.get('angle'):
            t = math.radians(r['angle']); c, s = math.cos(t), math.sin(t); k = 'xyz'.index(r['axis'])
            R = [np.array([[1, 0, 0], [0, c, -s], [0, s, c]]), np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]]), np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])][k]
            org = np.array(r['origin'], float)
            if r.get('rescale'): sc = np.full(3, 1 / math.cos(t)); sc[k] = 1
        for f, d in e.get('faces', {}).items():
            p = [R @ ((np.array(q) - org) * sc) + org + offset for q in corners(f, a, b)]
            tex = texture(res(d['texture'])); th, tw = tex.shape[:2]
            u0, v0, u1, v1 = d.get('uv') or default_uv(f, a, b)
            out.append(dict(el=i, name=e.get('name', ''), face=f, p=p, n=R @ np.array(NORMAL[f], float), uv=(u0 / 16, v0 / 16, u1 / 16, v1 / 16),
                            rot=d.get('rotation', 0), tex=tex, tid=res(d['texture']), size=tuple(np.linalg.norm(np.array(p[k]) - p[0]) for k in (1, 2)), tw=tw, th=th, rotated=bool(r and r.get('angle'))))
    return out


def sample(q, s, t):
    if q['rot'] == 90: s, t = t, 1 - s
    elif q['rot'] == 180: s, t = 1 - s, 1 - t
    elif q['rot'] == 270: s, t = 1 - t, s
    u0, v0, u1, v1 = q['uv']
    x = np.clip(((u0 + (u1 - u0) * s) * q['tw']).astype(int), 0, q['tw'] - 1)
    y = np.clip(((v0 + (v1 - v0) * t) * q['th']).astype(int), 0, q['th'] - 1)
    return q['tex'][y, x]


def shade(n):
    x, y, z = n * n
    return min(1, x * .6 + z * .8 + y * (1 if n[1] > 0 else .5))


def render(qs, view, size, scale=None, centre=None, bg=(54, 57, 64)):
    v = np.array(VIEWS[view] if isinstance(view, str) else view, float); v /= np.linalg.norm(v)
    up = np.array((0, 1, 0.)) if abs(v[1]) < .99 else np.array((0, 0, -1.)) * (1 if v[1] > 0 else -1)
    right = np.cross(up, v); right /= np.linalg.norm(right); up = np.cross(v, right)
    pts = np.array([c for q in qs for c in (*q['p'], q['p'][1] + q['p'][2] - q['p'][0])])
    s2 = np.stack([pts @ right, pts @ up], 1); lo, hi = s2.min(0), s2.max(0)
    mid = (lo + hi) / 2 if centre is None else np.array([np.dot(centre, right), np.dot(centre, up)])
    k = scale or .88 * size / max(hi - lo)
    img = np.empty((size, size, 3), np.uint8); img[:] = bg
    depth = np.full((size, size), -1e9)
    for q in qs:
        if np.dot(q['n'], v) <= 1e-6: continue
        P = [np.array(((np.dot(p, right) - mid[0]) * k + size / 2, size / 2 - (np.dot(p, up) - mid[1]) * k, np.dot(p, v))) for p in q['p']]
        A, B = P[1] - P[0], P[2] - P[0]
        det = A[0] * B[1] - A[1] * B[0]
        if abs(det) < 1e-9: continue
        cs = np.array([P[0], P[1], P[2], P[1] + B])
        x0, y0 = np.maximum(np.floor(cs[:, :2].min(0)).astype(int), 0); x1, y1 = np.minimum(np.ceil(cs[:, :2].max(0)).astype(int) + 1, size)
        if x0 >= x1 or y0 >= y1: continue
        X, Y = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
        dx, dy = X - P[0][0], Y - P[0][1]
        s, t = (dx * B[1] - dy * B[0]) / det, (A[0] * dy - A[1] * dx) / det
        z = P[0][2] + s * A[2] + t * B[2]
        m = (s >= 0) & (s < 1) & (t >= 0) & (t < 1) & (z > depth[y0:y1, x0:x1])
        if not m.any(): continue
        c = sample(q, s[m], t[m]); ok = c[:, 3] > 25
        yy, xx = np.nonzero(m); yy, xx = yy[ok] + y0, xx[ok] + x0
        img[yy, xx] = c[ok, :3] * shade(q['n']); depth[yy, xx] = z[m][ok]
    return Image.fromarray(img)


def tiles(q):
    """The face as painted: one sample per texel."""
    u0, v0, u1, v1 = q['uv']; w = max(1, round(abs(u1 - u0) * q['tw'])); h = max(1, round(abs(v1 - v0) * q['th']))
    if q['rot'] in (90, 270): w, h = h, w
    s, t = np.meshgrid((np.arange(w) + .5) / w, (np.arange(h) + .5) / h)
    return sample(q, s, t)


def metrics(qs):
    off, areas, cont, cols, bright, tot, sat = 0, 0, [], set(), 0, 0, []
    for q in qs:
        w, h = q['size']; u0, v0, u1, v1 = q['uv']; du, dv = abs(u1 - u0) * q['tw'], abs(v1 - v0) * q['th']
        if q['rot'] in (90, 270): du, dv = dv, du
        a = w * h; areas += a
        if min(w, h) > 0 and (abs(du / w - 1) > .02 or abs(dv / h - 1) > .02): off += a
        T = tiles(q).astype(float); o = T[..., 3] > 25; L = T[..., :3] @ (.299, .587, .114)
        for ax in (0, 1):
            d = np.abs(np.diff(L, axis=ax)); k = (o[1:] & o[:-1]) if ax == 0 else (o[:, 1:] & o[:, :-1]); cont += list(d[k])
        cols |= set(map(tuple, T[o][:, :3].astype(int)))
        lum = L[o]; bright += (lum > 190).sum(); tot += lum.size; sat += list(lum)
    # coplanar overlap of same-facing axis-aligned faces of different cubes
    cop = []
    flat = [q for q in qs if not q['rotated']]
    for i, a in enumerate(flat):
        for b in flat[i + 1:]:
            if a['face'] != b['face'] or a['el'] == b['el']: continue
            ax = int(np.argmax(np.abs(a['n'])))
            if abs(a['p'][0][ax] - b['p'][0][ax]) > 1e-3: continue
            A, B = [np.array([*q['p'], q['p'][1] + q['p'][2] - q['p'][0]]) for q in (a, b)]
            lo, hi = np.maximum(A.min(0), B.min(0)), np.minimum(A.max(0), B.max(0)); e = np.delete(hi - lo, ax)
            if (e > 1e-3).all(): cop.append((a['name'] or a['el'], b['name'] or b['el'], a['face'], round(float(e[0] * e[1]), 2)))
    c = np.array(cont) if cont else np.zeros(1)
    return dict(cubos=len({q['el'] for q in qs}), cores=len(cols), fora_1x1=round(float(100 * off / areas), 1), contraste=round(float(c.mean()), 1),
                degraus_fortes=round(100 * float((c > 40).mean()), 1), luz_media=round(float(np.mean(sat)), 1), claros=round(float(100 * bright / tot), 1), coplanares=cop)
