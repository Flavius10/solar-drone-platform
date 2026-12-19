"""Build a test "flight" video from REAL labelled test images, with an exact defect count.

It lays N images from the merged_defect test split on a grid (a mosaic), then moves a
virtual camera over it in a lawnmower pattern. The truth count comes from the YOLO label
files, so evaluate_tracking.py can compare the real model + tracker against it.
Limits: tile seams are visible and neighbouring tiles are unrelated scenes, so it is a
sanity test for counting, not a replacement for a real flight.

Usage (from ai-engine):
  python training\\mosaic_flight.py --tiles 20 --seed 1
  python src\\evaluate_tracking.py --truth-file test_videos\\mosaic_truth.json --trackers iou bytetrack --strides 1 --min-frames 3 5 --out tracking_mosaic.csv
  python src\\summarize_tracking.py tracking_mosaic.csv
"""
import argparse, json, os, random
from collections import Counter
import cv2
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
NAMES = ["CRACK", "HOTSPOT", "DIODE_FAILURE", "PID_EFFECT", "OBSTRUCTION", "BIRD_DROPPINGS"]
TW, TH = 640, 480          # tile size
VW, VH = 1280, 720         # camera view


def read_labels(path):
    boxes = []
    if os.path.exists(path):
        for line in open(path, encoding="utf-8"):
            p = line.split()
            if len(p) >= 5:
                boxes.append(int(float(p[0])))
    return boxes


def letterbox(img):
    h, w = img.shape[:2]
    s = min(TW / w, TH / h)
    nw, nh = int(w * s), int(h * s)
    out = np.full((TH, TW, 3), 114, np.uint8)
    ox, oy = (TW - nw) // 2, (TH - nh) // 2
    out[oy:oy + nh, ox:ox + nw] = cv2.resize(img, (nw, nh), interpolation=cv2.INTER_AREA)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--split-dir", default=os.path.join(HERE, "..", "datasets", "merged_defect", "test"))
    ap.add_argument("--tiles", type=int, default=20)
    ap.add_argument("--cols", type=int, default=5)
    ap.add_argument("--seed", type=int, default=1)
    ap.add_argument("--classes", nargs="*", default=None, help="only use images whose labels are all in these classes, e.g. CRACK HOTSPOT")
    ap.add_argument("--max-per-image", type=int, default=3, help="skip images with more boxes than this")
    ap.add_argument("--exclude", nargs="*", default=["_T_", "Snow", "Clean"], help="skip files whose name contains these")
    ap.add_argument("--speed", type=float, default=130.0, help="camera speed in mosaic px/s")
    ap.add_argument("--out", default=os.path.join(HERE, "..", "test_videos"))
    a = ap.parse_args()

    img_dir, lab_dir = os.path.join(a.split_dir, "images"), os.path.join(a.split_dir, "labels")
    allowed = {NAMES.index(c.upper()) for c in a.classes} if a.classes else None
    cands = []
    for f in sorted(os.listdir(img_dir)):
        if any(x in f for x in a.exclude):
            continue
        cls = read_labels(os.path.join(lab_dir, os.path.splitext(f)[0] + ".txt"))
        if not cls or len(cls) > a.max_per_image:
            continue
        if allowed is not None and not set(cls) <= allowed:
            continue
        cands.append((f, cls))
    rnd = random.Random(a.seed)
    rnd.shuffle(cands)
    chosen = cands[:a.tiles]
    if len(chosen) < a.tiles:
        print(f"only {len(chosen)} suitable images found")
    rows = (len(chosen) + a.cols - 1) // a.cols
    world = np.full((rows * TH, a.cols * TW, 3), 114, np.uint8)
    truth = Counter()
    for i, (f, cls) in enumerate(chosen):
        img = cv2.imread(os.path.join(img_dir, f))
        if img is None:
            continue
        r, c = divmod(i, a.cols)
        world[r * TH:(r + 1) * TH, c * TW:(c + 1) * TW] = letterbox(img)
        truth.update(NAMES[k] for k in cls)
    WH, WW = world.shape[:2]

    # lawnmower camera path
    fps, step = 30, a.speed / 30
    pts, x, y, d = [], 0.0, 0.0, 1
    nrng = np.random.default_rng(a.seed)
    while y + VH <= WH + 1:
        while 0 <= x <= WW - VW:
            pts.append((x, y)); x += d * step
        x = min(max(x, 0), WW - VW)
        target = min(y + VH * 0.7, WH - VH)
        if target <= y:
            break
        while y < target:
            pts.append((x, y)); y += step
        d *= -1
    os.makedirs(a.out, exist_ok=True)
    name = f"mosaic_{len(chosen)}tiles_seed{a.seed}.mp4"
    path = os.path.join(a.out, name)
    w = cv2.VideoWriter(path, cv2.VideoWriter_fourcc(*"mp4v"), fps, (VW, VH))
    for (cx, cy) in pts:
        ox = int(min(max(cx + nrng.normal(0, 1.0), 0), WW - VW)); oy = int(min(max(cy + nrng.normal(0, 1.0), 0), WH - VH))
        w.write(world[oy:oy + VH, ox:ox + VW])
    w.release()
    tp = os.path.join(a.out, "mosaic_truth.json")
    json.dump({"videos": [{"path": name, "model": "defect", "truth": dict(truth)}]}, open(tp, "w", encoding="utf-8"), indent=2)
    print(f"video: {path}\n{len(pts)} frames, {len(chosen)} tiles, truth {sum(truth.values())} defects: {dict(truth)}\ntruth file: {tp}")


if __name__ == "__main__":
    main()
