package com.solar.backend.mapper;

import com.solar.backend.model.Farm;
import com.solar.backend.model.Panel;
import com.solar.backend.model.WorkOrder;
import com.solar.backend.model.dto.WorkOrderDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkOrderMapperTest {

    @Test
    void nullStaysNull() {
        assertNull(WorkOrderMapper.toDTO(null));
    }

    @Test
    void mapsPanelFarmAndPhotoCount() {
        Farm farm = new Farm();
        farm.setId(3L);
        farm.setName("Nord");
        Panel p = new Panel();
        p.setId(7L);
        p.setFarm(farm);
        p.setRowNumber(2);
        p.setColumnNumber(5);
        p.setLatitude(45.1);
        p.setLongitude(25.2);
        WorkOrder wo = new WorkOrder();
        wo.setPanel(p);
        wo.setTitle("Repair");
        wo.setPhotoPaths("a.jpg\nb.jpg\nc.png");

        WorkOrderDTO dto = WorkOrderMapper.toDTO(wo);

        assertEquals(7L, dto.getPanelId());
        assertEquals("Nord", dto.getFarmName());
        assertEquals(2, dto.getPanelRow());
        assertEquals(45.1, dto.getPanelLatitude());
        assertEquals(3, dto.getPhotoCount());
    }

    @Test
    void noPhotosMeansZero() {
        WorkOrder wo = new WorkOrder();
        wo.setPhotoPaths("  ");
        assertEquals(0, WorkOrderMapper.toDTO(wo).getPhotoCount());
        wo.setPhotoPaths(null);
        assertEquals(0, WorkOrderMapper.toDTO(wo).getPhotoCount());
    }
}
