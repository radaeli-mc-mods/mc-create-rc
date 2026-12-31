"""The item icons, as pixel maps: this file is their source (docs/polimento/icones.md).

    python blockbench/tools/icons.py            the review sheet only, docs/polimento/img/icones-novos.png
    python blockbench/tools/icons.py --export   also the textures, their item models and the Curios slot's icon

Each icon shows the same parts as its model, in the same places, from the front (controllers, from above; the T3 closed,
as it is carried), in the tones of materials.py: brass and copper go from a lit left to a dark right with one glint,
the alloy has its streaks and the casing its boards. Being bound
raises the antennas of a controller, so the state reads in the silhouette and not only in the two texels of light.
A controller, or the goggles, is a sprite in the GUI and its full model everywhere else (neoforge:separate_transforms).
"""
import json, sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]; ASSETS = ROOT / 'src/main/resources/assets/create_rc'
C = dict(O='#353438', M='#592424', D='#301E0E',                                               # outlines: iron, brass or copper, wood
         b='#686C68', c='#8F9691', d='#828784', e='#A8B3AB', y='#4F4F4F', z='#757171',         # andesite, iron
         j='#3D2914', i='#553A1F', k='#614B2E', h='#70522E', q='#82613A',                      # wood
         W='#E3826C', p='#D67B5B', f='#C26B4C', o='#A75A40', n='#904931',                      # copper
         Y='#FFEB8C', u='#F7CB6C', v='#E4B763', t='#CEA05A', a='#BF8E55', s='#9E6947', m='#724731',  # brass
         H='#EEE4CE', B='#C8B794', x='#949188', Z='#9AA49D',                                   # bone, zinc
         K='#8CF4E2', E='#2CCDB1', Q='#349988', P='#258474', g='#105E51',                     # ender
         V='#171B23', G='#5371C6', R='#580101', L='#FD0000', r='#CD0000', w='#555555')
COLLAR = ['.....OyrryO.....', '.....OOOOOO.....']
E0 = '.' * 16


def t1(on):
    led = 'LL' if on else 'RR'
    mast = ['............OOO.', '............OuO.', '............OWO.', '............OpO.', '............OfO.', '............OoO.', '..OOOOOOOOOOOnO.'] if on else [*[E0] * 5, '...OOOOOOOOOOO..', '..OuofpWpffoonO.']
    lid = ['ecddd' + led + 'dcd', 'epppcddBcd', 'epHpcdBdBd', 'epppcddBcd', 'ebbbdcdbdb']
    return [*mast, '.OOeeeeeeeeeeOO.', *['.O' + a + r + b + 'O.' for a, b, r in zip('WWpff', 'ffoon', lid)], '.Onbihqhikqhbn' + 'O.', '.OOOOOOOOOOOOOO.', E0]


def lid(on, sleeves, mid='dddd'):
    led = 'LL' if on else 'RR'; a, b = sleeves
    return ['OO' + a[0] + 'eeeeeeee' + b[0] + 'OO', 'OY' + a[1] + 'dcd' + led + 'dcd' + b[1] + 'tO',
            *['O' + l + r + e + 'O' for l, e, r in zip('uuvvta', 'taaass', ('epppcddcpppd', 'epHpcddcpHpd', 'epppcddcpppd', 'edBbcddcdBbd', 'eBdB' + mid + 'BdBd', 'edBbcddcdBbd'))]]


def t2(on):
    top = ['............OOO.', '............OpO.', '............OYO.', '............OtO.', '..OOO....OOOOuO.'] if on else [*[E0] * 3, '............OOO.', '..OOO....OOOOpO.']
    return [*top, '.OzzzOOOOzzzOuO.', *lid(on, (('ee', 'ed'), ('pp', 'oo'))), 'OsbhqihqkihqhbmO', 'OOOOOOOOOOOOOOOO']


def t3(on):
    """The closed case, its handle up; bound, the antennas are out and the pearl is lit."""
    a = ['OOO', 'OEO', 'OZO', 'OZO', 'OeO'] if on else ['...'] * 3 + ['OOO', 'OQO']
    top = ['.' * 10, '.' * 10, '..DDDDDD..', '.DuvtaatD.', '.DaDDDDsD.']
    p = ('KKEE', 'KEEQ', 'EEQP') if on else ('EQQP', 'QQPP', 'QPPg')
    return [*[l + m + l for l, m in zip(a, top)], 'D' * 16, 'DYuvhqqhhqhhvtaD', 'DushhhhkhhqhhsaD', 'DvhhqhYuvthhqhkD', f'Diiiiv{p[0]}tiiijD', f'Dhqhht{p[1]}ahhqhD', f'Dkhhka{p[2]}shkhkD',
            'DiiiiiassmiiiijD', 'DthkhhkhqhhkhmsD', 'DtaskkkYtkkkssmD', 'D' * 16]


def goggles(on):
    l = 'L' if on else 'R'; a, b, c = ('GGGG', 'GGVV', 'GVVV') if on else ('GGVV', 'GVVV', 'VVVV')
    return [E0, E0, '.............MMM', '..MMMMMMMMM..MuM', '.MhhhhhhhkkM.MWM', 'MhkMMMMMMMkkMMpM', 'MiM.......MiMMfM', 'MMMMMMMMMMMMMMoM', 'MpWWWWpppfffoMoM',
            f'Mp{a}pf{a}oMoM', f'Mf{b}fo{b}oM{l}M', f'Mo{c}oo{c}nMnM', 'MoonnMMMMonnnMMM', 'MMMMMM..MMMMMM..', E0, E0]


SLOT = [E0, E0, E0, '..wwwwwwwww...w.', '.w.........w..w.', 'w...........w.w.', 'w...........w.w.', 'wwwwwwwwwwwww.w.', 'w...........w.w.', 'w.wwww.wwww.www.', 'w.w..w.w..w.www.', 'w.wwww.wwww.www.',
        'w....www....w...', 'wwwwww.wwwwww...', E0, E0]
COPPER = [E0, '......MMMM......', '......MYtM......', '......MonM......', '......MWfM......', '......MpoM......', *['.....MMonMM.....', '....MpWpfonM....'] * 3, '.....MMonMM.....', *COLLAR, E0]
BRASS = ['....MMMMMMMM....', '....MavYutsM....', '....MMMdbMMM....', '......McbM......', '...MMMMdbMMMM...', '...MavuYvtasM...', '...MMMMdbMMMM...', '......McbM......',
         '..MMMMMdbMMMMM..', '..MavuuYvttasM..', '..MMMMMYtMMMMM..', '......MasM......', '......MvaM......', *COLLAR, E0]
INCOMPLETE = [E0, E0, E0, '......MMMM......', '......MWfM......', '......MpoM......', '......MdbM......', '......McbM......', *BRASS[8:]]
LEFT, RIGHT = 'Yuuvvta', 'taaassm'     # a brass hoop's two uprights, from the top
def hoop(rows): return ['..M' + l + f + r + 'M..' for l, f, r in zip(LEFT, rows, RIGHT)]
DISH = ['....MMMMMMMM....', '...MavYuutasM...', *hoop(('HHHHHHHB', 'HBBBBBBB', 'HBxxxxBB', 'HBxKExBB', 'HBxEPxBB', 'HBxxxxBB', 'BBBBBBBB')),
        '...MattvtassM...', '....MMMYtMMM....', '......MasM......', '......OzyO......', *COLLAR, E0]
ENDER = ['....MMMMMMMM....', '...MavYuutasM...', *hoop(('MM.KE.MM', 'M..EP..M', 'M.KEEP.M', 'M.EEPg.M', 'M.PPgg.M', 'M..Eg..M', 'MM.Pg.MM')),
          '...MattvtassM...', '....MMMYtMMM....', '......MasM......', '......MvsM......', *COLLAR, E0]
GPS_COLOURS = {'0': '#592424', '1': '#E4B763', '2': '#BF8E55', '3': '#9E6947', '4': '#724731', '5': '#D4C2A4', '6': '#F9F2DE', '7': '#9A5038', '8': '#FD0000', '9': '#686C68'}
GPS = ['......0000......', '.....012230.....', '.....004400.....', '....00vYuv00....', '...0vuYu1v120...', '..011567766620..', '..015666668630..', '.01166666866330.', '.01666644666530.', '.01666544665630.', '.01166966656330.', '..015966656630..', '..026666566330..', '...0233333330...', '....00333300....', '......0000......']
C.update(GPS_COLOURS)
GUN = [E0, E0, E0, '....OOOOOOOOOO..', '....OeeeeeeeeO..', '.OOOOecdccdcdO..', '.MWpfdccdcddbO..', 'HHHMWdddddddbO..',
       'BBBMoOOuOOiiiD..', '...MMM.uMDqhiD..', '.......tM.DkijD.', '.......sM.DhkiD.', '........M.DkijD.', '..........DDDDD.', E0, E0]
ICONS = {'basic_controller_icon': t1(0), 'basic_controller_icon_bound': t1(1), 'intermediate_controller_icon': t2(0), 'intermediate_controller_icon_bound': t2(1),
         'advanced_controller_icon': t3(0), 'advanced_controller_icon_bound': t3(1), 'fpv_goggles_icon': goggles(0), 'fpv_goggles_icon_bound': goggles(1),
         'copper_antenna': COPPER, 'incomplete_brass_antenna': INCOMPLETE, 'brass_antenna': BRASS, 'dish_antenna': DISH, 'ender_antenna': ENDER, 'gps_module': GPS,
         'label_gun_icon': GUN}


def sprite(rows):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), [(i, len(r), r) for i, r in enumerate(rows) if len(r) != 16] or len(rows)
    im = Image.new('RGBA', (16, 16))
    for y, r in enumerate(rows):
        for x, k in enumerate(r):
            if k != '.': im.putpixel((x, y), tuple(int(C[k][i:i + 2], 16) for i in (1, 3, 5)) + (255,))
    return im


def sheet(ims, up=6):
    """Each icon on a light and a dark slot, the same in greys, and at the size of GUI scales 1 to 3."""
    w = 16 * up + 12; im = Image.new('RGB', (w * len(ims), 4 * w + 64), (54, 57, 64))
    for i, a in enumerate(ims):
        big = a.resize((16 * up,) * 2, Image.NEAREST); grey = Image.merge('RGBA', (*[big.convert('L')] * 3, big.getchannel('A')))
        for r, (pic, bg) in enumerate(((big, 139), (big, 40), (grey, 139), (grey, 40))):
            cell = Image.new('RGB', (w - 4,) * 2, (bg,) * 3); cell.paste(pic, (4, 4), pic); im.paste(cell, (i * w + 2, r * w + 2))
        x = i * w + 4
        for s in (1, 2, 3):
            small = a.resize((16 * s,) * 2, Image.NEAREST); im.paste(Image.new('RGB', (16 * s,) * 2, (139,) * 3), (x, 4 * w + 6)); im.paste(small, (x, 4 * w + 6), small); x += 16 * s + 2
    return im


def write(rel, value):
    f = ASSETS / rel
    if isinstance(value, Image.Image): value.save(f, optimize=True)
    else: f.write_text(json.dumps(value, indent=2) + '\n', encoding='utf8', newline='\n')


if __name__ == '__main__':
    ims = {n: sprite(r) for n, r in ICONS.items()}
    for n in ims:
        if n + '_bound' in ims: print(n, 'state changes', sum(ims[n].getpixel((i % 16, i // 16)) != ims[n + '_bound'].getpixel((i % 16, i // 16)) for i in range(256)), 'px')
    sheet([*ims.values(), sprite(SLOT)]).save(ROOT / 'docs/polimento/img/icones-novos.png', optimize=True)
    if '--export' in sys.argv:
        for n, im in ims.items():
            flat = dict(parent='minecraft:item/generated', textures=dict(layer0=f'create_rc:item/{n}'))
            write(f'textures/item/{n}.png', im); write(f'models/item/{n}.json', flat)
        held = {f'{t}_controller': dict.fromkeys(('', '_bound'), f'{t}_controller/full') for t in ('basic', 'intermediate', 'advanced')}
        held['fpv_goggles'] = {s: 'fpv_goggles_worn_full' + s for s in ('', '_bound')}
        for t, full in held.items():
            for s in ('', '_bound'):
                # gui_light is the root model's: without it the flat sprite is lit from the side, and comes out dark.
                look = dict(loader='neoforge:separate_transforms', gui_light='front', base=dict(parent=f'create_rc:item/{full[s]}'),
                            perspectives=dict(gui=dict(parent=f'create_rc:item/{t}_icon{s}')))
                if not s: look['overrides'] = [dict(predicate={'create_rc:bound': 1}, model=f'create_rc:item/{t}_bound')]
                write(f'models/item/{t}{s}.json', look)
        write('models/item/label_gun.json', dict(loader='neoforge:separate_transforms', gui_light='front', base=dict(parent='create_rc:item/label_gun_held'),
                                                 perspectives=dict(gui=dict(parent='create_rc:item/label_gun_icon'))))
        write('textures/slot/fpv_goggles.png', sprite(SLOT))
