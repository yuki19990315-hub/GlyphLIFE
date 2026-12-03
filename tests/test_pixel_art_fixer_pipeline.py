"""Regression tests for optional pre-import repair (no RD Flow weights required)."""
import importlib.util
import tempfile
import unittest
from pathlib import Path
from PIL import Image

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "pixel_art_fixer_pipeline.py"
spec = importlib.util.spec_from_file_location("pixel_pipeline", SCRIPT)
pipeline = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pipeline)


class PixelPipelineTests(unittest.TestCase):
    def test_real_native_skips_fix(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            png = root / "native.png"
            im = Image.new("RGBA", (64,64), (0,0,0,0))
            for y in range(12,52):
                for x in range(14,50):
                    im.putpixel((x,y), (240,50,40,255))
            im.save(png)
            result = pipeline.process_file(png,root/"out","auto",None,False)
            self.assertFalse(result["repair_applied"])
            self.assertEqual(result["colors_including_alpha"],2)
            with Image.open(result["game_asset"]) as output:
                self.assertEqual(output.size,(64,64))
            self.assertTrue(Path(result["comparison"]).exists())

    def test_larger_input_requires_fixer_in_auto(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            png=root/"fake.png"
            Image.new("RGBA",(512,512),"red").save(png)
            with self.assertRaises(ValueError):
                pipeline.process_file(png,root/"out","auto",None,False)

    def test_force_needs_upstream_checkout(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            png=root/"native.png"
            Image.new("RGBA",(64,64),"red").save(png)
            with self.assertRaises(FileNotFoundError):
                pipeline.process_file(png,root/"out","force",root/"missing",False)

    def test_many_colors_are_bounded(self):
        im=Image.new("RGBA",(64,64),(0,0,0,0))
        for y in range(12,50):
            for x in range(12,50):
                im.putpixel((x,y), ((x*13)%256,(y*17)%256,(x*y)%256,255))
        final=pipeline.fit_native(im)
        self.assertLessEqual(len(set(final.getdata())),16)
        self.assertEqual(final.size,(64,64))
        self.assertEqual(final.getpixel((0,0))[3],0)


if __name__=="__main__":
    unittest.main()
