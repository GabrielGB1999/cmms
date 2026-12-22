package com.grash.service;

import com.grash.dto.imports.AssetImportDTO;
import com.grash.dto.imports.LocationImportDTO;
import com.grash.dto.imports.PreventiveMaintenanceImportDTO;
import com.grash.dto.imports.WorkOrderImportDTO;
import com.grash.model.*;
import com.grash.repository.PreventiveMaintenanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Importing gives new rows a number; importing them again must not change it. */
class ImportKeepsNumberTest {
    private final CustomSequenceService sequences = mock(CustomSequenceService.class);
    private final PreventiveMaintenanceRepository pmRepository = mock(PreventiveMaintenanceRepository.class);
    private final Company company = new Company();

    @BeforeEach
    void setUp() {
        company.setId(1L);
        company.setCompanySettings(new CompanySettings());
        company.getCompanySettings().setGeneralPreferences(new GeneralPreferences());
        when(sequences.getNextAssetSequence(company)).thenReturn(1L, 2L);
        when(sequences.getNextLocationSequence(company)).thenReturn(1L, 2L);
        when(sequences.getNextWorkOrderSequence(company)).thenReturn(1L, 2L);
        when(sequences.getNextPreventiveMaintenanceSequence(company)).thenReturn(1L, 2L);
        when(pmRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // The services have a dozen dependencies each; everything but the two above is a plain mock.
    private <T> T create(Class<T> service) throws Exception {
        var constructor = service.getConstructors()[0];
        return service.cast(constructor.newInstance(Arrays.stream(constructor.getParameterTypes())
                .map(type -> type == CustomSequenceService.class ? sequences
                        : type == PreventiveMaintenanceRepository.class ? pmRepository : mock(type)).toArray()));
    }

    @Test
    void asset() throws Exception {
        AssetService service = create(AssetService.class);
        service.setDeps(mock(LocationService.class), null, null);
        Asset asset = new Asset();
        service.importAsset(asset, new AssetImportDTO(), company);
        service.importAsset(asset, new AssetImportDTO(), company);
        assertEquals("A000001", asset.getCustomId());
    }

    @Test
    void location() throws Exception {
        LocationService service = create(LocationService.class);
        Location location = new Location();
        service.importLocation(location, new LocationImportDTO(), company);
        service.importLocation(location, new LocationImportDTO(), company);
        assertEquals("L000001", location.getCustomId());
    }

    @Test
    void workOrder() throws Exception {
        WorkOrderService service = create(WorkOrderService.class);
        WorkOrder workOrder = new WorkOrder();
        service.importWorkOrder(workOrder, new WorkOrderImportDTO(), company);
        service.importWorkOrder(workOrder, new WorkOrderImportDTO(), company);
        assertEquals("WO000001", workOrder.getCustomId());
    }

    @Test
    void preventiveMaintenance() throws Exception {
        PreventiveMaintenanceService service = create(PreventiveMaintenanceService.class);
        PreventiveMaintenance pm = new PreventiveMaintenance();
        PreventiveMaintenanceImportDTO dto = new PreventiveMaintenanceImportDTO();
        dto.setFrequency(1);
        dto.setRecurrenceType("daily");
        dto.setRecurrenceBasedOn("Scheduled Date");
        service.importPreventiveMaintenance(pm, dto, company);
        service.importPreventiveMaintenance(pm, dto, company);
        assertEquals("PM000001", pm.getCustomId());
    }
}
