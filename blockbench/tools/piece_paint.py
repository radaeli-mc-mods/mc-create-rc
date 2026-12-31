"""Paints the blocks, the antennas and the held or worn items in their .bbmodel, with the materials of materials.py.

    python blockbench/tools/piece_paint.py <piece>|all --force
    python blockbench/tools/export_block.py blockbench/<folder>/<id>.bbmodel [--item]

The .bbmodel is the source: painting it again drops what was painted by hand in Blockbench, hence the --force. The T1
and the T2 have controller_paint.py. A texture for another state differs from the resting one only in what is lit.
"""
import base64, io, json, sys
from pathlib import Path
from PIL import Image
from materials import *

ROOT = Path(__file__).resolve().parents[1]
LIT = {'#460000': '#AE0000', '#500101': '#CD0000', '#580101': '#FD0000'}  # redstone, off and on
IRON = '#2B2B2E #353438 #3F3E42 #444444 #494848 #4F4F4F #595858 #676161 #757171 #858080'.split()
A, B, C, F = (lambda r: lambda *rows: keys(r, *rows))(ALLOY), (lambda *r: keys(BRASS, *r)), (lambda *r: keys(COPPER, *r)), (lambda *r: keys(IRON, *r))
W = lambda *r: keys(WOOD, *r)


def led(w, h=1):
    """A redstone lamp at rest: a lit corner, a dark foot."""
    return [['#580101' if x < w - 1 and y == 0 else '#500101' for x in range(w)] for y in range(h)]


def lamp(w=6):
    """The status light in its iron slot."""
    return [[CAVITY, *row, CAVITY] for row in led(w - 2, 2)]


def rcu():
    side = alloy_plate(16, 7); put(side, 2, 2, wood(12, 4)); put(side, 5, 3, lamp())
    lid_side = [[tone(ALLOY, c) for c in 'CBBBBAAAAAAAA998'], [tone(ALLOY, c) for c in '6666666666444443']]
    top = alloy_plate(16, 16)
    shadow = tone(ALLOY, '7')
    for x, y in [(11, y) for y in range(6, 12)] + [(x, 11) for x in range(6, 12)]: top[y][x] = shadow    # under the brass
    put(top, 5, 5, ring(flat(6, 6, CAVITY), 0, tone(BRASS, '9'), tone(BRASS, '8'), tone(BRASS, '3'), tone(BRASS, '4'),
                        (tone(BRASS, 'C'), tone(BRASS, '6'), tone(BRASS, '6'), tone(BRASS, '1'))))
    for x in (2, 12):
        for i in range(2): top[9][x + i] = shadow; top[7 + i][x + 2] = shadow
        put(top, x, 7, flat(2, 2, CAVITY))
    ledge = ring(alloy_plate(16, 16), 0, tone(ALLOY, '9'), tone(ALLOY, '9'), tone(ALLOY, '8'), tone(ALLOY, '8'))
    return {'cabinet': dict(sides=side, up=ledge, down=alloy_plate(16, 16)),
            'coil': dict(sides=bands(COPPER, 14, ('0', '2'), ('4', '8'), ('2', '5'))),
            'lid': dict(sides=lid_side, up=top),
            'dome': dict(sides=[['#580101', '#500101', '#500101', '#460000'], *B('6975')],
                         up=[['#580101'] * 3 + ['#500101']] + [['#580101', '#500101', '#500101', '#460000']] * 2 + [['#500101', '#460000', '#460000', '#460000']]),
            'dipole_west': dict(sides=B('A6') + C('31', '85', '63'), up=B('CA', 'A7'))}


def camera():
    back = alloy_plate(16, 16); put(back, 5, 2, lamp())
    put(back, 3, 5, ring(darker(ALLOY, alloy_field(10, 9), 2), 0, tone(ALLOY, '5'), tone(ALLOY, '5'), tone(ALLOY, 'A'), tone(ALLOY, 'A'),
                         (tone(ALLOY, '3'), tone(ALLOY, '7'), tone(ALLOY, '7'), tone(ALLOY, 'B'))))
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)): back[y][x] = tone(ALLOY, '5')
    rail = [[tone(ALLOY, c) for c in r] for r in ('A7', *['A8'] * 5, *['98'] * 5, *['97'] * 4, '43')]
    edge = [[tone(ALLOY, c) for c in '6CBBBBAAAAAAAA94'], [tone(ALLOY, c) for c in '4999998888888873']]

    def frame(w, h, inner):
        f = ring(flat(w, h, None), 0, *(tone(ALLOY, c) for c in ('A', '9', '6', '7')), (tone(ALLOY, 'B'), tone(ALLOY, '8'), tone(ALLOY, '7'), tone(ALLOY, '5')))
        for x in range(1, w // 3 + 1): f[0][x] = tone(ALLOY, 'B')
        return put(f, 1, 1, inner)
    arm = alloy_plate(10, 6, outline=False); put(arm, 3, 2, B('C8', '82')); arm[4][4] = arm[4][5] = arm[3][5] = tone(ALLOY, '7')
    inner_arm = [r[::-1] for r in alloy_plate(10, 6, outline=False)]; put(inner_arm, 5, 2, B('A7', '72'))
    rim = lambda *r: dict(up=C(*r[0]), down=C(*r[1]), sides=None)
    glass = [['#171B23', '#171B23', '#171B23', '#171B23', '#171B23', '#333846'], ['#171B23', '#5371C6', '#5371C6', '#282C37', '#282C37', '#333846'],
             ['#171B23', '#5059AB', '#13161D', '#13161D', '#282C37', '#333846'], ['#171B23', '#282C37', '#13161D', '#13161D', '#282C37', '#333846'],
             ['#171B23', '#282C37', '#282C37', '#282C37', '#282C37', '#333846'], ['#333846'] * 6]
    turning = alloy_field(8, 8, (2, 0))
    return {'bulkhead': dict(north=alloy_plate(16, 16), south=back, east=rail, up=edge),
            'body': dict(north=frame(10, 10, wood(8, 8)), south=frame(10, 10, turning), east=frame(8, 10, wood(6, 8, (3, 0))), up=frame(10, 8, wood(8, 6))),
            'fork_west': dict(west=arm, east=inner_arm, north=A('BA', 'A8', '98', '98', '98', '75'),
                              up=A('CB', 'BA', 'BA', 'A9', 'A9', 'A9', 'A8', '98', '98', '87'), down=A(*['65'] * 10)),
            'coil': dict(east=bands(COPPER, 3, ('4', '7'), ('3', '6'), ('2', '5'), ('0', '2')), up=C('356753', '578864', '246642'),
                         north=C('123321', '257753', '246642', '012210')),
            'rim_top': dict(up=C('578875', '467764'), down=C('123321', '234432'), north=C('578875'), east=C('75')),
            'rim_bottom': dict(up=C('235532', '346643'), down=C('123321', '123321'), north=C('246642'), east=C('42')),
            'rim_west': dict(north=C('8', '7', '7', '6', '5', '3'), east=C('75', '64', '64', '53', '53', '31'), up=C('8', '7'), down=C('2', '1')),
            'glass': dict(north=glass),
            'tally': dict(north=[['#580101', '#500101', '#500101', '#460000']], east=[['#500101', '#460000']],
                          up=[['#580101', '#580101', '#500101', '#500101'], ['#500101', '#500101', '#460000', '#460000']])}


def collar(mark, marks):
    """The iron foot every antenna shares. One bright bar per tier along two of its edges, as many texels as the tier."""
    face = F('8777', '7665', '7664', '5443'); m = [tone(*c) for c in mark]
    for i in range(marks): face[0][3 - i] = m[0]; face[3][i] = m[1]
    return dict(sides=F('5642'), up=face, down=flat(4, 4, tone(IRON, '1')))


def antenna_t1():
    """A copper coil on a pipe: bright turns over a mast in their shadow, a dark joint at both ends."""
    mast = C('31', '86', '75', '75', '42', '53', '42', '53', '42', '53', '75', '64', '21')
    return {'collar': collar(((COPPER, '8'), (COPPER, '7')), 1), 'mast': dict(sides=mast, up=C('32', '21'), down=C('21', '10')),
            'tip': dict(sides=B('A6'), up=B('DA', 'A7'), down=B('42', '21')),
            'turn_0': dict(sides=C('4863'), up=C('7886', '8215', '7114', '6443'), down=C('3443', '4112', '4112', '2221'))}


def antenna_t2():
    """Brass bars, each a rod lit left of its middle, on an andesite mast in the shadow of the bar above."""
    bar = lambda n: dict(sides=[round_row(BRASS, n, '2', 'B', .3)], up=[round_row(BRASS, n, '4', 'C', .3), round_row(BRASS, n, '2', '9', .3)],
                         down=[round_row(BRASS, n, '1', '5', .3), round_row(BRASS, n, '1', '4', .3)])
    out = {'collar': collar(((BRASS, 'C'), (BRASS, 'A')), 2), 'sleeve': dict(sides=B('C8', '52', 'A6', '73'), up=B('A8', '86'), down=B('21', '11')),
           'mast_0': dict(sides=A('64', 'A7'), up=A('98', '87'), down=A('43', '43')), 'mast_1': dict(sides=A('64', 'B8', '97'))}
    for i, n in enumerate((10, 8, 6)): out[f'bar_{i}'] = bar(n)
    out['bar_0'].update(east=B('73'), west=B('73')); return out


def antenna_t3():
    """The dish: a bone bowl in a brass rim, turned by a brass yoke on an iron mast."""
    side = B('A7', '96', '85', '74', '63', '42')
    return {'collar': collar(((BRASS, 'C'), (BRASS, 'A')), 3), 'mast': dict(sides=F('42', '64', '75', '64', '31'), up=F('64', '54'), down=F('21', '11')),
            'turntable': dict(sides=B('AC94', '5632'), up=B('8AC9', 'A426', '9215', '6542'), down=B('2332', '3112', '3112', '2221')),
            'arm': dict(sides=F('75', '64', '64', '54', '43', '31')),
            'plate': dict(south=F('76666664', '65555553', '65555553', *['65555553'] * 2, '65555553', '54444443', '43333332'), east=B('9', '8', '7', '7', '6', '5', '4', '2')),
            'rim_top': dict(north=B('6AC975'), east=B('83'), up=B('7ACCA8', '469A74'), down=B('234432', '123321')),
            'rim_bottom': dict(north=B('468753'), east=B('52'), up=B('357643', '246532'), down=B('123321', '123321')),
            'rim_west': dict(north=B('C', 'A', '8', '7', '5', '3'), east=side, up=B('C', 'A'), down=B('2', '1')),
            'hub': dict(north=B('8AA6', 'A874', '8653', '5321'), east=B('9', '7', '5', '2'), up=B('48A5'), down=B('2321')),
            'feed': dict(north=B('8'), east=B('479C'), up=B('B', '9', '7', '4'), down=B('4', '4', '3', '2'))}


def antenna_t4():
    """The Ender Antenna: one brass hoop, lit at the top left and darkening to its foot."""
    return {'collar': collar(((BRASS, 'C'), (BRASS, 'A')), 4), 'mast': dict(sides=B('C8', '52', 'A6', '84', '31'), up=B('A8', '86'), down=B('21', '11')),
            'hoop_bottom': dict(north=B('368753'), east=B('52'), up=B('479874', '257652'), down=B('123321', '123321')),
            'hoop_top': dict(north=B('6ACA74'), east=B('83'), up=B('7ACDA7', '58A964'), down=B('235532', '124421')),
            'hoop_west': dict(east=B('B7', 'A6', '96', '85', '85', '74', '63', '52', '31'), north=B('C', 'B', '9', '8', '8', '7', '6', '4', '2'), up=B('C', 'A'), down=B('2', '1'))}


def gps():
    """The heading ring: brass around a bone dial, whose own paint stays."""
    return {'case': dict(up=B('9A....86', 'A......5', '8......4', '7......4', '6......3', '65....42'), north=B('48000074'), south=B('36000063'),
                         east=B('654432'), west=B('8A9875')),
            'case_north': dict(up=B('7ACC97'), north=B('6AC975'), east=B('4')), 'case_south': dict(up=B('578754'), south=B('479753'))}


def goggles():
    """A copper frame lit along its brow, an iron back, and the leather strap as it was. The link light is the radio's
    alone, on the side of the head."""
    return {'frame_top': dict(north=C('6788877664'), south=C('5678887654'), up=C('6788887765'), down=C('2344443322'), east=C('5')),
            'frame_bottom': dict(north=C('4566655432'), up=C('5677765543'), down=C('1223332211'), east=C('3')),
            'frame_west': dict(north=C('7', '4')), 'bridge': dict(north=C('85', '42'), up=C('86'), down=C('32')),
            'radio': dict(east=C('786', '564', '332'), west=C('786', '5.4', '332'), north=C('7', '.', '3'), south=C('7', '5', '3'), up=C('8', '7', '5'), down=C('3', '2', '2')),
            'mast_tip': dict(north=B('9'), up=B('C')),
            'back': dict(north=F('8777776655', '7555555554', '6555555554', '4333333332'), east=F('6', '5', '4', '2'), up=F('8887766655'), down=F('3222222221')),
            'battery': dict(north=F('8775', '6554', '3332'), south=F('8775', '6554', '3332'), east=F('6', '5', '2'), up=F('8776'))}


def label_gun():
    """Andesite alloy body, copper snout, brass trigger and butt, a casing's boards for the grip."""
    def body(w):
        f = alloy_plate(w, 4, outline=False); f[3] = [tone(ALLOY, c) for c in ('5' * (w - 1) + '3')]; return f
    roof = alloy_plate(6, 9, outline=False); under = darker(ALLOY, alloy_plate(6, 9, outline=False), 3)
    grip = lambda at: wood(4, 6, (at, 0))
    side = grip(4)
    for y in (2, 4): side[y][1:3] = [tone(WOOD, '0')] * 2
    snout = C('7886', '6753', '5642', '2221')
    return {'body': dict(north=body(6), south=body(6), east=body(9), west=body(9), up=roof, down=under),
            'snout': dict(north=snout, south=snout, east=C('75', '64', '53', '21'), west=C('86', '75', '64', '32'), up=C('6886', '4664'), down=C('1221', '1221')),
            'grip': dict(north=grip(0), south=grip(4), east=side, west=side, down=wood(4, 4)),
            'butt': dict(north=B('4752'), south=B('7A84'), east=B('6853'), west=B('7A84'), down=B('4665', '6886', '5775', '3443')),
            'trigger': dict(north=B('A6', '95', '85', '74', '31'), south=B('A6', '95', '85', '74', '31'), east=B('8', '7', '6', '5', '2'), west=B('B', 'A', '8', '7', '3'), down=B('31'))}


BRACKET = ('CA9', 'A52', '92.'), ('A98', '257', '.27'), ('72.', '752', '654'), ('.26', '255', '543')  # top left, top right, bottom left, bottom right


def advanced_controller(cubes):
    """The T3's case: a casing's boards lying along it, brass brackets and bands, and the deck inside. The keys, the
    gem and every part of one or two texels keep their own paint; TransmitterControls.HELD reads a key's."""
    def lid(shade):
        f = lying(wood(12, 18, (0, 0), shaded=False))
        if shade: f = darker(WOOD, f, 1)
        for (x, y), b in zip(((0, 0), (15, 0), (0, 9), (15, 9)), BRACKET): put(f, x, y, keys(BRASS, *(b if not shade else [''.join(c if c == '.' else '%X' % max(1, int(c, 16) - 4) for c in r) for r in b])))
        return f

    def wall(w, h, ends, dark=0):
        f = darker(WOOD, lying(wood(h, w, (3 - h if h < 3 else 0, 0), shaded=False)), dark)
        n = len(ends[0]) // 2
        for y in range(h):
            r = ends[y]; put(f, 0, y, keys(BRASS, r[:n])); put(f, w - n, y, keys(BRASS, r[n:]))
        return f
    strip = lambda n, dark, light: [round_row(BRASS, n, dark, light, .25)]
    top = lid(False)
    for x in range(5, 12): top[10][x] = darker(WOOD, [[top[10][x]]], 2)[0][0]                    # under the gem's ring
    for y in range(5, 10): top[y][11] = darker(WOOD, [[top[y][11]]], 2)[0][0] if top[y][11] in WOOD else top[y][11]
    body = cubes['body']; stands = footprint([e for n, e in cubes.items() if n != 'body' and not n.startswith('keypad')], (body['from'][0], body['from'][2]), 4)
    inside = deck((18, 12), stands, sunk=1)
    for x in range(7, 11): inside[6][x] = inside[7][x] = inside[8][x] = inside[9][x] = tone(ALLOY, '4')  # between the four keys
    inside[4][8] = inside[4][9] = '#580101'
    lining = flat(18, 12, tone(ALLOY, '7'))
    lining[1] = [tone(ALLOY, '5')] * 18; ring(lining, 0, *[tone(WOOD, '2')] * 4)
    for y in range(1, 11): lining[y][16] = tone(ALLOY, '8')
    lining[10][1:17] = [tone(ALLOY, '8')] * 16
    column = lambda dark, light: [[c] for c in round_row(BRASS, 10, dark, light, .25)]
    return {'body': dict(up=inside, down=lid(True), north=wall(18, 2, ('A764', '8542')), east=wall(12, 2, ('A764', '8542'))),
            'wall_back': dict(up=strip(18, '5', 'C'), down=strip(18, '1', '4'), north=strip(18, '4', 'A')),
            'wall_left': dict(up=column('5', 'B'), down=column('1', '3'), east=strip(10, '1', '4'), west=strip(10, '4', 'A')),
            'handle_bar': dict(up=B('9A766785'), down=B('42111124'), north=B('78544563')),
            'keypad_lid': dict(up=top, down=lining, north=wall(18, 1, ('CA96',)), east=wall(12, 1, ('CA96',))),
            'keypad_rim_back': dict(north=wall(18, 3, ('A764', '9653', '7542')), south=wall(18, 3, ('4..4', '3..3', '2..2'), 1)),
            'keypad_rim_left': dict(east=wall(10, 3, ('4..4', '3..3', '2..2'), 1), west=wall(10, 3, ('A764', '9653', '7542'))),
            'keypad_latch': dict(north=B('AC', '85', '42'), south=B('CA', '96', '53'), east=B('7', '5', '2'), west=B('9', '7', '3'))}


PIECES = {'remote_control_unit': ('remote-control-unit', rcu), 'fpv_camera': ('fpv-camera', camera), 'rcu_antenna_t1': ('remote-control-unit', antenna_t1),
          'rcu_antenna_t2': ('remote-control-unit', antenna_t2), 'rcu_antenna_t3': ('remote-control-unit', antenna_t3), 'rcu_antenna_t4': ('remote-control-unit', antenna_t4),
          'rcu_gps': ('remote-control-unit', gps), 'fpv_goggles_worn': ('fpv-goggles', goggles), 'label_gun_held': ('label-gun', label_gun),
          'advanced_controller': ('transmitter-t3', advanced_controller)}
SIDES = ('north', 'east', 'south', 'west')


def repaint(source, parts):
    """The .bbmodel's texture painted part by part. "sides" stands for the four faces; a face not named keeps its paint."""
    bb = json.loads(source.read_text(encoding='utf8')); cubes = {e['name']: e for e in bb['elements']}
    images = [Image.open(io.BytesIO(base64.b64decode(t['source'].split(',')[1]))).convert('RGBA') for t in bb['textures']]
    rest, kept = images[0], [i.copy() for i in images]; px = rest.load()
    dye = lambda h: tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)
    used = {(x, y) for e in bb['elements'] for f in e['faces'].values() if f.get('texture') is not None
            for x in range(int(min(f['uv'][0], f['uv'][2])), int(-(-max(f['uv'][0], f['uv'][2]) // 1)))
            for y in range(int(min(f['uv'][1], f['uv'][3])), int(-(-max(f['uv'][1], f['uv'][3]) // 1)))}
    for part, faces in (parts(cubes) if parts.__code__.co_argcount else parts()).items():
        for face, rows in faces.items():
            if rows is None: continue
            u0, v0, u1, v1 = map(int, cubes[part]['faces'][SIDES[0] if face == 'sides' else face]['uv'])
            assert len(rows) == v1 - v0 and all(len(r) == u1 - u0 for r in rows), (part, face, len(rows), [len(r) for r in rows], (u0, v0, u1, v1))
            for y, row in enumerate(rows):
                for x, c in enumerate(row):
                    if c: px[u0 + x, v0 + y] = dye(c)
    for x in range(rest.width):
        for y in range(rest.height):
            if (x, y) not in used: px[x, y] = (0, 0, 0, 0)
    lit = {dye(a): dye(b) for a, b in LIT.items()}
    for i, (texture, image) in enumerate(zip(bb['textures'], images)):
        if i:                                                    # what the state lights, and any glass it changed before
            image.paste(rest); state = image.load(); was, now = kept[0].load(), kept[i].load(); glass = texture['name'].removesuffix('.png').endswith('_live')
            for x in range(rest.width):
                for y in range(rest.height):
                    if glass and was[x, y] != now[x, y]: state[x, y] = now[x, y]
                    elif not glass and px[x, y] in lit: state[x, y] = lit[px[x, y]]
        data = io.BytesIO(); image.save(data, 'PNG'); texture['source'] = 'data:image/png;base64,' + base64.b64encode(data.getvalue()).decode()
    pretty = source.read_text(encoding='utf8').lstrip().startswith('{\n')
    source.write_text(json.dumps(bb, indent=2 if pretty else None) + '\n' * pretty, encoding='utf8', newline='\n'); print('Painted', source.stem, len(rest.getcolors(4096)) - 1, 'colours')


if __name__ == '__main__':
    if len(sys.argv) != 3 or sys.argv[1] not in (*PIECES, 'all') or sys.argv[2] != '--force': sys.exit(__doc__)
    for name in PIECES if sys.argv[1] == 'all' else [sys.argv[1]]: repaint(ROOT / PIECES[name][0] / f'{name}.bbmodel', PIECES[name][1])
