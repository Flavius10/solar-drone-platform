# Comparație RF-DETR vs YOLO11 (detecția defectelor)

Cerință: compararea unui detector bazat pe transformer (RF-DETR) cu YOLO11 pe aceeași sarcină.

## Setup
- Date: `merged_defect` (10.905 imagini antrenare, 1.933 validare, **620 test**, 2.303 casete), 6 clase.
- Evaluare: **același set de test și același cod de metrici** pentru ambele modele (`ai-engine/training/compare_models.py`, `detection_metrics.py`), prag de scor 0,05 pentru curba precizie-recall și 0,25 pentru precizie/recall.
- YOLO11m: 80 de epoci, imgsz 800 (`models/defect/defect_v2`).
- RF-DETR base: 20 de epoci, rezoluția implicită a modelului, batch efectiv 16, GPU A100 (`models/defect/defect_rfdetr_v1`), ~3,5 minute per epocă.

## Rezultate (set de test, 620 imagini)

| metric | YOLO11 | RF-DETR base |
|---|---|---|
| **mAP50** | 0,725 | **0,775** |
| precizie (@0,25) | **0,729** | 0,642 |
| recall (@0,25) | 0,692 | **0,773** |
| AP50 CRACK | 0,835 | **0,885** |
| AP50 HOTSPOT | 0,755 | **0,838** |
| AP50 DIODE_FAILURE | 0,797 | **0,847** |
| AP50 PID_EFFECT | 0,881 | **0,894** |
| AP50 OBSTRUCTION | 0,884 | **0,915** |
| AP50 BIRD_DROPPINGS | 0,197 | **0,270** |

## Interpretare
- RF-DETR are mAP50 mai mare cu 5 puncte procentuale și câștigă pe toate cele 6 clase. Câștigul cel mai mare e la HOTSPOT (+8,3) și CRACK (+5,0).
- Precizia și recall-ul depind de pragul de scor (0,25), iar scorurile celor două modele sunt calibrate diferit: YOLO are precizie mai mare, RF-DETR recall mai mare. Metrica de referință pentru comparație este mAP50, care nu depinde de prag.
- BIRD_DROPPINGS rămâne clasa cea mai slabă la ambele (casete mici, imagini aeriene din surse diferite).

## Limite
- Un singur antrenament pe model, fără repetări cu alte semințe, deci nu avem interval de încredere; diferența de 5 puncte e consistentă pe clase, dar nu e testată statistic.
- Configurațiile nu sunt identice (YOLO: 80 de epoci la imgsz 800; RF-DETR: 20 de epoci la rezoluția lui implicită). Rezultatul arată ce se obține cu o configurație rezonabilă pentru fiecare, nu o comparație la resurse egale.
- Setul de test provine din date publice, nu din zboruri proprii.
- Valoarea de 0,725 pentru YOLO diferă de media AP50 raportată de Ultralytics (~0,77), pentru că aici se folosește același cod de metrici pentru ambele modele, nu cel intern al Ultralytics.

## Observație de implementare
Versiunea instalată de `rfdetr` raportează indicii claselor începând de la 0 (datele de antrenare folosesc ids 1..N). O primă rulare cu scăderea lui 1 a dat mAP50 ≈ 0 (clasele erau mutate cu o poziție). Verificat pe un eșantion de 120 de imagini: offset 0 → mAP50 0,67; offset 1 → 0,00. Corecția e în `compare_models.py` și în `serve.py`.
