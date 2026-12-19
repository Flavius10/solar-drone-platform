package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.repository.InspectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DatasetExportServiceTest {

    @TempDir
    Path tmp;

    private InspectionRepository repo;
    private FarmAccessService access;
    private DatasetExportService service;
    private Panel panel;

    @BeforeEach
    void setUp() {
        repo = mock(InspectionRepository.class);
        access = mock(FarmAccessService.class);
        service = new DatasetExportService(repo, access, mock(AuditLogService.class));
        Farm f = new Farm();
        f.setId(1L);
        panel = new Panel();
        panel.setFarm(f);
        when(access.hasAccess(1L)).thenReturn(true);
    }

    private File image(String name) throws Exception {
        File f = tmp.resolve(name).toFile();
        ImageIO.write(new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB), "jpg", f);
        return f;
    }

    private Inspection insp(long id, File img, String boxes, String type, String status, String corrected) {
        Inspection i = new Inspection();
        i.setId(id);
        i.setPanel(panel);
        i.setFilePath(img.getPath());
        i.setDetectionBoxes(boxes);
        i.setDefectType(type);
        i.setFeedbackStatus(status);
        i.setCorrectedDefectType(corrected);
        return i;
    }

    private Map<String, String> unzip(byte[] data) throws Exception {
        Map<String, String> out = new HashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                out.put(e.getName(), new String(z.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return out;
    }

    @Test
    void exportsReviewedImagesWithLabelsAndSkipsUnusable() throws Exception {
        File img = image("a.jpg");
        when(repo.findAll()).thenReturn(List.of(
                insp(1, img, "100,100,300,200,0.9", "HOTSPOT", "CORRECT", null),   // train, labelled
                insp(10, img, "0,0,200,200,0.5", "CRACK", "CORRECT", null),        // val split (id % 10 == 0)
                insp(2, img, "0,0,200,200,0.5", "HOTSPOT", "WRONG", "NONE"),       // negative
                insp(3, img, null, "HOTSPOT", "CORRECT", null),                    // no boxes -> skipped
                insp(4, img, "0,0,10,10,1", "HOTSPOT", null, null)));              // no feedback -> ignored

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int exported = service.writeZip(out);
        Map<String, String> files = unzip(out.toByteArray());

        assertEquals(3, exported);
        assertEquals("1 0.500000 0.375000 0.500000 0.250000", files.get("labels/train/insp_1.txt"));
        assertTrue(files.containsKey("labels/val/insp_10.txt"));
        assertTrue(files.containsKey("images/train/insp_1.jpg"));
        assertEquals("", files.get("labels/train/insp_2.txt"));
        assertFalse(files.containsKey("labels/train/insp_3.txt"));
        assertTrue(files.get("data.yaml").contains("0: CRACK"));
        assertTrue(files.get("data.yaml").contains("5: BIRD_DROPPINGS"));
    }

    @Test
    void skipsFarmsTheUserCannotAccess() throws Exception {
        File img = image("b.jpg");
        Farm other = new Farm();
        other.setId(2L);
        Panel p2 = new Panel();
        p2.setFarm(other);
        Inspection i = insp(5, img, "0,0,100,100,0.9", "CRACK", "CORRECT", null);
        i.setPanel(p2);
        when(access.hasAccess(2L)).thenReturn(false);
        when(repo.findAll()).thenReturn(List.of(i));

        assertEquals(0, service.writeZip(new ByteArrayOutputStream()));
    }

    @Test
    void missingImageFileIsSkipped() throws Exception {
        when(repo.findAll()).thenReturn(List.of(
                insp(6, new File(tmp.toFile(), "gone.jpg"), "0,0,100,100,0.9", "CRACK", "CORRECT", null)));
        assertEquals(0, service.writeZip(new ByteArrayOutputStream()));
    }
}
