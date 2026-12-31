"""Exports a block, or a worn item, from its .bbmodel to the game's assets.

    python blockbench/tools/export_block.py blockbench/<piece>/<id>.bbmodel [--item]

Every embedded texture goes to textures/block. The first is the resting one; each other is a state, named <id>_<state>.
Outliner groups: "body" becomes models/block/<id>.json and one <id>_<state>.json per state, any other group
becomes <id>_<group>.json, drawn by a renderer, and <id>_full.json holds them all for the block's item. A group other than
"body" gets a file for a state only when that state paints it differently. --item writes to models/item and textures/item,
and its full models, one per state named in FULL_STATES, carry the .bbmodel's display for the item in the hand.
"""
import base64, io, json, sys
from pathlib import Path
import numpy as np
from PIL import Image

FULL_STATES = ('', '_bound')
ASSETS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/create_rc'


def main(source, kind):
    bb = json.loads(source.read_text(encoding='utf8')); name = source.stem
    k = 16 / bb['resolution']['width']; size = [bb['resolution']['width'], bb['resolution']['height']]
    names = [t['name'].removesuffix('.png') for t in bb['textures']]
    assert names[0] == name and all(n.startswith(name + '_') for n in names[1:]), names
    for n, t in zip(names, bb['textures']): (ASSETS / f'textures/{kind}/{n}.png').write_bytes(base64.b64decode(t['source'].split(',')[1]))
    paint = [np.array(Image.open(io.BytesIO(base64.b64decode(t['source'].split(',')[1]))).convert('RGBA')) for t in bb['textures']]
    cubes = {e['uuid']: e for e in bb['elements']}
    tidy = lambda v: int(v) if float(v).is_integer() else round(v, 4)

    def element(e):
        out = dict(name=e['name'], **{'from': [tidy(v) for v in e['from']], 'to': [tidy(v) for v in e['to']]})
        turned = [(a, r) for a, r in zip('xyz', e.get('rotation') or (0, 0, 0)) if r]
        if turned: out['rotation'] = dict(angle=turned[0][1], axis=turned[0][0], origin=e['origin'])
        out['faces'] = {f: dict(uv=[tidy(v * k) for v in d['uv']], texture='#0', **({'cullface': d['cullface']} if d.get('cullface') else {}),
                             **({'tintindex': d['tint']} if d.get('tint', -1) >= 0 else {}))
                        for f, d in e['faces'].items() if d.get('texture') is not None}
        return out

    def write(file, elements, texture, **more):
        tex = f'create_rc:{kind}/{texture}'
        (ASSETS / f'models/{kind}/{file}.json').write_text(json.dumps(dict(parent='minecraft:block/block', texture_size=size,
            textures={'0': tex, 'particle': tex}, elements=elements, **more), indent=2) + '\n', encoding='utf8', newline='\n')

    groups = {g['name']: [element(cubes[u]) for u in g['children']] for g in bb['outliner']}
    faces = {g['name']: [d['uv'] for u in g['children'] for d in cubes[u]['faces'].values() if d.get('texture') is not None] for g in bb['outliner']}
    differs = lambda g, i: any((paint[i][y0:y1, x0:x1] != paint[0][y0:y1, x0:x1]).any() for x0, y0, x1, y1 in ((min(u[0], u[2]), min(u[1], u[3]), max(u[0], u[2]), max(u[1], u[3])) for u in (list(map(int, v)) for v in faces[g])))
    for g, els in groups.items():
        for i, n in enumerate(names):
            if g == 'body': write(n, els, n, **({'display': bb['display']} if kind == 'item' and len(groups) == 1 else {}))
            elif i == 0 or differs(g, i): write(f'{name}_{g}' + n[len(name):], els, n)
    if kind == 'block' and len(groups) > 1: write(name + '_full', [e for els in groups.values() for e in els], name)
    if kind == 'item' and len(groups) > 1:
        for n in names:
            if n[len(name):] in FULL_STATES: write(f'{name}_full' + n[len(name):], [e for els in groups.values() for e in els], n, display=bb['display'])
    print(f'Exported {name}: {len(cubes)} cubes, states {names[1:]}, groups {list(groups)}')


main(Path(sys.argv[1]), 'item' if '--item' in sys.argv else 'block')
