import argparse
import json
from pathlib import Path

HERE = Path(__file__).parent
MODELS = HERE.parent / "models"


def main():
    parser = argparse.ArgumentParser(description="Antreneaza un model YOLO pe setul unit.")
    parser.add_argument("--profile", choices=["defect", "soiling"], required=True)
    parser.add_argument("--data", default=None, help="Implicit: datasets/merged_<profil>/data.yaml")
    parser.add_argument("--model", default="yolo11m.pt", help="yolo11s.pt, yolo11m.pt, yolo11l.pt ...")
    parser.add_argument("--imgsz", type=int, default=1024)
    parser.add_argument("--epochs", type=int, default=120)
    parser.add_argument("--patience", type=int, default=25)
    parser.add_argument("--batch", type=int, default=-1, help="-1 = automat dupa memoria GPU")
    parser.add_argument("--name", default=None)
    parser.add_argument("--device", default=None, help="0, 0,1 sau cpu; implicit GPU daca exista")
    parser.add_argument("--workers", type=int, default=8)
    parser.add_argument("--cache", default="False", help="ram = images in RAM (faster on slow disks), False = off")
    parser.add_argument("--resume", action="store_true")
    args = parser.parse_args()

    import torch
    from ultralytics import YOLO

    device = args.device if args.device is not None else (0 if torch.cuda.is_available() else "cpu")
    print(f"Device: {device} | CUDA disponibil: {torch.cuda.is_available()}")
    if device == "cpu":
        print("ATENTIE: pe CPU antrenarea e foarte lenta. Verifica driverul NVIDIA si instalarea torch cu CUDA.")

    data = args.data or str(HERE.parent / "datasets" / f"merged_{args.profile}" / "data.yaml")
    name = args.name or f"{args.profile}_v2"
    project = str(MODELS / args.profile)

    if args.resume:
        last = Path(project) / name / "weights" / "last.pt"
        model = YOLO(str(last))
        model.train(resume=True)
    else:
        model = YOLO(args.model)
        model.train(
            data=data,
            epochs=args.epochs,
            patience=args.patience,
            imgsz=args.imgsz,
            batch=args.batch,
            device=device,
            workers=args.workers,
            cache=(False if args.cache.lower() == 'false' else args.cache),
            cos_lr=True,
            close_mosaic=10,
            degrees=10.0,
            flipud=0.5,
            fliplr=0.5,
            hsv_v=0.4,
            project=project,
            name=name,
            exist_ok=True,
            plots=True,
        )

    best = Path(project) / name / "weights" / "best.pt"
    print(f"\nGata. Greutati: {best}")
    print("Evalueaza cu: python evaluate.py --profile " + args.profile + " --name " + name)


if __name__ == "__main__":
    main()
