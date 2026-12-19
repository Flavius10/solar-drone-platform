# Seturi de date pentru reantrenarea modelelor

Linkurile au fost găsite prin căutare și din `ai-models-plan.md`. Nu am verificat licențele și nici că seturile mai sunt disponibile; verifică-le înainte de folosire.
Format de descărcare la Roboflow: YOLOv11 (necesită cont gratuit). Nu pune cheia API în cod; folosește o variabilă de mediu.

## RGB (casete, YOLO)

| Set | Conținut | Link |
|---|---|---|
| solar-panel-0swal | crack, normal, cover, dust (2.280 imagini) | https://universe.roboflow.com/gao-shou-zheng-b6xqc/solar-panel-0swal |
| solar-panel-2dgpy | broken glass, diode failure, hot spots, obscured, PID (1.428 imagini, CC BY 4.0) | https://universe.roboflow.com/yolo-ruk3b/solar-panel-2dgpy |
| dji123-pholl | crack, diode, hotspot, PID, shelter; imagini DJI (3.038) | https://universe.roboflow.com/liam-btmjc/dji123-pholl |
| solar-6z0ye | soiling pe 3 niveluri (1.523) | https://universe.roboflow.com/insigteye-workspace/solar-6z0ye |
| Solar_panels_RGB | crăpături, bird droppings, praf, hotspot (verifică clasele și licența în pagină) | https://universe.roboflow.com/solarpaneldefect/solar_panels_rgb |
| Lucrarea care îl îmbunătățește | benchmark UAV, set echilibrat | https://arxiv.org/abs/2509.05348 |

## Termic și mixt

| Set | Conținut | Link |
|---|---|---|
| solar-panel-defects-mqw9g | hotspot, RGB și FLIR (5.769) | https://universe.roboflow.com/hotspots-0n0e6/solar-panel-defects-mqw9g |
| Photovoltaic System Thermal Images (Mendeley) | 277 imagini termice de dronă | https://data.mendeley.com/datasets/82vzccxb6y |
| UAV radiometric, Catanzaro (Mendeley) | imagini radiometrice, centrală de 1,8 MW | https://data.mendeley.com/datasets/5jkd8b3zh5/1 |
| SolarFCD | RGB și termic, clase mari (clasificare) | https://arxiv.org/pdf/2604.23662 |
| Plant_Sicilia (în lucrare) | hotspot termice, 2.038 imagini | https://arxiv.org/pdf/2111.11709 |
| PV30 (teza Catania) | peste 5.000 de perechi RGB și termic; fără link direct către date | https://www.iris.unict.it/retrieve/71eb22fa-f998-4ef0-ab95-aec8730efe0b/Tesi-Onorato%20Salvatore%20Fabio-Rev-01.pdf |
| InfraredSolarModules, PVF-10 | decupaje termice mici (descrise în survey) | https://export.arxiv.org/pdf/2503.02128 |

## Imagini proprii (cele mai importante)

- Zboruri peste o fermă reală, două altitudini, cameră în jos, fără reflexii puternice.
- Etichetare în Roboflow sau CVAT; câteva sute de imagini pentru început.
- Păstrează aceste imagini ca test, nu le amesteca cu antrenarea.

## Plan pe scurt

1. Mapează toate clasele la cele din aplicație (CRACK, HOTSPOT, DIODE_FAILURE, PID_EFFECT, OBSTRUCTION, SOILING_*, BIRD_DROPPINGS).
2. Împarte pe sursă, ca să nu se scurgă imagini între antrenare și test.
3. Murdărie: detectează panoul, apoi clasifică decupajul (curat, murdar, bird droppings).
4. Antrenează pe GPU (Colab/Kaggle), YOLO11m la 1024 px; compară cu RF-DETR.
5. Evaluează pe imaginile tale și apoi rulează `src/evaluate_tracking.py`.
