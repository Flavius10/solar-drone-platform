# API reference

Generated from the controller mappings. Authentication: `Authorization: Bearer <JWT>` except `/api/auth/**`. Role rules are in `SecurityConfig`.


## AuditLogController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/audit-log` | getAll |

## AuthController

| Method | Path | Handler |
|---|---|---|
| POST | `/api/auth/login` | login |
| POST | `/api/auth/register-admin` | registerAdmin |
| GET | `/api/auth/users` | listUsers |
| PUT | `/api/auth/update-email` | updateEmail |
| POST | `/api/auth/forgot-password` | forgotPassword |
| POST | `/api/auth/reset-password-confirm` | resetPasswordConfirm |

## DatasetExportController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/inspections/feedback/dataset` | dataset |

## DemoController

| Method | Path | Handler |
|---|---|---|
| POST | `/api/demo/seed` | seed |

## DeviceController

| Method | Path | Handler |
|---|---|---|
| POST | `/api/devices` | register |
| DELETE | `/api/devices` | unregister |

## FarmController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/farms` | getAll |
| POST | `/api/farms` | create |
| PUT | `/api/farms/{id}/defaults` | updateDefaults |
| PUT | `/api/farms/{id}/notification-settings` | updateNotificationSettings |
| GET | `/api/farms/{id}/contractors` | getContractors |
| POST | `/api/farms/{id}/send-monthly-report` | sendMonthlyReport |
| GET | `/api/farms/{id}/row-alerts` | rowAlerts |
| GET | `/api/farms/{id}/maintenance-plan` | maintenancePlan |
| GET | `/api/farms/{id}/weather` | getWeather |
| PUT | `/api/farms/{id}/pricing-settings` | updatePricingSettings |
| POST | `/api/farms/{id}/test-whatsapp` | testWhatsapp |
| POST | `/api/farms/{id}/test-webhook` | testWebhook |
| PUT | `/api/farms/{id}/branding-settings` | updateBrandingSettings |
| POST | `/api/farms/{id}/branding-logo` | uploadLogo |
| DELETE | `/api/farms/{id}/branding-logo` | removeLogo |
| GET | `/api/farms/{id}/branding-logo` | getLogo |
| GET | `/api/farms/{id}/users` | getUsers |
| POST | `/api/farms/{id}/users` | assignUser |
| DELETE | `/api/farms/{id}/users/{username}` | unassignUser |

## FarmHealthController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/farms/{farmId}/health` | get |

## FlightPlanController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/farms/{farmId}/flight-plan` | plan |
| GET | `/api/farms/{farmId}/flight-plan/export` | export |

## ForecastController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/farms/{farmId}/forecast` | get |

## GeoJsonController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/farms/{farmId}/defects.geojson` | get |

## GeoreferenceController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/farms/{farmId}/georeference` | get |
| PUT | `/api/farms/{farmId}/georeference` | save |
| POST | `/api/farms/{farmId}/georeference/apply` | apply |

## InspectionController

| Method | Path | Handler |
|---|---|---|
| POST | `/api/inspections/upload` | uploadImage |
| GET | `/api/inspections/{id}/image` | getImage |
| GET | `/api/inspections/{id}` | getById |
| POST | `/api/inspections/upload-video` | uploadVideo |
| PUT | `/api/inspections/{id}/feedback` | feedback |
| GET | `/api/inspections/feedback/export` | exportFeedback |
| GET | `/api/inspections/video-batches` | getVideoBatches |
| GET | `/api/inspections/video-batches/{id}` | getVideoBatch |
| GET | `/api/inspections/video-batches/{id}/frames` | getVideoBatchFrames |
| GET | `/api/inspections/stats` | getStats |
| GET | `/api/inspections/history` | getHistory |

## NotificationController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/notifications` | getAll |
| GET | `/api/notifications/stream` | stream |
| GET | `/api/notifications/unread-count` | getUnreadCount |
| PUT | `/api/notifications/{id}/read` | markAsRead |
| DELETE | `/api/notifications/{id}` | delete |

## PanelController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/panels/grid` | getGrid |
| POST | `/api/panels` | createPanel |
| GET | `/api/panels/{id}` | getPanel |
| PATCH | `/api/panels/{id}/warranty` | updateWarranty |
| PATCH | `/api/panels/{id}` | updateSpecs |
| GET | `/api/panels/{id}/history` | getHistory |
| POST | `/api/panels/bulk-import` | bulkImport |

## PriorityController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/priorities` | getPriorities |

## QuoteController

| Method | Path | Handler |
|---|---|---|
| POST | `/api/quotes` | create |
| GET | `/api/quotes` | list |
| POST | `/api/quotes/{id}/offers` | addOffer |
| DELETE | `/api/quotes/offers/{offerId}` | deleteOffer |
| GET | `/api/public/quotes/{token}` | publicInfo |
| POST | `/api/public/quotes/{token}` | publicSubmit |

## ReportController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/reports/export/excel` | exportExcel |
| GET | `/api/reports/export/pdf` | exportPdf |

## ReviewController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/inspections/review/queue` | queue |
| GET | `/api/inspections/review/stats` | stats |

## SystemStatusController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/system/status` | status |

## TechnicianController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/technicians` | list |
| POST | `/api/technicians` | create |
| PUT | `/api/technicians/{id}` | update |
| DELETE | `/api/technicians/{id}` | delete |

## WorkOrderController

| Method | Path | Handler |
|---|---|---|
| GET | `/api/work-orders` | getAll |
| GET | `/api/work-orders/{id}` | getById |
| GET | `/api/work-orders/panel/{panelId}` | getByPanel |
| POST | `/api/work-orders` | create |
| POST | `/api/work-orders/{id}/photos` | addPhoto |
| GET | `/api/work-orders/{id}/photos/{index}` | getPhoto |
| PUT | `/api/work-orders/{id}/assign` | assign |
| PUT | `/api/work-orders/{id}/status` | updateStatus |
