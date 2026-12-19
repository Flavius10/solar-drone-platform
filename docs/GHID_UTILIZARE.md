# Ghid de utilizare Axela

## Roluri
- **Admin**: totul, inclusiv georeferențierea fermei, exportul datasetului YOLO și utilizatorii.
- **Operator / pilot**: încarcă zboruri, planifică zboruri, validează detecțiile.
- **Tehnician**: primește ordine de lucru, navighează la panou, trimite poze din teren (merge și offline).
- **Manager**: vede sănătatea fermei, prognoza, costurile și rapoartele.

## Flux obișnuit
1. **Fermă**: creează ferma și panourile; în Administrare fermă setează originea GPS, direcția și distanțele dintre panouri (georeferențiere).
2. **Planificare zbor**: alege ferma și scopul (tot / defecte / neinspectate / atenție), descarcă planul KML sau Litchi pentru dronă.
3. **Inspecție video**: încarcă filmarea, opțional fișierul `.SRT` al dronei (pentru poziția GPS), decupajul și intervalul de timp. Defectele sunt urmărite și numărate o singură dată.
4. **Validare**: pagina Review arată întâi detecțiile nesigure. Tastele: C = corect, W = greșit, 1-6 = clasa corectă, 0 = niciun defect, S = sari, Esc = ieșire.
5. **Ordine de lucru**: din defecte; tehnicianul apasă „Navigare” și deschide Google Maps spre panou.
6. **Sănătate și prognoză**: nota 0-100 pe fermă, recomandări și panourile care se degradează.
7. **Rapoarte**: PDF cu sănătate și prognoză, email lunar automat.

## Aplicația pe telefon
Instalează APK/IPA, la login completezi câmpul **Server** (ex. `https://axela.exemplu.ro`). Fără internet, schimbările de status și feedback-ul se pun în coadă și se trimit automat când revine conexiunea (apare un contor în bara de sus).
