$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$venv = Join-Path $root "ai-engine\venv\Scripts\Activate.ps1"

Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\backend'; .\mvnw spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "& '$venv'; cd '$root\ai-engine\src\soiling'; uvicorn serve:app --port 8081"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "& '$venv'; cd '$root\ai-engine\src\defect_detection'; uvicorn serve:app --port 8082"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\frontend'; npx ng serve"

Write-Host "Pornite: backend (8080), AI murdarie (8081), AI defecte (8082), frontend (4200)."
Write-Host "Verifica totul in aplicatie: Admin > Stare sistem."
