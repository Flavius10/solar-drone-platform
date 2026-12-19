package com.solar.backend.service;

import com.solar.backend.mapper.InspectionMapper;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.dto.InspectionDTO;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.util.UncertaintySampler;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Review queue (active learning): the detections a human should check first, and how the model is doing
 * according to the checks done so far.
 */
@Service
public class ReviewService {

    public static final int MAX_LIMIT = 100;

    public record TypeStat(String defectType, int correct, int wrong, Double precisionPercent) {
    }

    public record Stats(int pending, int reviewed, int correct, int wrong, Double precisionPercent,
                        List<TypeStat> byType) {
    }

    private final InspectionRepository inspectionRepository;
    private final FarmAccessService farmAccessService;

    public ReviewService(InspectionRepository inspectionRepository, FarmAccessService farmAccessService) {
        this.inspectionRepository = inspectionRepository;
        this.farmAccessService = farmAccessService;
    }

    private List<Inspection> candidates(Long farmId) {
        if (farmId != null) farmAccessService.requireAccess(farmId);
        List<Inspection> all = farmId != null ? inspectionRepository.findByPanel_FarmId(farmId) : inspectionRepository.findAll();
        List<Inspection> out = new ArrayList<>();
        for (Inspection i : all) {
            if (i.getPanel() == null || i.getPanel().getFarm() == null) continue;
            if (!farmAccessService.hasAccess(i.getPanel().getFarm().getId())) continue;
            if (i.getFilePath() == null) continue;
            if (i.getProcessingStatus() != null && !"COMPLETE".equals(i.getProcessingStatus())) continue;
            out.add(i);
        }
        return out;
    }

    private static boolean needsReview(Inspection i) {
        return i.getFeedbackStatus() == null && "DEFECT".equals(i.getStatus())
                && i.getDetectionBoxes() != null && !i.getDetectionBoxes().isBlank();
    }

    /** @param mode UNCERTAIN (default: least sure first) or NEWEST */
    public List<InspectionDTO> queue(Long farmId, String mode, int limit) {
        int max = Math.max(1, Math.min(MAX_LIMIT, limit));
        List<Inspection> pending = new ArrayList<>();
        for (Inspection i : candidates(farmId)) if (needsReview(i)) pending.add(i);

        if ("NEWEST".equalsIgnoreCase(mode)) {
            pending.sort(Comparator.comparing(Inspection::getId, Comparator.nullsLast(Comparator.reverseOrder())));
        } else {
            pending.sort(Comparator.comparingDouble((Inspection i) -> UncertaintySampler.score(i.getConfidenceScore())).reversed()
                    .thenComparing(Inspection::getId, Comparator.nullsLast(Comparator.reverseOrder())));
        }
        List<InspectionDTO> out = new ArrayList<>();
        for (Inspection i : pending) {
            if (out.size() >= max) break;
            out.add(InspectionMapper.toDTO(i));
        }
        return out;
    }

    public Stats stats(Long farmId) {
        int pending = 0, correct = 0, wrong = 0;
        Map<String, int[]> byType = new LinkedHashMap<>();
        for (Inspection i : candidates(farmId)) {
            if (needsReview(i)) {
                pending++;
            } else if (i.getFeedbackStatus() != null) {
                boolean ok = "CORRECT".equals(i.getFeedbackStatus());
                if (ok) correct++; else wrong++;
                String type = i.getDefectType() == null ? "UNKNOWN" : i.getDefectType();
                int[] c = byType.computeIfAbsent(type, k -> new int[2]);
                c[ok ? 0 : 1]++;
            }
        }
        List<TypeStat> types = new ArrayList<>();
        for (Map.Entry<String, int[]> e : byType.entrySet()) {
            types.add(new TypeStat(e.getKey(), e.getValue()[0], e.getValue()[1],
                    UncertaintySampler.precision(e.getValue()[0], e.getValue()[1])));
        }
        types.sort(Comparator.comparingInt((TypeStat t) -> t.correct() + t.wrong()).reversed());
        return new Stats(pending, correct + wrong, correct, wrong, UncertaintySampler.precision(correct, wrong), types);
    }
}
