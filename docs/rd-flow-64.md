# RD Flow 64 experimental asset pipeline

Personal/noncommercial model use only. Read https://github.com/Retro-Diffusion/rd-flow-64/blob/main/MODEL_LICENSE.md before downloading. Generated images may be included in games, but not used for ML training. No model weights are bundled.

Install upstream RD Flow 64 and its requirements in a PC Python environment. In that same environment run from GlyphLIFE:

```
python scripts/rd_flow_monsters.py --rd-root ../rd-flow-64 --caption "A single full-body side-facing fantasy wolf monster sprite, white fur, blue lightning horns, four distinct paws, long angular tail, centered with transparent margins, crisp pixel clusters, dark outline, no text, no ground shadow." --out ./rd-output --seed 42 --text-device cpu
```

Use a detailed English caption (upstream recommends 120–200 words). Select a generated PNG and use the existing Monster Quest artwork import for the desired monster and evolution stage. The script rejects non-native dimensions and opaque/empty images, limits the palette to 15 opaque colors plus transparency, and preserves the original pixel grid. It does not generate animation or DNA metadata. Android inference and automatic in-game generation are not implemented. Actual model inference must be tested on a suitable PC.
