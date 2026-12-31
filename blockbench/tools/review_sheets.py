"""Writes the review sheets of docs/polimento/img and prints the metrics. Usage: python blockbench/tools/review_sheets.py [out_dir]"""
import json, sys
import numpy as np
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
from model_review import RES, ROOT, VIEWS, asset, metrics, quads, render, texture
import io

OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / 'docs/polimento/img'
B, I = 'create_rc:block/', 'create_rc:item/'
UNIT, DIP = (B + 'remote_control_unit', (0, 0, 0)), (B + 'remote_control_unit_dipoles', (0, 0, 0))
MOVING = {3: ('_yoke', '_dish'), 4: ('_hoop', '_crystal')}
ant = lambda t: [UNIT] + [(B + f'rcu_antenna_t{t}{p}', (0, 0, 0)) for p in ('', '_led', *MOVING.get(t, ()))]


def open_parts(i):
    d = RES / f'create_rc/models/item/{i}'
    return [(I + f'{i}/{f.stem}', (0, 0, -16) if f.stem.startswith('ant_') else (0, 0, 0))
            for f in sorted(d.glob('*.json')) if not f.stem.endswith('_bound') and f.stem != 'full']


PIECES = {
    'remote_control_unit': [UNIT, DIP], 'remote_control_unit_powered': [(B + 'remote_control_unit_powered', (0, 0, 0)), DIP],
    'rcu_gps': [UNIT, DIP, (B + 'rcu_gps', (0, 0, 0)), (B + 'rcu_gps_needle', (0, 0, 0))],
    **{n: ant(t) for t, n in enumerate(('copper_antenna', 'brass_antenna', 'dish_antenna', 'ender_antenna'), 1)},
    'fpv_camera': [(B + 'fpv_camera', (0, 0, 0)), (B + 'fpv_camera_head', (0, 0, 0))], 'fpv_camera_observing': [(B + 'fpv_camera_observing', (0, 0, 0)), (B + 'fpv_camera_head_observing', (0, 0, 0))],
    'fpv_goggles': [(I + 'fpv_goggles_worn_optic', (0, 0, 0)), (I + 'fpv_goggles_worn_strap', (0, 0, 0)), (I + 'fpv_goggles_worn_lens', (0, 0, 0))],
    **{i: [(I + i + '/full', (0, 0, 0))] for i in ('basic_controller', 'intermediate_controller', 'advanced_controller')},
    'advanced_controller_open': open_parts('advanced_controller'), 'intermediate_controller_open': open_parts('intermediate_controller'),
    'basic_controller_open': open_parts('basic_controller'),
}
ONLY = {n: [p for p in ps if p[0] not in (UNIT[0], DIP[0])] for n, ps in PIECES.items() if 'antenna' in n or n == 'rcu_gps'}
REFS = {'redstone_link': 'create:block/redstone_link/transmitter', 'content_observer': 'create:block/content_observer/block', 'display_link': 'create:block/display_link/block',
        'mechanical_pump': 'create:block/mechanical_pump/item', 'steam_whistle': 'create:block/steam_whistle/item', 'stressometer': 'create:block/gauge/stressometer/item',
        'threshold_switch': 'create:block/threshold_switch/block_wall_0', 'linked_controller': 'create:item/linked_controller/item', 'goggles': 'create:block/goggles',
        'altitude_sensor': 'simulated:block/altitude_sensor/item', 'gimbal_sensor': 'simulated:block/gimbal_sensor/item', 'laser_pointer': 'simulated:block/laser_pointer/item', 'laser_sensor': 'simulated:block/laser_sensor/item'}
FONT = ImageFont.load_default(16)


def lid(q, sunk=0):
    """A face of the T3's lid, modelled closed, as the open case has it (TransmitterShape.Keypad: hinge and angle)."""
    a = np.radians(-105); c, s = np.cos(a), np.sin(a); turn = np.array(((1, 0, 0), (0, c, -s), (0, s, c))); hinge = np.array((8, 5, 1))
    return {**q, 'p': (np.asarray(q['p']) - (0, sunk, 0) - hinge) @ turn.T + hinge, 'n': np.asarray(q['n']) @ turn.T}


# The lid's parts, and how far each is sunk with the case in use: the button stays pressed (TransmitterMotion.Casing).
LID = {'keypad': 0, 'keypad_keys': 0, 'keypad_button': .95}


def build(ps):
    return [{**(lid(q, LID[rid.split('/')[-1]]) if rid.split('/')[-1] in LID else q), 'el': (k, q['el'])} for k, (rid, o) in enumerate(ps) for q in quads(rid, o)]


def sheet(qs, cell=340):
    im = Image.new('RGB', (cell * 3, cell * 2), (54, 57, 64)); d = ImageDraw.Draw(im)
    for k, v in enumerate(VIEWS):
        x, y = k % 3 * cell, k // 3 * cell
        im.paste(render(qs, v, cell), (x, y)); d.text((x + 8, y + 6), v, (220, 220, 220), FONT)
    return im


def job(a):
    kind, name, ps, out = a
    qs = build(ps)
    if not qs: return kind, name, None
    out.mkdir(parents=True, exist_ok=True)
    if kind != 'only': sheet(qs).save(out / f'{name}.png', optimize=True)
    return kind, name, metrics(qs)


if __name__ == '__main__':
    refout = ROOT / 'runs/visual-review/refs'
    jobs = [('peca', n, p, OUT) for n, p in PIECES.items()] + [('only', n, p, OUT) for n, p in ONLY.items()] + [('ref', n, [(r, (0, 0, 0))], refout) for n, r in REFS.items()]
    with ProcessPoolExecutor(6) as ex: res = list(ex.map(job, jobs))
    (ROOT / 'runs/visual-review').mkdir(parents=True, exist_ok=True)
    (ROOT / 'runs/visual-review/metrics.json').write_text(json.dumps(res, ensure_ascii=False, indent=1, default=lambda v: v.item()), encoding='utf8')
    for k, n, m in res: print(k, n, m if m is None else {**m, 'coplanares': (len(m['coplanares']), m['coplanares'][:4])})
