import json
import random
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import yaml
from PIL import Image

HERE = Path(__file__).parent


def make_dataset(root, names, splits, polygons=False, seed=0):
    rng = random.Random(seed)
    root = Path(root)
    for split, count in splits.items():
        (root / split / "images").mkdir(parents=True)
        (root / split / "labels").mkdir(parents=True)
        for i in range(count):
            color = (rng.randint(0, 255), rng.randint(0, 255), rng.randint(0, 255))
            Image.new("RGB", (800, 600), color).save(root / split / "images" / f"{split}_{i}.jpg")
            cls = rng.randrange(len(names))
            line = f"{cls} 0.1 0.1 0.3 0.1 0.3 0.4 0.1 0.4" if polygons else f"{cls} 0.5 0.5 0.2 0.1"
            (root / split / "labels" / f"{split}_{i}.txt").write_text(line)
    (root / "data.yaml").write_text(yaml.safe_dump({"names": names, "nc": len(names)}))


class MergeTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        make_dataset(self.tmp / "raw" / "a", ["crack", "dust", "normal"], {"train": 8, "valid": 2, "test": 2}, seed=1)
        make_dataset(self.tmp / "raw" / "b", ["Hot Spots", "PID Effect", "mystery"], {"train": 8, "valid": 2, "test": 2}, polygons=True, seed=2)
        make_dataset(self.tmp / "own", ["CRACK", "bird droppings"], {"train": 10}, seed=3)
        shutil.copy(self.tmp / "raw/a/train/images/train_0.jpg", self.tmp / "raw/b/train/images/train_0.jpg")
        self.out = self.tmp / "merged"

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def run_merge(self, profile):
        result = subprocess.run(
            [sys.executable, str(HERE / "merge_datasets.py"), "--profile", profile,
             "--raw", str(self.tmp / "raw"), "--own", str(self.tmp / "own"), "--out", str(self.out)],
            capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        return json.loads((self.out / "merge_report.json").read_text())

    def test_defect_profile(self):
        report = self.run_merge("defect")
        data = yaml.safe_load((self.out / "data.yaml").read_text())
        self.assertEqual(data["names"], ["CRACK", "HOTSPOT", "DIODE_FAILURE", "PID_EFFECT", "OBSTRUCTION", "BIRD_DROPPINGS"])
        self.assertEqual(report["per_source"]["b"]["duplicates"], 1)
        self.assertIn("mystery", report["unmapped_names"]["b"])
        self.assertGreater(report["images"]["test"], 0)
        for label_file in (self.out / "train" / "labels").glob("*.txt"):
            for line in label_file.read_text().splitlines():
                parts = line.split()
                self.assertEqual(len(parts), 5)
                self.assertLess(int(parts[0]), 6)
                self.assertTrue(all(0 <= float(v) <= 1 for v in parts[1:]))

    def test_dust_is_not_in_defect_profile(self):
        report = self.run_merge("defect")
        self.assertNotIn("SOILING_MODERATE", report["instances"]["train"])

    def test_images_and_labels_match(self):
        self.run_merge("defect")
        for split in ("train", "val", "test"):
            images = {p.stem for p in (self.out / split / "images").iterdir()}
            labels = {p.stem for p in (self.out / split / "labels").iterdir()}
            self.assertEqual(images, labels)


if __name__ == "__main__":
    unittest.main()
