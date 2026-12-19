package com.solar.backend.repository;

import com.solar.backend.model.QuoteRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuoteRequestRepository extends JpaRepository<QuoteRequest, Long> {
    List<QuoteRequest> findByFarm_IdOrderByIdDesc(Long farmId);

    List<QuoteRequest> findByPanel_IdAndDefectTypeOrderByIdDesc(Long panelId, String defectType);
}
