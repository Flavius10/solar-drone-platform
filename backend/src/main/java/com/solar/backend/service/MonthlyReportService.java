package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.UserAccount;
import com.solar.backend.model.WorkOrder;
import com.solar.backend.model.dto.RepairPriorityDTO;
import com.solar.backend.repository.FarmRepository;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.UserRepository;
import com.solar.backend.repository.WorkOrderRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class MonthlyReportService {

    private final FarmRepository farmRepository;
    private final InspectionRepository inspectionRepository;
    private final WorkOrderRepository workOrderRepository;
    private final UserRepository userRepository;
    private final ReportService reportService;
    private final ProductionLossService productionLossService;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final FarmHealthService farmHealthService;

    public MonthlyReportService(FarmRepository farmRepository, InspectionRepository inspectionRepository,
                                WorkOrderRepository workOrderRepository, UserRepository userRepository,
                                ReportService reportService, ProductionLossService productionLossService,
                                EmailService emailService, AuditLogService auditLogService,
                                FarmHealthService farmHealthService) {
        this.farmHealthService = farmHealthService;
        this.farmRepository = farmRepository;
        this.inspectionRepository = inspectionRepository;
        this.workOrderRepository = workOrderRepository;
        this.userRepository = userRepository;
        this.reportService = reportService;
        this.productionLossService = productionLossService;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
    }

    @Scheduled(cron = "0 0 8 1 * *")
    public void sendScheduledReports() {
        for (Farm farm : farmRepository.findAll()) {
            if (!Boolean.TRUE.equals(farm.getMonthlyReportEnabled())) continue;
            try {
                sendReport(farm.getId());
            } catch (Exception e) {
                System.err.println("Monthly report failed for farm '" + farm.getName() + "': " + e.getMessage());
            }
        }
    }

    public int sendReport(Long farmId) throws Exception {
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new IllegalArgumentException("Farm not found with id " + farmId));
        Set<String> recipients = recipientsFor(farm);
        if (recipients.isEmpty()) {
            throw new IllegalArgumentException("No recipients: set report emails or give an admin an email address.");
        }

        var previous = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "system", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        try {
            byte[] pdf = reportService.generatePdfReport(farmId);
            String summary = buildSummary(farm);
            int sent = 0;
            for (String to : recipients) {
                emailService.sendMonthlyReport(to, farm.getName(), summary, pdf);
                sent++;
            }
            auditLogService.log("system", "SEND_MONTHLY_REPORT", "Farm '" + farm.getName() + "' -> " + sent + " recipient(s)");
            return sent;
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }

    private Set<String> recipientsFor(Farm farm) {
        Set<String> out = new LinkedHashSet<>();
        if (farm.getReportRecipients() != null) {
            for (String part : farm.getReportRecipients().split("[\\s,;]+")) {
                if (part.contains("@")) out.add(part.trim());
            }
        }
        if (out.isEmpty()) {
            for (UserAccount u : userRepository.findAll()) {
                if ("ADMIN".equals(u.getRole()) && u.getEmail() != null && !u.getEmail().isBlank()) {
                    out.add(u.getEmail().trim());
                }
            }
        }
        return out;
    }

    private String buildSummary(Farm farm) {
        LocalDate since = LocalDate.now().minusDays(30);
        List<Inspection> recent = new ArrayList<>();
        for (Inspection i : inspectionRepository.findByPanel_FarmId(farm.getId())) {
            if (i.getInspectionDate() != null && !i.getInspectionDate().isBefore(since)) recent.add(i);
        }
        long defects = recent.stream().filter(i -> "DEFECT".equals(i.getStatus())).count();

        List<RepairPriorityDTO> priorities = productionLossService.getPriorities(farm.getId());
        double monthlyLoss = priorities.stream().mapToDouble(RepairPriorityDTO::getMonthlyLossMoney).sum();
        String currency = priorities.isEmpty() ? (farm.getCurrency() != null ? farm.getCurrency().name() : "USD") : priorities.get(0).getCurrency();

        LocalDateTime cutoff = LocalDateTime.now().minusDays(30);
        int resolved = 0;
        for (WorkOrder w : workOrderRepository.findAll()) {
            if (w.getPanel() != null && w.getPanel().getFarm() != null && w.getPanel().getFarm().getId().equals(farm.getId())
                    && w.getResolvedAt() != null && w.getResolvedAt().isAfter(cutoff)) {
                resolved++;
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Monthly summary for ").append(farm.getName()).append("\n\n");
        try {
            FarmHealthService.FarmHealth health = farmHealthService.getHealth(farm.getId());
            sb.append("Farm health: ").append(Math.round(health.score())).append("/100 (grade ").append(health.grade())
              .append("), ").append(Math.round(health.coveragePercent())).append("% of panels inspected in the last ")
              .append(health.staleDays()).append(" days\n");
        } catch (Exception ignored) {
            // the summary is still useful without the health line
        }
        sb.append("Inspections in the last 30 days: ").append(recent.size()).append("\n");
        sb.append("Defects detected: ").append(defects).append("\n");
        sb.append("Open defective panels now: ").append(priorities.size()).append("\n");
        sb.append("Estimated production loss: ").append(Math.round(monthlyLoss)).append(" ").append(currency).append(" / month\n");
        sb.append("Repairs completed (work orders resolved): ").append(resolved).append("\n\n");
        if (!priorities.isEmpty()) {
            sb.append("Top priorities:\n");
            for (int i = 0; i < Math.min(3, priorities.size()); i++) {
                RepairPriorityDTO p = priorities.get(i);
                sb.append("  #").append(p.getRank()).append(" panel (").append(p.getRowNumber()).append(", ")
                        .append(p.getColumnNumber()).append(") ").append(p.getDefectType()).append(" - ")
                        .append(Math.round(p.getMonthlyLossMoney())).append(" ").append(p.getCurrency()).append("/month\n");
            }
            sb.append("\n");
        }
        sb.append("The full report is attached as PDF.\n\n- Axela");
        return sb.toString();
    }
}
