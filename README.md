# Axela - platformă de inspecție a panourilor solare cu drone

Backend Spring Boot (Java 17) + frontend Angular/Clarity + servicii AI Python (FastAPI/YOLO).

## Pornire

1. **MySQL** pe `localhost:3306` (baza `solardrone_db` se creează singură).
2. **Backend** (port 8080): în `backend/`, copiază `application.properties` (nu e în git) și rulează `./mvnw spring-boot:run`.
   Proprietăți importante: `spring.datasource.*`, `spring.mail.*`, `jwt.*`, `app.frontend-url`, `ai.*`.
3. **Servicii AI** (din `ai-engine/src/<model>`, cu venv activ):
   - murdărie: `uvicorn serve:app --port 8081`
   - defecte (crăpături etc.): `uvicorn serve:app --port 8082`
   - modelele antrenate (`ai-engine/models/defect/defect_v2/weights/best.pt` și `ai-engine/models/soiling/soiling_v2/weights/best.pt`) nu sunt în git; se pun manual (vezi `ai-engine/training/README_TRAINING.md`). Serviciile le găsesc singure; la pornire afișează calea modelului.
4. **Frontend** (port 4200): în `frontend/`, `npm install` apoi `npx ng serve`.

## Funcții principale

- Inspecții din imagine și video, cu tracking al defectelor (BoT-SORT/ByteTrack).
- Harta fermei cu stare pe panou, acoperire și hartă termică a pierderilor.
- Priorități de reparații: pierdere de producție în bani, termen de amortizare, garanție.
- Cereri de ofertă către tehnicieni prin email; mediana ofertelor devine costul real.
- Registru propriu de tehnicieni și căutare de firme din zonă (OpenStreetMap).
- Prognoză meteo pentru curățare, rapoarte PDF cu poze și marcaje, notificări Telegram/email.
- Video: tăiere pe interval de timp și decupare pe zonă înainte de analiză.
- Feedback pe detecții (Rapoarte) și export CSV pentru reantrenare.
- Antrenare modele: vezi `ai-engine/training/README_TRAINING.md`; seturile de date sunt în `ai-engine/DATASETS.md`.
- PWA instalabilă (HTTPS necesar în afară de localhost), paletă de comenzi Ctrl+K, RO/EN, dark/light.

## Listă de testare manuală

1. Login ca admin, creează o fermă și setează prețul energiei și orele de soare.
2. Farm Management, secțiunea demo: generează date de test; verifică Dashboard și Priorități.
3. Priorități, „Caută firme", apoi „Cere oferte" către o adresă proprie de email; deschide linkul din mail și trimite o sumă.
4. Pagina Oferte: apare suma, mediana, iar în Priorități rândul e marcat „Oferte reale".
5. Video Inspection: încarcă un video scurt; verifică un singur rând per defect unic.
6. Evaluare tracking: `python ai-engine/src/evaluate_tracking.py --video v.mp4 --model defect --truth CRACK=5 --out rezultate.csv`.
7. Rapoarte: descarcă PDF-ul de inspecție și verifică pozele cu marcaje.

## Limite cunoscute

- Panoul asociat unui defect din video se alege round-robin (nu există poziție în imagine).
- Procentele de pierdere pe tip de defect sunt estimări, nu măsurători.
- Acoperirea OSM pentru firme solare din România poate fi slabă.
- Modelul pentru crăpături are mAP50 ≈ 0.47; rezultatele de tracking depind de el.
- Harta termică se bazează pe pierderea estimată, nu pe imagini termice reale.

## GPS din video, export dataset, teste

- **Georeferențiere**: Administrare ferme → "Georeferențierea panourilor" (GPS panou rând 1/coloană 1, direcție, distanțe) → "Salvează și aplică". La încărcarea unui video poți adăuga și fișierul `.SRT` DJI; defectele sunt asociate celui mai apropiat panou (≤15 m), altfel rămâne asocierea veche. Precizia GPS e de câțiva metri, deci rezultatul e aproximativ.
- **Export dataset**: Rapoarte → "Exportă dataset YOLO (zip)" (ADMIN). Conține imaginile verificate manual (Corect/Greșit) cu etichete YOLO + `data.yaml`; pune-l în `ai-engine/datasets/own/`.
- **Teste backend**: `cd backend && ./mvnw test` (GeoUtil, SrtGpsParser, YoloLabelUtil, mediana ofertelor, alerte pe rând, VideoPrepOptions).
- **Teste frontend**: `cd frontend && npm test` (guards, interceptori, servicii HTTP, pipe-uri, smoke test pentru toate paginile). Pe un PC slab, dacă workerii pică la pornire: `set VITEST_MAX_WORKERS=1` înainte. Consistența traducerilor: `python frontend/check_i18n.py`.

## Aplicația pe telefon (Android + iPhone)

Aceeași aplicație Angular, împachetată cu Capacitor (`frontend/android`, `frontend/ios`). Pe telefon are bară de taburi jos (Panou, Ordine, Inspectează, Hartă, Mai mult), cameră nativă la inspecție, cache offline (doar citire), bannerul „offline" și notificări push.

**Server**: telefonul nu vede `localhost`. La prima pornire, pe ecranul de login apare câmpul „Server": pune adresa PC-ului/serverului (ex. `http://192.168.1.20:8080` în aceeași rețea Wi-Fi, sau `https://axela.exemplu.ro` în producție). Backendul trebuie pornit cu `server.address=0.0.0.0` (implicit e ok) și portul 8080 deschis în firewall. Pentru producție folosește HTTPS.

**Android** (Windows/Mac/Linux, Android Studio instalat):
```
cd frontend
npm install
npm run mobile:android      # build + cap sync + deschide Android Studio
```
În Android Studio: Run (telefon cu USB debugging) sau Build → Generate Signed Bundle/APK.

**iPhone** (doar pe Mac cu Xcode; un cont Apple Developer pentru instalare permanentă/App Store):
```
cd frontend
npm install
npm run mobile:ios          # deschide Xcode
```
În Xcode: Signing & Capabilities → alege Team-ul tău, adaugă capability „Push Notifications" și „Background Modes → Remote notifications".

**Notificări push** (opțional): creează un proiect Firebase, adaugă aplicațiile Android (`ro.axela.platform`) și iOS, pune `google-services.json` în `frontend/android/app/` și încarcă cheia APNs în Firebase pentru iOS. Pe backend: Firebase Console → Service accounts → Generate key, apoi `fcm.service-account-file=C:/cale/cheie.json` în `application.properties`. Fără asta aplicația merge, doar fără push.

După fiecare modificare de frontend: `npm run build:mobile` (build de producție + `cap sync`).

## Sănătatea fermei și planificatorul de zbor

- **Indice de sănătate** (card pe Dashboard, `GET /api/farms/{id}/health`): scor 0-100 și notă A-E din patru părți: panouri defecte (35%), pierdere de energie (25%), acoperirea inspecțiilor în ultimele 30 de zile (20%) și ordine de lucru pentru defecte (20%). Dedesubt: ce să faci în continuare, cu link direct.
- **Acoperire inspecții** pe Harta fermei: panourile colorate după cât de demult au fost verificate, cu link către planificator pentru cele vechi.
- **Planificator de zbor** (meniu Operațiuni, ADMIN/OPERATOR; `GET /api/farms/{id}/flight-plan`): traseu "lawnmower" generat din georeferențierea fermei, pe toată ferma sau doar pe rândurile cu defecte / neinspectate recent. Arată distanța, timpul, bateriile necesare, numărul de poze, previzualizare și export KML, Litchi (CSV) și GeoJSON. Verifică planul în aplicația de zbor înainte de decolare (spațiu aerian, obstacole, vânt). Formatul Litchi CSV l-am scris după formatul documentat; dacă la import se plânge, KML merge sigur.

## Prognoză de degradare

Meniu Operațiuni → Prognoză (`GET /api/farms/{id}/forecast`). Din istoricul de inspecții: rata lunară de panouri defecte cu proiecție pe 3 luni, pierderea estimată acum vs. peste 90 de zile, și lista panourilor cu tendință de înrăutățire (linie dreaptă pe severitatea defectelor, minim 3 inspecții pe cel puțin 14 zile). E o estimare simplă, nu o garanție; devine utilă după câteva luni de inspecții. Ferma demo e acum și georeferențiată, deci planificatorul de zbor merge direct pe ea.

## Verificare detecții (active learning), coadă offline, RF-DETR

- **Verificare detecții** (meniu Inspecții, ADMIN/OPERATOR): coada arată întâi detecțiile la care modelul e cel mai nesigur. Tastele: `C` corect, `W` greșit apoi `1-6` clasa reală sau `0` fără defect, `S` sari, `Esc` înapoi. Fiecare răspuns intră în exportul de dataset (Rapoarte) și în estimarea de precizie a modelului (în dreapta, pe clase). Endpointuri: `GET /api/inspections/review/queue` și `/review/stats`.
- **Coadă offline** (aplicația de telefon): schimbările mici făcute fără semnal (status/atribuire ordin de lucru, răspunsuri de verificare) se păstrează și se trimit automat, în ordine, când revine conexiunea; bannerul de sus arată câte sunt în așteptare. Pozele și creările de ordine noi cer încă conexiune.
- **RF-DETR vs YOLO** (cerința profesorului), în `ai-engine/training`:
  ```
  pip install rfdetr
  python train_rfdetr.py --profile defect --size base --epochs 50        # convertește singur datasetul în COCO
  python compare_models.py --profile defect --yolo ../models/defect/defect_v2/weights/best.pt \
      --rfdetr ../models/defect/defect_rfdetr/checkpoint_best_total.pth --size base
  ```
  `compare_models.py` evaluează ambele modele pe același split de test, cu același cod de metrici (mAP50, precizie, recall, pe clase) și scrie `compare_defect.md`. Pentru a servi RF-DETR în aplicație: `DEFECT_BACKEND=rfdetr`, `DEFECT_MODEL_PATH=<checkpoint.pth>`, `RFDETR_SIZE=base` înainte de pornirea serviciului. Urmărirea pe video merge și cu RF-DETR: `ai-engine/src/detector_tracking.py` e un tracker independent de detector (asociere stil ByteTrack + compensare de mișcare a camerei). `evaluate_tracking.py --trackers botsort bytetrack iou` îl compară cu BoT-SORT și ByteTrack pe același detector YOLO. Scripturile de antrenare/comparare nu au rulat în sandbox (cer GPU și `rfdetr`); convertorul COCO și metricile sunt testate (`python -m unittest test_rfdetr_tools test_detector_tracking`).
- **Raport PDF și email lunar** includ acum nota de sănătate a fermei, acoperirea inspecțiilor și prognoza.

## Deploy (Docker + HTTPS)

Everything (MySQL, backend, two AI services, web app, Caddy with automatic HTTPS) runs from one compose file:

```bash
cp deploy/.env.example .env      # set DOMAIN, DB_PASSWORD, JWT_SECRET, mail
docker compose up -d --build
```

- `DOMAIN` must point to the server (ports 80/443 open); Caddy gets the certificate by itself. Use `DOMAIN=localhost` for a local test.
- Model weights are mounted from `./models` and `./ai-engine/models` (not baked into the images).
- Push notifications: put the Firebase service-account JSON in `./secrets/` and set `FCM_SERVICE_ACCOUNT_FILE=/secrets/firebase.json`.
- In the phone app, type `https://<DOMAIN>` in the **Server** field on the login screen.
- Not tested in the development sandbox (no Docker available there); if a build fails, the error will name the exact file.

## CI

`.github/workflows/ci.yml` runs on every push: backend `./mvnw test`, frontend i18n check + unit tests + production build, and the Python dataset/metrics tests.
