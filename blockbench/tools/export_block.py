"""Exports a block's preview from its .bbmodel to the game's assets.

    python blockbench/tools/export_block.py blockbench/<piece>/new_<id>.bbmodel

Every embedded texture goes to textures/block. The first is the resting one; each other is a state, named new_<id>_<state>.
Outliner groups: "body" becomes models/block/new_<id>.json and one new_<id>_<state>.json per state, any other group
becomes new_<id>_<group>.json, drawn by a renderer, and new_<id>_full.json holds them all for the item.
"""
import base64, json, sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/create_rc'


def main(source):
    bb = json.loads(source.read_text(encoding='utf8')); name = source.stem
    k = 16 / bb['resolution']['width']; size = [bb['resolution']['width'], bb['resolution']['height']]
    names = [t['name'].removesuffix('.png') for t in bb['textures']]
    assert names[0] == name and all(n.startswith(name + '_') for n in names[1:]), names
    for n, t in zip(names, bb['textures']): (ASSETS / f'textures/block/{n}.png').write_bytes(base64.b64decode(t['source'].split(',')[1]))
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

    def write(file, elements, texture):
        tex = 'create_rc:block/' + texture
        (ASSETS / f'models/block/{file}.json').write_text(json.dumps(dict(parent='minecraft:block/block', texture_size=size,
            textures={'0': tex, 'particle': tex}, elements=elements), indent=2) + '\n', encoding='utf8', newline='\n')

    groups = {g['name']: [element(cubes[u]) for u in g['children']] for g in bb['outliner']}
    for n in names: write(n, groups['body'], n)
    for g, els in groups.items():
        if g != 'body': write(f'{name}_{g}', els, name)
    write(name + '_full', [e for els in groups.values() for e in els], name)
    print(f'Exported {name}: {len(cubes)} cubes, states {names[1:]}, groups {list(groups)}')


main(Path(sys.argv[1]))
