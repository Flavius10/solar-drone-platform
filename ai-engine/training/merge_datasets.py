import argparse
import hashlib
import json
import re
import shutil
from collections import Counter, defaultdict
from pathlib import Path

import yaml

HERE = Path(__file__).parent
DATASETS = HERE.parent / "datasets"
RAW = DATASETS / "raw"
IMAGE_EXT = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}
SPLIT_DIRS = {"train": ["train"], "val": ["valid", "val"], "test": ["test"]}


def normalize(name):
    return re.sub(r"[\s_\-]+", " ", str(name).strip().lower())


class Resolver:
    def __init__(self, config, profile):
        self.keep = config["profiles"][profile]["names"]
        self.index = {name: i for i, name in enumerate(self.keep)}
        self.alias = {}
        for unified, aliases in config["aliases"].items():
            for alias in aliases:
                self.alias[normalize(alias)] = unified
            self.alias[normalize(unified)] = unified
        self.background = {normalize(n) for n in config.get("background", [])}
        self.drop = {normalize(n) for n in config.get("drop", [])}

    def resolve(self, source_name):
        key = normalize(source_name)
        if key in self.background:
            return "BACKGROUND"
        if key in self.drop:
            return "DROP"
        unified = self.alias.get(key)
        if unified is None:
            return "UNKNOWN"
        if unified in self.index:
            return unified
        return "DROP"


def load_names(data_yaml):
    names = data_yaml.get("names", [])
    if isinstance(names, dict):
        return {int(k): v for k, v in names.items()}
    return {i: n for i, n in enumerate(names)}


def find_split_dir(root, split):
    for candidate in SPLIT_DIRS[split]:
        images = root / candidate / "images"
        if images.is_dir():
            return root / candidate
    return None


def read_boxes(label_path):
    boxes = []
    if not label_path.exists():
        return boxes
    for line in label_path.read_text().splitlines():
        parts = line.split()
        if len(parts) < 5:
            continue
        try:
            cls = int(float(parts[0]))
            values = [float(v) for v in parts[1:]]
        except ValueError:
            continue
        if len(values) == 4:
            cx, cy, w, h = values
        else:
            xs = values[0::2]
            ys = values[1::2]
            x1, x2, y1, y2 = min(xs), max(xs), min(ys), max(ys)
            cx, cy, w, h = (x1 + x2) / 2, (y1 + y2) / 2, x2 - x1, y2 - y1
        if w <= 0 or h <= 0:
            continue
        boxes.append((cls, cx, cy, w, h))
    return boxes


def file_md5(path):
    digest = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def own_split(image_path, test_ratio, val_ratio):
    value = int(hashlib.md5(image_path.name.encode()).hexdigest(), 16) % 1000 / 1000.0
    if value < test_ratio:
        return "test"
    if value < test_ratio + val_ratio:
        return "val"
    return "train"


def collect_source(root, is_own, test_ratio, val_ratio):
    data_yaml = yaml.safe_load((root / "data.yaml").read_text())
    names = load_names(data_yaml)
    items = []
    if is_own:
        for split in SPLIT_DIRS:
            split_dir = find_split_dir(root, split)
            if split_dir is None:
                continue
            for image in sorted((split_dir / "images").iterdir()):
                if image.suffix.lower() in IMAGE_EXT:
                    items.append((own_split(image, test_ratio, val_ratio), image, split_dir / "labels" / (image.stem + ".txt")))
    else:
        for split in SPLIT_DIRS:
            split_dir = find_split_dir(root, split)
            if split_dir is None:
                continue
            for image in sorted((split_dir / "images").iterdir()):
                if image.suffix.lower() in IMAGE_EXT:
                    items.append((split, image, split_dir / "labels" / (image.stem + ".txt")))
    return names, items


def main():
    parser = argparse.ArgumentParser(description="Uneste seturile din datasets/raw intr-un singur set YOLO pentru un profil.")
    parser.add_argument("--profile", choices=["defect", "soiling"], required=True)
    parser.add_argument("--raw", default=str(RAW))
    parser.add_argument("--own", default=str(DATASETS / "own"), help="Folder cu imaginile tale etichetate (export YOLO din Roboflow/CVAT)")
    parser.add_argument("--own-test", type=float, default=0.4, help="Cat din imaginile proprii merge in test (restul in val/train)")
    parser.add_argument("--own-val", type=float, default=0.1)
    parser.add_argument("--out", default=None)
    parser.add_argument("--keep-background", type=float, default=0.15, help="Maxim cate imagini fara obiecte (fata de numarul de imagini cu obiecte)")
    args = parser.parse_args()

    config = yaml.safe_load((HERE / "classes.yaml").read_text())
    resolver = Resolver(config, args.profile)
    out_root = Path(args.out) if args.out else DATASETS / f"merged_{args.profile}"
    if out_root.exists():
        shutil.rmtree(out_root)
    for split in SPLIT_DIRS:
        (out_root / split / "images").mkdir(parents=True)
        (out_root / split / "labels").mkdir(parents=True)

    sources = []
    raw = Path(args.raw)
    if raw.is_dir():
        for folder in sorted(raw.iterdir()):
            if (folder / "data.yaml").exists():
                sources.append((folder.name, folder, False))
    own = Path(args.own)
    if (own / "data.yaml").exists():
        sources.append(("own", own, True))
    if not sources:
        raise SystemExit(f"Nu am gasit seturi in {raw}. Ruleaza mai intai download_datasets.py.")

    seen = {}
    stats = {"per_source": {}, "unmapped_names": defaultdict(set)}
    class_counts = {split: Counter() for split in SPLIT_DIRS}
    image_counts = {split: 0 for split in SPLIT_DIRS}
    background_pool = []
    total_with_objects = 0

    for name, root, is_own in sources:
        names, items = collect_source(root, is_own, args.own_test, args.own_val)
        kept = skipped_dup = skipped_drop = background = 0
        for split, image, label_path in items:
            digest = file_md5(image)
            if digest in seen:
                skipped_dup += 1
                continue
            seen[digest] = True

            kept_boxes = []
            has_drop = False
            has_background_label = False
            for cls, cx, cy, w, h in read_boxes(label_path):
                source_name = names.get(cls, f"class_{cls}")
                resolved = resolver.resolve(source_name)
                if resolved == "UNKNOWN":
                    stats["unmapped_names"][name].add(str(source_name))
                    has_drop = True
                elif resolved == "DROP":
                    has_drop = True
                elif resolved == "BACKGROUND":
                    has_background_label = True
                else:
                    kept_boxes.append((resolver.index[resolved], cx, cy, w, h))

            if not kept_boxes:
                if has_drop and not has_background_label:
                    skipped_drop += 1
                    continue
                background_pool.append((split, name, image))
                background += 1
                continue

            new_name = f"{name}__{image.name}"
            shutil.copy2(image, out_root / split / "images" / new_name)
            lines = [f"{c} {cx:.6f} {cy:.6f} {w:.6f} {h:.6f}" for c, cx, cy, w, h in kept_boxes]
            (out_root / split / "labels" / (Path(new_name).stem + ".txt")).write_text("\n".join(lines) + "\n")
            image_counts[split] += 1
            total_with_objects += 1
            for c, *_ in kept_boxes:
                class_counts[split][resolver.keep[c]] += 1
            kept += 1
        stats["per_source"][name] = {"kept": kept, "duplicates": skipped_dup, "skipped_other_classes": skipped_drop, "background_candidates": background}

    limit = int(total_with_objects * args.keep_background)
    added = 0
    for split, name, image in background_pool:
        if added >= limit:
            break
        new_name = f"{name}__{image.name}"
        shutil.copy2(image, out_root / split / "images" / new_name)
        (out_root / split / "labels" / (Path(new_name).stem + ".txt")).write_text("")
        image_counts[split] += 1
        added += 1

    data = {
        "path": str(out_root.resolve()),
        "train": "train/images",
        "val": "val/images",
        "test": "test/images",
        "nc": len(resolver.keep),
        "names": resolver.keep,
    }
    (out_root / "data.yaml").write_text(yaml.safe_dump(data, sort_keys=False))

    report = {
        "profile": args.profile,
        "images": image_counts,
        "instances": {split: dict(counter) for split, counter in class_counts.items()},
        "per_source": stats["per_source"],
        "unmapped_names": {k: sorted(v) for k, v in stats["unmapped_names"].items()},
        "background_images_added": added,
    }
    (out_root / "merge_report.json").write_text(json.dumps(report, indent=2))

    print(json.dumps(report, indent=2))
    low = [c for c in resolver.keep if class_counts["train"][c] < 100]
    if low:
        print("\nAVERTISMENT: clase cu sub 100 de exemple in train: " + ", ".join(low))
    if report["unmapped_names"]:
        print("\nAVERTISMENT: nume de clase necunoscute (adauga-le in classes.yaml, la aliases, background sau drop):")
        for source, names_list in report["unmapped_names"].items():
            print(f"  {source}: {names_list}")
    if image_counts["test"] == 0:
        print("\nAVERTISMENT: nu exista imagini de test. Pune imaginile tale etichetate in datasets/own/.")
    print(f"\nSet gata: {out_root / 'data.yaml'}")


if __name__ == "__main__":
    main()
