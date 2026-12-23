"""First version of the RCU preview's GPS: the heading ring of the study (gps_study.py, option C).

    python blockbench/tools/gps_preview.py [--force]
    python blockbench/tools/export_block.py blockbench/remote-control-unit/new_rcu_gps.bbmodel
    python blockbench/tools/gps_preview.py --board      the exported models on the RCU, docs/polimento/img/new_rcu_gps.png

The .bbmodel it writes is the source from then on: without --force it refuses to run over an existing one.
The body is the case, part of the block model, a pixel high around the antenna's socket; its corners are cut like the
dish's. The needle group is the two marks, red for north and dark for south, which RcuAntennaRenderer turns together
about the block's middle. The case has no face where the lid or its own cubes cover it.
"""
import json, sys
import numpy as np
from PIL import Image
from antenna_preview import DIR, bbmodel
from antenna_study import BRA, CREAM, IRON, RED, bar, flat, rgb

OUT = DIR / 'new_rcu_gps.bbmodel'


def case():
    top = flat(8, 8, CREAM[3]); top[0] = top[:, 0] = rgb(BRA[4]); top[-1] = top[:, -1] = rgb(BRA[2]); top[0, 1:4] = rgb(BRA[6])
    top[1, 1] = rgb(BRA[4]); top[1, 6] = top[6, 1] = rgb(BRA[3]); top[6, 6] = rgb(BRA[2])  # the cut corners' rim
    for i in (3, 4): top[1, i] = top[6, i] = top[i, 1] = top[i, 6] = rgb(CREAM[0])          # the four quarters
    end = flat(1, 1, BRA[2])
    return [('case_north', (5, 12, 4), (11, 13, 5), dict(up=top[:1, 1:7], north=bar(6, BRA), east=end, west=end), None),
            ('case', (4, 12, 5), (12, 13, 11), dict(up=top[1:7], north=bar(8, BRA), south=bar(8, BRA, 2), east=bar(6, BRA, 2), west=bar(6, BRA)), None),
            ('case_south', (5, 12, 11), (11, 13, 12), dict(up=top[7:, 1:7], south=bar(6, BRA, 2), east=end, west=end), None)]


def mark(name, z, up, side):
    s, e = flat(2, 1, side), flat(1, 1, side); s[0, 0] = rgb(up); t = flat(2, 1, up)
    return name, (7, 12.5, z), (9, 13.5, z + 1), dict(up=t, down=flat(2, 1, side), north=s, south=s, east=e, west=e), None


if __name__ == '__main__':
    if '--board' in sys.argv:
        from antenna_study import build, render, unit
        cell = 300; im = Image.new('RGB', (cell * 4, cell), (54, 57, 64)); B = 'create_rc:block/'; gps = (B + 'new_rcu_gps_full', (0, 0, 0))
        for i, (extra, v) in enumerate((('new_remote_control_unit_dipoles', '3/4'), ('new_rcu_antenna_t2_full', '3/4'), ('new_rcu_antenna_t3_full', '3/4 costas'), ('new_remote_control_unit_dipoles', 'topo'))):
            im.paste(render(build(unit + [gps, (B + extra, (0, 0, 0))]), v, cell, scale=cell / (22 if v == 'topo' else 34), centre=(8, 15, 8)), (i * cell, 0))
        im.save(DIR.parents[1] / 'docs/polimento/img/new_rcu_gps.png', optimize=True); sys.exit()
    if OUT.exists() and '--force' not in sys.argv: sys.exit(f'{OUT} exists; edit it in Blockbench, or pass --force to start over')
    marks = [mark('north', 4.1, RED[True][1], RED[True][0]), mark('south', 10.9, IRON[1], IRON[0])]
    OUT.write_text(json.dumps(bbmodel('new_rcu_gps', dict(body=case(), needle=marks))), encoding='utf8', newline='\n')
