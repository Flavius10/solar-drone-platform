package com.solar.backend.service;

import com.solar.backend.model.QuoteOffer;
import com.solar.backend.model.QuoteRequest;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.QuoteOfferRepository;
import com.solar.backend.repository.QuoteRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuoteServiceMedianTest {

    private QuoteRequestRepository requests;
    private QuoteOfferRepository offers;
    private QuoteService service;

    @BeforeEach
    void setUp() {
        requests = mock(QuoteRequestRepository.class);
        offers = mock(QuoteOfferRepository.class);
        service = new QuoteService(requests, offers, mock(PanelRepository.class), mock(InspectionRepository.class),
                mock(FarmAccessService.class), mock(EmailService.class));
    }

    private QuoteRequest request(long id) {
        QuoteRequest r = new QuoteRequest();
        r.setId(id);
        return r;
    }

    private QuoteOffer offer(String status, Double amount) {
        QuoteOffer o = new QuoteOffer();
        o.setStatus(status);
        o.setAmount(amount);
        return o;
    }

    @Test
    void oddCountTakesMiddle() {
        when(requests.findByPanel_IdAndDefectTypeOrderByIdDesc(1L, "CRACK")).thenReturn(List.of(request(10)));
        when(offers.findByRequest_IdOrderByIdAsc(10L)).thenReturn(List.of(
                offer("RECEIVED", 300.0), offer("RECEIVED", 100.0), offer("RECEIVED", 200.0)));
        QuoteService.Median m = service.medianFor(1L, "CRACK");
        assertNotNull(m);
        assertEquals(200.0, m.value(), 0.001);
        assertEquals(3, m.count());
    }

    @Test
    void evenCountAveragesMiddleTwoAndIgnoresInvited() {
        when(requests.findByPanel_IdAndDefectTypeOrderByIdDesc(1L, "CRACK")).thenReturn(List.of(request(10)));
        when(offers.findByRequest_IdOrderByIdAsc(10L)).thenReturn(List.of(
                offer("RECEIVED", 100.0), offer("RECEIVED", 201.0), offer("INVITED", null), offer("INVITED", 9999.0)));
        QuoteService.Median m = service.medianFor(1L, "CRACK");
        assertEquals(150.5, m.value(), 0.001);
        assertEquals(2, m.count());
    }

    @Test
    void noReceivedOffersReturnsNull() {
        when(requests.findByPanel_IdAndDefectTypeOrderByIdDesc(anyLong(), anyString())).thenReturn(List.of(request(10)));
        when(offers.findByRequest_IdOrderByIdAsc(10L)).thenReturn(List.of(offer("INVITED", null)));
        assertNull(service.medianFor(1L, "CRACK"));
    }
}
