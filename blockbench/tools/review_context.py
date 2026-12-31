"""Context, distance, state and icon sheets. Sheets that show Create assets go to runs/visual-review (outside Git)."""
import io
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from model_review import ROOT, render, texture, quads, asset, model
from review_sheets import PIECES, REFS, build, B, I
LOCAL, IMG = ROOT / 'runs/visual-review', ROOT / 'docs/polimento/img'
F = ImageFont.load_default(15); BG = (54, 57, 64)
O = (0, 0, 0)


def row(items, cell, k, view='3/4', centre=(8, 11, 8), up=1):
    im = Image.new('RGB', (cell * up * len(items), cell * up + 24), BG); d = ImageDraw.Draw(im)
    for n, (name, ps) in enumerate(items):
        t = render(build(ps), view, cell, scale=k, centre=np.array(centre, float))
        im.paste(t.resize((cell * up,) * 2, 0), (n * cell * up, 24)); d.text((n * cell * up + 6, 4), name, (225, 225, 225), F)
    return im


def stack(rows):
    im = Image.new('RGB', (max(r.width for r in rows), sum(r.height for r in rows)), BG); y = 0
    for r in rows: im.paste(r, (0, y)); y += r.height
    return im


def icon(rid, up=8):
    a = Image.fromarray(texture(rid)); a = a.resize((a.width * up * 16 // a.width,) * 2, 0)
    bg = Image.new('RGBA', a.size, (139, 139, 139, 255)); bg.alpha_composite(a); return bg.convert('RGB')


ref = lambda n: (n, [(REFS[n], O)])
p = lambda n, lab=None: (lab or n, PIECES[n])
# same scale beside Create, large and at the size of a block four blocks away in a 1080p window at FOV 70 (about 190 px)
big = [ref('redstone_link'), p('remote_control_unit'), ref('laser_sensor'), p('fpv_camera'), ref('content_observer'), ref('altitude_sensor')]
row(big, 200, 7.5).save(LOCAL / 'contexto-blocos.png', optimize=True)
ants = [p(n) for n in ('copper_antenna', 'brass_antenna', 'dish_antenna', 'ender_antenna')]
stack([row([('steam_whistle (Create)', [(REFS['steam_whistle'], O)])] + ants, 300, 7.5, centre=(8, 16, 8)), row([('steam_whistle (Create)', [(REFS['steam_whistle'], O)])] + ants, 100, 2.5, centre=(8, 16, 8), up=3)]).save(LOCAL / 'contexto-antenas.png')
ctr = [ref('linked_controller')] + [p(n) for n in ('basic_controller', 'intermediate_controller', 'advanced_controller')]
stack([row(ctr, 360, 15, centre=(8, 3, 8)), row(ctr, 360, 15, view='topo', centre=(8, 3, 6))]).save(LOCAL / 'contexto-controles.png')
# states
bound = lambda i: [(I + i + '/full', O)]
def tex_swap(ps, a, b):
    qs = build(ps); return [{**q, 'tex': texture(q['tid'].replace(a, b)) if q['tid'].endswith(a) else q['tex']} for q in qs]
im = Image.new('RGB', (200 * 5, 224 * 2), BG); d = ImageDraw.Draw(im)
pairs = [('RCU', build(PIECES['remote_control_unit']), build(PIECES['remote_control_unit_powered'])), ('Camera', build(PIECES['fpv_camera']), build(PIECES['fpv_camera_observing']))]
pairs += [(t, build(PIECES[i]), tex_swap(PIECES[i], i, i + '_bound')) for t, i in (('T1', 'basic_controller'), ('T3', 'advanced_controller'))]
pairs += [('Goggles', build(PIECES['fpv_goggles']), tex_swap(PIECES['fpv_goggles'], 'fpv_goggles_worn', 'fpv_goggles_worn_bound'))]
for n, (t, off, on) in enumerate(pairs):
    for r, (qs, s) in enumerate(((off, 'repouso'), (on, 'ativo'))):
        im.paste(render(qs, '3/4', 200), (n * 200, r * 224 + 24)); d.text((n * 200 + 6, r * 224 + 4), f'{t} {s}', (225, 225, 225), F)
im.save(IMG / 'estados.png', optimize=True)
# icons
ours = ['basic_controller_icon', 'basic_controller_icon_bound', 'intermediate_controller_icon', 'advanced_controller_icon', 'fpv_goggles_icon', 'fpv_goggles_icon_bound', 'copper_antenna', 'brass_antenna', 'dish_antenna', 'ender_antenna', 'gps_module']
theirs = ['create:item/goggles', 'create:item/electron_tube', 'create:item/precision_mechanism', 'create:item/wrench', 'create:item/transmitter', 'create:item/brass_hand', 'minecraft:item/compass_00', 'create:item/crafting_blueprint']
def icons(names, pre=''):
    im = Image.new('RGB', (150 * len(names), 190), BG); d = ImageDraw.Draw(im)
    for n, r in enumerate(names):
        rid = r if ':' in r else I + r
        im.paste(icon(rid), (n * 150 + 10, 24)); im.paste(icon(rid, 2), (n * 150 + 10, 156)); d.text((n * 150 + 6, 4), r.split('/')[-1].replace('controller', 'ctrl').replace('intermediate', 'interm')[:19], (225, 225, 225), F)
    return im
icons(ours).save(IMG / 'icones.png'); stack([icons(ours), icons([t for t in theirs if asset(t, 'textures', '.png')])]).save(LOCAL / 'icones-create.png')
# gui look of block items: 48 px = GUI scale 3
gui = (-.612, .5, -.612)
its = [('remote_control_unit', PIECES['remote_control_unit']), ('fpv_camera', PIECES['fpv_camera'])] + [(n, [(REFS[n], O)]) for n in ('redstone_link', 'content_observer', 'linked_controller', 'mechanical_pump')]
row(its, 48, 1.88, view=gui, centre=(8, 8, 8), up=4).save(LOCAL / 'gui-blocos.png')
# closed vs open
row([(f'{t} aberto' if t != 'T1' else 'T1 (mastro dobrado)', PIECES[i + '_open']) for t, i in (('T1', 'basic_controller'), ('T2', 'intermediate_controller'), ('T3', 'advanced_controller'))], 420, 9, centre=(8, 3, -2)).save(IMG / 'controles-abertos.png')

# selection against mesh: share of the selection volume that is empty (0.5 px cells)
def solid(ps, boxes=None):
    g = np.zeros((32, 64, 32), bool)
    for x0, y0, z0, x1, y1, z1 in boxes or [(*e['from'], *e['to']) for r, o in ps for e in model(r)[0]]:
        g[round(x0 * 2):round(x1 * 2), round(y0 * 2):round(y1 * 2), round(z0 * 2):round(z1 * 2)] = True
    return g
rcu = [(0, 0, 0, 16, 4, 16), (1, 4, 1, 15, 7, 15), (0, 7, 0, 16, 12, 16), (6, 12, 6, 10, 14, 10), (2, 12, 7, 4, 16, 9), (12, 12, 7, 14, 16, 9)]
s = solid(None, rcu)
for n in ('remote_control_unit', 'rcu_gps', 'copper_antenna', 'brass_antenna', 'dish_antenna', 'ender_antenna'):
    m = solid(PIECES[n]); print(n, 'malha', m.sum() / 8, 'px3; selecionado vazio', (s & ~m).sum() / 8, '; malha fora da selecao', (m & ~s).sum() / 8)
