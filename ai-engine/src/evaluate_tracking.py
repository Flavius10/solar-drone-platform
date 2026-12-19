import argparse
import csv
import itertools
import json
import os
import time
from collections import Counter
from datetime import datetime

from tracking_utils import run_tracking

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))

MODELS = {
    "defect": {
        "path": os.path.join(ROOT, "ai-engine", "models", "defect", "defect_v2", "weights", "best.pt"),
        "classes": None,  # read from the model itself (v2 has 6 classes)
        "ignore": {"HEALTHY", "BACKGROUND"},
        "conf": 0.20,
    },
    "soiling": {
        "path": os.path.join(ROOT, "ai-engine", "models", "soiling", "soiling_v2", "weights", "best.pt"),
        "classes": None,
        "ignore": {"CLEAN"},
        "conf": 0.25,
    },
}


def parse_truth(items):
    truth = {}
    for item in items or []:
        label, _, value = item.partition("=")
        truth[label.strip().upper()] = int(value)
    return truth


def load_jobs(args):
    jobs = []
    if args.truth_file:
        with open(args.truth_file, encoding="utf-8") as handle:
            data = json.load(handle)
        base = os.path.dirname(os.path.abspath(args.truth_file))
        for entry in data["videos"]:
            path = entry["path"]
            if not os.path.isabs(path):
                path = os.path.join(base, path)
            jobs.append({"video": path, "model": entry["model"], "truth": {k.upper(): int(v) for k, v in entry.get("truth", {}).items()}})
    if args.video:
        jobs.append({"video": args.video, "model": args.model, "truth": parse_truth(args.truth)})
    return jobs


def evaluate(job, tracker, vid_stride, min_frames):
    spec = dict(MODELS[job["model"]])
    if spec["classes"] is None:
        from ultralytics import YOLO as _YOLO
        spec["classes"] = {int(k): str(v).upper() for k, v in _YOLO(spec["path"]).names.items()}
    started = time.time()
    if tracker == "iou":
        # detector-agnostic tracker (the one used for RF-DETR) with the same YOLO detector, for a fair comparison
        from ultralytics import YOLO
        from detector_tracking import run_tracking_with_detector
        yolo = YOLO(spec["path"])

        def detect(rgb):
            r = yolo.predict(rgb[..., ::-1], conf=spec["conf"], verbose=False)[0]
            return [(int(b.cls[0]), float(b.conf[0]), tuple(float(v) for v in b.xyxy[0])) for b in r.boxes]

        result = run_tracking_with_detector(detect, spec["classes"], spec["ignore"], job["video"], min_frames, vid_stride)
    else:
        result = run_tracking(spec["path"], spec["classes"], spec["ignore"], job["video"], tracker, spec["conf"], min_frames, vid_stride)
    elapsed = time.time() - started

    predicted = Counter(track["label"] for track in result["tracks"])
    truth = job["truth"]
    labels = sorted(set(predicted) | set(truth))
    predicted_total = sum(predicted.values())
    truth_total = sum(truth.values())

    row = {
        "video": os.path.basename(job["video"]),
        "model": job["model"],
        "tracker": tracker,
        "vid_stride": vid_stride,
        "min_frames": min_frames,
        "frames_analyzed": result["framesAnalyzed"],
        "raw_detections": result["detectionsTotal"],
        "tracked_unique": predicted_total,
        "truth_total": truth_total if truth else "",
        "seconds": round(elapsed, 1),
        "per_label": ";".join(f"{label}:{predicted.get(label, 0)}/{truth.get(label, 0)}" for label in labels),
    }

    if truth_total > 0:
        row["abs_error"] = abs(predicted_total - truth_total)
        row["rel_error_pct"] = round(abs(predicted_total - truth_total) / truth_total * 100, 1)
        row["naive_error_pct"] = round(abs(result["detectionsTotal"] - truth_total) / truth_total * 100, 1)
    else:
        row["abs_error"] = ""
        row["rel_error_pct"] = ""
        row["naive_error_pct"] = ""
    return row


def print_table(rows):
    columns = ["video", "model", "tracker", "vid_stride", "min_frames", "raw_detections", "tracked_unique",
               "truth_total", "abs_error", "rel_error_pct", "naive_error_pct", "seconds", "per_label"]
    widths = {c: max(len(c), *(len(str(r[c])) for r in rows)) for c in columns}
    print(" | ".join(c.ljust(widths[c]) for c in columns))
    print("-+-".join("-" * widths[c] for c in columns))
    for row in rows:
        print(" | ".join(str(row[c]).ljust(widths[c]) for c in columns))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--video")
    parser.add_argument("--model", choices=sorted(MODELS), default="defect")
    parser.add_argument("--truth", nargs="*")
    parser.add_argument("--truth-file")
    parser.add_argument("--trackers", nargs="+", default=["botsort", "bytetrack", "iou"])
    parser.add_argument("--strides", nargs="+", type=int, default=[1, 2, 3])
    parser.add_argument("--min-frames", nargs="+", type=int, default=[1, 3, 5])
    parser.add_argument("--out")
    args = parser.parse_args()

    jobs = load_jobs(args)
    if not jobs:
        parser.error("give --video (with --model/--truth) or --truth-file")

    rows = []
    combinations = list(itertools.product(jobs, args.trackers, args.strides, args.min_frames))
    for index, (job, tracker, stride, min_frames) in enumerate(combinations, start=1):
        print(f"[{index}/{len(combinations)}] {os.path.basename(job['video'])} {job['model']} {tracker} stride={stride} min_frames={min_frames}", flush=True)
        rows.append(evaluate(job, tracker, stride, min_frames))

    print()
    print_table(rows)

    out_path = args.out or f"tracking_eval_{datetime.now().strftime('%Y%m%d_%H%M%S')}.csv"
    with open(out_path, "w", newline="", encoding="utf-8") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)
    print(f"\nSaved: {out_path}")


if __name__ == "__main__":
    main()
