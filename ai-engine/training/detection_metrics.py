"""Detection metrics without any ML library, so YOLO and RF-DETR are scored by exactly the same code.

Boxes are (x1, y1, x2, y2) in any consistent unit. A prediction is (class_id, confidence, box);
a ground-truth box is (class_id, box).
"""
from collections import defaultdict


def iou(a, b):
    ix1, iy1 = max(a[0], b[0]), max(a[1], b[1])
    ix2, iy2 = min(a[2], b[2]), min(a[3], b[3])
    inter = max(0.0, ix2 - ix1) * max(0.0, iy2 - iy1)
    union = (a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - inter
    return inter / union if union > 0 else 0.0


def _match(preds, gts, iou_thr):
    """Greedy matching per image and class, highest confidence first.
    Returns a list of (confidence, is_true_positive) and the number of ground-truth boxes."""
    records = []
    used = set()
    for conf, box, idx in sorted(preds, key=lambda p: -p[0]):
        best, best_iou = None, iou_thr
        for g_idx, g_box in gts:
            if g_idx in used:
                continue
            value = iou(box, g_box)
            if value >= best_iou:
                best, best_iou = g_idx, value
        if best is not None:
            used.add(best)
            records.append((conf, True))
        else:
            records.append((conf, False))
    return records


def average_precision(records, n_gt):
    """Area under the precision-recall curve (all-point interpolation, like COCO/VOC2010+)."""
    if n_gt == 0:
        return None
    records = sorted(records, key=lambda r: -r[0])
    tp = fp = 0
    precisions, recalls = [], []
    for _, is_tp in records:
        tp += is_tp
        fp += not is_tp
        precisions.append(tp / (tp + fp))
        recalls.append(tp / n_gt)
    # make precision monotonically decreasing, then integrate
    for i in range(len(precisions) - 2, -1, -1):
        precisions[i] = max(precisions[i], precisions[i + 1])
    ap, prev_recall = 0.0, 0.0
    for p, r in zip(precisions, recalls):
        ap += (r - prev_recall) * p
        prev_recall = r
    return ap


def evaluate(predictions, ground_truth, class_names, iou_thr=0.5, conf_thr=0.25):
    """
    predictions:  {image_id: [(class_id, confidence, (x1, y1, x2, y2)), ...]}
    ground_truth: {image_id: [(class_id, (x1, y1, x2, y2)), ...]}
    Returns {"mAP50": float, "precision": float, "recall": float, "per_class": {name: {...}}}
    where precision/recall are measured at conf_thr over all classes together.
    """
    per_class = {}
    ap_values = []
    total_tp = total_pred = total_gt = 0

    for class_id, name in enumerate(class_names):
        records = []
        n_gt = 0
        for image_id in set(predictions) | set(ground_truth):
            gts = [(f"{image_id}:{i}", box) for i, (c, box) in enumerate(ground_truth.get(image_id, [])) if c == class_id]
            preds = [(conf, box, None) for c, conf, box in predictions.get(image_id, []) if c == class_id]
            n_gt += len(gts)
            records.extend(_match(preds, gts, iou_thr))
        ap = average_precision(records, n_gt)
        confident = [r for r in records if r[0] >= conf_thr]
        tp = sum(1 for _, ok in confident if ok)
        entry = {
            "ground_truth": n_gt,
            "predictions": len(confident),
            "AP50": None if ap is None else round(ap, 4),
            "precision": round(tp / len(confident), 4) if confident else None,
            "recall": round(tp / n_gt, 4) if n_gt else None,
        }
        per_class[name] = entry
        if ap is not None:
            ap_values.append(ap)
        total_tp += tp
        total_pred += len(confident)
        total_gt += n_gt

    return {
        "mAP50": round(sum(ap_values) / len(ap_values), 4) if ap_values else 0.0,
        "precision": round(total_tp / total_pred, 4) if total_pred else 0.0,
        "recall": round(total_tp / total_gt, 4) if total_gt else 0.0,
        "per_class": per_class,
    }


def yolo_label_to_boxes(text, width, height):
    """YOLO txt (class cx cy w h, normalised) -> [(class_id, (x1, y1, x2, y2))] in pixels."""
    out = []
    for line in text.splitlines():
        parts = line.split()
        if len(parts) < 5:
            continue
        c, cx, cy, w, h = int(float(parts[0])), *map(float, parts[1:5])
        out.append((c, ((cx - w / 2) * width, (cy - h / 2) * height, (cx + w / 2) * width, (cy + h / 2) * height)))
    return out


def format_table(results):
    """results: {model_name: evaluate(...) output} -> markdown table."""
    names = list(results)
    lines = ["| metric | " + " | ".join(names) + " |", "|---|" + "---|" * len(names)]
    for metric in ("mAP50", "precision", "recall"):
        lines.append(f"| {metric} | " + " | ".join(f"{results[n][metric]:.3f}" for n in names) + " |")
    classes = list(next(iter(results.values()))["per_class"])
    for c in classes:
        cells = []
        for n in names:
            ap = results[n]["per_class"][c]["AP50"]
            cells.append("-" if ap is None else f"{ap:.3f}")
        lines.append(f"| AP50 {c} | " + " | ".join(cells) + " |")
    return "\n".join(lines)
