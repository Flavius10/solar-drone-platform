package com.solar.backend.service;

import com.solar.backend.model.Inspection;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.util.YoloLabelUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Exports inspections that a human reviewed as a YOLO dataset, so the models can be retrained on corrected data.
 */
@Service
public class DatasetExportService {

    // Same order as ai-engine/training/classes.yaml (profile "defect")
    public static final List<String> DEFECT_CLASSES = List.of(
            "CRACK", "HOTSPOT", "DIODE_FAILURE", "PID_EFFECT", "OBSTRUCTION", "BIRD_DROPPINGS");

    private final InspectionRepository inspectionRepository;
    private final FarmAccessService farmAccessService;
    private final AuditLogService auditLogService;

    public DatasetExportService(InspectionRepository inspectionRepository, FarmAccessService farmAccessService,
                                AuditLogService auditLogService) {
        this.inspectionRepository = inspectionRepository;
        this.farmAccessService = farmAccessService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public int writeZip(OutputStream out) throws IOException {
        int exported = 0, negatives = 0, skipped = 0;
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Inspection i : inspectionRepository.findAll()) {
                if (i.getFeedbackStatus() == null || i.getFilePath() == null) continue;
                Long farmId = i.getPanel() != null && i.getPanel().getFarm() != null ? i.getPanel().getFarm().getId() : null;
                if (farmId == null || !farmAccessService.hasAccess(farmId)) continue;

                File img = new File(i.getFilePath());
                int[] size = img.isFile() ? imageSize(img) : null;
                if (size == null) { skipped++; continue; }

                List<String> lines = YoloLabelUtil.labelLines(i.getDetectionBoxes(), size[0], size[1],
                        i.getDefectType(), i.getFeedbackStatus(), i.getCorrectedDefectType(), DEFECT_CLASSES);
                if (lines == null) { skipped++; continue; }

                String split = (i.getId() % 10 == 0) ? "val" : "train";
                String ext = img.getName().contains(".") ? img.getName().substring(img.getName().lastIndexOf('.')) : ".jpg";
                String base = "insp_" + i.getId();

                zip.putNextEntry(new ZipEntry("images/" + split + "/" + base + ext));
                java.nio.file.Files.copy(img.toPath(), zip);
                zip.closeEntry();

                zip.putNextEntry(new ZipEntry("labels/" + split + "/" + base + ".txt"));
                zip.write(String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();

                exported++;
                if (lines.isEmpty()) negatives++;
            }

            StringBuilder yaml = new StringBuilder("path: .\ntrain: images/train\nval: images/val\nnames:\n");
            for (int k = 0; k < DEFECT_CLASSES.size(); k++) {
                yaml.append("  ").append(k).append(": ").append(DEFECT_CLASSES.get(k)).append('\n');
            }
            zip.putNextEntry(new ZipEntry("data.yaml"));
            zip.write(yaml.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();

            zip.putNextEntry(new ZipEntry("README.txt"));
            zip.write(("Exported from Axela. Images: " + exported + " (negatives: " + negatives + "), skipped: " + skipped
                    + ".\nPut this folder in ai-engine/datasets/own/ and run the merge step (see ai-engine/training/README_TRAINING.md).\n")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        auditLogService.logCurrentUser("EXPORT_DATASET", exported + " imagini exportate, " + skipped + " sarite");
        return exported;
    }

    private int[] imageSize(File f) {
        try (ImageInputStream in = ImageIO.createImageInputStream(f)) {
            if (in == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            ImageReader r = readers.next();
            try {
                r.setInput(in);
                return new int[]{r.getWidth(0), r.getHeight(0)};
            } finally {
                r.dispose();
            }
        } catch (IOException e) {
            return null;
        }
    }
}
