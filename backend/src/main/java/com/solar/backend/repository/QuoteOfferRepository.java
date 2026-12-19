package com.solar.backend.repository;

import com.solar.backend.model.QuoteOffer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuoteOfferRepository extends JpaRepository<QuoteOffer, Long> {
    Optional<QuoteOffer> findByToken(String token);

    List<QuoteOffer> findByRequest_IdOrderByIdAsc(Long requestId);
}
