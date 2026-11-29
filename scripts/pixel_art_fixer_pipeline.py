"""Optional, non-destructive Pixel Art Fixer preprocessor for Monster Quest art.

Install the upstream MIT-licensed Pixel Art Fixer separately:
https://github.com/Retro-Diffusion/pixel-art-fixer
Only external/upscaled images are eligible for auto repair. Native 64px sprites
are deliberately never reconstructed in automatic mode.
"""
from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
from pathlib import Path
from PIL import Image, ImageOps, ImageDraw


def already_native(image: Image.Image) -> bool:
    """64x64 is already the target raster; don't hallucinate an underlying grid."""
    return image.size == (64, 64)


def quantize_rgba(image: Image.Image, colors: int = 15) -> Image.Image:
    """Palette-reduce only visible RGB, preserving binary transparency."""
    rgba = image.convert("RGBA")
    pixels = list(rgba.getdata())
    visible = [p[:3] for p in pixels if p[3] >= 128]
    if not visible:
        raise ValueError("Image contains no visible sprite pixels")
    strip = Image.new("RGB", (len(visible), 1))
    strip.putdata(visible)
    palette = strip.quantize(colors=colors, dither=Image.Dither.NONE)
    rgb = rgba.convert("RGB").quantize(palette=palette, dither=Image.Dither.NONE).convert("RGB")
    result = Image.new("RGBA", rgba.size, (0, 0, 0, 0))
    result.putdata([
        (*color, 255) if original[3] >= 128 else (0, 0, 0, 0)
        for color, original in zip(rgb.getdata(), pixels)
    ])
    assert len(set(result.getdata())) <= colors + 1
    return result


def fit_native(image: Image.Image) -> Image.Image:
    """Centre without cropping; no fractional resampling or edge anti-aliasing."""
    rgba = image.convert("RGBA")
    mask = rgba.getchannel("A").point(lambda a: 255 if a >= 128 else 0)
    bounds = mask.getbbox()
    if not bounds:
        raise ValueError("Empty alpha silhouette")
    crop = rgba.crop(bounds)
    w, h = crop.size
    # Never scale up small native sprites: preserve original pixels.
    ratio = min(56 / w, 56 / h, 1.0)
    target = (max(1, int(w * ratio)), max(1, int(h * ratio)))
    if target != crop.size:
        crop = crop.resize(target, Image.Resampling.NEAREST)
    canvas = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    canvas.alpha_composite(crop, ((64 - crop.width)//2, (64 - crop.height)//2))
    return quantize_rgba(canvas)


def run_fixer(source: Path, destination: Path, root: Path, fast: bool) -> dict:
    package = (root / "python" / "pixelfixer").resolve()
    if not (package / "cli.py").is_file():
        raise FileNotFoundError("Expected upstream pixel-art-fixer/python/pixelfixer/cli.py")
    env = os.environ.copy()
    env["PYTHONPATH"] = str(package.parent) + os.pathsep + env.get("PYTHONPATH", "")
    destination.parent.mkdir(parents=True, exist_ok=True)
    cmd = [sys.executable, "-m", "pixelfixer.cli", str(source), "--extract", str(destination)]
    if fast:
        cmd.append("--fast")
    proc = subprocess.run(cmd, env=env, capture_output=True, text=True, timeout=180)
    if proc.returncode != 0 or not destination.is_file():
        raise RuntimeError("Pixel Art Fixer failed: " + (proc.stderr or proc.stdout)[-1800:])
    if destination.stat().st_size > 12_000_000:
        raise ValueError("Fixer output exceeded size limit")
    return {"command": "python -m pixelfixer.cli", "returncode": proc.returncode}


def comparison(original: Image.Image, repaired: Image.Image, final: Image.Image, path: Path) -> None:
    view = Image.new("RGB", (3*256, 284), "#25303a")
    canvas = ImageDraw.Draw(view)
    for index, (im, title) in enumerate([
        (original, "ORIGINAL"), (repaired, "PIXEL FIXER"), (final, "64x64 GAME ASSET")
    ]):
        thumb = ImageOps.contain(im.convert("RGBA"), (248, 248),
                                 method=Image.Resampling.NEAREST)
        backdrop = Image.new("RGBA", (256, 256), "#d2dce1")
        backdrop.alpha_composite(thumb, ((256-thumb.width)//2, (256-thumb.height)//2))
        view.paste(backdrop.convert("RGB"), (index*256, 0))
        canvas.text((index*256+8, 260), title, fill="white")
    view.save(path)


def process_file(source: Path, out: Path, mode: str, fixer_root: Path | None, fast: bool) -> dict:
    if not source.is_file() or source.suffix.lower() not in (".png", ".jpg", ".jpeg", ".webp"):
        raise ValueError("Expected supported image file")
    if source.stat().st_size > 12_000_000:
        raise ValueError("Input exceeds 12MB limit")
    with Image.open(source) as loaded:
        width, height = loaded.size
        if width < 16 or height < 16 or width*height > 4_000_000:
            raise ValueError("Invalid image dimensions")
        original = loaded.convert("RGBA")
    was_native = already_native(original)
    # Explicit user intent only: never silently overwrite an authored sprite.
    should_fix = mode == "force" or (mode == "auto" and not was_native)
    out.mkdir(parents=True, exist_ok=True)
    stem = source.stem
    repaired = original
    applied = False
    if should_fix:
        if fixer_root is None:
            raise ValueError("--fixer-root is required when repair is selected")
        intermediate = out / f"{stem}.fixed-native.png"
        run_fixer(source, intermediate, fixer_root, fast)
        with Image.open(intermediate) as im:
            repaired = im.convert("RGBA")
        applied = True
    final = fit_native(repaired)
    final_path = out / f"{stem}.64px.png"
    comparison_path = out / f"{stem}.comparison.png"
    final.save(final_path)
    comparison(original, repaired, final, comparison_path)
    result = {
        "source": str(source), "original_size": [width, height],
        "native_input": was_native, "repair_applied": applied,
        "fixer_mode": mode, "repaired_size": list(repaired.size),
        "game_asset": str(final_path), "comparison": str(comparison_path),
        "colors_including_alpha": len(set(final.getdata())),
        "note": "Generated preview only; no automatic replacement of existing game assets.",
    }
    (out / f"{stem}.report.json").write_text(
        json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return result


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, required=True, help="PNG/JPEG/WebP or folder")
    parser.add_argument("--out", type=Path, required=True, help="Separate output folder")
    parser.add_argument("--fixer-root", type=Path, default=None,
                        help="Checkout of Retro-Diffusion/pixel-art-fixer")
    parser.add_argument("--mode", choices=["auto", "skip", "force"], default="auto")
    parser.add_argument("--fast", action="store_true", help="Use fast upstream detector")
    args = parser.parse_args()
    paths = sorted(p for p in args.input.iterdir() if p.suffix.lower() in
                   (".png", ".jpg", ".jpeg", ".webp")) if args.input.is_dir() else [args.input]
    if not paths:
        parser.error("No supported files")
    if args.input.resolve() == args.out.resolve():
        parser.error("Input and output directories must differ")
    results = []
    failed = 0
    for source in paths:
        try:
            results.append(process_file(source, args.out, args.mode, args.fixer_root, args.fast))
        except (OSError, ValueError, RuntimeError, subprocess.TimeoutExpired) as error:
            failed += 1
            results.append({"source": str(source), "error": str(error)})
    (args.out / "batch-report.json").write_text(
        json.dumps(results, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"processed": len(paths)-failed, "failed": failed, "out": str(args.out)}))
    if failed:
        sys.exit(1)


if __name__ == "__main__":
    main()
