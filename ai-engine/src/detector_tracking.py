"""Video tracking that works with ANY detector (RF-DETR, YOLO, ...).

The detector only has to return [(class_id, confidence, (x1, y1, x2, y2)), ...] for one RGB frame.
Association is ByteTrack-style (high-confidence detections first, then low-confidence ones to
recover occluded tracks) with a constant-velocity prediction, plus a global camera-motion
compensation (phase correlation between consecutive frames) because the drone camera moves.
Output has the same shape as tracking_utils.run_tracking, so the backend needs no change.
Depends only on numpy and OpenCV.
"""
import base64
from collections import defaultdict

import cv2
import numpy as np

MAX_FRAME_WIDTH = 1280


def iou_matrix(a, b):
    if len(a) == 0 or len(b) == 0:
        return np.zeros((len(a), len(b)))
    a = np.asarray(a, dtype=float)[:, None, :]
    b = np.asarray(b, dtype=float)[None, :, :]
    ix1 = np.maximum(a[..., 0], b[..., 0])
    iy1 = np.maximum(a[..., 1], b[..., 1])
    ix2 = np.minimum(a[..., 2], b[..., 2])
    iy2 = np.minimum(a[..., 3], b[..., 3])
    inter = np.clip(ix2 - ix1, 0, None) * np.clip(iy2 - iy1, 0, None)
    area_a = (a[..., 2] - a[..., 0]) * (a[..., 3] - a[..., 1])
    area_b = (b[..., 2] - b[..., 0]) * (b[..., 3] - b[..., 1])
    union = area_a + area_b - inter
    return np.where(union > 0, inter / np.maximum(union, 1e-9), 0.0)


def greedy_match(iou, threshold):
    """Greedy one-to-one matching by descending IoU. Returns (pairs, unmatched_rows, unmatched_cols)."""
    pairs, used_r, used_c = [], set(), set()
    if iou.size:
        order = np.dstack(np.unravel_index(np.argsort(-iou, axis=None), iou.shape))[0]
        for r, c in order:
            if iou[r, c] < threshold:
                break
            if r in used_r or c in used_c:
                continue
            pairs.append((int(r), int(c)))
            used_r.add(int(r))
            used_c.add(int(c))
    rows = [r for r in range(iou.shape[0]) if r not in used_r]
    cols = [c for c in range(iou.shape[1]) if c not in used_c]
    return pairs, rows, cols


class Track:
    def __init__(self, track_id, box):
        self.id = track_id
        self.box = np.asarray(box, dtype=float)
        self.velocity = np.zeros(2)
        self.missed = 0
        self.hits = 1

    def predict(self, shift=(0.0, 0.0)):
        move = self.velocity + np.asarray(shift, dtype=float)
        self.box = self.box + np.array([move[0], move[1], move[0], move[1]])
        return self.box

    def update(self, box):
        new = np.asarray(box, dtype=float)
        old_center = (self.box[:2] + self.box[2:]) / 2
        new_center = (new[:2] + new[2:]) / 2
        self.velocity = 0.6 * self.velocity + 0.4 * (new_center - old_center)
        self.box = new
        self.missed = 0
        self.hits += 1


class IouTracker:
    def __init__(self, high=0.4, iou_high=0.25, iou_low=0.4, max_missed=30):
        self.high = high
        self.iou_high = iou_high
        self.iou_low = iou_low
        self.max_missed = max_missed
        self.tracks = []
        self._next = 1

    def update(self, detections, camera_shift=(0.0, 0.0)):
        """detections: [(box, conf)]. Returns [(track_id, detection_index)]."""
        for t in self.tracks:
            t.predict(camera_shift)
        high_idx = [i for i, (_, c) in enumerate(detections) if c >= self.high]
        low_idx = [i for i, (_, c) in enumerate(detections) if c < self.high]
        assigned = []

        pairs, un_tracks, un_high = greedy_match(
            iou_matrix([t.box for t in self.tracks], [detections[i][0] for i in high_idx]), self.iou_high)
        for r, c in pairs:
            self.tracks[r].update(detections[high_idx[c]][0])
            assigned.append((self.tracks[r].id, high_idx[c]))

        rest = [self.tracks[r] for r in un_tracks]
        pairs2, un_rest, _ = greedy_match(
            iou_matrix([t.box for t in rest], [detections[i][0] for i in low_idx]), self.iou_low)
        for r, c in pairs2:
            rest[r].update(detections[low_idx[c]][0])
            assigned.append((rest[r].id, low_idx[c]))
        for r in un_rest:
            rest[r].missed += 1

        for c in un_high:  # only confident detections start new tracks
            track = Track(self._next, detections[high_idx[c]][0])
            self._next += 1
            self.tracks.append(track)
            assigned.append((track.id, high_idx[c]))

        self.tracks = [t for t in self.tracks if t.missed <= self.max_missed]
        return assigned


def camera_shift(prev_gray, gray):
    """Global (dx, dy) translation of the scene between two grayscale frames (phase correlation)."""
    if prev_gray is None or prev_gray.shape != gray.shape:
        return 0.0, 0.0
    (dx, dy), response = cv2.phaseCorrelate(np.float32(prev_gray), np.float32(gray))
    if response < 0.05:  # unreliable
        return 0.0, 0.0
    return float(dx), float(dy)


def _encode(frame_bgr, box):
    height, width = frame_bgr.shape[:2]
    scale = MAX_FRAME_WIDTH / width if width > MAX_FRAME_WIDTH else 1.0
    if scale < 1.0:
        frame_bgr = cv2.resize(frame_bgr, (int(width * scale), int(height * scale)), interpolation=cv2.INTER_AREA)
    ok, buf = cv2.imencode(".jpg", frame_bgr, [cv2.IMWRITE_JPEG_QUALITY, 85])
    if not ok:
        return None, box
    return base64.b64encode(buf.tobytes()).decode("ascii"), [float(v) * scale for v in box]


def run_tracking_with_detector(detect_fn, class_map, ignore_labels, video_path, min_frames, vid_stride, tracker_name="iou-bytetrack"):
    """detect_fn(rgb_ndarray) -> [(class_id, confidence, (x1, y1, x2, y2)), ...]"""
    capture = cv2.VideoCapture(video_path)
    fps = capture.get(cv2.CAP_PROP_FPS) or 30.0
    total_frames = int(capture.get(cv2.CAP_PROP_FRAME_COUNT) or 0)
    tracker = IouTracker()
    tracks = {}
    analyzed = 0
    detections_total = 0
    prev_gray = None
    frame_index = -1

    while True:
        ok, frame = capture.read()
        if not ok:
            break
        frame_index += 1
        if frame_index % vid_stride:
            continue
        analyzed += 1
        small = cv2.resize(frame, (0, 0), fx=0.25, fy=0.25) if frame.shape[1] > 640 else frame
        gray = cv2.cvtColor(small, cv2.COLOR_BGR2GRAY)
        factor = frame.shape[1] / small.shape[1]
        dx, dy = camera_shift(prev_gray, gray)
        prev_gray = gray

        found = detect_fn(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))
        detections = [(tuple(box), float(conf)) for _, conf, box in found]
        detections_total += len(detections)
        for track_id, index in tracker.update(detections, (dx * factor, dy * factor)):
            class_id, confidence, box = found[index]
            label = class_map.get(int(class_id), "UNKNOWN")
            track = tracks.setdefault(track_id, {"votes": defaultdict(float), "frames": 0, "best": -1.0,
                                                  "frame_index": frame_index, "frame": None, "box": box})
            track["votes"][label] += confidence
            track["frames"] += 1
            if confidence > track["best"] + 0.02 or track["frame"] is None:
                encoded, scaled = _encode(frame, box)
                if encoded is not None:
                    track.update(best=float(confidence), frame_index=frame_index, frame=encoded, box=scaled)
    capture.release()

    output = []
    for track_id, t in tracks.items():
        if t["frames"] < min_frames or t["frame"] is None:
            continue
        label = max(t["votes"].items(), key=lambda kv: kv[1])[0]
        if label in ignore_labels or label == "UNKNOWN":
            continue
        x1, y1, x2, y2 = t["box"]
        output.append({
            "trackId": int(track_id), "label": label, "confidence": round(t["best"], 4),
            "framesSeen": int(t["frames"]), "frameIndex": int(t["frame_index"]),
            "timestampSeconds": round(t["frame_index"] / fps, 2),
            "box": {"x1": x1, "y1": y1, "x2": x2, "y2": y2}, "frameJpegBase64": t["frame"],
        })
    output.sort(key=lambda item: item["timestampSeconds"])
    return {"fps": fps, "totalFrames": total_frames, "framesAnalyzed": analyzed,
            "detectionsTotal": detections_total, "tracker": tracker_name, "tracks": output}
