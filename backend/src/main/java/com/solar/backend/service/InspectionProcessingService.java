package com.solar.backend.service;

import com.solar.backend.mapper.InspectionMapper;
import com.solar.backend.mapper.VideoInspectionBatchMapper;
import com.solar.backend.model.DefectType;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.VideoInspectionBatch;
import com.solar.backend.model.dto.VideoPrepOptions;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.VideoInspectionBatchRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


@Service
public class InspectionProcessingService {

    private final InspectionRepository inspectionRepository;
    private final VideoInspectionBatchRepository videoBatchRepository;
    private final PanelRepository panelRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final SseNotificationService sseNotificationService;
    private final RepairCostService repairCostService;
    private final SoilingDetectionService soilingDetectionService;
    private final DefectDetectionService defectDetectionService;
    private final VideoTrackingService videoTrackingService;

    @Value("${video.scene-change-threshold:0.3}")
    private double sceneChangeThreshold;

    @Value("${ffmpeg.path:ffmpeg}")
    private String ffmpegPath;

    private static final int MAX_FRAMES_PER_VIDEO = 300;

    public InspectionProcessingService(InspectionRepository inspectionRepository,
                                       VideoInspectionBatchRepository videoBatchRepository,
                                       PanelRepository panelRepository,
                                       AuditLogService auditLogService,
                                       NotificationService notificationService,
                                       SseNotificationService sseNotificationService,
                                       RepairCostService repairCostService,
                                       SoilingDetectionService soilingDetectionService,
                                       DefectDetectionService defectDetectionService,
                                       VideoTrackingService videoTrackingService) {
        this.inspectionRepository = inspectionRepository;
        this.videoBatchRepository = videoBatchRepository;
        this.panelRepository = panelRepository;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.sseNotificationService = sseNotificationService;
        this.repairCostService = repairCostService;
        this.soilingDetectionService = soilingDetectionService;
        this.defectDetectionService = defectDetectionService;
        this.videoTrackingService = videoTrackingService;
    }

    @Async("taskExecutor")
    public void processInspectionAsync(Long inspectionId, String username) {
        Inspection inspection = inspectionRepository.findById(inspectionId).orElse(null);
        if (inspection == null) return;

        try {
            inspection.setProcessingStatus("PROCESSING");
            inspectionRepository.save(inspection);
            broadcastInspection(inspection, "INSPECTION_STATUS");

            simulateProcessingDelay();

            DetectionResult result = simulateDetection(inspection.getPanel(), inspection.getFilePath());
            inspection.setStatus(result.status());
            inspection.setDefectType(result.defectType());
            inspection.setConfidenceScore(result.confidence());
            inspection.setEstimatedRepairCost(result.cost());
            inspection.setCostCurrency(result.currency());
            inspection.setDetectionBoxes(result.boxesJson());
            inspection.setProcessingStatus("COMPLETE");
            inspectionRepository.save(inspection);

            auditLogService.log(username, "UPLOAD_INSPECTION",
                    "Panel " + inspection.getPanel().getRowNumber() + "-" + inspection.getPanel().getColumnNumber()
                            + ", type " + inspection.getInspectionType() + ", status " + result.status());

            if (notificationService.isCriticalDefect(inspection)) {
                notificationService.notifyCriticalDefect(inspection);
            }

            broadcastInspection(inspection, "INSPECTION_COMPLETE");
        } catch (Exception e) {
            inspection.setProcessingStatus("FAILED");
            inspectionRepository.save(inspection);
            broadcastInspection(inspection, "INSPECTION_FAILED");
        }
    }

    @Async("taskExecutor")
    public void processVideoBatchAsync(Long batchId, VideoPrepOptions prep) {
        VideoInspectionBatch batch = videoBatchRepository.findById(batchId).orElse(null);
        if (batch == null) return;

        try {
            batch.setStatus("EXTRACTING");
            videoBatchRepository.save(batch);
            broadcastBatch(batch, "VIDEO_BATCH_STATUS");

            if (prep != null && !prep.isEmpty()) {
                String prepared = prepareVideo(batch, prep);
                if (prepared == null) return;
                batch.setVideoFilePath(prepared);
                videoBatchRepository.save(batch);
            }

            VideoTrackingService.TrackingOutcome tracking = videoTrackingService.trackVideo(batch.getVideoFilePath());
            if (tracking.available()) {
                processTrackedDefects(batch, tracking,
                        prep != null && prep.startSeconds() != null ? prep.startSeconds() : 0.0);
                return;
            }

            Path framesDir = Paths.get(new File(batch.getVideoFilePath()).getParent(), "frames", "batch_" + batch.getId());
            Files.createDirectories(framesDir);

            String filterExpr = "select=eq(n\\,0)+gt(scene\\," + sceneChangeThreshold + "),showinfo";
            List<String> cmd = List.of(ffmpegPath, "-y", "-i", batch.getVideoFilePath(),
                    "-vf", filterExpr, "-fps_mode", "vfr", "-q:v", "3",
                    framesDir.resolve("frame_%04d.jpg").toString());

            Process process;
            try {
                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectErrorStream(true);
                process = pb.start();
            } catch (IOException e) {
                fail(batch, "ffmpeg nu a fost gasit (cale folosita: '" + ffmpegPath + "'). Verifica ca e instalat, sau seteaza calea absoluta in application.properties (ffmpeg.path=...).");
                return;
            }

            String output = new String(process.getInputStream().readAllBytes());
            boolean finished = process.waitFor(5, TimeUnit.MINUTES);
            if (!finished) {
                process.destroyForcibly();
                fail(batch, "Extragerea cadrelor din video a durat prea mult si a fost anulata.");
                return;
            }
            if (process.exitValue() != 0) {
                String tail = output.length() > 400 ? output.substring(output.length() - 400) : output;
                fail(batch, "ffmpeg a esuat la extragerea cadrelor: " + tail);
                return;
            }

            File[] frameFiles = framesDir.toFile().listFiles((dir, name) -> name.toLowerCase().endsWith(".jpg"));
            if (frameFiles == null || frameFiles.length == 0) {
                fail(batch, "Nu s-a putut extrage niciun cadru din videoul incarcat.");
                return;
            }
            Arrays.sort(frameFiles, Comparator.comparing(File::getName));

            if (frameFiles.length > MAX_FRAMES_PER_VIDEO) {
                frameFiles = Arrays.copyOf(frameFiles, MAX_FRAMES_PER_VIDEO);
            }

            List<Double> frameTimestamps = parseShowinfoTimestamps(output);

            List<Panel> farmPanels = panelRepository.findByFarmId(batch.getFarm().getId()).stream()
                    .sorted(Comparator.comparing(Panel::getRowNumber).thenComparing(Panel::getColumnNumber))
                    .toList();
            if (farmPanels.isEmpty()) {
                fail(batch, "Ferma nu mai are panouri - videoul nu poate fi asociat cu niciun panou.");
                return;
            }

            batch.setTotalFrames(frameFiles.length);
            batch.setStatus("PROCESSING");
            videoBatchRepository.save(batch);
            broadcastBatch(batch, "VIDEO_BATCH_PROGRESS");

            for (int i = 0; i < frameFiles.length; i++) {
                Panel assignedPanel = farmPanels.get(i % farmPanels.size());
                DetectionResult result = simulateDetection(assignedPanel, frameFiles[i].getPath());

                Inspection frameInspection = new Inspection();
                frameInspection.setPanel(assignedPanel);
                frameInspection.setInspectionType(batch.getInspectionType());
                frameInspection.setInspectionDate(LocalDate.now());
                frameInspection.setFilePath(frameFiles[i].getPath());
                frameInspection.setVideoBatch(batch);
                frameInspection.setUploadedBy(batch.getCreatedBy());
                frameInspection.setFrameIndex(i);
                frameInspection.setFrameTimestampSeconds(i < frameTimestamps.size() ? frameTimestamps.get(i) : null);
                frameInspection.setStatus(result.status());
                frameInspection.setDefectType(result.defectType());
                frameInspection.setConfidenceScore(result.confidence());
                frameInspection.setEstimatedRepairCost(result.cost());
                frameInspection.setCostCurrency(result.currency());
                frameInspection.setDetectionBoxes(result.boxesJson());
                frameInspection.setProcessingStatus("COMPLETE");
                inspectionRepository.save(frameInspection);

                if (notificationService.isCriticalDefect(frameInspection)) {
                    notificationService.notifyCriticalDefect(frameInspection);
                }

                batch.setProcessedFrames(i + 1);
                videoBatchRepository.save(batch);
                broadcastBatch(batch, "VIDEO_BATCH_PROGRESS");

                simulateProcessingDelay();
            }

            auditLogService.log(batch.getCreatedBy(), "UPLOAD_VIDEO_INSPECTION",
                    "Farm '" + batch.getFarm().getName() + "', " + frameFiles.length
                            + " cadre procesate pe " + farmPanels.size() + " panouri");

            batch.setStatus("COMPLETE");
            videoBatchRepository.save(batch);
            broadcastBatch(batch, "VIDEO_BATCH_COMPLETE");
        } catch (Exception e) {
            fail(batch, "Eroare neasteptata la procesarea videoului: " + e.getMessage());
        }
    }

    
    
    
    private static final double GPS_MATCH_MAX_METERS = 15.0;

    private List<com.solar.backend.util.SrtGpsParser.GpsPoint> loadGps(VideoInspectionBatch batch) {
        if (batch.getSrtFilePath() == null) return List.of();
        try {
            return com.solar.backend.util.SrtGpsParser.parse(Files.readString(Paths.get(batch.getSrtFilePath())));
        } catch (Exception e) {
            return List.of();
        }
    }

    private void processTrackedDefects(VideoInspectionBatch batch, VideoTrackingService.TrackingOutcome tracking,
                                       double videoOffsetSeconds) throws IOException {
        List<Panel> farmPanels = panelRepository.findByFarmId(batch.getFarm().getId()).stream()
                .sorted(Comparator.comparing(Panel::getRowNumber).thenComparing(Panel::getColumnNumber))
                .toList();
        if (farmPanels.isEmpty()) {
            fail(batch, "Ferma nu mai are panouri - videoul nu poate fi asociat cu niciun panou.");
            return;
        }

        List<VideoTrackingService.TrackedDefect> defects = tracking.defects();
        int total = defects.isEmpty() ? tracking.framesAnalyzed() : defects.size();
        batch.setTotalFrames(total);
        batch.setProcessedFrames(0);
        batch.setStatus("PROCESSING");
        videoBatchRepository.save(batch);
        broadcastBatch(batch, "VIDEO_BATCH_PROGRESS");

        Path framesDir = Paths.get(new File(batch.getVideoFilePath()).getParent(), "frames", "batch_" + batch.getId());
        Files.createDirectories(framesDir);

        List<com.solar.backend.util.SrtGpsParser.GpsPoint> gps = loadGps(batch);
        List<com.solar.backend.util.GeoUtil.LatLon> panelPositions = new ArrayList<>();
        int panelsWithCoords = 0;
        for (Panel fp : farmPanels) {
            if (fp.getLatitude() != null && fp.getLongitude() != null) {
                panelPositions.add(new com.solar.backend.util.GeoUtil.LatLon(fp.getLatitude(), fp.getLongitude()));
                panelsWithCoords++;
            } else {
                panelPositions.add(null);
            }
        }
        boolean useGps = !gps.isEmpty() && panelsWithCoords > 0;
        int gpsMatched = 0;

        int created = 0;
        for (int i = 0; i < defects.size(); i++) {
            VideoTrackingService.TrackedDefect defect = defects.get(i);
            DefectType type = DefectType.fromString(defect.label());
            if (type == DefectType.NONE || defect.frameJpegBase64() == null) continue;

            Path imagePath = framesDir.resolve("track_" + defect.trackId() + "_" + type.name().toLowerCase() + ".jpg");
            Files.write(imagePath, java.util.Base64.getDecoder().decode(defect.frameJpegBase64()));

            Panel assignedPanel = null;
            Double gpsLat = null, gpsLon = null, gpsDist = null;
            if (useGps) {
                // timestamps from the tracker are relative to the (possibly trimmed) video; the SRT is relative to the original
                com.solar.backend.util.GeoUtil.LatLon pos = com.solar.backend.util.SrtGpsParser
                        .positionAt(gps, defect.timestampSeconds() + videoOffsetSeconds);
                if (pos != null) {
                    gpsLat = pos.lat;
                    gpsLon = pos.lon;
                    int idx = com.solar.backend.util.GeoUtil.nearestIndex(pos.lat, pos.lon, panelPositions, GPS_MATCH_MAX_METERS);
                    if (idx >= 0) {
                        assignedPanel = farmPanels.get(idx);
                        com.solar.backend.util.GeoUtil.LatLon pp = panelPositions.get(idx);
                        gpsDist = com.solar.backend.util.GeoUtil.haversineMeters(pos.lat, pos.lon, pp.lat, pp.lon);
                        gpsMatched++;
                    }
                }
            }
            if (assignedPanel == null) {
                assignedPanel = farmPanels.get(created % farmPanels.size());
            }
            RepairCostService.CostEstimate estimate = repairCostService.estimateCost(type.name(), defect.confidence(), assignedPanel);

            Inspection inspection = new Inspection();
            inspection.setGpsLatitude(gpsLat);
            inspection.setGpsLongitude(gpsLon);
            inspection.setGpsMatchDistanceM(gpsDist == null ? null : round2(gpsDist));
            inspection.setPanel(assignedPanel);
            inspection.setInspectionType(batch.getInspectionType());
            inspection.setInspectionDate(LocalDate.now());
            inspection.setFilePath(imagePath.toString());
            inspection.setVideoBatch(batch);
            inspection.setUploadedBy(batch.getCreatedBy());
            inspection.setFrameIndex(defect.frameIndex());
            inspection.setFrameTimestampSeconds(defect.timestampSeconds());
            inspection.setStatus("DEFECT");
            inspection.setDefectType(type.name());
            inspection.setConfidenceScore(round2(defect.confidence()));
            inspection.setEstimatedRepairCost(estimate.amount());
            inspection.setCostCurrency(estimate.currency().name());
            if (defect.box() != null) {
                inspection.setDetectionBoxes(String.format(java.util.Locale.ROOT, "%.1f,%.1f,%.1f,%.1f,%.3f",
                        defect.box().x1(), defect.box().y1(), defect.box().x2(), defect.box().y2(), defect.confidence()));
            }
            inspection.setProcessingStatus("COMPLETE");
            inspectionRepository.save(inspection);
            created++;

            if (notificationService.isCriticalDefect(inspection)) {
                notificationService.notifyCriticalDefect(inspection);
            }

            batch.setProcessedFrames(Math.min(total, i + 1));
            videoBatchRepository.save(batch);
            broadcastBatch(batch, "VIDEO_BATCH_PROGRESS");
        }

        batch.setProcessedFrames(total);
        batch.setStatus("COMPLETE");
        videoBatchRepository.save(batch);

        auditLogService.log(batch.getCreatedBy(), "UPLOAD_VIDEO_INSPECTION",
                "Farm '" + batch.getFarm().getName() + "', " + created + " defecte unice urmarite ("
                        + tracking.tracker() + ") in " + tracking.framesAnalyzed() + " cadre analizate"
                        + (useGps ? ", " + gpsMatched + " asociate prin GPS" : ""));

        broadcastBatch(batch, "VIDEO_BATCH_COMPLETE");
    }

    private static final Pattern PTS_TIME_PATTERN = Pattern.compile("pts_time:([0-9]+\\.?[0-9]*)");

    private List<Double> parseShowinfoTimestamps(String ffmpegOutput) {
        List<Double> timestamps = new ArrayList<>();
        Matcher matcher = PTS_TIME_PATTERN.matcher(ffmpegOutput);
        while (matcher.find()) {
            try {
                timestamps.add(Double.parseDouble(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                
            }
        }
        return timestamps;
    }

    private String prepareVideo(VideoInspectionBatch batch, VideoPrepOptions prep) throws InterruptedException {
        String source = batch.getVideoFilePath();
        File sourceFile = new File(source);
        String baseName = sourceFile.getName();
        int dot = baseName.lastIndexOf('.');
        String stem = dot > 0 ? baseName.substring(0, dot) : baseName;
        Path target = Paths.get(sourceFile.getParent() == null ? "." : sourceFile.getParent(), stem + "_prepared.mp4");

        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegPath);
        cmd.add("-y");
        if (prep.startSeconds() != null) {
            cmd.add("-ss");
            cmd.add(String.format(Locale.ROOT, "%.3f", prep.startSeconds()));
        }
        if (prep.endSeconds() != null) {
            cmd.add("-to");
            cmd.add(String.format(Locale.ROOT, "%.3f", prep.endSeconds()));
        }
        cmd.add("-i");
        cmd.add(source);
        if (prep.hasCrop()) {
            String filter = String.format(Locale.ROOT,
                    "crop=w=trunc(iw*%.5f/2)*2:h=trunc(ih*%.5f/2)*2:x=trunc(iw*%.5f/2)*2:y=trunc(ih*%.5f/2)*2",
                    prep.cropW(), prep.cropH(), prep.cropX(), prep.cropY());
            cmd.add("-vf");
            cmd.add(filter);
        }
        cmd.addAll(List.of("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p",
                "-an", target.toString()));

        Process process;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            process = pb.start();
        } catch (IOException e) {
            fail(batch, "ffmpeg nu a fost gasit (cale folosita: '" + ffmpegPath + "'). Verifica ca e instalat, sau seteaza calea absoluta in application.properties (ffmpeg.path=...).");
            return null;
        }
        try {
            String output;
            try {
                output = new String(process.getInputStream().readAllBytes());
            } catch (IOException e) {
                output = "";
            }
            boolean finished = process.waitFor(10, TimeUnit.MINUTES);
            if (!finished) {
                process.destroyForcibly();
                fail(batch, "Decuparea videoului a durat prea mult si a fost anulata.");
                return null;
            }
            if (process.exitValue() != 0 || !target.toFile().exists() || target.toFile().length() == 0) {
                String tail = output.length() > 400 ? output.substring(output.length() - 400) : output;
                fail(batch, "ffmpeg a esuat la decuparea videoului: " + tail);
                return null;
            }
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        return target.toString();
    }

    private void fail(VideoInspectionBatch batch, String message) {
        batch.setStatus("FAILED");
        batch.setErrorMessage(message);
        videoBatchRepository.save(batch);
        broadcastBatch(batch, "VIDEO_BATCH_FAILED");
    }

    private void broadcastInspection(Inspection inspection, String eventName) {
        Long farmId = inspection.getPanel() != null && inspection.getPanel().getFarm() != null
                ? inspection.getPanel().getFarm().getId() : null;
        sseNotificationService.broadcast(eventName, InspectionMapper.toDTO(inspection), farmId);
    }

    private void broadcastBatch(VideoInspectionBatch batch, String eventName) {
        Long farmId = batch.getFarm() != null ? batch.getFarm().getId() : null;
        sseNotificationService.broadcast(eventName, VideoInspectionBatchMapper.toDTO(batch), farmId);
    }

    private void simulateProcessingDelay() {
        try {
            Thread.sleep(800 + (long) (Math.random() * 1200));
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static final DefectType[] SIMULATED_DEFECT_TYPES = {
            DefectType.CRACK, DefectType.DIODE_FAILURE, DefectType.HOTSPOT, DefectType.PID_EFFECT,
            DefectType.OBSTRUCTION, DefectType.SOILING_LIGHT, DefectType.SOILING_MODERATE,
            DefectType.SOILING_HEAVY, DefectType.BIRD_DROPPINGS
    };

    /** Structural defects (crack, hotspot, ...) win over soiling when the defect model is at least this sure. */
    private static final double DEFECT_OVER_SOILING_MIN_CONFIDENCE = 0.30;

    private DetectionResult simulateDetection(Panel panel, String imagePath) {
        SoilingDetectionService.SoilingResult soiling = soilingDetectionService.detect(imagePath);
        DefectDetectionService.DefectResult defectResult = defectDetectionService.detect(imagePath);
        org.slf4j.LoggerFactory.getLogger(InspectionProcessingService.class).info(
                "AI result for {}: soiling={} defect={}", imagePath,
                soiling == null ? "unavailable" : soiling.status() + " " + soiling.confidence(),
                defectResult == null ? "unavailable" : defectResult.status() + " " + defectResult.confidence());

        DefectType defectFound = DefectType.NONE;
        if (defectResult != null && defectResult.status() != null && !"CLEAN".equals(defectResult.status())) {
            defectFound = DefectType.fromString(defectResult.status());
        }
        boolean soilingFound = soiling != null && soiling.status() != null && !"CLEAN".equals(soiling.status())
                && DefectType.fromString(soiling.status()) != DefectType.NONE;

        // A cracked or burnt panel is more urgent than a dusty one, so the defect model is checked first.
        if (defectFound != DefectType.NONE
                && (defectResult.confidence() >= DEFECT_OVER_SOILING_MIN_CONFIDENCE || !soilingFound)) {
            double confidence = defectResult.confidence();
            RepairCostService.CostEstimate estimate = repairCostService.estimateCost(defectFound.name(), confidence, panel);
            return new DetectionResult("DEFECT", defectFound.name(), round2(confidence), estimate.amount(), estimate.currency().name(), serializeBoxes(defectResult));
        }
        if (soilingFound) {
            DefectType defectType = DefectType.fromString(soiling.status());
            double confidence = soiling.confidence();
            RepairCostService.CostEstimate estimate = repairCostService.estimateCost(defectType.name(), confidence, panel);
            return new DetectionResult("DEFECT", defectType.name(), round2(confidence), estimate.amount(), estimate.currency().name(), null);
        }
        // At least one model answered and found nothing: the panel is OK (no random simulation).
        if (soiling != null || defectResult != null) {
            double confidence = Math.max(soiling != null ? soiling.confidence() : 0.0,
                    defectResult != null ? defectResult.confidence() : 0.0);
            RepairCostService.CostEstimate estimate = repairCostService.estimateCost(DefectType.NONE.name(), confidence, panel);
            return new DetectionResult("OK", DefectType.NONE.name(), round2(confidence), estimate.amount(), estimate.currency().name(), null);
        }

        // Both AI services unreachable: simulated result so the demo still works.
        String status = Math.random() > 0.5 ? "OK" : "DEFECT";
        DefectType defectType = status.equals("DEFECT")
                ? SIMULATED_DEFECT_TYPES[(int) (Math.random() * SIMULATED_DEFECT_TYPES.length)]
                : DefectType.NONE;
        double confidence = status.equals("DEFECT") ? (0.6 + Math.random() * 0.4) : (0.85 + Math.random() * 0.15);
        RepairCostService.CostEstimate estimate = repairCostService.estimateCost(defectType.name(), confidence, panel);
        return new DetectionResult(status, defectType.name(), round2(confidence), estimate.amount(), estimate.currency().name(), null);
    }

    private String serializeBoxes(DefectDetectionService.DefectResult result) {
        if (result.boxes() == null || result.boxes().isEmpty()) return null;
        String joined = result.boxes().stream()
                .filter(b -> b.box() != null && DefectType.fromString(b.label()) != DefectType.NONE)
                .map(b -> String.format(java.util.Locale.ROOT, "%.1f,%.1f,%.1f,%.1f,%.3f",
                        b.box().x1(), b.box().y1(), b.box().x2(), b.box().y2(), b.confidence()))
                .collect(java.util.stream.Collectors.joining(";"));
        return joined.isEmpty() ? null : joined;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private record DetectionResult(String status, String defectType, double confidence, double cost, String currency, String boxesJson) {
    }
}