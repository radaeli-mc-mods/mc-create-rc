"""Runs the game and takes captures of a piece, always from the same cameras and light, on one sheet.

    python blockbench/tools/compare_in_game.py basic_controller   a controller in hand, worn and in use
    python blockbench/tools/compare_in_game.py remote_control_unit   the RCU with each upgrade
    python blockbench/tools/compare_in_game.py rcu_antennas   the antennas, the dish at rest and aiming at the pilot, the hoop turning
    python blockbench/tools/compare_in_game.py rcu_mounts     the RCU on floor, walls and ceiling with each antenna, and a T1 connecting
    python blockbench/tools/compare_in_game.py rcu_gps        the heading ring, alone, under each antenna and on a vehicle
    python blockbench/tools/compare_in_game.py rcu_selection  the RCU's outline with each upgrade
    python blockbench/tools/compare_in_game.py fpv_camera     the camera, its two states, six directions and outline
    python blockbench/tools/compare_in_game.py fpv_angles     what cameras turned forward and back show in FPV: the sky is always up
    python blockbench/tools/compare_in_game.py fpv_goggles    the goggles on the head: at rest, coming down and over the eyes
    python blockbench/tools/compare_in_game.py fpv_goggles_hand   the goggles in each hand, on their way to the head and put on by a real use
    python blockbench/tools/compare_in_game.py fpv_goggles_helmets   the goggles in their Curios slot, over Minecraft's helmets
    python blockbench/tools/compare_in_game.py fpv_hud        the FPV HUD of a named vehicle: going in, every element, a stick held, going out
    python blockbench/tools/compare_in_game.py tooltips       each item's tooltip, as it is and with Shift held, in both languages
    python blockbench/tools/compare_in_game.py transmitter_keypad   the T3's keypad closed, opening, open and lit, on another player
    python blockbench/tools/compare_in_game.py transmitter_controls   each controller's body with its controls held, on another player
    python blockbench/tools/compare_in_game.py transmitter_hand   each transmitter in another player's right and left hand
    python blockbench/tools/compare_in_game.py transmitter_beacon   the blinking tips of a connected T3, at night
    python blockbench/tools/compare_in_game.py screens        every screen in three sizes and both languages; fails on hidden controls and cut texts
    python blockbench/tools/compare_in_game.py label_gun      the Label Gun in the hand, its dialog and what goggles show about a labelled link
    python blockbench/tools/compare_in_game.py icons          the item icons in the inventory and on the hotbar
    python blockbench/tools/compare_in_game.py blocks             bench of blocks
    python blockbench/tools/compare_in_game.py media_kit      the captures of the project page (docs/MEDIA_KIT.md), over real terrain

With REVIEW_SHADERS=<a pack's file name in runs/client/shaderpacks> the game runs with Iris and that pack.
REVIEW_QUICK=1 keeps the screens to one size and one language, and transmitter_hand to the T3, to look at a change before the whole round.
REVIEW_GRADLE_ARGS are passed on to Gradle, as in -Pr_ui_lib_jar=<path> to review with a library not yet published.

Opens a game window for about a minute; it must stay open, though not in front. Shots and sheet (folha.png) go to runs/visual-review/jogo/<piece> (outside Git: they show
Create's assets).
"""
import os, shutil, subprocess, sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

INTEGRATIONS = {'fpv_goggles_helmets': ['curios']}  # the scenes that need an optional mod
ROOT = Path(__file__).resolve().parents[2]
REVIEW = ROOT / 'runs/visual-review'
OPTIONS = '''version:3955
renderDistance:6
simulationDistance:5
onboardAccessibility:false
skipMultiplayerWarning:true
pauseOnLostFocus:false
tutorialStep:none
maxFps:60
fov:0.0
guiScale:3
soundCategory_master:0.0
bobView:false
enableVsync:false
renderClouds:"false"
'''


def launch(command, env):
    """Runs the game and returns its log; a failed mod load leaves it on an error screen, so that ends it at once."""
    game = subprocess.Popen(command, cwd=ROOT, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors='replace')
    lines = []
    for line in game.stdout:
        lines.append(line)
        if 'broken mod state' in line or 'Reported exception thrown' in line or '#@!@# Game crashed' in line:
            lines.append('REVIEW THE GAME FAILED\n')
            if os.name == 'nt': subprocess.run(['taskkill', '/T', '/F', '/PID', str(game.pid)], capture_output=True)
            else: game.terminate()
            break
    return game.wait(), ''.join(lines)


def shaders(game, pack):
    """Turns the shader pack on in the review's game folder. Sodium and Iris only start from a mods folder, not from
    -Pintegrations, so they come from runs/client/mods; returns the copies, to be taken away afterwards."""
    source, folder = ROOT / 'runs/client/shaderpacks' / pack, game / 'shaderpacks'
    for name in ('shaderpacks', 'config', 'mods'): (game / name).mkdir(exist_ok=True)
    if not (folder / pack).exists(): (shutil.copytree if source.is_dir() else shutil.copy)(source, folder / pack)
    (game / 'config/iris.properties').write_text(f'enableShaders=true\nshaderPack={pack}\ndisableUpdateMessage=true\n', encoding='utf8')
    jars = [j for name in ('sodium', 'iris') for j in (ROOT / 'runs/client/mods').glob(f'{name}-*.jar')]
    return [Path(shutil.copy(j, game / 'mods')) for j in jars]


def main(piece):
    pack = os.environ.get('REVIEW_SHADERS')
    game, out = REVIEW / 'game', REVIEW / 'jogo' / (piece + (f'_{Path(pack).stem}' if pack else ''))
    game.mkdir(parents=True, exist_ok=True)
    if not (game / 'options.txt').exists(): (game / 'options.txt').write_text(OPTIONS)
    env = {**os.environ, 'GRADLE_USER_HOME': os.environ.get('GRADLE_USER_HOME') or str(ROOT / '.gradle-create_rc')}
    wrapper = ROOT / ('gradlew.bat' if os.name == 'nt' else 'gradlew')
    integrations, mods = INTEGRATIONS.get(piece, ()), shaders(game, pack) if pack else []
    extra = [f'-Pintegrations={",".join(integrations)}'] if integrations else []
    extra += os.environ.get('REVIEW_GRADLE_ARGS', '').split()
    try: code, text = launch([str(wrapper), '--offline', 'runVisualReview', f'-Ppiece={piece}', *extra, '--console=plain'], env)
    finally:
        for jar in mods: jar.unlink()
    (REVIEW / 'compare.log').write_text(text, encoding='utf8')
    for line in text.splitlines():
        if 'REVIEW' in line or 'BUILD' in line or 'error:' in line or 'Missing textures' in line or 'Unable to load model' in line: print(line[-200:])
    shots = sorted((game / 'screenshots').glob('*.png'))
    if code or not shots: sys.exit(f'no captures; see {REVIEW / "compare.log"}')
    if any(Image.open(s).width < 640 for s in shots): sys.exit('the game window was minimised, so the captures are empty; run again and leave it open')
    out.mkdir(parents=True, exist_ok=True)
    for s in shots: shutil.copy(s, out / s.name)
    w, h = 640, 360; rows = -(-len(shots) // 3)
    board = Image.new('RGB', (w * 3, (h + 4) * rows)); d = ImageDraw.Draw(board); font = ImageFont.load_default(18)
    for i, shot in enumerate(shots):
        x, y = i % 3 * w, i // 3 * (h + 4)
        board.paste(Image.open(shot).convert('RGB').resize((w, h), Image.LANCZOS), (x, y))
        d.text((x + 8, y + 6), shot.stem, (255, 255, 255), font, stroke_width=2, stroke_fill=(0, 0, 0))
    board.save(out / 'folha.png'); print('sheet', out / 'folha.png')
    if 'REVIEW DONE' not in text: sys.exit(f'the game stopped before the last capture; see {REVIEW / "compare.log"}')
    if 'REVIEW AUDIT' in text: sys.exit('a screen has hidden controls or cut texts; see the REVIEW AUDIT lines')


main(sys.argv[1])
