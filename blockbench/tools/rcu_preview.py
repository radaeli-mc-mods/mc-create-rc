"""First version of the RCU preview: option B of the study (rcu_study.py), "gabinete de madeira".

    python blockbench/tools/rcu_preview.py [--force]
    python blockbench/tools/export_block.py blockbench/remote-control-unit/new_remote_control_unit.bbmodel

The .bbmodel it writes is the source from then on: without --force it refuses to run over an existing one.
The crown's top stays at y 12 and the dome and the dipoles stay where they were, so antennas, GPS and DipoleMotion fit.
Faces another cube always covers are left out; the coil keeps none on top or below, where the lid and the cabinet are.
"""
import base64, io, json, sys, uuid
from pathlib import Path
import numpy as np
from PIL import Image
import rcu_study
from rcu_study import option

OUT = Path(__file__).resolve().parents[2] / 'blockbench/remote-control-unit/new_remote_control_unit.bbmodel'
SIZE = 64
HIDDEN = {'coil': ('up', 'down'), 'dome': ('down',), 'dipole_west': ('down',), 'dipole_east': ('down',)}
GROUPS = {'body': ('cabinet', 'coil', 'lid', 'dome'), 'dipoles': ('dipole_west', 'dipole_east')}


def pack(off, on):
    """One place in the atlas for each distinct pair of paintings, so both textures share the UVs."""
    faces = [(e[0], f, a, o[3][f]) for e, o in zip(off, on) for f, a in e[3].items() if f not in HIDDEN.get(e[0], ())]
    faces.sort(key=lambda t: (-t[2].shape[0], -t[2].shape[1]))
    sheets = [Image.new('RGBA', (SIZE, SIZE)) for _ in range(2)]; x = y = row = 0; seen, uv = {}, {}
    for name, f, a, b in faces:
        h, w = a.shape[:2]; key = (h, w, a.tobytes(), b.tobytes())
        if key not in seen:
            if x + w > SIZE: x, y, row = 0, y + row, 0
            assert y + h <= SIZE, 'atlas full'
            for s, p in zip(sheets, (a, b)): s.paste(Image.fromarray(np.ascontiguousarray(p)), (x, y))
            seen[key] = [x, y, x + w, y + h]; x += w; row = max(row, h)
        uv[name, f] = seen[key]
    return sheets, uv


def main():
    if OUT.exists() and '--force' not in sys.argv: sys.exit(f'{OUT} exists; edit it in Blockbench, or pass --force to start over')
    # In the game the study's wood went almost black in the shade: one step lighter. And one tone for the dome's collar.
    rcu_study.WOOD = ['301E0E', '3A2411', '442B15', '4F3118', '5A3E1E', '614B2E', '70522E', '7A5A34']
    off, on = option('b', False), option('b', True)
    for cubes in (off, on):
        collar = next(c for c in cubes if c[0] == 'dome')[3]['north']  # the same painting on the four sides
        collar[1] = rcu_study.rgb(rcu_study.BRA[2]); collar[1, 0] = rcu_study.rgb(rcu_study.BRA[3])
    sheets, uv = pack(off, on)
    uid = lambda n: str(uuid.uuid5(uuid.NAMESPACE_URL, 'create_rc/new_remote_control_unit/' + n))
    elements = [dict(name=n, box_uv=False, rescale=False, locked=False, **{'from': list(a), 'to': list(b)}, autouv=0, color=0, origin=[8, 8, 8],
                     faces={f: dict(uv=uv[n, f], texture=0, **({'cullface': 'down'} if n == 'cabinet' and f == 'down' else {})) for f in fs if (n, f) in uv},
                     type='cube', uuid=uid(n)) for n, a, b, fs in off]
    textures = []
    for i, (name, im) in enumerate(zip(('new_remote_control_unit', 'new_remote_control_unit_powered'), sheets)):
        b = io.BytesIO(); im.save(b, 'PNG', optimize=True)
        textures.append(dict(name=name + '.png', folder='block', namespace='create_rc', id=str(i), particle=i == 0, render_mode='default', visible=True,
                             internal=True, saved=False, uuid=uid(name), source='data:image/png;base64,' + base64.b64encode(b.getvalue()).decode()))
    outliner = [dict(name=g, origin=[8, 8, 8], color=0, uuid=uid('group ' + g), export=True, isOpen=True, visibility=True, autouv=0, children=[uid(n) for n in ns])
                for g, ns in GROUPS.items()]
    OUT.write_text(json.dumps(dict(meta=dict(format_version='4.10', model_format='java_block', box_uv=False), name='new_remote_control_unit',
                                   model_identifier='new_remote_control_unit', visible_box=[1, 1, 0], resolution=dict(width=SIZE, height=SIZE),
                                   elements=elements, outliner=outliner, textures=textures)), encoding='utf8', newline='\n')


main()
