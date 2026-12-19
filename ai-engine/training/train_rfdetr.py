"""Train RF-DETR on the same merged dataset as YOLO (the professor asked for the comparison).

    pip install rfdetr
    python train_rfdetr.py --profile defect --size base --epochs 50 --batch 4

Output: ai-engine/models/<profile>/<profile>_rfdetr/  (checkpoint_best_total.pth ...)
"""
import argparse
from pathlib import Path

from yolo_to_coco import convert

HERE = Path(__file__).parent
AI = HERE.parent


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--profile", choices=["defect", "soiling"], required=True)
    parser.add_argument("--size", choices=["nano", "small", "base", "medium", "large"], default="base")
    parser.add_argument("--epochs", type=int, default=50)
    parser.add_argument("--batch", type=int, default=4)
    parser.add_argument("--grad-accum", type=int, default=4, help="effective batch = batch * grad-accum")
    parser.add_argument("--lr", type=float, default=1e-4)
    parser.add_argument("--data", default=None, help="merged YOLO dataset (default: datasets/merged_<profile>)")
    parser.add_argument("--name", default=None)
    args = parser.parse_args()

    src = Path(args.data) if args.data else AI / "datasets" / f"merged_{args.profile}"
    coco = src.parent / f"{src.name}_coco"
    if not (coco / "train" / "_annotations.coco.json").exists():
        print(f"Convertesc {src} -> {coco} (format COCO)")
        names, summary = convert(src, coco)
        print("Clase:", names, summary)

    import rfdetr
    models = {
        "nano": "RFDETRNano", "small": "RFDETRSmall", "base": "RFDETRBase",
        "medium": "RFDETRMedium", "large": "RFDETRLarge",
    }
    cls = getattr(rfdetr, models[args.size], None)
    if cls is None:
        raise SystemExit(f"Versiunea instalata de rfdetr nu are {models[args.size]}. Ruleaza: pip install -U rfdetr")

    name = args.name or f"{args.profile}_rfdetr"
    output = AI / "models" / args.profile / name
    output.mkdir(parents=True, exist_ok=True)

    model = cls()
    model.train(
        dataset_dir=str(coco),
        epochs=args.epochs,
        batch_size=args.batch,
        grad_accum_steps=args.grad_accum,
        lr=args.lr,
        output_dir=str(output),
    )
    print("Gata. Checkpointuri in", output)


if __name__ == "__main__":
    main()
