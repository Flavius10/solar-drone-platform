"""Synthetic drone flight with a KNOWN number of defects, to test the tracker's counting.

It renders a solar field (panel grid + textured ground), places N defects at known
world positions, and flies a virtual camera over it in a lawnmower pattern with
wind jitter. Two evaluations:

  1. Oracle detector (default): detections come from the known positions with realistic
     noise (missed detections, box jitter, false positives). The tracker and the camera
     motion compensation run on the REAL rendered video, so this tests the counting
     logic independent of any trained model.
  2. --save-only: just write the .mp4 + truth json, to run evaluate_tracking.py on it.
     (A real YOLO model trained on photos may not fire on synthetic defects.)

Usage:
  python synthetic_flight.py --defects 25 --out ../../outputs_synth
  python synthetic_flight.py --defects 25 --miss 0.3 --seeds 1 2 3 4 5
"""
import argparse, json, os, random, sys
import cv2
import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src"))
from detector_tracking import run_tracking_with_detector

W, H = 1280, 720
WORLD_W, WORLD_H = 3600, 2200
BOX = 70


def build_world(rng, n_defects):
    world = np.zeros((WORLD_H, WORLD_W, 3), np.uint8)
    world[:] = (70, 95, 80)
    noise = rng.integers(0, 40, (WORLD_H // 4, WORLD_W // 4, 3), dtype=np.uint8)
    world = cv2.add(world, cv2.resize(noise, (WORLD_W, WORLD_H), interpolation=cv2.INTER_CUBIC))
    pw, ph, gap = 190, 120, 14
    cells = []
    for y in range(60, WORLD_H - ph, ph + gap):
        for x in range(60, WORLD_W - pw, pw + gap):
            cells.append((x, y))
            cv2.rectangle(world, (x, y), (x + pw, y + ph), (120, 70, 40), -1)
            for gx in range(x + 24, x + pw, 24):
                cv2.line(world, (gx, y), (gx, y + ph), (160, 110, 70), 1)
            for gy in range(y + 24, y + ph, 24):
                cv2.line(world, (x, gy), (x + pw, gy), (160, 110, 70), 1)
    chosen = rng.choice(len(cells), size=n_defects, replace=False)
    defects = []
    for i in chosen:
        x, y = cells[i]
        cx, cy = x + pw // 2 + int(rng.integers(-30, 30)), y + ph // 2 + int(rng.integers(-20, 20))
        cv2.circle(world, (cx, cy), 20, (30, 30, 200), -1)
        cv2.line(world, (cx - 25, cy - 18), (cx + 25, cy + 18), (10, 10, 120), 3)
        defects.append((cx, cy))
    return world, defects


def camera_path(rng, fps=30, speed=130.0):
    """Lawnmower path (world px/s) with wind jitter; returns list of top-left corners."""
    pts, x, y, direction = [], 0.0, 0.0, 1
    step = speed / fps
    while y + H <= WORLD_H:
        while 0 <= x <= WORLD_W - W:
            pts.append((x + rng.normal(0, 1.2), y + rng.normal(0, 1.2)))
            x += direction * step
        x = min(max(x, 0), WORLD_W - W)
        target = y + H * 0.7
        while y < target and y + H <= WORLD_H:
            pts.append((x + rng.normal(0, 1.2), y + rng.normal(0, 1.2)))
            y += step
        direction *= -1
    return pts


def render(seed, n_defects, out_video):
    rng = np.random.default_rng(seed)
    world, defects = build_world(rng, n_defects)
    path = camera_path(rng)
    writer = cv2.VideoWriter(out_video, cv2.VideoWriter_fourcc(*"mp4v"), 30, (W, H))
    frames_gt = []
    for (cx, cy) in path:
        ox, oy = int(round(min(max(cx, 0), WORLD_W - W))), int(round(min(max(cy, 0), WORLD_H - H)))
        writer.write(world[oy:oy + H, ox:ox + W])
        boxes = []
        for (dx, dy) in defects:
            px, py = dx - ox, dy - oy
            if BOX // 2 <= px <= W - BOX // 2 and BOX // 2 <= py <= H - BOX // 2:  # fully inside
                boxes.append((px - BOX / 2, py - BOX / 2, px + BOX / 2, py + BOX / 2))
        frames_gt.append(boxes)
    writer.release()
    return frames_gt


def make_oracle(frames_gt, miss, jitter, false_pos, seed):
    rnd = random.Random(seed)
    state = {"i": -1}

    def detect(_rgb):
        state["i"] += 1
        out = []
        for (x1, y1, x2, y2) in frames_gt[min(state["i"], len(frames_gt) - 1)]:
            if rnd.random() < miss:
                continue
            j = lambda: rnd.gauss(0, jitter)
            out.append((0, rnd.uniform(0.35, 0.9), (x1 + j(), y1 + j(), x2 + j(), y2 + j())))
        if rnd.random() < false_pos:
            fx, fy = rnd.uniform(50, W - 120), rnd.uniform(50, H - 120)
            out.append((0, rnd.uniform(0.25, 0.4), (fx, fy, fx + BOX, fy + BOX)))
        return out
    return detect


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--defects", type=int, default=25)
    ap.add_argument("--seeds", type=int, nargs="+", default=[1, 2, 3])
    ap.add_argument("--miss", type=float, default=0.15, help="probability a visible defect is missed in a frame")
    ap.add_argument("--jitter", type=float, default=3.0, help="box noise in px")
    ap.add_argument("--false-pos", type=float, default=0.05, help="probability of a false detection per frame")
    ap.add_argument("--stride", type=int, default=1)
    ap.add_argument("--min-frames", type=int, default=5)
    ap.add_argument("--out", default="synthetic_out")
    ap.add_argument("--save-only", action="store_true")
    ap.add_argument("--csv", help="also write results in the evaluate_tracking.py format (for summarize_tracking.py)")
    ap.add_argument("--strides", type=int, nargs="+", default=None, help="sweep strides (needs --csv)")
    ap.add_argument("--min-frames-list", type=int, nargs="+", default=None, help="sweep min-frames (needs --csv)")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    entries, rows, csv_rows = [], [], []
    for seed in a.seeds:
        video = os.path.join(a.out, f"synthetic_{a.defects}defects_seed{seed}.mp4")
        gt = render(seed, a.defects, video)
        entries.append({"path": os.path.basename(video), "model": "defect", "truth": {"CRACK": a.defects}})
        if a.save_only:
            continue
        for stride in (a.strides or [a.stride]):
            for mf in (a.min_frames_list or [a.min_frames]):
                res = run_tracking_with_detector(make_oracle(gt, a.miss, a.jitter, a.false_pos, seed), {0: "CRACK"}, set(),
                                                 video, mf, stride)
                counted = len(res["tracks"])
                rows.append((seed, a.defects, counted, res["framesAnalyzed"]))
                csv_rows.append({"video": os.path.basename(video), "model": "oracle", "tracker": "iou", "vid_stride": stride,
                                 "min_frames": mf, "frames_analyzed": res["framesAnalyzed"], "raw_detections": res["detectionsTotal"],
                                 "tracked_unique": counted, "truth_total": a.defects, "seconds": 0, "per_label": f"CRACK:{counted}/{a.defects}",
                                 "abs_error": abs(counted - a.defects), "rel_error_pct": round(abs(counted - a.defects) / a.defects * 100, 1),
                                 "naive_error_pct": round(abs(res["detectionsTotal"] - a.defects) / a.defects * 100, 1)})
                print(f"seed {seed} stride {stride} min_frames {mf}: truth {a.defects}  counted {counted}  (error {counted - a.defects:+d})")
    with open(os.path.join(a.out, "truth.json"), "w", encoding="utf-8") as f:
        json.dump({"videos": entries}, f, indent=2)
    if a.csv and csv_rows:
        import csv as _csv
        with open(a.csv, "w", newline="", encoding="utf-8") as f:
            w = _csv.DictWriter(f, fieldnames=list(csv_rows[0].keys())); w.writeheader(); w.writerows(csv_rows)
        print("Saved:", a.csv)
    if rows:
        err = [abs(c - t) for _, t, c, _ in rows]
        print(f"mean absolute error: {sum(err) / len(err):.2f} defects out of {a.defects}")


if __name__ == "__main__":
    main()
