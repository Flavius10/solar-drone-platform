package com.solar.backend.service;

import com.solar.backend.model.DefectType;
import com.solar.backend.model.Farm;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.QuoteOffer;
import com.solar.backend.model.QuoteRequest;
import com.solar.backend.model.dto.QuoteDTOs;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.QuoteOfferRepository;
import com.solar.backend.repository.QuoteRequestRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;

@Service
public class QuoteService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final QuoteRequestRepository requestRepository;
    private final QuoteOfferRepository offerRepository;
    private final PanelRepository panelRepository;
    private final InspectionRepository inspectionRepository;
    private final FarmAccessService farmAccessService;
    private final EmailService emailService;

    @Value("${app.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    public QuoteService(QuoteRequestRepository requestRepository,
                        QuoteOfferRepository offerRepository,
                        PanelRepository panelRepository,
                        InspectionRepository inspectionRepository,
                        FarmAccessService farmAccessService,
                        EmailService emailService) {
        this.requestRepository = requestRepository;
        this.offerRepository = offerRepository;
        this.panelRepository = panelRepository;
        this.inspectionRepository = inspectionRepository;
        this.farmAccessService = farmAccessService;
        this.emailService = emailService;
    }

    public QuoteDTOs.Request create(QuoteDTOs.CreateRequest body) {
        if (body == null || body.getPanelId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "panelId is required");
        }
        if (body.getCompanies() == null || body.getCompanies().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one company is required");
        }
        Panel panel = panelRepository.findById(body.getPanelId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Panel not found"));
        Farm farm = panel.getFarm();
        farmAccessService.requireAccess(farm.getId());

        Inspection latest = inspectionRepository.findByPanel_FarmId(farm.getId()).stream()
                .filter(i -> i.getPanel() != null && i.getPanel().getId().equals(panel.getId()))
                .filter(i -> "DEFECT".equals(i.getStatus()))
                .max(Comparator.comparing(Inspection::getId))
                .orElse(null);

        QuoteRequest request = new QuoteRequest();
        request.setFarm(farm);
        request.setPanel(panel);
        request.setDefectType(latest != null && latest.getDefectType() != null
                ? DefectType.fromString(latest.getDefectType()).name() : "UNKNOWN");
        request.setConfidence(latest != null ? latest.getConfidenceScore() : null);
        request.setEstimatedCost(latest != null ? latest.getEstimatedRepairCost() : null);
        request.setCurrency(latest != null && latest.getCostCurrency() != null ? latest.getCostCurrency()
                : (farm.getCurrency() != null ? farm.getCurrency().name() : "USD"));
        request.setDescription(body.getDescription());
        request.setCreatedBy(currentUser());
        request = requestRepository.save(request);

        for (QuoteDTOs.Company c : body.getCompanies()) {
            if (c.getEmail() == null || c.getEmail().isBlank() || !c.getEmail().contains("@")) continue;
            QuoteOffer offer = new QuoteOffer();
            offer.setRequest(request);
            offer.setCompanyName(c.getName() != null && !c.getName().isBlank() ? c.getName().trim() : c.getEmail().trim());
            offer.setCompanyEmail(c.getEmail().trim());
            offer.setToken(newToken());
            offer.setSource("EMAIL");
            offer.setStatus("INVITED");
            offer.setEmailSent(false);
            offer = offerRepository.save(offer);
            try {
                emailService.sendQuoteRequest(offer.getCompanyEmail(), offer.getCompanyName(), farm.getName(),
                        farm.getLocation(), panelLabel(panel), request.getDefectType(), request.getDescription(),
                        request.getCurrency(), frontendUrl + "/quote/" + offer.getToken());
                offer.setEmailSent(true);
                offerRepository.save(offer);
            } catch (Exception e) {
                offer.setEmailSent(false);
                offerRepository.save(offer);
            }
        }
        return toDto(request);
    }

    public List<QuoteDTOs.Request> list(Long farmId) {
        List<QuoteRequest> all;
        if (farmId != null) {
            farmAccessService.requireAccess(farmId);
            all = requestRepository.findByFarm_IdOrderByIdDesc(farmId);
        } else {
            all = requestRepository.findAll();
            all.sort(Comparator.comparing(QuoteRequest::getId).reversed());
            all = new ArrayList<>(all.stream()
                    .filter(r -> r.getFarm() != null && farmAccessService.hasAccess(r.getFarm().getId()))
                    .toList());
        }
        List<QuoteDTOs.Request> out = new ArrayList<>();
        for (QuoteRequest r : all) out.add(toDto(r));
        return out;
    }

    public QuoteDTOs.Request addManualOffer(Long requestId, QuoteDTOs.ManualOffer body) {
        QuoteRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        farmAccessService.requireAccess(request.getFarm().getId());
        if (body.getAmount() == null || body.getAmount() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount must be positive");
        }
        if (body.getCompanyName() == null || body.getCompanyName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company name is required");
        }
        QuoteOffer offer = new QuoteOffer();
        offer.setRequest(request);
        offer.setCompanyName(body.getCompanyName().trim());
        offer.setCompanyEmail(body.getCompanyEmail());
        offer.setToken(newToken());
        offer.setAmount(body.getAmount());
        offer.setNotes(body.getNotes());
        offer.setStatus("RECEIVED");
        offer.setSource("MANUAL");
        offer.setReceivedAt(LocalDateTime.now());
        offerRepository.save(offer);
        return toDto(request);
    }

    public void deleteOffer(Long offerId) {
        QuoteOffer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        farmAccessService.requireAccess(offer.getRequest().getFarm().getId());
        offerRepository.delete(offer);
    }

    public QuoteDTOs.PublicInfo getPublic(String token) {
        QuoteOffer offer = offerRepository.findByToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invalid link"));
        QuoteRequest r = offer.getRequest();
        QuoteDTOs.PublicInfo info = new QuoteDTOs.PublicInfo();
        info.setCompanyName(offer.getCompanyName());
        info.setFarmName(r.getFarm().getName());
        info.setLocation(r.getFarm().getLocation());
        info.setPanel(panelLabel(r.getPanel()));
        info.setWattage(r.getPanel().getEffectiveWattage());
        info.setDefectType(r.getDefectType());
        info.setConfidence(r.getConfidence());
        info.setDescription(r.getDescription());
        info.setCurrency(r.getCurrency());
        info.setStatus(offer.getStatus());
        info.setAmount(offer.getAmount());
        info.setNotes(offer.getNotes());
        return info;
    }

    public void submitPublic(String token, QuoteDTOs.Submit body) {
        QuoteOffer offer = offerRepository.findByToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invalid link"));
        if (body == null || body.getAmount() == null || body.getAmount() <= 0 || body.getAmount() > 10_000_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid amount");
        }
        offer.setAmount(body.getAmount());
        String notes = body.getNotes();
        if (notes != null && notes.length() > 2000) notes = notes.substring(0, 2000);
        offer.setNotes(notes);
        offer.setStatus("RECEIVED");
        offer.setReceivedAt(LocalDateTime.now());
        offerRepository.save(offer);
    }

    public record Median(double value, int count) {
    }

    public Median medianFor(Long panelId, String defectType) {
        List<QuoteRequest> requests = requestRepository.findByPanel_IdAndDefectTypeOrderByIdDesc(panelId, defectType);
        for (QuoteRequest r : requests) {
            List<Double> amounts = receivedAmounts(r);
            if (!amounts.isEmpty()) {
                return new Median(median(amounts), amounts.size());
            }
        }
        return null;
    }

    private List<Double> receivedAmounts(QuoteRequest r) {
        List<Double> amounts = new ArrayList<>();
        for (QuoteOffer o : offerRepository.findByRequest_IdOrderByIdAsc(r.getId())) {
            if ("RECEIVED".equals(o.getStatus()) && o.getAmount() != null) amounts.add(o.getAmount());
        }
        return amounts;
    }

    private double median(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        sorted.sort(Double::compareTo);
        int n = sorted.size();
        double m = n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
        return Math.round(m * 100.0) / 100.0;
    }

    private QuoteDTOs.Request toDto(QuoteRequest r) {
        QuoteDTOs.Request dto = new QuoteDTOs.Request();
        dto.setId(r.getId());
        dto.setFarmId(r.getFarm().getId());
        dto.setPanelId(r.getPanel().getId());
        dto.setRowNumber(r.getPanel().getRowNumber());
        dto.setColumnNumber(r.getPanel().getColumnNumber());
        dto.setPanelLabel(r.getPanel().getLabel());
        dto.setDefectType(r.getDefectType());
        dto.setConfidence(r.getConfidence());
        dto.setEstimatedCost(r.getEstimatedCost());
        dto.setCurrency(r.getCurrency());
        dto.setDescription(r.getDescription());
        dto.setCreatedBy(r.getCreatedBy());
        dto.setCreatedAt(r.getCreatedAt());
        List<QuoteDTOs.Offer> offers = new ArrayList<>();
        List<Double> amounts = new ArrayList<>();
        for (QuoteOffer o : offerRepository.findByRequest_IdOrderByIdAsc(r.getId())) {
            offers.add(new QuoteDTOs.Offer(o.getId(), o.getCompanyName(), o.getCompanyEmail(), o.getAmount(),
                    o.getNotes(), o.getStatus(), o.getSource(), o.getEmailSent(), o.getInvitedAt(), o.getReceivedAt()));
            if ("RECEIVED".equals(o.getStatus()) && o.getAmount() != null) amounts.add(o.getAmount());
        }
        dto.setOffers(offers);
        dto.setReceivedCount(amounts.size());
        if (!amounts.isEmpty()) {
            dto.setMedianAmount(median(amounts));
            OptionalDouble avg = amounts.stream().mapToDouble(Double::doubleValue).average();
            dto.setAverageAmount(avg.isPresent() ? Math.round(avg.getAsDouble() * 100.0) / 100.0 : null);
        }
        return dto;
    }

    private String panelLabel(Panel p) {
        return "(" + p.getRowNumber() + ", " + p.getColumnNumber() + ")"
                + (p.getLabel() != null && !p.getLabel().isBlank() ? " - " + p.getLabel() : "");
    }

    private String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private String currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : null;
    }
}
