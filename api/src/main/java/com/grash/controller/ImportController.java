package com.grash.controller;

import com.grash.dto.SuccessResponse;
import com.grash.dto.imports.*;
import com.grash.exception.CustomException;
import com.grash.model.Company;
import com.grash.model.OwnUser;
import com.grash.model.enums.ImportEntity;
import com.grash.model.enums.Language;
import com.grash.model.enums.PermissionEntity;
import com.grash.model.enums.PlanFeatures;
import com.grash.service.AsyncImportService;
import com.grash.service.ImportService;
import com.grash.service.UserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

@RestController
@RequestMapping("/import")
@Tag(name = "import", description = "Imports run in the background. The caller picks a uuid and gets the result, " +
        "{created, updated} or {success: false, message}, over the WebSocket on " +
        "/notifications/{userId}/imports/{uuid}")
@RequiredArgsConstructor
public class ImportController {

    private final UserService userService;
    private final ImportService importService;
    private final AsyncImportService asyncImportService;

    @PostMapping("/work-orders")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse importWorkOrders(@Valid @RequestBody List<WorkOrderImportDTO> toImport,
                                           @RequestParam UUID uuid, HttpServletRequest req) {
        return importRows(req, uuid, PermissionEntity.WORK_ORDERS, toImport, importService::importWorkOrders);
    }

    @PostMapping("/assets")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse importAssets(@Valid @RequestBody List<AssetImportDTO> toImport,
                                           @RequestParam UUID uuid, HttpServletRequest req) {
        return importRows(req, uuid, PermissionEntity.ASSETS, toImport, importService::importAssets);
    }

    @PostMapping("/locations")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse importLocations(@Valid @RequestBody List<LocationImportDTO> toImport,
                                           @RequestParam UUID uuid, HttpServletRequest req) {
        return importRows(req, uuid, PermissionEntity.LOCATIONS, toImport, importService::importLocations);
    }

    @PostMapping("/meters")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse importMeters(@Valid @RequestBody List<MeterImportDTO> toImport,
                                           @RequestParam UUID uuid, HttpServletRequest req) {
        return importRows(req, uuid, PermissionEntity.METERS, toImport, importService::importMeters);
    }

    @PostMapping("/parts")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse importParts(@Valid @RequestBody List<PartImportDTO> toImport,
                                           @RequestParam UUID uuid, HttpServletRequest req) {
        return importRows(req, uuid, PermissionEntity.PARTS_AND_MULTIPARTS, toImport, importService::importParts);
    }

    @PostMapping("/preventive-maintenances")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public SuccessResponse importPreventiveMaintenances(@Valid @RequestBody List<PreventiveMaintenanceImportDTO> toImport,
                                           @RequestParam UUID uuid, HttpServletRequest req) {
        return importRows(req, uuid, PermissionEntity.PREVENTIVE_MAINTENANCES, toImport, importService::importPreventiveMaintenances);
    }

    @GetMapping("/download-template")
    @PreAuthorize("hasRole('ROLE_CLIENT')")
    public byte[] importMeters(@RequestParam Language language, @RequestParam ImportEntity importEntity,
                               HttpServletRequest req) throws IOException {
        String path =
                "import-templates/" + language.name().toLowerCase() + "/" + importEntity.name().toLowerCase() + ".csv";
        String fallbackPath = "import-templates/en/" + importEntity.name().toLowerCase() + ".csv";

        return readFileWithFallback(path, fallbackPath);
    }

    private <T> SuccessResponse importRows(HttpServletRequest req, UUID uuid, PermissionEntity permission,
                                           List<T> toImport,
                                           BiFunction<List<T>, Company, ImportResponse> importer) {
        OwnUser user = userService.whoami(req);
        if (!user.getRole().getCreatePermissions().contains(permission)
                || !user.getCompany().getSubscription().getSubscriptionPlan().getFeatures().contains(PlanFeatures.IMPORT_CSV))
            throw new CustomException("Access Denied", HttpStatus.FORBIDDEN);
        asyncImportService.importRows(user.getId(), uuid, toImport, importer);
        return new SuccessResponse(true, uuid.toString());
    }

    private byte[] readFileWithFallback(String path, String fallbackPath) throws IOException {
        ClassPathResource resource = new ClassPathResource(path);

        if (!resource.exists()) {
            resource = new ClassPathResource(fallbackPath);
        }

        return StreamUtils.copyToByteArray(resource.getInputStream());
    }
}


