import argparse
import csv
import json
from pathlib import Path

HERE = Path(__file__).parent
MODELS = HERE.parent / "models"


def main():
    parser = argparse.ArgumentParser(description="Evalueaza un model pe split-ul de test, pe clase.")
    parser.add_argument("--profile", choices=["defect", "soiling"], required=True)
    parser.add_argument("--name", default=None)
    parser.add_argument("--data", default=None)
    parser.add_argument("--weights", default=None)
    parser.add_argument("--imgsz", type=int, default=1024)
    parser.add_argument("--split", default="test", choices=["val", "test"])
    parser.add_argument("--device", default=None)
    args = parser.parse_args()

    import torch
    from ultralytics import YOLO

    name = args.name or f"{args.profile}_v2"
    weights = args.weights or str(MODELS / args.profile / name / "weights" / "best.pt")
    data = args.data or str(HERE.parent / "datasets" / f"merged_{args.profile}" / "data.yaml")
    device = args.device if args.device is not None else (0 if torch.cuda.is_available() else "cpu")

    model = YOLO(weights)
    metrics = model.val(data=data, split=args.split, imgsz=args.imgsz, device=device, plots=True)

    rows = []
    for i, class_index in enumerate(metrics.box.ap_class_index):
        precision, recall, ap50, ap = metrics.box.class_result(i)
        rows.append({
            "class": metrics.names[int(class_index)],
            "precision": round(float(precision), 4),
            "recall": round(float(recall), 4),
            "mAP50": round(float(ap50), 4),
            "mAP50-95": round(float(ap), 4),
        })
    summary = {
        "weights": weights,
        "split": args.split,
        "mAP50": round(float(metrics.box.map50), 4),
        "mAP50-95": round(float(metrics.box.map), 4),
        "per_class": rows,
    }
    out_dir = Path(weights).parent.parent
    (out_dir / f"eval_{args.split}.json").write_text(json.dumps(summary, indent=2))
    with open(out_dir / f"eval_{args.split}.csv", "w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=["class", "precision", "recall", "mAP50", "mAP50-95"])
        writer.writeheader()
        writer.writerows(rows)
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
