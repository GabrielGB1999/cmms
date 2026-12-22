package com.grash.controller;

import com.grash.dto.SuccessResponse;
import com.grash.exception.CustomException;
import com.grash.model.OwnUser;
import com.grash.model.enums.PermissionEntity;
import com.grash.service.*;
import com.grash.utils.CsvFileGenerator;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.function.BiFunction;

@RestController
@RequestMapping("/export")
@Tag(name = "export", description = "Exports run in the background. The caller picks a uuid and gets the result, " +
        "{success, message: file URL}, over the WebSocket on /notifications/{userId}/exports/{uuid}")
@RequiredArgsConstructor
public class ExportController {

    private final AssetService assetService;
    private final MeterService meterService;
    private final UserService userService;
    private final LocationService locationService;
    private final PartService partService;
    private final WorkOrderService workOrderService;
    private final PreventiveMaintenanceService preventiveMaintenanceService;
    private final CsvFileGenerator csvFileGenerator;
    private final AsyncExportService asyncExportService;

    @GetMapping("/work-orders")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportWorkOrders(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.WORK_ORDERS, "Work Orders.csv", "work-orders",
                workOrderService::findByCompany, csvFileGenerator::writeWorkOrdersToCsv);
    }

    @GetMapping("/assets")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportAssets(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.ASSETS, "Assets.csv", "assets",
                assetService::findByCompany, csvFileGenerator::writeAssetsToCsv);
    }

    @GetMapping("/locations")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportLocations(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.LOCATIONS, "Locations.csv", "locations",
                locationService::findByCompany, csvFileGenerator::writeLocationsToCsv);
    }

    @GetMapping("/parts")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportParts(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.PARTS_AND_MULTIPARTS, "Parts.csv", "parts",
                partService::findByCompany, csvFileGenerator::writePartsToCsv);
    }

    @GetMapping("/meters")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportMeters(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.METERS, "Meters.csv", "meters",
                meterService::findByCompany, csvFileGenerator::writeMetersToCsv);
    }

    @GetMapping("/preventive-maintenances")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportPreventiveMaintenances(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.PREVENTIVE_MAINTENANCES, "Preventive Maintenances.csv", "preventive-maintenances",
                preventiveMaintenanceService::findByCompany, csvFileGenerator::writePreventiveMaintenancesToCsv);
    }

    @GetMapping("/costs-times")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse exportCostsAndTimes(@RequestParam UUID uuid, HttpServletRequest req) {
        return export(req, uuid, PermissionEntity.WORK_ORDERS, "Costs and Times.csv", "costs-times",
                workOrderService::findWithTimeOrCostByCompany, csvFileGenerator::writeCostsAndTimesToCsv);
    }

    private <T> SuccessResponse export(HttpServletRequest req, UUID uuid, PermissionEntity permission,
                                       String fileName, String folder,
                                       BiFunction<Long, Pageable, Slice<T>> findPage,
                                       AsyncExportService.CsvWriter<T> csvWriter) {
        OwnUser user = userService.whoami(req);
        if (!user.getRole().getViewOtherPermissions().contains(permission))
            throw new CustomException("Access Denied", HttpStatus.FORBIDDEN);
        asyncExportService.export(user.getId(), uuid, fileName, folder, findPage, csvWriter);
        return new SuccessResponse(true, uuid.toString());
    }
}
