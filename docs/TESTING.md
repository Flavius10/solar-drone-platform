# Testing

| Area | Command | Notes |
|---|---|---|
| Backend (JUnit 5 + Mockito) | `cd backend && ./mvnw test` | utilities, services, controllers, security, mappers |
| Frontend (Vitest) | `cd frontend && npm test` | on Windows `set VITEST_MAX_WORKERS=1` if workers time out |
| Translations | `cd frontend && python check_i18n.py` | EN and RO must have identical keys |
| AI tools | `cd ai-engine/training && python -m unittest test_merge test_rfdetr_tools test_detector_tracking` | merge, COCO, metrics |

CI (`.github/workflows/ci.yml`) runs all of the above on every push.

Not covered by automated tests: real YOLO/RF-DETR inference quality (measure with `training/compare_models.py` on a held-out set), push delivery (needs a Firebase project), and the native apps (build with `npm run mobile:android` / `mobile:ios`).
