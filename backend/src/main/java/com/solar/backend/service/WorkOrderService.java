package com.solar.backend.service;

import com.solar.backend.mapper.WorkOrderMapper;
import com.solar.backend.model.Inspection;
import com.solar.backend.model.Panel;
import com.solar.backend.model.WorkOrder;
import com.solar.backend.model.dto.AssignWorkOrderDTO;
import com.solar.backend.model.dto.CreateWorkOrderDTO;
import com.solar.backend.model.dto.UpdateWorkOrderStatusDTO;
import com.solar.backend.model.dto.WorkOrderDTO;
import com.solar.backend.repository.InspectionRepository;
import com.solar.backend.repository.PanelRepository;
import com.solar.backend.repository.WorkOrderRepository;
import com.solar.backend.model.DefectType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.UUID;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class WorkOrderService {

    private static final List<String> STATUS_ORDER = List.of("OPEN", "ASSIGNED", "IN_PROGRESS", "RESOLVED", "CLOSED");
    private static final Set<String> VALID_STATUSES = Set.copyOf(STATUS_ORDER);

    private final WorkOrderRepository workOrderRepository;
    private final PanelRepository panelRepository;
    private final InspectionRepository inspectionRepository;
    private final AuditLogService auditLogService;
    private final FarmAccessService farmAccessService;
    private final ProductionLossService productionLossService;
    private final PushService pushService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    public WorkOrderService(WorkOrderRepository workOrderRepository, PanelRepository panelRepository,
                             InspectionRepository inspectionRepository, AuditLogService auditLogService,
                             FarmAccessService farmAccessService, ProductionLossService productionLossService,
                             PushService pushService) {
        this.pushService = pushService;
        this.productionLossService = productionLossService;
        this.workOrderRepository = workOrderRepository;
        this.panelRepository = panelRepository;
        this.inspectionRepository = inspectionRepository;
        this.auditLogService = auditLogService;
        this.farmAccessService = farmAccessService;
    }

    private Long farmIdOf(WorkOrder workOrder) {
        return (workOrder.getPanel() != null && workOrder.getPanel().getFarm() != null)
                ? workOrder.getPanel().getFarm().getId() : null;
    }

    private boolean isTechnician() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_TECHNICIAN"));
    }

    private boolean canSee(WorkOrder w) {
        if (!isTechnician()) return true;
        String me = auditLogService.getCurrentUsername();
        return me != null && me.equals(w.getAssignedTo());
    }

    private void requireVisible(WorkOrder w) {
        farmAccessService.requireAccess(farmIdOf(w));
        if (!canSee(w)) {
            throw new AccessDeniedException("You can only access work orders assigned to you.");
        }
    }

    private WorkOrderDTO toDtoWithRoi(WorkOrder w) {
        WorkOrderDTO dto = WorkOrderMapper.toDTO(w);
        if (w.getResolvedAt() != null && w.getPanel() != null) {
            java.time.LocalDate since = w.getResolvedAt().toLocalDate();
            Inspection latest = inspectionRepository.findByPanelOrderByInspectionDateAscIdAsc(w.getPanel()).stream()
                    .filter(i -> i.getInspectionDate() != null && !i.getInspectionDate().isBefore(since))
                    .filter(i -> i.getProcessingStatus() == null || "COMPLETE".equals(i.getProcessingStatus()))
                    .filter(i -> w.getInspection() == null || i.getId() > w.getInspection().getId())
                    .reduce((a, b) -> b)
                    .orElse(null);
            if (latest == null) {
                dto.setReinspectionStatus("PENDING");
                dto.setRecoveredMonthly(0.0);
            } else if ("DEFECT".equals(latest.getStatus())) {
                dto.setReinspectionStatus("STILL_DEFECT");
                dto.setRecoveredMonthly(0.0);
            } else {
                dto.setReinspectionStatus("FIXED");
                dto.setRecoveredMonthly(w.getMonthlyLossBefore() != null ? w.getMonthlyLossBefore() : 0.0);
            }
        }
        return dto;
    }

    public List<WorkOrderDTO> getAll() {
        java.util.Set<Long> accessible = farmAccessService.getAccessibleFarmIds();
        return workOrderRepository.findAll().stream()
                .filter(w -> accessible == null || farmIdOf(w) == null || accessible.contains(farmIdOf(w)))
                .filter(this::canSee)
                .map(this::toDtoWithRoi)
                .collect(Collectors.toList());
    }

    public WorkOrderDTO addPhoto(Long id, MultipartFile file) throws IOException {
        WorkOrder workOrder = workOrderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found with id " + id));
        requireVisible(workOrder);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Empty file.");
        }
        if (file.getSize() > 10L * 1024 * 1024) {
            throw new IllegalArgumentException("File too large (max 10 MB).");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.')) : "";
        if (!List.of(".jpg", ".jpeg", ".png", ".webp").contains(ext)) {
            throw new IllegalArgumentException("Only JPG, PNG or WEBP images are allowed.");
        }
        Path dir = Paths.get(uploadDir, "work-orders", String.valueOf(id));
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + ext;
        Files.copy(file.getInputStream(), dir.resolve(name));
        String existing = workOrder.getPhotoPaths();
        workOrder.setPhotoPaths(existing == null || existing.isBlank() ? name : existing + "\n" + name);
        WorkOrder saved = workOrderRepository.save(workOrder);
        auditLogService.logCurrentUser("ADD_WORK_ORDER_PHOTO", "Work order #" + id + " photo added");
        return toDtoWithRoi(saved);
    }

    public File getPhotoFile(Long id, int index) {
        WorkOrder workOrder = workOrderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found with id " + id));
        requireVisible(workOrder);
        String paths = workOrder.getPhotoPaths();
        if (paths == null || paths.isBlank()) {
            throw new IllegalArgumentException("No photos for this work order.");
        }
        String[] names = paths.split("\n");
        if (index < 0 || index >= names.length) {
            throw new IllegalArgumentException("Photo not found.");
        }
        File file = Paths.get(uploadDir, "work-orders", String.valueOf(id), names[index]).toFile();
        if (!file.exists()) {
            throw new IllegalArgumentException("Photo file is missing.");
        }
        return file;
    }

    public WorkOrderDTO getById(Long id) {
        WorkOrder workOrder = workOrderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found with id " + id));
        requireVisible(workOrder);
        return toDtoWithRoi(workOrder);
    }

    public List<WorkOrderDTO> getByPanel(Long panelId) {
        Panel panel = panelRepository.findById(panelId)
                .orElseThrow(() -> new IllegalArgumentException("Panel not found with id " + panelId));
        farmAccessService.requireAccess(panel.getFarm() != null ? panel.getFarm().getId() : null);
        return workOrderRepository.findByPanel(panel).stream()
                .filter(this::canSee)
                .map(this::toDtoWithRoi)
                .collect(Collectors.toList());
    }

    public WorkOrderDTO createWorkOrder(CreateWorkOrderDTO request) {
        if (request.getPanelId() == null) {
            throw new IllegalArgumentException("panelId is required.");
        }
        if (request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("title is required.");
        }

        Panel panel = panelRepository.findById(request.getPanelId())
                .orElseThrow(() -> new IllegalArgumentException("Panel not found with id " + request.getPanelId()));

        farmAccessService.requireAccess(panel.getFarm() != null ? panel.getFarm().getId() : null);

        Inspection inspection = null;
        if (request.getInspectionId() != null) {
            inspection = inspectionRepository.findById(request.getInspectionId())
                    .orElseThrow(() -> new IllegalArgumentException("Inspection not found with id " + request.getInspectionId()));
        }

        WorkOrder workOrder = new WorkOrder();
        workOrder.setPanel(panel);
        workOrder.setInspection(inspection);
        workOrder.setTitle(request.getTitle());
        workOrder.setDescription(request.getDescription());
        workOrder.setStatus("OPEN");
        workOrder.setCreatedBy(auditLogService.getCurrentUsername());

        WorkOrder saved = workOrderRepository.save(workOrder);
        auditLogService.logCurrentUser("CREATE_WORK_ORDER",
                "Work order #" + saved.getId() + " created for panel (row " + panel.getRowNumber()
                        + ", col " + panel.getColumnNumber() + "): " + saved.getTitle());
        return WorkOrderMapper.toDTO(saved);
    }

    public WorkOrderDTO assign(Long id, AssignWorkOrderDTO request) {
        if (request.getAssignedTo() == null || request.getAssignedTo().isBlank()) {
            throw new IllegalArgumentException("assignedTo is required.");
        }

        if (isTechnician()) {
            throw new AccessDeniedException("Technicians cannot assign work orders.");
        }

        WorkOrder workOrder = workOrderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found with id " + id));
        farmAccessService.requireAccess(farmIdOf(workOrder));

        if ("CLOSED".equals(workOrder.getStatus())) {
            throw new IllegalArgumentException("Cannot assign a work order that is already CLOSED.");
        }

        workOrder.setAssignedTo(request.getAssignedTo());
        if ("OPEN".equals(workOrder.getStatus())) {
            workOrder.setStatus("ASSIGNED");
        }

        WorkOrder saved = workOrderRepository.save(workOrder);
        auditLogService.logCurrentUser("ASSIGN_WORK_ORDER",
                "Work order #" + saved.getId() + " assigned to " + saved.getAssignedTo());
        pushService.sendToUsers(java.util.List.of(saved.getAssignedTo()), "Axela - new work order",
                saved.getTitle() != null ? saved.getTitle() : "Work order #" + saved.getId(), "/work-orders");
        return WorkOrderMapper.toDTO(saved);
    }

    private void captureLossBefore(WorkOrder workOrder) {
        Panel panel = workOrder.getPanel();
        if (panel == null) return;
        Inspection source = workOrder.getInspection();
        if (source == null || source.getDefectType() == null) {
            source = inspectionRepository.findByPanelOrderByInspectionDateAscIdAsc(panel).stream()
                    .filter(i -> "DEFECT".equals(i.getStatus()))
                    .max(Comparator.comparing(Inspection::getId))
                    .orElse(null);
        }
        if (source == null || source.getDefectType() == null) return;
        DefectType type = DefectType.fromString(source.getDefectType());
        if (type == DefectType.NONE) return;
        ProductionLossService.LossEstimate loss = productionLossService.estimate(type, panel, 0.0);
        workOrder.setMonthlyLossBefore(loss.monthlyMoney());
        workOrder.setLossCurrency(source.getCostCurrency() != null ? source.getCostCurrency()
                : (panel.getFarm() != null && panel.getFarm().getCurrency() != null ? panel.getFarm().getCurrency().name() : "USD"));
        if (workOrder.getInspection() == null) {
            workOrder.setInspection(source);
        }
    }

    public WorkOrderDTO updateStatus(Long id, UpdateWorkOrderStatusDTO request) {
        String newStatus = request.getStatus() != null ? request.getStatus().toUpperCase() : null;
        if (newStatus == null || !VALID_STATUSES.contains(newStatus)) {
            throw new IllegalArgumentException("Invalid status. Must be one of " + STATUS_ORDER);
        }

        WorkOrder workOrder = workOrderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found with id " + id));
        requireVisible(workOrder);

        if ("CLOSED".equals(workOrder.getStatus())) {
            throw new IllegalArgumentException("Cannot change status of a CLOSED work order.");
        }

        String previousStatus = workOrder.getStatus();
        workOrder.setStatus(newStatus);
        if (("RESOLVED".equals(newStatus) || "CLOSED".equals(newStatus)) && workOrder.getResolvedAt() == null) {
            workOrder.setResolvedAt(LocalDateTime.now());
            captureLossBefore(workOrder);
        }
        WorkOrder saved = workOrderRepository.save(workOrder);

        auditLogService.logCurrentUser("UPDATE_WORK_ORDER_STATUS",
                "Work order #" + saved.getId() + " status changed " + previousStatus + " -> " + newStatus);
        return toDtoWithRoi(saved);
    }
}
