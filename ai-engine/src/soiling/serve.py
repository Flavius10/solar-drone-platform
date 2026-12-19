from fastapi import FastAPI, File, UploadFile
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
    os.environ.get("SOILING_MODEL_PATH") or "",
    os.path.join(_AI, "models", "soiling", "soiling_v2", "weights", "best.pt"),
    os.path.join(_AI, "models", "soiling", "solar_soiling_v1", "weights", "best.pt"),
    os.path.join(_ROOT, "models", "soiling", "solar_soiling_v1", "weights", "best.pt"),
]
MODEL_PATH = next((p for p in _CANDIDATES if p and os.path.exists(p)), _CANDIDATES[-1])
print("Soiling model:", MODEL_PATH)
model = YOLO(MODEL_PATH)

NAME_ALIASES = {"mid-soiled": "SOILING_MODERATE", "mid soiled": "SOILING_MODERATE", "soiled": "SOILING_HEAVY", "clean": "CLEAN"}


def build_class_map(names):
    result = {}
    for i, n in names.items():
        key = str(n).strip().lower()
        result[int(i)] = NAME_ALIASES.get(key, str(n).strip().upper().replace(" ", "_"))
    return result


_LEGACY_MAP = {0: "SOILING_MODERATE", 1: "SOILING_HEAVY", 2: "CLEAN"}
CLASS_MAP = build_class_map(model.names) if any(str(n).strip().upper().startswith("SOILING") or str(n).strip().lower() in NAME_ALIASES for n in model.names.values()) else _LEGACY_MAP

@app.post("/predict")
async def predict(file: UploadFile = File(...)):
    image_bytes = await file.read()
    image = Image.open(io.BytesIO(image_bytes)).convert("RGB")
    results = model.predict(image, conf=0.25, verbose=False)[0]

    if  len(results.boxes) == 0:
        return {"status": "CLEAN", "confidence": 0.9}

    best = max(results.boxes, key=lambda b: float(b.conf[0]))
    class_id = int(best.cls[0])
    confidence = float(best.conf[0])

    return {
        "status": CLASS_MAP.get(class_id, "CLEAN"),
        "confidence": round(confidence, 4)
    }

@app.post("/track-video")
def track_video(file: UploadFile = File(...), tracker: str = "bytetrack", min_frames: int = 5, vid_stride: int = 1):
    suffix = os.path.splitext(file.filename or "")[1] or ".mp4"
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        shutil.copyfileobj(file.file, tmp)
        video_path = tmp.name
    try:
        return run_tracking(MODEL_PATH, CLASS_MAP, {"CLEAN"}, video_path, tracker, 0.25, min_frames, max(1, vid_stride))
    finally:
        os.remove(video_path)


@app.get("/health")
async def health():
    return {"status": "ok"}
