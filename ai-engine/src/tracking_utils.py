import base64
from collections import defaultdict

import cv2
from ultralytics import YOLO

MAX_FRAME_WIDTH = 1280
TRACKERS = {
    "botsort": "botsort.yaml",
    "bytetrack": "bytetrack.yaml",
}


def resolve_tracker(name):
    key = (name or "botsort").lower().replace(".yaml", "")
    return TRACKERS.get(key, "botsort.yaml")


def encode_frame(frame, boxes):
    height, width = frame.shape[:2]
    scale = MAX_FRAME_WIDTH / width if width > MAX_FRAME_WIDTH else 1.0
    if scale < 1.0:
        frame = cv2.resize(frame, (int(width * scale), int(height * scale)), interpolation=cv2.INTER_AREA)
    ok, buffer = cv2.imencode(".jpg", frame, [cv2.IMWRITE_JPEG_QUALITY, 85])
    if not ok:
        return None, boxes
    scaled = [coord * scale for coord in boxes]
    return base64.b64encode(buffer.tobytes()).decode("ascii"), scaled


def run_tracking(model_path, class_map, ignore_labels, video_path, tracker, conf, min_frames, vid_stride):
    capture = cv2.VideoCapture(video_path)
    fps = capture.get(cv2.CAP_PROP_FPS) or 30.0
    total_frames = int(capture.get(cv2.CAP_PROP_FRAME_COUNT) or 0)
    capture.release()

    model = YOLO(model_path)
    tracks = {}
    frames_analyzed = 0
    detections_total = 0

    stream = model.track(
        source=video_path,
        tracker=resolve_tracker(tracker),
        persist=True,
        stream=True,
        conf=conf,
        vid_stride=vid_stride,
        verbose=False,
    )

    for position, result in enumerate(stream):
        frames_analyzed += 1
        frame_index = position * vid_stride
        boxes = result.boxes
        if boxes is None or boxes.id is None:
            continue

        ids = boxes.id.int().tolist()
        classes = boxes.cls.int().tolist()
        confidences = boxes.conf.tolist()
        coordinates = boxes.xyxy.tolist()
        detections_total += len(ids)

        for track_id, class_id, confidence, coords in zip(ids, classes, confidences, coordinates):
            label = class_map.get(class_id, "UNKNOWN")
            track = tracks.get(track_id)
            if track is None:
                track = {
                    "votes": defaultdict(float),
                    "frames": 0,
                    "best_confidence": -1.0,
                    "frame_index": frame_index,
                    "frame": None,
                    "box": coords,
                }
                tracks[track_id] = track

            track["votes"][label] += confidence
            track["frames"] += 1

            if confidence > track["best_confidence"] + 0.02 or track["frame"] is None:
                encoded, scaled_box = encode_frame(result.orig_img, coords)
                if encoded is not None:
                    track["best_confidence"] = confidence
                    track["frame_index"] = frame_index
                    track["frame"] = encoded
                    track["box"] = scaled_box

    output = []
    for track_id, track in tracks.items():
        if track["frames"] < min_frames or track["frame"] is None:
            continue
        label = max(track["votes"].items(), key=lambda item: item[1])[0]
        if label in ignore_labels or label == "UNKNOWN":
            continue
        x1, y1, x2, y2 = track["box"]
        output.append({
            "trackId": int(track_id),
            "label": label,
            "confidence": round(float(track["best_confidence"]), 4),
            "framesSeen": int(track["frames"]),
            "frameIndex": int(track["frame_index"]),
            "timestampSeconds": round(track["frame_index"] / fps, 2),
            "box": {"x1": x1, "y1": y1, "x2": x2, "y2": y2},
            "frameJpegBase64": track["frame"],
        })

    output.sort(key=lambda item: item["timestampSeconds"])
    return {
        "fps": fps,
        "totalFrames": total_frames,
        "framesAnalyzed": frames_analyzed,
        "detectionsTotal": detections_total,
        "tracker": resolve_tracker(tracker),
        "tracks": output,
    }
