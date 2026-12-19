# Evaluarea numărării defectelor (tracking)

Obiectiv: să numărăm fiecare defect o singură dată dintr-un video de dronă, fără SLAM.

## Metodă
Trei teste, în ordinea crescătoare a realismului:

1. **Zbor sintetic cu detector simulat** (`ai-engine/training/synthetic_flight.py`). Câmp solar randat cu număr cunoscut de defecte, cameră în benzi paralele cu vibrație de vânt. Detecțiile vin din pozițiile reale, cu zgomot (15–40% ratate, ±3 px, alarme false). Tracker-ul și compensarea mișcării camerei rulează pe video-ul real randat. Testează logica de numărare, nu modelul.
2. **Mozaic din imagini reale de test** (`ai-engine/training/mosaic_flight.py`). 20 de imagini din splitul de test `merged_defect`, camera trece peste ele. Numărul real vine din fișierele de etichete. Testează modelul YOLO real + tracker-ul.
3. **Zbor real** (de făcut): zbor scurt peste un rând cu defecte numărate manual.

Rularea: `python src/evaluate_tracking.py --truth-file <truth.json> --trackers ...` apoi `python src/summarize_tracking.py <csv>` (PDF).

## Rezultate

**1. Detector simulat, 25 de defecte, 3 zboruri, stride 1**

| Condiții | Numărat | Eroare medie |
|---|---|---|
| Normale (15% ratate, 5% alarme false) | 26, 23, 23 | 1,7 |
| Grele (40% ratate, 15% alarme false) | 28, 22, 26 | 2,3 |

Cu 60 de defecte: eroare medie 4,5 (~7%). La `stride 2` numărătoarea cade (13 din 25): între cadrele analizate mișcarea camerei e prea mare pentru asociere. Concluzie: stride 1.

**2. Mozaic, model `defect_v2`, 31 de defecte reale**

| Tracker | min_frames | Numărat | Eroare |
|---|---|---|---|
| bytetrack | 5 | 34 | 9,7% |
| bytetrack | 3 | 43 | 38,7% |
| iou | 5 | 58 | 87,1% |
| iou | 3 | 61 | 96,8% |

Numărând detecțiile brute, fără tracking, eroarea ar fi de ordinul zecilor de mii de procente (4373 detecții pentru 31 de defecte). ByteTrack cu `min_frames 5` pe clase: BIRD_DROPPINGS 4/4, CRACK 5/5, HOTSPOT 17/18, DIODE_FAILURE 2/1, OBSTRUCTION 2/1, PID_EFFECT 4/2.

## Setările alese
`tracker=bytetrack`, `min_frames=5`, `vid_stride=1` (`application.properties`, `docker-compose.yml`, valorile implicite din `serve.py`).
Tracker-ul propriu (`iou`, folosit pentru RF-DETR) numără dublu pe mozaic; i-am crescut `max_missed` de la 8 la 30 de cadre (ca bufferul ByteTrack). Efectul pe date reale nu a fost remăsurat.

## Limite
- Un singur video de mozaic, 31 de defecte; îmbinările dintre imagini sunt vizibile, iar unele imagini sunt termice.
- Pe zbor real nu s-a testat încă.
- BIRD_DROPPINGS are mAP50 de doar 0,22 pe setul de test, deci numărătoarea pe această clasă e nesigură.
- Modelul nu detectează defecte desenate sintetic, de aceea testul 1 folosește detector simulat.

## Vezi și
Comparația RF-DETR vs YOLO11 pe detecție: `docs/COMPARATIE_RFDETR_YOLO.md`.
