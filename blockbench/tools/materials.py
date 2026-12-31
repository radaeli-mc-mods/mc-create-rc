"""The mod's four painted materials, each recalling the one of Create it stands beside. The rules are in
docs/GUIA-VISUAL.md, section 3; piece_paint.py and controller_paint.py apply them.

Create's textures are All Rights Reserved: only the tones and the way of shading are followed here. The patterns are
ours, written out below, never sampled from its files and never random.

A painted face is a list of rows of '#RRGGBB'. Light falls from the top left.
"""
ALLOY = '#353B39 #404543 #494C4A #505351 #585B58 #60635F #686C68 #707570 #828784 #8F9691 #9AA49D #A8B3AB #B4C1B8'.split()
WOOD = '#3D2914 #553A1F #5A4424 #614B2E #70522E #7A5A34 #82613A #886539'.split()
BRASS = '#592424 #724731 #9E6947 #AF794F #BF8E55 #C79758 #CEA05A #D7AA5E #E4B763 #EEC168 #F7CB6C #FBDC7D #FFEB8C #FFF9C7'.split()
COPPER = '#793B2B #904931 #9A5038 #A75A40 #B26247 #C26B4C #C87456 #D67B5B #E3826C'.split()
CAVITY = '#2B2B2E'

# Streaks: the tones across, and how far each row shifts them. The alloy's run down, the brass's and copper's aslant.
ALLOY_ACROSS, ALLOY_SHIFT = '9AA98ABA9889', (0, 0, 0, 1, 1, 1, 1, 0, 0, 0, 11, 11)
BRASS_ACROSS, BRASS_SHIFT = '678986556788', (0, 1, 2, 2, 3, 4, 5, 6, 6, 7, 8, 9)
COPPER_ACROSS, COPPER_SHIFT = '566754445655', (0, 1, 2, 3, 3, 4, 5, 6, 7, 7, 8, 9)
# Create's casing boards: planks of one to three texels between dark joints. First row in the frame's shadow.
BOARDS = ('112112211211', '145245415423', '156246516524', '156146516414', '255156425415', '245157425515',
          '146257514524', '156246514624', '157145515614', '246155425615', '244145424524', '123123212311')


def tone(ramp, key):
    return ramp[int(key, 16)]


def flat(w, h, colour):
    return [[colour] * w for _ in range(h)]


def streaks(ramp, across, shift, w, h, at=(0, 0)):
    return [[tone(ramp, across[(x + at[0] + shift[(y + at[1]) % len(shift)]) % len(across)]) for x in range(w)] for y in range(h)]


def alloy_field(w, h, at=(0, 0)): return streaks(ALLOY, ALLOY_ACROSS, ALLOY_SHIFT, w, h, at)
def brass_field(w, h, at=(0, 0)): return streaks(BRASS, BRASS_ACROSS, BRASS_SHIFT, w, h, at)
def copper_field(w, h, at=(0, 0)): return streaks(COPPER, COPPER_ACROSS, COPPER_SHIFT, w, h, at)


def wood(w, h, at=(0, 0), shaded=True):
    """Boards standing up, with the frame's shadow on their first row and, from five rows on, on the last."""
    rows = [BOARDS[1 + (y + at[1]) % 10] for y in range(h)]
    if shaded: rows[0] = BOARDS[0]
    if shaded and h > 4: rows[-1] = BOARDS[-1]
    return [[tone(WOOD, r[(x + at[0]) % 12]) for x in range(w)] for r in rows]


def lying(face):
    """The same face with its boards lying down."""
    return [list(r) for r in zip(*face)]


def darker(ramp, face, n, floor=0):
    """The same face n tones down its ramp, for a part sunk into another or in its shadow."""
    return [[ramp[max(floor, ramp.index(c) - n)] for c in r] for r in face]


def put(face, x, y, part):
    for j, row in enumerate(part):
        for i, c in enumerate(row):
            if c: face[y + j][x + i] = c
    return face


def ring(face, inset, top, left, bottom, right, corners=(None, None, None, None)):
    """One texel all the way round, inset texels in. Corners: top left, top right, bottom left, bottom right."""
    h, w, i = len(face), len(face[0]), inset
    a, b, c, d = i, w - 1 - i, i, h - 1 - i
    for y in range(c, d + 1): face[y][a] = left; face[y][b] = right
    for x in range(a, b + 1): face[c][x] = top; face[d][x] = bottom
    face[d][a] = left; face[c][b] = top
    for (x, y), k in zip(((a, c), (b, c), (a, d), (b, d)), corners):
        if k: face[y][x] = k
    return face


def alloy_plate(w, h, outline=True, at=(0, 0)):
    """Create's andesite alloy: a darker outline, one tone softer than its own, a lit bevel inside it, streaks running
    down. Without the outline, only the bevel: what a part that is not the piece's base gets."""
    k = lambda c: tone(ALLOY, c); face = alloy_field(w, h, at); i = int(outline)
    if outline: ring(face, 0, k('6'), k('6'), k('4'), k('4'), (k('6'), k('3'), k('3'), k('1')))
    ring(face, i, k('A'), k('A'), k('8'), k('8'), (k('C'), k('9'), k('9'), k('7')))
    for x in range(i, i + max(1, (w - 2 * i) // 3)): face[i][x] = k('B')           # the one reflection, by the lit corner
    face[i][i] = k('C')
    if w > 9 and h > 9:                                                          # the sunk corners of the field
        for x, y in ((i + 1, i + 1), (w - 2 - i, i + 1), (i + 1, h - 2 - i), (w - 2 - i, h - 2 - i)): face[y][x] = k('7')
    return face


def brass_plate(w, h, outline=True, at=(0, 0)):
    """Create's brass: a bronze outline, a bright bevel and slanted streaks. The glint is the ingot's, one texel."""
    k = lambda c: tone(BRASS, c); face = brass_field(w, h, at); i = int(outline)
    if outline: ring(face, 0, k('2'), k('2'), k('1'), k('1'), (k('2'), k('1'), k('1'), k('0')))
    ring(face, i, k('A'), k('A'), k('6'), k('6'), (k('D'), k('8'), k('8'), k('4')))
    for x in range(i + 1, i + 1 + max(1, (w - 2 * i) // 3)): face[i][x] = k('C')
    return face


def copper_plate(w, h, outline=True, at=(0, 0)):
    """Create's copper caps: outline, lit bevel, one slanted streak."""
    k = lambda c: tone(COPPER, c); face = copper_field(w, h, at); i = int(outline)
    if outline: ring(face, 0, k('3'), k('3'), k('1'), k('1'), (k('4'), k('2'), k('2'), k('1')))
    ring(face, i, k('7'), k('7'), k('5'), k('5'), (k('8'), k('6'), k('6'), k('4')))
    for x in range(i, i + max(1, (w - 2 * i) // 2)): face[i][x] = k('8')
    return face


def round_row(ramp, w, dark, light, peak=.42):
    """One band around a cylinder, as on Create's tank and pipes: dark at both ends, lightest a little left of the middle."""
    a, b = int(dark, 16), int(light, 16); out = []
    for x in range(w):
        t = (x + .5) / w; far = (peak - t) / peak if t < peak else (t - peak) / (1 - peak)
        out.append(ramp[round(b - (b - a) * far ** 1.4)])
    return out


def bands(ramp, w, *spans):
    """A cylinder seen from the side: one (dark, light) pair per row, from the top."""
    return [round_row(ramp, w, *s) for s in spans]


def keys(ramp, *rows):
    """A small part written out: one ramp key per texel, a dot leaves it alone."""
    return [[None if c == '.' else tone(ramp, c) for c in r] for r in rows]


def deck(size, stands, plate=None, sunk=0):
    """The andesite face the controls stand on, seen from above: a bevel, the alloy's streaks and, to the right of and
    below each texel in stands, a contact shadow. plate (x, first row, last row) is the raised middle, three wide."""
    w, h = size; k = lambda c: tone(ALLOY, c); face = darker(ALLOY, alloy_field(w, h), sunk)
    if plate:
        x, first, last = plate
        for y in range(first, last + 1):
            foot = y == last; put(face, x, y, [[k('B'), *([k('8')] * 3 if foot else [k('A'), k('A'), k('9')]), k('7')]])
        face[first][x + 1] = k('B')
    shade = {(x + dx, y + dy) for x, y in stands for dx, dy in ((1, 0), (0, 1))} - set(stands)
    for x, y in shade:
        if x < w and y < h: face[y][x] = darker(ALLOY, [[face[y][x]]], 2)[0][0]
    ring(face, 0, k('A'), k('A'), k('7'), k('7'), (k('C'), k('8'), k('8'), k('5')))
    for x in range(1, w // 3): face[0][x] = k('B')
    return face


def footprint(cubes, origin, top):
    """The texels of a deck that starts at origin (x, z) on which the cubes standing at height top rest."""
    from math import ceil, floor
    return {(x - int(origin[0]), z - int(origin[1])) for a, b in ((e['from'], e['to']) for e in cubes) if a[1] == top
            for x in range(floor(a[0]), ceil(b[0])) for z in range(floor(a[2]), ceil(b[2]))}
