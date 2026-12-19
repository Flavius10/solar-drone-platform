# Antrenare modele (calculatorul facultății)

Scripturile din acest folder descarcă seturile, le unesc într-un singur set pe profil, antrenează și evaluează.
Au fost testate doar pe date sintetice (îmbinarea și tăierea în bucăți); antrenarea efectivă nu a rulat încă.

Profile:
- `defect`: CRACK, HOTSPOT, DIODE_FAILURE, PID_EFFECT, OBSTRUCTION, BIRD_DROPPINGS (model de detecție cu casete)
- `soiling`: SOILING_LIGHT, SOILING_MODERATE, SOILING_HEAVY

Clasele și sinonimele lor sunt în `classes.yaml`. Dacă un set are un nume de clasă necunoscut, `merge_datasets.py` îl afișează la final; adaugă-l acolo la `aliases`, `background` (imagini fără defect) sau `drop` (se ignoră).

## 1. Pregătirea calculatorului

1. Verifică GPU-ul: `nvidia-smi` (trebuie să apară placa și driverul).
2. Creează un mediu și instalează PyTorch cu CUDA conform comenzii de pe https://pytorch.org/get-started/locally/ (alege Pip, Windows sau Linux și versiunea CUDA potrivită driverului).
3. Din folderul `ai-engine/training`:

```
pip install -r requirements-train.txt
python -c "import torch; print(torch.cuda.is_available())"
```

Trebuie să afișeze `True`. Dacă afișează `False`, antrenarea va merge pe CPU și va fi foarte lentă.

4. Contul Roboflow (gratuit): Settings, API Keys. Setează cheia doar în terminal, nu în cod:
   - PowerShell: `$env:ROBOFLOW_API_KEY="cheia_ta"`
   - Linux/macOS: `export ROBOFLOW_API_KEY=cheia_ta`

## 2. Datele

1. `python download_datasets.py` descarcă în `ai-engine/datasets/raw/<nume>`. Dacă un set eșuează, descarcă-l manual de pe Roboflow (format YOLOv11) și pune-l în `datasets/raw/<nume>/` (cu `data.yaml` și `train`, `valid`, `test`). Linkurile sunt în `../DATASETS.md`.
2. Imaginile tale etichetate: exportă din Roboflow sau CVAT în format YOLO și pune-le în `ai-engine/datasets/own/` (cu `data.yaml`). Scriptul pune 40% din ele în test, 10% în val și restul în train. Fără imagini proprii, testul vine doar din seturile publice și nu arată cât de bun e modelul pe camera ta.
3. Unește seturile:

```
python merge_datasets.py --profile defect
python merge_datasets.py --profile soiling
```

Citește raportul de la final: numărul de imagini, de exemple pe clasă, duplicatele eliminate și avertismentele (clase cu sub 100 de exemple, nume necunoscute).

4. Opțional, pentru crăpături mici: `python tile_dataset.py --data ../datasets/merged_defect/data.yaml` taie imaginile mari din train în bucăți de 640 px.

## 3. Test rapid (5 minute)

Înainte de antrenarea lungă, verifică că totul pornește:

```
python train.py --profile defect --model yolo11s.pt --epochs 2 --imgsz 640 --name smoke
```

## 4. Antrenarea

```
python train.py --profile defect --model yolo11m.pt --imgsz 1024 --epochs 120
python train.py --profile soiling --model yolo11m.pt --imgsz 960 --epochs 100
```

- Dacă memoria GPU se termină: `--batch 8` sau `--imgsz 800`; dacă tot nu merge, `--model yolo11s.pt`.
- Dacă se întrerupe: `python train.py --profile defect --resume`.
- Greutățile ajung în `ai-engine/models/<profil>/<profil>_v2/weights/best.pt`.
- `yolo11m.pt` se descarcă automat la prima rulare (calculatorul are nevoie de internet).

## 5. Evaluarea

```
python evaluate.py --profile defect
python evaluate.py --profile soiling
```

Rezultatele (mAP50 pe clasă) sunt salvate în `eval_test.json` și `eval_test.csv` lângă model. Dacă o clasă are mAP50 mic, uită-te la matricea de confuzie și la câte exemple are.

## 6. Folosirea în aplicație

Copiază folderul `ai-engine/models/` pe calculatorul tău (doar `best.pt` și fișierele `eval_*`). Serviciile `serve.py` caută automat `defect_v2` și `soiling_v2`; dacă nu există, folosesc modelele vechi. Poți forța o cale cu variabilele `DEFECT_MODEL_PATH` și `SOILING_MODEL_PATH`.

După ce pornești serviciile (portul 8081 pentru murdărie, 8082 pentru defecte), rulează `src/evaluate_tracking.py` pe câteva videouri cu numărătoare manuală.

## 7. Ce să aduci de acolo

- `best.pt` pentru fiecare profil
- `eval_test.json` și `confusion_matrix.png`
- `merge_report.json` din fiecare folder `merged_*`

## Note

- RF-DETR (cerut de profesor) nu e inclus în scripturi; se poate compara ulterior pe același set unit.
- Verifică licența fiecărui set înainte să-l folosești într-un produs comercial.
- Seturile Roboflow includ adesea imagini augmentate; de aceea scriptul păstrează împărțirea train, valid și test a fiecărui set și elimină doar duplicatele exacte.
