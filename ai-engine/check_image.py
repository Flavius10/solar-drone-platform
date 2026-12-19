"""Run BOTH models on one image and print what each says (no Docker, no backend).

  python check_image.py                       # uses a cracked-panel test image from the dataset
  python check_image.py C:\\path\\to\\photo.jpg  # your own image
"""
import glob, os, sys
from ultralytics import YOLO

HERE = os.path.dirname(os.path.abspath(__file__))
default = glob.glob(os.path.join(HERE, "datasets", "merged_defect", "test", "images", "pv_faults__Physical_Damge_451*"))
img = sys.argv[1] if len(sys.argv) > 1 else (default[0] if default else None)
if not img or not os.path.exists(img):
    sys.exit("Image not found: " + str(img))
print("Image:", img)

for name, rel in (("DEFECT model", r"models\defect\defect_v2\weights\best.pt"),
                  ("SOILING model", r"models\soiling\soiling_v2\weights\best.pt")):
    model = YOLO(os.path.join(HERE, rel))
    for conf in (0.20, 0.05):
        boxes = model.predict(img, conf=conf, verbose=False)[0].boxes
        found = sorted(((model.names[int(b.cls)], round(float(b.conf), 2)) for b in boxes), key=lambda x: -x[1])
        print(f"{name} (conf>={conf}): {found[:8] if found else 'nothing'}")
