# Pixel Art Fixer for Monster Quest

Source: https://github.com/Retro-Diffusion/pixel-art-fixer (MIT-licensed code).
It detects the implied pixel grid in fake/upscaled pixel art and reconstructs a
native raster. It is **not** a creature generator, animator, or a repair for
incorrect anatomy. No service calls, GPU, or weights are required.

## Usage (PC preparation stage)

Install Python/Pillow and the upstream Pixel Art Fixer separately:

```bash
git clone https://github.com/Retro-Diffusion/pixel-art-fixer.git ../pixel-art-fixer
python -m pip install -r ../pixel-art-fixer/python/requirements.txt
python scripts/pixel_art_fixer_pipeline.py --input ./incoming-sprites \
  --out ./fixed-previews --fixer-root ../pixel-art-fixer --mode auto
python -m unittest discover -s tests -p 'test_pixel_art_fixer_pipeline.py'
```

- `auto` **skips** existing 64x64 rasters; larger images are sent through upstream
  detection and reconstruction. It does not magically improve authentic 64px art.
- `skip` bypasses the fixer and runs only the size/palette compatibility conversion.
- `force` explicitly reconstructs any input, including 64px art; use only after inspection.
- All runs preserve source files. Results include `*.fixed-native.png` (when run),
  `*.64px.png`, `*.comparison.png`, and JSON reports. **Nothing is imported or
  replaced in Monster Quest automatically.**
- The final sprite is centered in 64x64 using nearest-neighbor, with a palette of
  at most 15 opaque colors plus transparency. This enforces the project limit
  but can lose subtle accents. Inspect silhouettes and limb/wing direction manually.
- Only import an accepted `*.64px.png` using Monster Quest's existing artwork
  import screen and select the intended monster/evolution stage.
- Upstream's neural web-only fixer is **not** this MIT-licensed local implementation.

## Relation to RD Flow 64

RD Flow 64 generates native 64x64 images. Use `--mode skip` for those,
or just import them directly through the current Monster Quest pipeline.
Use Pixel Art Fixer for *other* upscaled/blurred AI pixel art, e.g. 512px
fake pixel illustrations. This tool is deliberately separate from the Android
runtime so APK size, existing saves, and renderers are unchanged.

Neither image generation nor third-party fixer integration has been benchmarked
on production game assets in this PR. No weights or upstream sources are copied
into the repository.
