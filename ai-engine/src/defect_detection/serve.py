from fastapi import FastAPI, File, HTTPException, UploadFile
from ultralytics import YOLO
from PIL import Image
import io
import os
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
from tracking_utils import run_tracking

app = FastAPI()
HERE = os.path.dirname(os.path.abspath(__file__))
_AI = os.path.join(HERE, "..", "..")
_ROOT = os.path.join(HERE, "..", "..", "..")
_CANDIDATES = [
    os.environ.get("DEFECT_MODEL_PATH") or "",
    os.path.join(_AI, "models", "defect", "defect_v2", "weights", "best.pt"),
    os.path.join(_ROOT, "models", "defect_detection", "solar_defect_v1", "weights", "best.pt"),
    os.path.join(_AI, "models", "defect_detection", "solar_defect_v1", "weights", "best.pt"),
]
MODEL_PATH = next((p for p in _CANDIDATES if p and os.path.exists(p)), _CANDIDATES[-1])
print("Defect model:", MODEL_PATH)

# DEFECT_BACKEND=rfdetr serves an RF-DETR checkpoint (see training/train_rfdetr.py) instead of YOLO.
# Set DEFECT_MODEL_PATH to the .pth checkpoint and RFDETR_SIZE (nano|small|base|medium|large, default base).
BACKEND = os.environ.get("DEFECT_BACKEND", "yolo").lower()
CLASS_NAMES_FILE = os.environ.get("DEFECT_CLASS_NAMES", "CRACK,HOTSPOT,DIODE_FAILURE,PID_EFFECT,OBSTRUCTION,BIRD_DROPPINGS")
model = None
rfdetr_model = None
if BACKEND == "rfdetr":
    import rfdetr
    _size = os.environ.get("RFDETR_SIZE", "base")
    _cls = getattr(rfdetr, {"nano": "RFDETRNano", "small": "RFDETRSmall", "base": "RFDETRBase",
                            "medium": "RFDETRMedium", "large": "RFDETRLarge"}[_size])
    _names = [n.strip() for n in CLASS_NAMES_FILE.split(",") if n.strip()]
    rfdetr_model = _cls(pretrain_weights=MODEL_PATH, num_classes=len(_names))
    print("Backend: RF-DETR", _size, _names)
else:
    model = YOLO(MODEL_PATH)

NAME_ALIASES = {"cracked": "CRACK", "crack": "CRACK", "healthy": "HEALTHY", "clean": "HEALTHY"}


def build_class_map(names):
    return {int(i): NAME_ALIASES.get(str(n).strip().lower(), str(n).strip().upper().replace(" ", "_")) for i, n in names.items()}


if rfdetr_model is not None:
    # rfdetr 1.x reports 0-based class ids (verified against the test split: offset 0 -> mAP50 0.67, offset 1 -> 0.00)
    CLASS_MAP = {i: n for i, n in enumerate(_names)}
else:
    CLASS_MAP = build_class_map(model.names)
IGNORE_LABELS = {"HEALTHY"}


def detect(image):
    """[(class_id, confidence, (x1, y1, x2, y2)), ...] from whichever backend is loaded."""
    if rfdetr_model is not None:
        det = rfdetr_model.predict(image, threshold=0.20)
        return [(int(c), float(s), tuple(float(v) for v in b)) for b, s, c in zip(det.xyxy, det.confidence, det.class_id)]
    results = model.predict(image, conf=0.20, verbose=False)[0]
    return [(int(b.cls[0]), float(b.conf[0]), tuple(float(v) for v in b.xyxy[0])) for b in results.boxes]


@app.post("/predict")
async def predict(file: UploadFile = File(...)):
    image_bytes = await file.read()
    image = Image.open(io.BytesIO(image_bytes)).convert("RGB")
    detections = detect(image)

    if len(detections) == 0:
        return {"status": "CLEAN", "confidence": 0.9, "boxes": []}

    boxes_out = []
    best_label = None
    best_conf = -1.0
    for class_id, confidence, (x1, y1, x2, y2) in detections:
        label = CLASS_MAP.get(class_id, "UNKNOWN")
        boxes_out.append({
            "label": label,
            "confidence": round(confidence, 4),
            "box": {"x1": x1, "y1": y1, "x2": x2, "y2": y2},
        })
        if confidence > best_conf:
            best_conf = confidence
            best_label = label

    if best_label is None or best_label in IGNORE_LABELS or best_label == "UNKNOWN":
        return {"status": "CLEAN", "confidence": round(max(best_conf, 0.0), 4), "boxes": boxes_out}
    return {"status": best_label, "confidence": round(best_conf, 4), "boxes": boxes_out}


@app.post("/track-video")
def track_video(file: UploadFile = File(...), tracker: str = "bytetrack", min_frames: int = 5, vid_stride: int = 1):
    suffix = os.path.splitext(file.filename or "")[1] or ".mp4"
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        shutil.copyfileobj(file.file, tmp)
        video_path = tmp.name
    try:
        if rfdetr_model is not None:
            # RF-DETR: detector-agnostic tracker (ByteTrack-style association + camera-motion compensation)
            from detector_tracking import run_tracking_with_detector
            return run_tracking_with_detector(lambda rgb: detect(Image.fromarray(rgb)), CLASS_MAP, IGNORE_LABELS,
                                              video_path, min_frames, max(1, vid_stride))
        return run_tracking(MODEL_PATH, CLASS_MAP, IGNORE_LABELS, video_path, tracker, 0.20, min_frames, max(1, vid_stride))
    finally:
        os.remove(video_path)


@app.get("/health")
async def health():
    return {"status": "ok"}
