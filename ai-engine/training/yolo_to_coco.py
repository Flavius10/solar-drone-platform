"""Convert a merged YOLO dataset (<split>/images, <split>/labels, data.yaml) to the COCO layout RF-DETR reads:

    out/train/_annotations.coco.json + images
    out/valid/...
    out/test/...

Category ids follow the Roboflow convention: 0 is a placeholder, the real classes are 1..N
(so class index i in the YOLO files becomes category id i + 1).
"""
import argparse
import json
import shutil
from pathlib import Path

import yaml
from PIL import Image

SPLITS = {"train": "train", "val": "valid", "test": "test"}
IMAGE_SUFFIXES = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}


def convert_split(src_split: Path, dst_split: Path, names, copy_images=True):
    images_dir = src_split / "images"
    labels_dir = src_split / "labels"
    dst_split.mkdir(parents=True, exist_ok=True)

    coco = {
        "info": {"description": "converted from YOLO"},
        "categories": [{"id": 0, "name": "objects", "supercategory": "none"}]
        + [{"id": i + 1, "name": n, "supercategory": "objects"} for i, n in enumerate(names)],
        "images": [],
        "annotations": [],
    }
    ann_id = 1
    for image_id, image in enumerate(sorted(p for p in images_dir.iterdir() if p.suffix.lower() in IMAGE_SUFFIXES), start=1):
        with Image.open(image) as im:
            width, height = im.size
        coco["images"].append({"id": image_id, "file_name": image.name, "width": width, "height": height})
        if copy_images:
            shutil.copy2(image, dst_split / image.name)
        label = labels_dir / (image.stem + ".txt")
        if not label.exists():
            continue
        for line in label.read_text().splitlines():
            parts = line.split()
            if len(parts) != 5:     # polygons should already be boxes after merge_datasets.py
                continue
            cls, cx, cy, w, h = int(float(parts[0])), *map(float, parts[1:])
            bw, bh = w * width, h * height
            x, y = cx * width - bw / 2, cy * height - bh / 2
            coco["annotations"].append({
                "id": ann_id, "image_id": image_id, "category_id": cls + 1,
                "bbox": [round(x, 2), round(y, 2), round(bw, 2), round(bh, 2)],
                "area": round(bw * bh, 2), "iscrowd": 0,
            })
            ann_id += 1
    (dst_split / "_annotations.coco.json").write_text(json.dumps(coco))
    return len(coco["images"]), len(coco["annotations"])


def convert(src_root: Path, dst_root: Path, copy_images=True):
    data = yaml.safe_load((src_root / "data.yaml").read_text())
    names = data["names"]
    if isinstance(names, dict):
        names = [names[k] for k in sorted(names, key=int)]
    summary = {}
    for src_name, dst_name in SPLITS.items():
        if (src_root / src_name / "images").exists():
            summary[dst_name] = convert_split(src_root / src_name, dst_root / dst_name, names, copy_images)
    return names, summary


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--src", required=True, help="YOLO dataset folder (the one with data.yaml)")
    parser.add_argument("--dst", required=True, help="output folder for the COCO dataset")
    args = parser.parse_args()
    names, summary = convert(Path(args.src), Path(args.dst))
    print("Clase:", names)
    for split, (images, boxes) in summary.items():
        print(f"  {split}: {images} imagini, {boxes} casete")
