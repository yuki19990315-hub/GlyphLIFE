"""Generate native Monster Quest sprites using a separately installed RD Flow 64 checkout."""
import argparse
import subprocess
import sys
import tempfile
from pathlib import Path
from PIL import Image

def normalize(source, target):
    im = Image.open(source).convert("RGBA")
    if im.size != (64, 64):
        raise ValueError("Expected native 64x64 output")
    mask = im.getchannel("A").point(lambda a: 255 if a >= 128 else 0)
    if not mask.getbbox() or mask.getextrema() != (0, 255):
        raise ValueError("Expected visible sprite with transparent background")
    rgb = im.convert("RGB")
    samples = [p[:3] for p in im.getdata() if p[3] >= 128]
    strip = Image.new("RGB", (len(samples), 1))
    strip.putdata(samples)
    palette = strip.quantize(colors=15, dither=Image.Dither.NONE)
    out = rgb.quantize(palette=palette, dither=Image.Dither.NONE).convert("RGBA")
    out.putalpha(mask)
    out.putdata([p if p[3] else (0,0,0,0) for p in out.getdata()])
    assert len(set(out.getdata())) <= 16
    out.save(target)

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--rd-root", type=Path, required=True)
    p.add_argument("--caption", required=True)
    p.add_argument("--out", type=Path, required=True)
    p.add_argument("--seed", type=int, default=42)
    p.add_argument("--count", type=int, choices=range(1,9), default=4)
    p.add_argument("--text-device", choices=["auto","cpu","cuda","mps"], default="auto")
    p.add_argument("--model-device", choices=["auto","cpu","cuda","mps"], default="auto")
    a = p.parse_args()
    root = a.rd_root.resolve()
    a.out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run([sys.executable, str(root/"generate.py"), a.caption,
            "--n", str(a.count), "--seed", str(a.seed), "--scale", "1",
            "--out", tmp, "--text-device", a.text_device,
            "--model-device", a.model_device], cwd=root, check=True)
        files = sorted(Path(tmp).glob("*.png"))
        if len(files) != a.count:
            raise RuntimeError("Unexpected output count")
        for f in files:
            normalize(f, a.out / f.name)
        (a.out / "caption.txt").write_text(a.caption, encoding="utf-8")

if __name__ == "__main__":
    main()
