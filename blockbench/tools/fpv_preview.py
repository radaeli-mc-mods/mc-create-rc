"""First version of the FPV previews: the camera held by a fork and the sliding goggles, options C of fpv_study.py.

    python blockbench/tools/fpv_preview.py [--force]
    python blockbench/tools/export_block.py blockbench/fpv-camera/new_fpv_camera.bbmodel
    python blockbench/tools/export_block.py blockbench/fpv-goggles/new_fpv_goggles_worn.bbmodel --item

The .bbmodel files it writes are the source from then on: without --force it refuses to run over an existing one.
Camera: nothing in front of z 0 (CameraPose.LENS_OFFSET), a flat plate at z 16 with its middle free for the FOV box, and
the boxes of CameraOutline. Goggles: groups strap (still), optic (moved by GogglesRig.Fit.SLIDING) and lens, which moves
with the optic and is drawn at full brightness over the eyes. Faces another cube always covers are left out.
"""
import base64, io, json, sys, uuid
from pathlib import Path
import numpy as np
from PIL import Image
import rcu_study
rcu_study.WOOD = ['301E0E', '3A2411', '442B15', '4F3118', '5A3E1E', '614B2E', '70522E', '7A5A34']  # as the RCU's preview: one step lighter
import fpv_study  # noqa: E402
from fpv_study import AND, BRA, COP, IRON, RED, camera, cube, flat, lens, rgb, strap  # noqa: E402

ROOT = Path(__file__).resolve().parents[2] / 'blockbench'
SIZE = 64
ALL = ('north', 'south', 'east', 'west', 'up', 'down')
HIDDEN = {'glass': ALL[1:], 'coil': ('north', 'south'), 'fork_west': ('south',), 'fork_east': ('south',), 'tally': ('down',), 'dipole': ('down', 'south', 'up'),
          'dipole_tip': ('down', 'south'), **{'rim_' + s: ('south',) for s in ('top', 'bottom', 'west', 'east')}}


def moved(e, dz): n, a, b, f, r = e; return n, (a[0], a[1], a[2] + dz), (b[0], b[1], b[2] + dz), f, r


def new_camera(on):
    els = {e[0]: e for e in camera('c', on)}
    rear = els['bulkhead'][3]['south']  # a sunken panel, as on Create's casings: shade above, light below
    rear[4:12, 3:13] = rgb(AND[3]); rear[4, 3:13] = rear[4:12, 3] = rgb(AND[1]); rear[11, 3:13] = rear[4:12, 12] = rgb(AND[5])
    wood = rcu_study.WOOD
    for f in ('north', 'east', 'west', 'up', 'down'):  # one seam in the boards, so that the wood reads as planks
        a = els['body'][3][f]; m = a.shape[1] // 2; a[1:-1, m] = rgb(wood[1]); a[1:-1, m - 1] = rgb(wood[6])
    for f in ('up', 'east', 'west', 'down'): els['coil'][3][f][:] = np.array([rgb(COP[c]) for c in (5, 2, 4)], np.uint8)[:, None] if f in ('up', 'down') else np.array([rgb(COP[c]) for c in (5, 2, 4)], np.uint8)[None]
    for n in ('dipole', 'dipole_tip'): els[n] = moved(els[n], 1)  # against the plate
    return dict(body=list(els.values()))


def new_goggles(state):
    """States: resting, bound (the lights of the link) and live (only the lenses, lit)."""
    bound, live = state == 'bound', state == 'live'; r = rgb(RED[bound][2])
    top = cube('frame_top', (3, 9, 2), (13, 10, 3), COP, 5); top[3]['north'][0, 7:9] = r
    optic = [top, cube('frame_bottom', (3, 6, 2), (13, 7, 3), COP, 3), cube('frame_west', (3, 7, 2), (4, 9, 3), COP, 4), cube('bridge', (7, 7, 2), (9, 9, 3), COP, 4),
             cube('frame_east', (12, 7, 2), (13, 9, 3), COP, 4), cube('back', (3, 6, 3), (13, 10, 4), IRON, 3)]
    glass = lens(3, 2, live)
    return dict(strap=strap(bound), optic=optic, lens=[(n, (x, 7, 2), (x + 3, 9, 3), dict(north=glass), None) for n, x in (('lens_west', 4), ('lens_east', 9))])


def bbmodel(name, states, folder):
    """One place in the atlas for each distinct set of paintings, so every state shares the UVs. The first state rests."""
    uid = lambda n: str(uuid.uuid5(uuid.NAMESPACE_URL, f'create_rc/{name}/{n}'))
    base = next(iter(states.values())); look = [{(e[0], f): a for els in s.values() for e in els for f, a in e[3].items()} for s in states.values()]
    kept = lambda e: [f for f in e[3] if f not in HIDDEN.get(e[0], ())]
    faces = sorted(((e[0], f) for els in base.values() for e in els for f in kept(e)), key=lambda k: (-look[0][k].shape[0], -look[0][k].shape[1]))
    sheets = [Image.new('RGBA', (SIZE, SIZE)) for _ in states]; x = y = row = 0; seen, uv = {}, {}
    for k in faces:
        arts = [np.ascontiguousarray(p[k]) for p in look]; h, w = arts[0].shape[:2]; key = (h, w, *(a.tobytes() for a in arts))
        if key not in seen:
            if x + w > SIZE: x, y, row = 0, y + row, 0
            assert y + h <= SIZE, 'atlas full'
            for s, a in zip(sheets, arts): s.paste(Image.fromarray(a), (x, y))
            seen[key] = [x, y, x + w, y + h]; x += w; row = max(row, h)
        uv[k] = seen[key]
    elements = [dict(name=e[0], box_uv=False, rescale=False, locked=False, **{'from': list(e[1]), 'to': list(e[2])}, autouv=0, color=0, origin=[8, 8, 8],
                     faces={f: dict(uv=uv[e[0], f], texture=0) for f in kept(e)}, type='cube', uuid=uid(e[0])) for els in base.values() for e in els]
    textures = []
    for i, (s, im) in enumerate(zip(states, sheets)):
        b = io.BytesIO(); im.save(b, 'PNG', optimize=True); n = name + (f'_{s}' if s else '')
        textures.append(dict(name=n + '.png', folder=folder, namespace='create_rc', id=str(i), particle=i == 0, render_mode='default', visible=True, internal=True,
                             saved=False, uuid=uid(n), source='data:image/png;base64,' + base64.b64encode(b.getvalue()).decode()))
    outliner = [dict(name=g, origin=[8, 6, 4] if g in ('optic', 'lens') else [8, 8, 8], color=0, uuid=uid('group ' + g), export=True, isOpen=True, visibility=True, autouv=0,
                     children=[uid(e[0]) for e in els]) for g, els in base.items()]
    return dict(meta=dict(format_version='4.10', model_format='java_block', box_uv=False), name=name, model_identifier=name, visible_box=[1, 1, 0],
                resolution=dict(width=SIZE, height=SIZE), elements=elements, outliner=outliner, textures=textures)


if __name__ == '__main__':
    files = {ROOT / 'fpv-camera/new_fpv_camera.bbmodel': lambda: bbmodel('new_fpv_camera', {'': new_camera(False), 'observing': new_camera(True)}, 'block'),
             ROOT / 'fpv-goggles/new_fpv_goggles_worn.bbmodel': lambda: bbmodel('new_fpv_goggles_worn', {s: new_goggles(s) for s in ('', 'bound', 'live')}, 'item')}
    old = [f.name for f in files if f.exists()]
    if old and '--force' not in sys.argv: sys.exit(f'{old} exist; edit them in Blockbench, or pass --force to start over')
    for f, make in files.items(): f.write_text(json.dumps(make()), encoding='utf8', newline='\n')
