"""Runs the game and lays the original beside its preview, from the same camera and light.

    python blockbench/tools/compare_in_game.py basic_controller   original x preview of a controller
    python blockbench/tools/compare_in_game.py remote_control_unit   the RCU and its preview block
    python blockbench/tools/compare_in_game.py rcu_antennas   the antennas, the dish aiming and the hoop turning
    python blockbench/tools/compare_in_game.py rcu_gps        the heading ring, alone, under each antenna and on a vehicle
    python blockbench/tools/compare_in_game.py rcu_selection  the RCU's outline with each upgrade
    python blockbench/tools/compare_in_game.py fpv_camera     the camera, its two states, six directions and outline
    python blockbench/tools/compare_in_game.py fpv_goggles    the goggles on the head: at rest, coming down and over the eyes
    python blockbench/tools/compare_in_game.py fpv_goggles_helmets   the goggles in their Curios slot, over Minecraft's helmets
    python blockbench/tools/compare_in_game.py blocks             bench of blocks, no pairs

Opens a game window for about a minute; it must stay open, though not in front. Shots and board go to runs/visual-review/jogo/<piece> (outside Git: they show
Create's assets).
"""
import os, shutil, subprocess, sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

INTEGRATIONS = {'fpv_goggles_helmets': ('-Pintegrations=curios',)}  # the scenes that need an optional mod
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
        if 'broken mod state' in line:
            lines.append('REVIEW MOD LOADING FAILED\n')
            if os.name == 'nt': subprocess.run(['taskkill', '/T', '/F', '/PID', str(game.pid)], capture_output=True)
            else: game.terminate()
            break
    return game.wait(), ''.join(lines)


def main(piece):
    game, out = REVIEW / 'game', REVIEW / 'jogo' / piece
    game.mkdir(parents=True, exist_ok=True)
    if not (game / 'options.txt').exists(): (game / 'options.txt').write_text(OPTIONS)
    env = {**os.environ, 'GRADLE_USER_HOME': str(ROOT / '.gradle-create_rc')}
    wrapper = ROOT / ('gradlew.bat' if os.name == 'nt' else 'gradlew')
    code, text = launch([str(wrapper), '--offline', 'runVisualReview', f'-Ppiece={piece}', *INTEGRATIONS.get(piece, ()), '--console=plain'], env)
    (REVIEW / 'compare.log').write_text(text, encoding='utf8')
    for line in text.splitlines():
        if 'REVIEW' in line or 'BUILD' in line or 'error:' in line or 'Missing textures' in line or 'Unable to load model' in line: print(line[-200:])
    shots = sorted((game / 'screenshots').glob('*.png'))
    if code or not shots: sys.exit(f'no captures; see {REVIEW / "compare.log"}')
    if any(Image.open(s).width < 640 for s in shots): sys.exit('the game window was minimised, so the captures are empty; run again and leave it open')
    out.mkdir(parents=True, exist_ok=True)
    for s in shots: shutil.copy(s, out / s.name)
    names = [s.stem[:-9] for s in shots if s.stem.endswith('-original')]
    if not names: return
    w, h = 640, 360
    board = Image.new('RGB', (w * 2, (h + 4) * len(names))); d = ImageDraw.Draw(board); font = ImageFont.load_default(18)
    for i, n in enumerate(names):
        for k, side in enumerate(('original', 'previa')):
            board.paste(Image.open(out / f'{n}-{side}.png').convert('RGB').resize((w, h), Image.LANCZOS), (k * w, i * (h + 4)))
            d.text((k * w + 8, i * (h + 4) + 6), f'{n} / {side}', (255, 255, 255), font, stroke_width=2, stroke_fill=(0, 0, 0))
    board.save(out / 'comparacao.png'); print('board', out / 'comparacao.png')


main(sys.argv[1])
