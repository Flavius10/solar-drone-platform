import json
import tempfile
import unittest
from pathlib import Path

import yaml
from PIL import Image

from detection_metrics import average_precision, evaluate, format_table, iou, yolo_label_to_boxes
from yolo_to_coco import convert


class MetricsTest(unittest.TestCase):
    def test_iou(self):
        self.assertAlmostEqual(iou((0, 0, 10, 10), (0, 0, 10, 10)), 1.0)
        self.assertAlmostEqual(iou((0, 0, 10, 10), (5, 0, 15, 10)), 1 / 3)
        self.assertEqual(iou((0, 0, 1, 1), (5, 5, 6, 6)), 0.0)

    def test_average_precision_perfect_and_empty(self):
        self.assertAlmostEqual(average_precision([(0.9, True), (0.8, True)], 2), 1.0)
        self.assertIsNone(average_precision([], 0))
        self.assertEqual(average_precision([(0.9, False)], 2), 0.0)

    def test_average_precision_with_a_false_positive_first(self):
        # FP at 0.9, TP at 0.8, one GT: precision at recall 1 is 0.5
        self.assertAlmostEqual(average_precision([(0.9, False), (0.8, True)], 1), 0.5)

    def test_perfect_predictions_score_one(self):
        gt = {"a": [(0, (0, 0, 10, 10))], "b": [(1, (20, 20, 40, 40))]}
        pred = {"a": [(0, 0.9, (0, 0, 10, 10))], "b": [(1, 0.8, (21, 21, 40, 40))]}
        r = evaluate(pred, gt, ["CRACK", "HOTSPOT"])
        self.assertEqual(r["mAP50"], 1.0)
        self.assertEqual(r["precision"], 1.0)
        self.assertEqual(r["recall"], 1.0)

    def test_wrong_class_and_duplicates_hurt(self):
        gt = {"a": [(0, (0, 0, 10, 10))]}
        pred = {"a": [(1, 0.9, (0, 0, 10, 10)),          # right place, wrong class
                      (0, 0.8, (0, 0, 10, 10)),          # correct
                      (0, 0.7, (0, 0, 10, 10))]}         # duplicate of the same object -> false positive
        r = evaluate(pred, gt, ["CRACK", "HOTSPOT"])
        crack = r["per_class"]["CRACK"]
        self.assertEqual(crack["AP50"], 1.0)             # the TP ranks above the duplicate
        self.assertEqual(crack["precision"], 0.5)
        self.assertIsNone(r["per_class"]["HOTSPOT"]["AP50"])   # no ground truth for it
        self.assertEqual(r["mAP50"], 1.0)                      # classes without GT are not averaged

    def test_low_confidence_predictions_do_not_count_for_precision_recall(self):
        gt = {"a": [(0, (0, 0, 10, 10))]}
        pred = {"a": [(0, 0.1, (0, 0, 10, 10))]}
        r = evaluate(pred, gt, ["CRACK"], conf_thr=0.25)
        self.assertEqual(r["recall"], 0.0)
        self.assertEqual(r["mAP50"], 1.0)                      # AP still sees it

    def test_yolo_label_conversion(self):
        boxes = yolo_label_to_boxes("1 0.5 0.5 0.2 0.1\n\nbad line", 200, 100)
        self.assertEqual(len(boxes), 1)
        c, (x1, y1, x2, y2) = boxes[0]
        self.assertEqual(c, 1)
        for got, want in zip((x1, y1, x2, y2), (80.0, 45.0, 120.0, 55.0)):
            self.assertAlmostEqual(got, want)

    def test_table_has_one_column_per_model(self):
        r = evaluate({"a": [(0, 0.9, (0, 0, 1, 1))]}, {"a": [(0, (0, 0, 1, 1))]}, ["CRACK"])
        table = format_table({"YOLO11": r, "RF-DETR base": r})
        self.assertIn("| metric | YOLO11 | RF-DETR base |", table)
        self.assertIn("AP50 CRACK", table)


class ConvertTest(unittest.TestCase):
    def test_yolo_to_coco(self):
        with tempfile.TemporaryDirectory() as tmp:
            src, dst = Path(tmp) / "yolo", Path(tmp) / "coco"
            for split in ("train", "val"):
                (src / split / "images").mkdir(parents=True)
                (src / split / "labels").mkdir(parents=True)
                Image.new("RGB", (400, 200)).save(src / split / "images" / f"{split}.jpg")
            (src / "train" / "labels" / "train.txt").write_text("1 0.5 0.5 0.5 0.5\n0 0.25 0.25 0.1 0.2\n")
            (src / "val" / "labels" / "val.txt").write_text("")      # background image
            (src / "data.yaml").write_text(yaml.safe_dump({"names": ["CRACK", "HOTSPOT"]}))

            names, summary = convert(src, dst)

            self.assertEqual(names, ["CRACK", "HOTSPOT"])
            self.assertEqual(summary, {"train": (1, 2), "valid": (1, 0)})
            coco = json.loads((dst / "train" / "_annotations.coco.json").read_text())
            self.assertEqual([c["id"] for c in coco["categories"]], [0, 1, 2])
            self.assertEqual(coco["images"][0]["width"], 400)
            first = coco["annotations"][0]
            self.assertEqual(first["category_id"], 2)                 # HOTSPOT (index 1) -> id 2
            self.assertEqual(first["bbox"], [100.0, 50.0, 200.0, 100.0])
            self.assertTrue((dst / "train" / "train.jpg").exists())
            self.assertTrue((dst / "valid" / "_annotations.coco.json").exists())


if __name__ == "__main__":
    unittest.main()
