package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.dto.WeatherOutlookDTO;
import com.solar.backend.repository.FarmRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class WeatherService {

    private static final String GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search";
    private static final String FORECAST_URL = "https://api.open-meteo.com/v1/forecast";
    private static final double RAIN_THRESHOLD_MM = 3.0;
    private static final int CLEANING_LOOKAHEAD_DAYS = 3;

    private final RestTemplate restTemplate;
    private final FarmRepository farmRepository;
    private final FarmAccessService farmAccessService;

    public WeatherService(RestTemplate restTemplate, FarmRepository farmRepository, FarmAccessService farmAccessService) {
        this.restTemplate = restTemplate;
        this.farmRepository = farmRepository;
        this.farmAccessService = farmAccessService;
    }

    public record GeoResult(String name, double latitude, double longitude) {}

    public record GeoResponse(List<GeoResult> results) {}

    public record Daily(List<String> time, List<Double> precipitation_sum, List<Double> temperature_2m_max,
                        List<Integer> weather_code) {}

    public record ForecastResponse(Daily daily) {}

    public WeatherOutlookDTO getOutlook(Long farmId) {
        farmAccessService.requireAccess(farmId);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new IllegalArgumentException("Farm not found with id " + farmId));

        ensureCoordinates(farm);

        String url = UriComponentsBuilder.fromUriString(FORECAST_URL)
                .queryParam("latitude", farm.getLatitude())
                .queryParam("longitude", farm.getLongitude())
                .queryParam("daily", "precipitation_sum,weather_code,temperature_2m_max")
                .queryParam("forecast_days", 7)
                .queryParam("timezone", "auto")
                .build().toUriString();

        ForecastResponse response;
        try {
            response = restTemplate.getForObject(url, ForecastResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("Weather service is unavailable right now.");
        }
        if (response == null || response.daily() == null || response.daily().time() == null) {
            throw new IllegalStateException("Weather service returned no data.");
        }

        Daily daily = response.daily();
        List<WeatherOutlookDTO.Day> days = new ArrayList<>();
        for (int i = 0; i < daily.time().size(); i++) {
            WeatherOutlookDTO.Day day = new WeatherOutlookDTO.Day();
            day.setDate(LocalDate.parse(daily.time().get(i)));
            day.setPrecipitationMm(valueAt(daily.precipitation_sum(), i));
            day.setTemperatureMax(valueAt(daily.temperature_2m_max(), i));
            Integer code = daily.weather_code() != null && i < daily.weather_code().size() ? daily.weather_code().get(i) : null;
            day.setWeatherCode(code);
            day.setCondition(condition(code));
            days.add(day);
        }

        WeatherOutlookDTO outlook = new WeatherOutlookDTO();
        outlook.setLocationName(farm.getLocation());
        outlook.setDays(days);

        LocalDate rainDate = null;
        for (int i = 0; i < Math.min(CLEANING_LOOKAHEAD_DAYS, days.size()); i++) {
            Double rain = days.get(i).getPrecipitationMm();
            if (rain != null && rain >= RAIN_THRESHOLD_MM) {
                rainDate = days.get(i).getDate();
                break;
            }
        }
        outlook.setRainDate(rainDate);
        outlook.setCleaningAdvice(rainDate != null ? "POSTPONE_RAIN" : "GOOD_WINDOW");

        for (WeatherOutlookDTO.Day day : days) {
            if ("STORM".equals(day.getCondition())) {
                outlook.setInspectAfterDate(day.getDate().plusDays(1));
                break;
            }
        }
        return outlook;
    }

    public void ensureCoordinates(Farm farm) {
        if (farm.getLatitude() != null && farm.getLongitude() != null) return;
        if (farm.getLocation() == null || farm.getLocation().isBlank()) {
            throw new IllegalArgumentException("Set a location for this farm first.");
        }
        GeoResult geo = geocode(farm.getLocation());
        if (geo == null) {
            throw new IllegalArgumentException("Could not find coordinates for location '" + farm.getLocation() + "'.");
        }
        farm.setLatitude(geo.latitude());
        farm.setLongitude(geo.longitude());
        farmRepository.save(farm);
    }

    private GeoResult geocode(String name) {
        try {
            String url = UriComponentsBuilder.fromUriString(GEOCODING_URL)
                    .queryParam("name", name)
                    .queryParam("count", 1)
                    .build().encode().toUriString();
            GeoResponse response = restTemplate.getForObject(url, GeoResponse.class);
            if (response == null || response.results() == null || response.results().isEmpty()) {
                return null;
            }
            return response.results().get(0);
        } catch (Exception e) {
            return null;
        }
    }

    private Double valueAt(List<Double> values, int index) {
        return values != null && index < values.size() ? values.get(index) : null;
    }

    private String condition(Integer code) {
        if (code == null) return "UNKNOWN";
        if (code >= 95) return "STORM";
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return "SNOW";
        if (code >= 51 && code <= 67 || code >= 80 && code <= 82) return "RAIN";
        if (code >= 45 && code <= 48) return "FOG";
        if (code == 0 || code == 1) return "CLEAR";
        return "CLOUDY";
    }
}
