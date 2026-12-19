package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.dto.InspectionDTO;
import com.solar.backend.repository.InspectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReviewServiceTest {

    private InspectionRepository repo;
    private FarmAccessService access;
    private ReviewService service;
    private final List<Inspection> all = new ArrayList<>();
    private Panel panel;

    @BeforeEach
    void setUp() {
        repo = mock(InspectionRepository.class);
        access = mock(FarmAccessService.class);
        service = new ReviewService(repo, access);
        Farm farm = new Farm();
        farm.setId(1L);
        panel = new Panel();
        panel.setId(5L);
        panel.setFarm(farm);
        when(access.hasAccess(1L)).thenReturn(true);
        when(repo.findByPanel_FarmId(1L)).thenReturn(all);
        when(repo.findAll()).thenReturn(all);
    }

    private Inspection add(long id, double confidence, String type, String feedback) {
        Inspection i = new Inspection();
        i.setId(id);
        i.setPanel(panel);
        i.setStatus("DEFECT");
        i.setDefectType(type);
        i.setConfidenceScore(confidence);
        i.setFilePath("/tmp/x" + id + ".jpg");
        i.setDetectionBoxes("0,0,10,10," + confidence);
        i.setProcessingStatus("COMPLETE");
        i.setFeedbackStatus(feedback);
        all.add(i);
        return i;
    }

    @Test
    void uncertainModeShowsTheLeastSureDetectionsFirst() {
        add(1, 0.97, "CRACK", null);
        add(2, 0.56, "HOTSPOT", null);
        add(3, 0.80, "CRACK", null);

        List<InspectionDTO> q = service.queue(1L, "UNCERTAIN", 10);

        assertEquals(List.of(2L, 3L, 1L), q.stream().map(InspectionDTO::getId).toList());
    }

    @Test
    void newestModeSortsByIdDescending() {
        add(1, 0.97, "CRACK", null);
        add(7, 0.56, "HOTSPOT", null);
        assertEquals(7L, service.queue(1L, "newest", 10).get(0).getId());
    }

    @Test
    void reviewedUnfinishedAndBoxlessInspectionsAreNotQueued() {
        add(1, 0.6, "CRACK", "CORRECT");
        Inspection processing = add(2, 0.6, "CRACK", null);
        processing.setProcessingStatus("PROCESSING");
        Inspection noBoxes = add(3, 0.6, "CRACK", null);
        noBoxes.setDetectionBoxes(null);
        Inspection ok = add(4, 0.6, "NONE", null);
        ok.setStatus("OK");
        add(5, 0.6, "CRACK", null);

        assertEquals(List.of(5L), service.queue(1L, "UNCERTAIN", 10).stream().map(InspectionDTO::getId).toList());
    }

    @Test
    void limitIsRespectedAndCapped() {
        for (long i = 1; i <= 150; i++) add(i, 0.5, "CRACK", null);
        assertEquals(5, service.queue(1L, "UNCERTAIN", 5).size());
        assertEquals(ReviewService.MAX_LIMIT, service.queue(1L, "UNCERTAIN", 9999).size());
        assertEquals(1, service.queue(1L, "UNCERTAIN", -3).size());
    }

    @Test
    void inaccessibleFarmsAreHidden() {
        Farm other = new Farm();
        other.setId(2L);
        Panel p2 = new Panel();
        p2.setFarm(other);
        Inspection hidden = add(1, 0.55, "CRACK", null);
        hidden.setPanel(p2);
        when(access.hasAccess(2L)).thenReturn(false);
        assertTrue(service.queue(null, "UNCERTAIN", 10).isEmpty());
    }

    @Test
    void statsCountPendingAndEstimatePrecisionPerType() {
        add(1, 0.9, "CRACK", "CORRECT");
        add(2, 0.8, "CRACK", "CORRECT");
        add(3, 0.7, "CRACK", "WRONG");
        add(4, 0.7, "HOTSPOT", "WRONG");
        add(5, 0.6, "HOTSPOT", null);
        add(6, 0.6, "HOTSPOT", null);

        ReviewService.Stats s = service.stats(1L);

        assertEquals(2, s.pending());
        assertEquals(4, s.reviewed());
        assertEquals(2, s.correct());
        assertEquals(50.0, s.precisionPercent());
        ReviewService.TypeStat crack = s.byType().get(0);       // most reviewed first
        assertEquals("CRACK", crack.defectType());
        assertEquals(66.7, crack.precisionPercent(), 0.01);
        assertEquals(0.0, s.byType().get(1).precisionPercent(), 0.01);
    }

    @Test
    void statsWithoutAnyReviewHaveNoPrecision() {
        add(1, 0.6, "CRACK", null);
        ReviewService.Stats s = service.stats(1L);
        assertNull(s.precisionPercent());
        assertEquals(1, s.pending());
    }
}
