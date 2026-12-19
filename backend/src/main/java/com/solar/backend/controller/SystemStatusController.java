package com.solar.backend.controller;

import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.UserRepository;
import com.solar.backend.repository.VideoInspectionBatchRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/system")
@CrossOrigin(origins = "http://localhost:4200")
public class SystemStatusController {

    public record Check(String name, boolean ok, String detail) {
    }

    private final RestTemplate restTemplate;
    private final FarmRepository farmRepository;
    private final PanelRepository panelRepository;
    private final InspectionRepository inspectionRepository;
    private final UserRepository userRepository;
    private final VideoInspectionBatchRepository videoBatchRepository;

    @Value("${ai.soiling-service.url:http://localhost:8081/predict}")
    private String soilingUrl;

    @Value("${ai.defect-service.url:http://localhost:8082/predict}")
    private String defectUrl;

    @Value("${ffmpeg.path:ffmpeg}")
    private String ffmpegPath;

    @Value("${file.upload-dir:uploads/images}")
    private String uploadDir;

    @Value("${file.video-upload-dir:uploads/videos}")
    private String videoUploadDir;

    @Value("${spring.mail.username:}")
    private String mailUser;

    @Value("${app.frontend-url:}")
    private String frontendUrl;

    public SystemStatusController(RestTemplate restTemplate, FarmRepository farmRepository, PanelRepository panelRepository,
                                  InspectionRepository inspectionRepository, UserRepository userRepository,
                                  VideoInspectionBatchRepository videoBatchRepository) {
        this.restTemplate = restTemplate;
        this.farmRepository = farmRepository;
        this.panelRepository = panelRepository;
        this.inspectionRepository = inspectionRepository;
        this.userRepository = userRepository;
        this.videoBatchRepository = videoBatchRepository;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        List<Check> checks = List.of(
                database(),
                aiService("AI murdarie", soilingUrl),
                aiService("AI defecte", defectUrl),
                ffmpeg(),
                directory("Folder imagini", uploadDir),
                directory("Folder video", videoUploadDir),
                new Check("Email configurat", mailUser != null && !mailUser.isBlank(),
                        mailUser == null || mailUser.isBlank() ? "spring.mail.username lipseste" : mailUser),
                new Check("Adresa frontend", frontendUrl != null && !frontendUrl.isBlank(),
                        frontendUrl == null || frontendUrl.isBlank() ? "app.frontend-url lipseste (linkurile din email nu vor merge)" : frontendUrl)
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("checks", checks);
        Map<String, Object> counts = new LinkedHashMap<>();
        try {
            counts.put("farms", farmRepository.count());
            counts.put("panels", panelRepository.count());
            counts.put("inspections", inspectionRepository.count());
            counts.put("users", userRepository.count());
            counts.put("videoBatches", videoBatchRepository.count());
        } catch (Exception ignored) {
        }
        result.put("counts", counts);
        return ResponseEntity.ok(result);
    }

    private Check database() {
        try {
            long users = userRepository.count();
            return new Check("Baza de date", true, users + " utilizatori");
        } catch (Exception e) {
            return new Check("Baza de date", false, e.getMessage());
        }
    }

    private Check aiService(String name, String predictUrl) {
        String healthUrl = predictUrl.replaceAll("/predict/?$", "/health");
        try {
            String body = restTemplate.getForObject(healthUrl, String.class);
            return new Check(name, true, healthUrl + " -> " + (body != null ? body : "ok"));
        } catch (Exception e) {
            return new Check(name, false, "Nu raspunde la " + healthUrl);
        }
    }

    private Check ffmpeg() {
        try {
            Process process = new ProcessBuilder(ffmpegPath, "-version").redirectErrorStream(true).start();
            String firstLine = new String(process.getInputStream().readAllBytes()).split("\n")[0];
            boolean done = process.waitFor(5, TimeUnit.SECONDS);
            if (!done) {
                process.destroyForcibly();
                return new Check("ffmpeg", false, "Nu a raspuns la timp");
            }
            return new Check("ffmpeg", process.exitValue() == 0, firstLine);
        } catch (Exception e) {
            return new Check("ffmpeg", false, "Nu a fost gasit: '" + ffmpegPath + "' (seteaza ffmpeg.path)");
        }
    }

    private Check directory(String name, String path) {
        File dir = new File(path);
        if (!dir.exists() && !dir.mkdirs()) {
            return new Check(name, false, "Nu pot crea " + dir.getAbsolutePath());
        }
        return new Check(name, dir.canWrite(), dir.getAbsolutePath());
    }
}
