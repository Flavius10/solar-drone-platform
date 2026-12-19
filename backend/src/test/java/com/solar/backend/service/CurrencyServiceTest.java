package com.solar.backend.service;

import com.solar.backend.model.Currency;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurrencyServiceTest {

    static CurrencyService rates() {
        CurrencyService s = new CurrencyService();
        ReflectionTestUtils.setField(s, "eurPerUsd", 0.86);
        ReflectionTestUtils.setField(s, "ronPerUsd", 4.52);
        return s;
    }

    @Test
    void convertsFromUsd() {
        CurrencyService s = rates();
        assertEquals(100.0, s.fromUsd(100, Currency.USD), 1e-9);
        assertEquals(86.0, s.fromUsd(100, Currency.EUR), 1e-9);
        assertEquals(452.0, s.fromUsd(100, Currency.RON), 1e-9);
    }
}
