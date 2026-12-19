import argparse
import shutil
from pathlib import Path

import yaml
from PIL import Image


def tiles(width, height, size, overlap):
    step = max(1, int(size * (1 - overlap)))
    xs = list(range(0, max(1, width - size + 1), step))
    ys = list(range(0, max(1, height - size + 1), step))
    if xs[-1] + size < width:
        xs.append(max(0, width - size))
    if ys[-1] + size < height:
        ys.append(max(0, height - size))
    return [(x, y) for y in ys for x in xs]


def main():
    parser = argparse.ArgumentParser(description="Taie imaginile mari din train in bucati, ca defectele mici (crapaturi) sa ramana vizibile.")
    parser.add_argument("--data", required=True, help="data.yaml al setului unit")
    parser.add_argument("--size", type=int, default=640)
    parser.add_argument("--overlap", type=float, default=0.2)
    parser.add_argument("--min-visible", type=float, default=0.4, help="Cat din caseta trebuie sa ramana in bucata")
    parser.add_argument("--min-image", type=int, default=1000, help="Taie doar imaginile mai late decat atat")
    args = parser.parse_args()

    data_path = Path(args.data)
    data = yaml.safe_load(data_path.read_text())
    root = Path(data["path"])
    train_images = root / "train" / "images"
    train_labels = root / "train" / "labels"

    created = 0
    for image_path in sorted(train_images.iterdir()):
        if "__tile" in image_path.name:
            continue
        with Image.open(image_path) as image:
            width, height = image.size
            if max(width, height) < args.min_image:
                continue
            label_path = train_labels / (image_path.stem + ".txt")
            boxes = []
            if label_path.exists():
                for line in label_path.read_text().splitlines():
                    p = line.split()
                    if len(p) == 5:
                        c, cx, cy, w, h = int(p[0]), *[float(v) for v in p[1:]]
                        boxes.append((c, (cx - w / 2) * width, (cy - h / 2) * height, (cx + w / 2) * width, (cy + h / 2) * height))
            for index, (tx, ty) in enumerate(tiles(width, height, args.size, args.overlap)):
                tile_w = min(args.size, width - tx)
                tile_h = min(args.size, height - ty)
                lines = []
                for c, x1, y1, x2, y2 in boxes:
                    ix1, iy1 = max(x1, tx), max(y1, ty)
                    ix2, iy2 = min(x2, tx + tile_w), min(y2, ty + tile_h)
                    if ix2 <= ix1 or iy2 <= iy1:
                        continue
                    area = (x2 - x1) * (y2 - y1)
                    if area <= 0 or (ix2 - ix1) * (iy2 - iy1) / area < args.min_visible:
                        continue
                    cx = ((ix1 + ix2) / 2 - tx) / tile_w
                    cy = ((iy1 + iy2) / 2 - ty) / tile_h
                    lines.append(f"{c} {cx:.6f} {cy:.6f} {(ix2 - ix1) / tile_w:.6f} {(iy2 - iy1) / tile_h:.6f}")
                if not lines:
                    continue
                name = f"{image_path.stem}__tile{index}"
                image.crop((tx, ty, tx + tile_w, ty + tile_h)).convert("RGB").save(train_images / (name + ".jpg"), quality=95)
                (train_labels / (name + ".txt")).write_text("\n".join(lines) + "\n")
                created += 1
    print(f"Bucati create: {created}")


if __name__ == "__main__":
    main()
