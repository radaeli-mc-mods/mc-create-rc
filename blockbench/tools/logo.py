#!/usr/bin/env python3
"""The mod's logo and icon: the T1 transmitter, connected, with its mast out, rendered from its exported models.

    python blockbench/tools/logo.py

Writes docs/gallery/logo.png (1024, for the CurseForge page) and assets/create_rc/icon.png (512, the mod list).
Needs Pillow, Node and the shared media kit engine: MEDIA_KIT_HOME, ../mc-mods-media-kit or ../media-kit.
"""
import json
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/create_rc"
MODELS = ASSETS / "models/item/basic_controller"
TEXTURE = "basic_controller_bound"
VIEW = [55, -30, 0]  # from the pilot's side, the mast towards the top right corner
MAST_SHIFT = 16  # export-transmitter.mjs exports the antenna parts moved by this much in z
MAST_HINGE = [14, 3, 3]  # as in TransmitterShape: the mast folds out by -90 degrees about it


def engine():
    home = os.environ.get("MEDIA_KIT_HOME")
    places = [Path(home)] if home else [ROOT.parent / "mc-mods-media-kit", ROOT.parent / "media-kit"]
    for place in places:
        if (place / "cli.mjs").is_file():
            return place / "cli.mjs"
    raise SystemExit(f"Media kit engine not found in: {', '.join(map(str, places))}")


def elements(name):
    return json.loads((MODELS / f"{name}.json").read_text(encoding="utf-8"))["elements"]


def posed_model():
    parts = [e for e in elements("full") if e["name"] not in ("ant_mast", "ant_tip")]
    for part in elements("ant_mast"):
        part["from"][2] -= MAST_SHIFT
        part["to"][2] -= MAST_SHIFT
        part["rotation"] = {"angle": -90, "axis": "y", "origin": MAST_HINGE}
        parts.append(part)
    texture = f"create_rc:item/{TEXTURE}"
    return {"textures": {"0": texture, "particle": texture}, "elements": parts}


def render(folder):
    resources = folder / "resources/assets/create_rc"
    (resources / "models/item").mkdir(parents=True)
    (resources / "textures/item").mkdir(parents=True)
    (resources / "models/item/logo.json").write_text(json.dumps(posed_model()), encoding="utf-8")
    shutil.copy(ASSETS / f"textures/item/{TEXTURE}.png", resources / "textures/item")
    manifest = folder / "manifest.json"
    manifest.write_text(json.dumps({
        "outputDir": "./out",
        "provenanceFile": "./provenance.json",
        "blockAssetDefaults": {
            "source": {"type": "resources", "dir": "./resources"},
            "size": 1024, "margin": 0.06, "antialias": False, "shading": "gui",
        },
        "blockAssets": [{"id": "logo", "model": "create_rc:item/logo", "output": "./logo.png",
                         "view": {"rotation": VIEW}}],
        "sections": {},
    }), encoding="utf-8")
    subprocess.run(["node", str(engine()), "prepare-assets", "--manifest", str(manifest)], check=True)
    with Image.open(folder / "logo.png") as image:
        return image.convert("RGBA")


def centred(image):
    piece = image.crop(image.getbbox())
    canvas = Image.new("RGBA", image.size)
    canvas.alpha_composite(piece, ((canvas.width - piece.width) // 2, (canvas.height - piece.height) // 2))
    return canvas


def main():
    with tempfile.TemporaryDirectory() as folder:
        logo = centred(render(Path(folder)))
    page = ROOT / "docs/gallery/logo.png"
    page.parent.mkdir(parents=True, exist_ok=True)
    logo.save(page, optimize=True)
    logo.resize((512, 512), Image.LANCZOS).save(ASSETS / "icon.png", optimize=True)
    print(f"Wrote {page.relative_to(ROOT)} and {(ASSETS / 'icon.png').relative_to(ROOT)}")


if __name__ == "__main__":
    main()
