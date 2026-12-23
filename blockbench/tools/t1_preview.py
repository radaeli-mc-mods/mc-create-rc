"""First version of the T1 preview: basic_controller.bbmodel, repainted and with the mast seated in its hinge.

    python blockbench/tools/t1_preview.py [--force]
    node blockbench/export-transmitter.mjs blockbench/transmitter-t1/new_basic_controller.bbmodel

The .bbmodel it writes is the source from then on: without --force it refuses to run over an existing one.
Keeps every part name, pivot and control position. Texels the game reads from the bound texture (TransmitterControls
BASIC_SCREEN): body top (4,5) screen background, (7,5) lit screen, (6,1) signal bar.
"""
import base64, io, json, sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SRC, OUT = (ROOT / 'blockbench/transmitter-t1' / n for n in ('basic_controller.bbmodel', 'new_basic_controller.bbmodel'))
STRAP = ROOT / 'src/main/resources/assets/create_rc/textures/entity/new_transmitter_strap.png'
C = dict(a='#505351', b='#60635F', c='#707570', d='#828784', e='#8F9691', f='#9AA49D',      # andesite
         h='#3A2411', i='#442B15', j='#4F3118', k='#5A3E1E', l='#70522E',                    # wood, leather
         m='#904931', n='#A75A40', o='#B26247', p='#C87456', q='#D67B5B', r='#E3826C',       # copper
         s='#9E6947', t='#CEA05A', u='#F7CB6C', x='#2B2B2E', y='#3F3E42', z='#595858',       # brass, iron
         V='#171B23', W='#282C37', G='#5371C6', R='#460000', L='#FD0000')
rgb = lambda k: tuple(int(C[k][i:i + 2], 16) for i in (1, 3, 5)) + (255,)

SIDE12 = ['feeeeeeeeeed', 'bkkkkkkkkkkb', 'bjjjjjjjjjjb', 'ahhhhhhhhhha']
SIDE8 = [r[:4] + r[-4:] for r in SIDE12]
# Rows run from the antenna's edge (z 4) to the player's (z 12). One recess per group of controls.
TOP = ['fyyyeeeeyyyd',
       'eddddRRddddc',
       'eyyyddddyyyc',
       'eyxyddddyxyc',
       'eyyyppppyyyc',
       'eddpVWWWnddc',
       'eddpWWWWnddc',
       'dcccccccccca']
BOTTOM = ['hhhhhhhhhhhh'] + ['hjjjjjjjjjjh'] * 6 + ['hhhhhhhhhhhh']
CHEEK = ['oppooo', 'nnnnnn', 'nnnnnn', 'mmmmmm']
CAP = {'up': ['qqp', 'q*o', 'poo'], 'down': ['nnn'] * 3, **{f: ['nnn'] for f in ('north', 'east', 'south', 'west')}}
PAINT = {
    'body': {'north': SIDE12, 'south': SIDE12, 'east': SIDE8, 'west': SIDE8, 'up': TOP, 'down': BOTTOM},
    **{c: {'east': CHEEK, 'west': CHEEK, 'north': list('onnm'), 'south': list('onnm'), 'up': list('oppooo'), 'down': list('mmmmmm')}
       for c in ('cheek_west', 'cheek_east')},
    'ant_hinge': {'north': ['po', 'nm'], 'south': ['po', 'nm'], 'east': ['po', 'nm'], 'west': ['po', 'nm'], 'up': ['qp', 'po'], 'down': ['nm', 'mm']},
    'ant_mast': {'north': ['nnnoooonnnn'], 'south': ['nnnnoooonnn'], 'up': ['ooooppqpooo'], 'down': ['mmmmmmmmmmm'], 'east': ['n'], 'west': ['n']},
    'ant_tip': {'north': ['t'], 'south': ['t'], 'up': ['u'], 'down': ['s'], 'east': ['t'], 'west': ['u']},
    'stick_l_cap': CAP,
}


def main():
    if OUT.exists() and '--force' not in sys.argv: sys.exit(f'{OUT} exists; edit it in Blockbench, or pass --force to start over')
    bb = json.loads(SRC.read_text(encoding='utf8'))
    load = lambda t: Image.open(io.BytesIO(base64.b64decode(t['source'].split(',')[1]))).convert('RGBA')
    off = load(next(t for t in bb['textures'] if not t['name'].startswith('basic_controller_bound')))
    el = {e['name']: e for e in bb['elements']}
    # The hinge is a 2 px knuckle and the mast turns inside it: they share no plane at any angle.
    el['ant_hinge']['from'][2] = 2
    for n, x in zip(('north', 'east', 'south', 'west', 'up', 'down'), range(0, 12, 2)): el['ant_hinge']['faces'][n]['uv'] = [x, 16, x + 2, 18]
    for n in ('ant_mast', 'ant_tip'): el[n]['from'][2], el[n]['to'][2] = 2.5, 3.5
    px = off.load()
    for name, faces in PAINT.items():
        for face, rows in faces.items():
            u0, v0, u1, v1 = map(int, el[name]['faces'][face]['uv'])
            assert u0 < u1 and v0 < v1 and len(rows) == v1 - v0 and all(len(r) == u1 - u0 for r in rows), (name, face, rows)
            for y, r in enumerate(rows):
                for x, k in enumerate(r): px[u0 + x, v0 + y] = (0xEE, 0xE4, 0xCE, 255) if k == '*' else rgb(k)
    on = off.copy(); u, v = map(int, el['body']['faces']['up']['uv'][:2])
    for x, y in ((5, 1), (6, 1)): on.putpixel((u + x, v + y), rgb('L'))
    for x, y in ((5, 5), (6, 5), (7, 5), (4, 6), (5, 6), (6, 6), (7, 6)): on.putpixel((u + x, v + y), rgb('G'))
    for t in bb['textures']:
        lit = t['name'].startswith('basic_controller_bound'); b = io.BytesIO(); (on if lit else off).save(b, 'PNG')
        t['source'] = 'data:image/png;base64,' + base64.b64encode(b.getvalue()).decode()
        t['name'] = 'new_' + t['name']
        for k in ('path', 'relative_path'): t.pop(k, None)
    bb['display']['fixed'].update(rotation=[-90, 180, 0], translation=[0, 0, -5])  # upright on an item frame, not sunk into the wall
    bb['name'] = bb['model_identifier'] = 'new_basic_controller'
    OUT.write_text(json.dumps(bb), encoding='utf8', newline='\n')
    strap()


def strap():
    """Leather webbing and pad, steel lugs and iron buckles, in the columns TransmitterRenderer samples."""
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        web = 'h' + ('l' if y % 4 == 1 else 'j') + 'jh'
        pad = 'i' + ('l' if y % 4 == 1 else 'k') + 'ki'
        for x, k in enumerate(web + pad): im.putpixel((x, y), rgb(k))
        for x, c in enumerate(((0x75, 0x71, 0x71), (0xA8, 0xB3, 0xAB), (0x8F, 0x96, 0x91), (0x59, 0x58, 0x58))): im.putpixel((8 + x, y), (*c, 255))
        for x, k in enumerate('yzzy'): im.putpixel((12 + x, y), rgb(k))
    im.save(STRAP, optimize=True)


main()
