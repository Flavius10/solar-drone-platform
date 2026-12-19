package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.dto.ContractorDTO;
import com.solar.backend.repository.FarmRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class ContractorSearchService {

    private static final String OVERPASS_URL = "https://overpass-api.de/api/interpreter";
    private static final long CACHE_MILLIS = 6L * 60 * 60 * 1000;
    private static final Pattern SOLAR_NAME = Pattern.compile("solar|fotovolt|photovolt|\\bpv\\b|energie|energy|eco", Pattern.CASE_INSENSITIVE);
    private static final Pattern STRONG_SOLAR_NAME = Pattern.compile("solar|fotovolt|photovolt|\\bpv\\b", Pattern.CASE_INSENSITIVE);

    private final RestTemplate externalRestTemplate;
    private final FarmRepository farmRepository;
    private final FarmAccessService farmAccessService;
    private final WeatherService weatherService;

    private final Map<String, CachedResult> cache = new ConcurrentHashMap<>();

    public ContractorSearchService(@Qualifier("externalRestTemplate") RestTemplate externalRestTemplate,
                                   FarmRepository farmRepository,
                                   FarmAccessService farmAccessService,
                                   WeatherService weatherService) {
        this.externalRestTemplate = externalRestTemplate;
        this.farmRepository = farmRepository;
        this.farmAccessService = farmAccessService;
        this.weatherService = weatherService;
    }

    public record Center(Double lat, Double lon) {}

    public record Element(String type, Double lat, Double lon, Center center, Map<String, String> tags) {}

    public record OverpassResponse(List<Element> elements) {}

    private record CachedResult(long timestamp, List<ContractorDTO> data) {}

    public List<ContractorDTO> search(Long farmId, int radiusKm) {
        farmAccessService.requireAccess(farmId);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new IllegalArgumentException("Farm not found with id " + farmId));
        weatherService.ensureCoordinates(farm);

        int radius = Math.max(5, Math.min(100, radiusKm));
        String key = farmId + ":" + radius;
        CachedResult cached = cache.get(key);
        if (cached != null && System.currentTimeMillis() - cached.timestamp() < CACHE_MILLIS) {
            return cached.data();
        }

        double lat = farm.getLatitude();
        double lon = farm.getLongitude();
        int meters = radius * 1000;
        String around = "(around:" + meters + "," + lat + "," + lon + ")";
        String query = "[out:json][timeout:30];("
                + "nwr[\"craft\"=\"photovoltaic\"]" + around + ";"
                + "nwr[\"shop\"=\"solar\"]" + around + ";"
                + "nwr[\"office\"=\"energy_supplier\"][\"name\"~\"solar|fotovolt|photovolt\",i]" + around + ";"
                + "nwr[\"name\"~\"solar|fotovolt|photovolt\",i][\"amenity\"!~\".\"]" + around + ";"
                + "nwr[\"craft\"=\"electrician\"]" + around + ";"
                + ");out center tags 120;";

        OverpassResponse response;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            headers.set("User-Agent", "AxelaPlatform/1.0");
            MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
            body.add("data", query);
            response = externalRestTemplate.postForObject(OVERPASS_URL, new HttpEntity<>(body, headers), OverpassResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("The company search service is unavailable right now. Try again in a minute.");
        }

        List<ContractorDTO> results = new ArrayList<>();
        if (response != null && response.elements() != null) {
            for (Element element : response.elements()) {
                ContractorDTO dto = toDto(element, lat, lon);
                if (dto != null) results.add(dto);
            }
        }
        results.sort(Comparator.comparing(ContractorDTO::getScore).reversed()
                .thenComparing(ContractorDTO::getDistanceKm));
        List<ContractorDTO> top = results.size() > 40 ? new ArrayList<>(results.subList(0, 40)) : results;
        cache.put(key, new CachedResult(System.currentTimeMillis(), top));
        return top;
    }

    private ContractorDTO toDto(Element element, double farmLat, double farmLon) {
        Map<String, String> tags = element.tags();
        if (tags == null) return null;
        String name = tags.get("name");
        if (name == null || name.isBlank()) return null;

        Double lat = element.lat() != null ? element.lat() : (element.center() != null ? element.center().lat() : null);
        Double lon = element.lon() != null ? element.lon() : (element.center() != null ? element.center().lon() : null);
        if (lat == null || lon == null) return null;

        String phone = first(tags, "contact:phone", "phone", "contact:mobile");
        String email = first(tags, "contact:email", "email");
        String website = first(tags, "contact:website", "website", "url");
        double distance = haversineKm(farmLat, farmLon, lat, lon);

        boolean strong = STRONG_SOLAR_NAME.matcher(name).find()
                || "photovoltaic".equals(tags.get("craft")) || "solar".equals(tags.get("shop"));
        boolean weak = SOLAR_NAME.matcher(name).find();
        boolean electrician = "electrician".equals(tags.get("craft"));

        int score = 0;
        if (strong) score += 50;
        else if (weak) score += 20;
        else if (electrician) score += 12;
        if (phone != null) score += 12;
        if (email != null) score += 8;
        if (website != null) score += 8;
        score += (int) Math.max(0, 22 - distance * 0.6);

        ContractorDTO dto = new ContractorDTO();
        dto.setName(name);
        dto.setCategory(strong ? "SOLAR" : electrician ? "ELECTRICIAN" : "ENERGY");
        dto.setPhone(phone);
        dto.setEmail(email);
        dto.setWebsite(website);
        dto.setAddress(address(tags));
        dto.setDistanceKm(Math.round(distance * 10.0) / 10.0);
        dto.setLatitude(lat);
        dto.setLongitude(lon);
        dto.setSolarSpecialist(strong);
        dto.setScore(score);
        dto.setMapUrl(String.format(Locale.ROOT, "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=17/%.6f/%.6f", lat, lon, lat, lon));
        return dto;
    }

    private String first(Map<String, String> tags, String... keys) {
        for (String key : keys) {
            String value = tags.get(key);
            if (value != null && !value.isBlank()) return value.trim();
        }
        return null;
    }

    private String address(Map<String, String> tags) {
        List<String> parts = new ArrayList<>();
        String street = tags.get("addr:street");
        String number = tags.get("addr:housenumber");
        if (street != null) parts.add(number != null ? street + " " + number : street);
        String city = tags.get("addr:city");
        if (city != null) parts.add(city);
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
