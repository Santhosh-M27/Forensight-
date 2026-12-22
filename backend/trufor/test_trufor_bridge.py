"""Exercise real bridge pre/postprocessing with a synthetic model subprocess.

This is deliberately NOT an accuracy test or a substitute for the upstream weights.
Run with the bridge's Pillow, numpy and matplotlib dependencies installed.
"""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from PIL import Image


BRIDGE = Path(__file__).with_name("trufor_bridge.py").resolve()
MOCK_MODEL = """
import os
import sys
from pathlib import Path
from PIL import Image
import numpy as np

source = Path(sys.argv[sys.argv.index('-in') + 1])
out = Path(sys.argv[sys.argv.index('-out') + 1])
with Image.open(source) as image:
    assert image.size == (768, 512), image.size
score = np.nan if os.environ.get('SYNTHETIC_BAD_SCORE') else 0.25
np.savez(out / 'synthetic.npz', score=score,
         conf=np.full((10, 15), 0.8), map=np.full((10, 15), 0.2))
"""


class BridgeTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        code = self.root / "model" / "src"
        weights = self.root / "model" / "weights"
        code.mkdir(parents=True)
        weights.mkdir()
        (code / "trufor_test.py").write_text(MOCK_MODEL)
        (weights / "trufor.pth.tar").touch()  # Only a fixture; not loaded.
        self.input = self.root / "source.png"
        Image.new("RGB", (1200, 800), "white").save(self.input)
        self.env = {**os.environ, "TRUFOR_ROOT": str(self.root / "model"),
                    "TRUFOR_OUTPUT_DIR": str(self.root / "output"),
                    "TRUFOR_MAX_SIDE": "768", "TRUFOR_PYTHON": sys.executable}
        self.env.pop("SYNTHETIC_BAD_SCORE", None)

    def tearDown(self):
        self.tmp.cleanup()

    def run_bridge(self):
        return subprocess.run([sys.executable, str(BRIDGE), str(self.input), "synthetic"],
                              env=self.env, text=True, capture_output=True, timeout=30)

    def test_real_preprocessing_and_output_artifacts(self):
        result = self.run_bridge()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("Input image: 1200x800; TruFor model input: 768x512", result.stdout)
        self.assertIn("Score: 0.2500000000", result.stdout)
        for file_name in ("trufor_localization_map.png", "trufor_confidence_map.png"):
            paths = list((self.root / "output").rglob(file_name))
            self.assertEqual(1, len(paths))
            with Image.open(paths[0]) as generated:
                self.assertEqual((15, 10), generated.size)
        with Image.open(self.input) as original:
            self.assertEqual((1200, 800), original.size)

    def test_invalid_model_score_rejected(self):
        self.env["SYNTHETIC_BAD_SCORE"] = "1"
        result = self.run_bridge()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("Invalid TruFor image score", result.stdout)


if __name__ == "__main__":
    unittest.main()
