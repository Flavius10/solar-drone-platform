# Architecture

```mermaid
flowchart LR
  subgraph Clients
    W[Angular web app]
    M[Capacitor Android/iOS app]
  end
  C[Caddy - HTTPS]
  B[Spring Boot backend]
  DB[(MySQL)]
  S[AI soiling service - FastAPI/YOLO :8081]
  D[AI defect service - FastAPI/YOLO or RF-DETR :8082]
  F[FFmpeg]
  P[Firebase Cloud Messaging]
  W --> C
  M --> C
  C -->|/api| B
  C -->|static| W
  B --> DB
  B --> S
  B --> D
  B --> F
  B --> P
```

## Inspection flow

```mermaid
sequenceDiagram
  participant U as Pilot
  participant B as Backend
  participant A as AI defect service
  U->>B: upload video (+ .SRT, crop, time range)
  B->>B: FFmpeg trim/crop
  B->>A: /track-video (YOLO + BoT-SORT)
  A-->>B: tracked defects (one per physical defect)
  B->>B: match GPS (SRT) to nearest georeferenced panel
  B->>B: create Inspection + Defect, push on critical
  U->>B: review queue (uncertain first) - confirm / wrong
  B->>B: feedback -> YOLO dataset export
```

## Backend modules (`com.solar.backend`)

- `controller` REST endpoints (see API.md), `service` business logic, `repository` Spring Data JPA, `model` entities, `dto`/`mapper` transport objects.
- `util` pure, dependency-free algorithms (unit tested): `GeoUtil`, `SrtGpsParser`, `YoloLabelUtil`, `HealthScoreCalculator`, `FlightPlanner`, `FlightPlanExporter`, `DegradationForecaster`, `UncertaintySampler`.
- Key services: `InspectionProcessingService` (video to defects), `ProductionLossService` (kWh and money), `FarmHealthService` (0-100 score), `ForecastService` (per-panel trend), `FlightPlanService`, `ReviewService` (active learning), `PushService` (FCM), `ReportService`/`MonthlyReportService` (PDF + email).
- Security: stateless JWT, roles ADMIN / OPERATOR / TECHNICIAN / MANAGER enforced in `SecurityConfig`.

## Frontend (`frontend/src/app`)

Standalone Angular components, Clarity UI, flat `.properties` translations (EN/RO), services per backend area, interceptors in order: auth, offline queue, offline cache, error. On phones the same code runs in Capacitor, with the API address set at login.

## AI engine (`ai-engine`)

`src/soiling` and `src/defect_detection` expose `/predict` and `/track-video`; `training/` has dataset merge, YOLO-to-COCO conversion, RF-DETR training and a model comparison script (precision/recall/AP at IoU 0.5).

## Key formulas

- Production: kWh/month = wattage/1000 x sun hours x 30 x 0.8 x loss fraction.
- Health score = 35% defects + 25% loss + 20% inspection coverage (30 days) + 20% follow-up by work orders. Grades A>=90, B>=80, C>=65, D>=50, else E.
- Forecast: least-squares line over each panel's severity history (min 3 points over 14+ days).
- Active learning: priority peaks at detection confidence 0.55.
