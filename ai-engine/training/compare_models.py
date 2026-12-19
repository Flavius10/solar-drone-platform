"""Score YOLO and RF-DETR on the SAME test split with the SAME metric code.

    python compare_models.py --profile defect --yolo ../models/defect/defect_v2/weights/best.pt \
        --rfdetr ../models/defect/defect_rfdetr/checkpoint_best_total.pth --size base

Writes a markdown table next to the dataset (compare_<profile>.md) and prints it.
"""
import argparse
import json
from pathlib import Path

import yaml
from PIL import Image

from detection_metrics import evaluate, format_table, yolo_label_to_boxes

HERE = Path(__file__).parent
AI = HERE.parent
IMAGE_SUFFIXES = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}


def load_ground_truth(root: Path, split: str):
    images = sorted(p for p in (root / split / "images").iterdir() if p.suffix.lower() in IMAGE_SUFFIXES)
    truth = {}
    for image in images:
        with Image.open(image) as im:
            w, h = im.size
        label = root / split / "labels" / (image.stem + ".txt")
        truth[image.name] = yolo_label_to_boxes(label.read_text() if label.exists() else "", w, h)
    return images, truth


def predict_yolo(weights, images, conf):
    from ultralytics import YOLO
    model = YOLO(weights)
    out = {}
    for image in images:
        result = model.predict(str(image), conf=conf, verbose=False)[0]
        out[image.name] = [(int(b.cls[0]), float(b.conf[0]), tuple(float(v) for v in b.xyxy[0])) for b in result.boxes]
    return out


def predict_rfdetr(weights, size, num_classes, images, conf, offset=0):
    import rfdetr
    cls = getattr(rfdetr, {"nano": "RFDETRNano", "small": "RFDETRSmall", "base": "RFDETRBase",
                           "medium": "RFDETRMedium", "large": "RFDETRLarge"}[size])
    model = cls(pretrain_weights=weights, num_classes=num_classes)
    out = {}
    for image in images:
        with Image.open(image) as im:
            det = model.predict(im.convert("RGB"), threshold=conf)
        # Training data uses COCO ids 1..N, but the installed rfdetr reports 0-based class ids (verified: offset 0 -> mAP50 0.67, offset 1 -> 0.00)
        out[image.name] = [(int(c) - offset, float(s), tuple(float(v) for v in box))
                           for box, s, c in zip(det.xyxy, det.confidence, det.class_id)]
    return out


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--profile", choices=["defect", "soiling"], required=True)
    parser.add_argument("--data", default=None)
    parser.add_argument("--split", default="test", choices=["val", "test"])
    parser.add_argument("--yolo", default=None, help="path to best.pt")
    parser.add_argument("--rfdetr", default=None, help="path to the RF-DETR checkpoint (.pth)")
    parser.add_argument("--size", default="base", choices=["nano", "small", "base", "medium", "large"])
    parser.add_argument("--conf", type=float, default=0.05, help="low threshold for the PR curve")
    parser.add_argument("--report-conf", type=float, default=0.25, help="threshold for precision/recall")
    parser.add_argument("--rfdetr-offset", type=int, default=0, help="class_id - offset = YOLO class index (rfdetr 1.x reports 0-based ids; older versions 1-based -> 1)")
    parser.add_argument("--rfdetr-num-classes", type=int, default=None, help="head size when loading (default: number of classes; try +1)")
    parser.add_argument("--limit", type=int, default=0, help="only the first N images (quick diagnostic; nothing is written)")
    args = parser.parse_args()

    root = Path(args.data) if args.data else AI / "datasets" / f"merged_{args.profile}"
    names = yaml.safe_load((root / "data.yaml").read_text())["names"]
    if isinstance(names, dict):
        names = [names[k] for k in sorted(names, key=int)]
    images, truth = load_ground_truth(root, args.split)
    if args.limit:
        images = images[:args.limit]
        truth = {im.name: truth[im.name] for im in images}
    print(f"{len(images)} imagini in '{args.split}', {sum(len(v) for v in truth.values())} casete")

    results = {}
    if args.yolo:
        results["YOLO11"] = evaluate(predict_yolo(args.yolo, images, args.conf), truth, names, conf_thr=args.report_conf)
    if args.rfdetr:
        results[f"RF-DETR {args.size}"] = evaluate(
            predict_rfdetr(args.rfdetr, args.size, args.rfdetr_num_classes or len(names), images, args.conf, args.rfdetr_offset), truth, names, conf_thr=args.report_conf)
    if not results:
        raise SystemExit("Da cel putin --yolo sau --rfdetr.")

    table = format_table(results)
    print("\n" + table)
    if args.limit:
        print("\n(diagnostic cu --limit: nu s-a scris nimic)")
        return
    (root / f"compare_{args.profile}.md").write_text(table + "\n")
    (root / f"compare_{args.profile}.json").write_text(json.dumps(results, indent=2))
    print(f"\nSalvat in {root}/compare_{args.profile}.md")


if __name__ == "__main__":
    main()
