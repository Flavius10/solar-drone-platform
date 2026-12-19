package com.solar.backend.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WeatherOutlookDTO {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Day {
        private LocalDate date;
        private Double precipitationMm;
        private Double temperatureMax;
        private Integer weatherCode;
        private String condition;
    }

    private String locationName;
    private List<Day> days;
    private String cleaningAdvice;
    private LocalDate rainDate;
    private LocalDate inspectAfterDate;
}
