package com.solar.backend.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class VideoTrackingService {

    private final RestTemplate trackingRestTemplate;

    @Value("${ai.soiling-tracking.url:http://localhost:8081/track-video}")
    private String soilingTrackingUrl;

    @Value("${ai.defect-tracking.url:http://localhost:8082/track-video}")
    private String defectTrackingUrl;

    @Value("${ai.tracker:bytetrack}")
    private String tracker;

    @Value("${ai.tracker.min-frames:5}")
    private int minFrames;

    @Value("${ai.tracker.vid-stride:1}")
    private int vidStride;

    public VideoTrackingService(@Qualifier("trackingRestTemplate") RestTemplate trackingRestTemplate) {
        this.trackingRestTemplate = trackingRestTemplate;
    }

    public record Coords(double x1, double y1, double x2, double y2) {}

    public record TrackedDefect(int trackId, String label, double confidence, int framesSeen, int frameIndex,
                                double timestampSeconds, Coords box, String frameJpegBase64) {}

    public record TrackResponse(double fps, int totalFrames, int framesAnalyzed, String tracker,
                                List<TrackedDefect> tracks) {}

    public record TrackingOutcome(boolean available, int framesAnalyzed, String tracker, List<TrackedDefect> defects) {}

    public TrackingOutcome trackVideo(String videoPath) {
        File file = new File(videoPath);
        if (!file.exists()) {
            return new TrackingOutcome(false, 0, tracker, List.of());
        }

        TrackResponse soiling = callService(soilingTrackingUrl, file);
        TrackResponse defect = callService(defectTrackingUrl, file);

        if (soiling == null && defect == null) {
            return new TrackingOutcome(false, 0, tracker, List.of());
        }

        List<TrackedDefect> merged = new ArrayList<>();
        int framesAnalyzed = 0;
        String trackerUsed = tracker;
        for (TrackResponse response : new TrackResponse[]{soiling, defect}) {
            if (response == null) continue;
            framesAnalyzed = Math.max(framesAnalyzed, response.framesAnalyzed());
            if (response.tracker() != null) trackerUsed = response.tracker();
            if (response.tracks() != null) merged.addAll(response.tracks());
        }
        merged.sort(Comparator.comparingDouble(TrackedDefect::timestampSeconds));
        return new TrackingOutcome(true, framesAnalyzed, trackerUsed, merged);
    }

    private TrackResponse callService(String baseUrl, File file) {
        try {
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", new FileSystemResource(file));

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);

            String url = baseUrl + "?tracker=" + tracker + "&min_frames=" + minFrames + "&vid_stride=" + vidStride;
            return trackingRestTemplate.postForObject(url, new HttpEntity<>(body, headers), TrackResponse.class);
        } catch (Exception e) {
            return null;
        }
    }
}
